package io.github.foursource.scoreline.tools.docs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.util.ElementFilter;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.doctree.DocTree;
import com.sun.source.doctree.EndElementTree;
import com.sun.source.doctree.LinkTree;
import com.sun.source.doctree.LiteralTree;
import com.sun.source.doctree.ParamTree;
import com.sun.source.doctree.ReturnTree;
import com.sun.source.doctree.StartElementTree;
import com.sun.source.doctree.TextTree;
import com.sun.source.doctree.ThrowsTree;
import com.sun.source.util.DocTreePath;

import jdk.javadoc.doclet.Doclet;
import jdk.javadoc.doclet.DocletEnvironment;
import jdk.javadoc.doclet.Reporter;

/**
 * Writes the Javadoc of the {@code api} module as Markdown pages for the docs site: {@code index.md} with the package and a list of its types, and a page per type, with the types nested in it. A page
 * of the site has its navigation, search and colors, which Javadoc's own HTML has not.
 * <p>
 * It knows only the tags and HTML elements the API's Javadoc uses. Any other stops the build with a message, so nothing goes missing from the pages unseen.
 */
public final class ApiReferenceDoclet implements Doclet {
    /** The longest signature written on one line; a longer one gets a line per parameter. */
    private static final int MAX_LINE_LENGTH = 90;

    /** The folder to write to, from the option {@code -d}. */
    private Path outputFolder;
    /** The sources and their comments. */
    private DocletEnvironment environment;
    /** The anchor of each type, method and constant on its page. */
    private final Map<Element, String> anchors = new HashMap<>();

    /** Creates the doclet; the javadoc tool needs this constructor. */
    public ApiReferenceDoclet() {}

    /**
     * Does nothing: problems are thrown, which the javadoc tool reports.
     *
     * @param locale unused
     * @param reporter unused
     */
    @Override
    public void init(Locale locale, Reporter reporter) {}

    /**
     * Gives the name the javadoc tool uses in messages.
     *
     * @return the name
     */
    @Override
    public String getName() {
        return "ApiReference";
    }

    /**
     * Gives the one option, the output folder.
     *
     * @return the options
     */
    @Override
    public Set<Option> getSupportedOptions() {
        return Set.of(new OutputFolderOption());
    }

    /**
     * Gives the newest Java version the sources may use.
     *
     * @return the version of the running Java
     */
    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latest();
    }

    /**
     * Writes the pages.
     *
     * @param environment the sources and their comments
     * @return true; a problem is thrown instead
     */
    @Override
    public boolean run(DocletEnvironment environment) {
        this.environment = environment;
        // By name, so a nested type follows the one around it
        List<TypeElement> types = ElementFilter.typesIn(environment.getIncludedElements()).stream().sorted(Comparator.comparing(type -> type.getQualifiedName().toString())).toList();
        types.forEach(this::addAnchors);

        StringBuilder index = new StringBuilder("# API reference\n\n");
        for (PackageElement packageElement : ElementFilter.packagesIn(environment.getIncludedElements())) {
            index.append(description(packageElement));
        }
        Map<String, StringBuilder> pages = new TreeMap<>();
        List<String> rows = new ArrayList<>();
        for (TypeElement type : types) {
            if (type.getNestingKind().isNested()) {
                pages.get(pageOf(type)).append(typeSection("##", type));
            }
            else {
                pages.put(pageOf(type), new StringBuilder(typeSection("#", type)));
                DocCommentTree comment = environment.getDocTrees().getDocCommentTree(type);
                rows.add("| [`" + nameOf(type) + "`](" + pageOf(type) + ") | " + markdown(type, comment, comment.getFirstSentence()) + " |\n");
            }
        }
        pages.put("index.md", index.append(table("Type", rows)));
        try {
            Files.createDirectories(outputFolder);
            for (Map.Entry<String, StringBuilder> page : pages.entrySet()) {
                Files.writeString(outputFolder.resolve(page.getKey()), page.getValue());
            }
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return true;
    }

    /**
     * Gives a type and its members their anchors: {@code StatDefinition}, {@code StatDefinition.general}, and {@code StatDefinition.general-2} for the second method of that name. An enum's constants
     * share the anchor of the enum, whose table lists them.
     *
     * @param type the type
     */
    private void addAnchors(TypeElement type) {
        String typeAnchor = nameOf(type);
        anchors.put(type, typeAnchor);
        Map<String, Integer> countByAnchor = new HashMap<>();
        for (Element member : members(type)) {
            if (member.getKind() == ElementKind.ENUM_CONSTANT) {
                anchors.put(member, typeAnchor);
            }
            else {
                String anchor = typeAnchor + "." + member.getSimpleName();
                int count = countByAnchor.merge(anchor, 1, Integer::sum);
                anchors.put(member, count == 1 ? anchor : anchor + "-" + count);
            }
        }
    }

    /**
     * Lists the members of a type that belong on the page, in the order of the source. A nested type is one of them, but has a section of its own.
     *
     * @param type the type
     * @return its public members, without those the compiler adds, such as an enum's {@code values()}
     */
    private List<? extends Element> members(TypeElement type) {
        return type.getEnclosedElements().stream().filter(environment::isIncluded).filter(member -> environment.getDocTrees().getTree(member) != null).toList();
    }

    /**
     * Writes a type: its declaration, its description and its members.
     *
     * @param level the number signs of its heading; its members get one more
     * @param type the type
     * @return the Markdown
     * @throws IllegalArgumentException for a public constructor, a kind of type other than class, interface and enum, a superclass or an interface it implements, none of which the API has
     */
    private String typeSection(String level, TypeElement type) {
        String superclass = type.getSuperclass().toString();
        boolean isPlainClass = type.getKind() == ElementKind.CLASS && superclass.equals("java.lang.Object");
        if (!(isPlainClass || type.getKind() == ElementKind.INTERFACE || type.getKind() == ElementKind.ENUM) || !type.getInterfaces().isEmpty()) {
            throw new IllegalArgumentException("ApiReferenceDoclet cannot write the declaration of " + type);
        }
        String kind = type.getKind().toString().toLowerCase(Locale.ROOT);
        StringBuilder section = new StringBuilder(heading(level, nameOf(type), type));
        section.append(codeBlock(kind + " " + nameOf(type) + typeParameters(type.getTypeParameters())));
        section.append(description(type));
        List<? extends Element> members = members(type);
        List<String> constants = members.stream().filter(member -> member.getKind() == ElementKind.ENUM_CONSTANT)
                .map(constant -> "| `" + constant.getSimpleName() + "` | " + cell(constant, description(constant).strip()) + " |\n").toList();
        section.append(table("Constant", constants));
        for (Element member : members) {
            if (member.getKind() == ElementKind.CONSTRUCTOR) {
                throw new IllegalArgumentException("ApiReferenceDoclet cannot write the constructor of " + type);
            }
            if (member instanceof ExecutableElement method) {
                String names = method.getParameters().stream().map(parameter -> parameter.getSimpleName().toString()).collect(Collectors.joining(", "));
                section.append(heading(level + "#", method.getSimpleName() + "(" + names + ")", method)).append(codeBlock(signature(method))).append(description(method));
            }
            else if (member instanceof VariableElement field && field.getKind() == ElementKind.FIELD) {
                // Without its value: a mod uses the name, and the value may change
                section.append(heading(level + "#", field.getSimpleName().toString(), field)).append(codeBlock(modifiers(field) + shortNames(field.asType().toString()) + " " + field.getSimpleName()))
                        .append(description(field));
            }
        }
        return section.toString();
    }

    /**
     * Writes a method's declaration, on several lines when it is long.
     *
     * @param method the method
     * @return the declaration
     */
    private static String signature(ExecutableElement method) {
        String typeParameters = typeParameters(method.getTypeParameters());
        String start = modifiers(method) + (typeParameters.isEmpty() ? "" : typeParameters + " ") + shortNames(method.getReturnType().toString()) + " " + method.getSimpleName() + "(";
        List<String> parameters = method.getParameters().stream().map(parameter -> shortNames(parameter.asType().toString()) + " " + parameter.getSimpleName()).toList();
        String line = start + String.join(", ", parameters) + ")";
        if (line.length() > MAX_LINE_LENGTH) {
            return start + "\n        " + String.join(",\n        ", parameters) + ")";
        }
        return line;
    }

    /**
     * Writes the modifiers a mod has to know: {@code static}, and {@code default} for an interface's method that need not be implemented. Everything on the page is public.
     *
     * @param member the method or constant
     * @return {@code "static "}, {@code "default "} or nothing
     */
    private static String modifiers(Element member) {
        if (member.getModifiers().contains(Modifier.DEFAULT)) {
            return "default ";
        }
        return member.getModifiers().contains(Modifier.STATIC) ? "static " : "";
    }

    /**
     * Writes type parameters with their bounds.
     *
     * @param parameters the parameters
     * @return such as {@code <T>} or {@code <T extends Item>}, or nothing without any
     */
    private static String typeParameters(List<? extends TypeParameterElement> parameters) {
        return parameters.isEmpty() ? "" : parameters.stream().map(parameter -> {
            String bounds = parameter.getBounds().stream().map(bound -> shortNames(bound.toString())).collect(Collectors.joining(" & "));
            return bounds.equals("Object") ? parameter.toString() : parameter + " extends " + bounds;
        }).collect(Collectors.joining(", ", "<", ">"));
    }

    /**
     * Drops the packages from a type as the compiler writes it.
     *
     * @param type such as {@code java.util.Map<java.lang.String,java.lang.String>}
     * @return such as {@code Map<String, String>}
     */
    private static String shortNames(String type) {
        return type.replaceAll("\\b([a-z]\\w*\\.)+", "").replace(",", ", ");
    }

    /**
     * Gives a type's name without its package, a nested one with the type around it.
     *
     * @param type the type
     * @return such as {@code StatDefinition.Builder}
     */
    private static String nameOf(TypeElement type) {
        return shortNames(type.getQualifiedName().toString());
    }

    /**
     * Gives the page a type or member is on: that of the outermost type around it.
     *
     * @param element the type or member
     * @return the page's file name, such as {@code StatDefinition.md} also for {@code StatDefinition.Builder}
     */
    private String pageOf(Element element) {
        return nameOf(environment.getElementUtils().getOutermostTypeElement(element)) + ".md";
    }

    /**
     * Writes a heading with the element's anchor.
     *
     * @param level the number signs
     * @param text the text, written as code
     * @param element what the heading stands above
     * @return the Markdown
     */
    private String heading(String level, String text, Element element) {
        return level + " `" + text + "` { #" + anchors.get(element) + " }\n\n";
    }

    /**
     * Writes a block of Java code.
     *
     * @param code the code
     * @return the Markdown
     */
    private static String codeBlock(String code) {
        return "```java\n" + code + "\n```\n\n";
    }

    /**
     * Writes a table that explains names.
     *
     * @param title the heading of the first column
     * @param rows the rows
     * @return the Markdown, or nothing without rows
     */
    private static String table(String title, List<String> rows) {
        return rows.isEmpty() ? "" : "| " + title + " | Description |\n| --- | --- |\n" + String.join("", rows) + "\n";
    }

    /**
     * Checks a text for a table's cell, which must stay on one line.
     *
     * @param element the element the text belongs to
     * @param text the text
     * @return the text
     * @throws IllegalArgumentException when it has several lines, such as from a paragraph or a list
     */
    private static String cell(Element element, String text) {
        if (text.contains("\n")) {
            throw new IllegalArgumentException("ApiReferenceDoclet cannot write several lines into a table, in the Javadoc of " + element + ": " + text);
        }
        return text;
    }

    /**
     * Writes an element's Javadoc: the text, then its parameters, what it returns and what it throws.
     *
     * @param element the element
     * @return the Markdown
     * @throws IllegalArgumentException when it has no Javadoc, or holds a tag or HTML element this doclet does not know
     */
    private String description(Element element) {
        DocCommentTree comment = environment.getDocTrees().getDocCommentTree(element);
        if (comment == null) {
            throw new IllegalArgumentException(element + " has no Javadoc");
        }
        List<String> parameters = new ArrayList<>();
        StringBuilder results = new StringBuilder();
        for (DocTree tag : comment.getBlockTags()) {
            switch (tag) {
            case ParamTree param -> {
                String name = param.isTypeParameter() ? "<" + param.getName() + ">" : param.getName().toString();
                parameters.add("| `" + name + "` | " + cell(element, markdown(element, comment, param.getDescription())) + " |\n");
            }
            case ReturnTree returned -> results.append("**Returns** ").append(markdown(element, comment, returned.getDescription())).append("\n\n");
            case ThrowsTree thrown ->
                results.append("**Throws** `").append(shortNames(thrown.getExceptionName().toString())).append("` ").append(markdown(element, comment, thrown.getDescription())).append("\n\n");
            default -> throw unknown(element, tag);
            }
        }
        return markdown(element, comment, comment.getFullBody()) + "\n\n" + table("Parameter", parameters) + results;
    }

    /**
     * Turns a part of a Javadoc comment into Markdown.
     *
     * @param element the element the comment belongs to
     * @param comment the whole comment
     * @param parts the part
     * @return the Markdown
     */
    private String markdown(Element element, DocCommentTree comment, List<? extends DocTree> parts) {
        StringBuilder text = new StringBuilder();
        for (DocTree part : parts) {
            text.append(switch (part) {
            case TextTree plain -> plain.getBody().replaceAll("\\s+", " ").replaceAll("[\\\\`*_\\[\\]<>|]", "\\\\$0");
            case LiteralTree code when code.getKind() == DocTree.Kind.CODE -> "`" + code.getBody().getBody() + "`";
            case LinkTree link -> link(element, comment, link);
            case StartElementTree start -> switch (start.getName().toString()) {
            case "b" -> "**";
            case "p", "ul" -> "\n\n";
            case "li" -> "\n- ";
            default -> throw unknown(element, part);
            };
            case EndElementTree end -> switch (end.getName().toString()) {
            case "b" -> "**";
            case "ul" -> "\n\n";
            default -> "";
            };
            default -> throw unknown(element, part);
            });
        }
        // Spaces that line breaks of the comment left around the paragraphs
        return text.toString().replaceAll(" *\n *", "\n").strip();
    }

    /**
     * Writes a link: to its place on its page, or only the name of something that has none, such as a class of Minecraft.
     *
     * @param element the element the comment belongs to
     * @param comment the whole comment
     * @param link the link
     * @return the Markdown
     */
    private String link(Element element, DocCommentTree comment, LinkTree link) {
        DocTreePath path = DocTreePath.getPath(environment.getDocTrees().getPath(element), comment, link.getReference());
        Element target = environment.getDocTrees().getElement(path);
        if (target == null || target instanceof PackageElement || !link.getLabel().isEmpty()) {
            throw unknown(element, link);
        }
        String name;
        if (target instanceof TypeElement type) {
            name = nameOf(type);
        }
        else {
            // The type is named only where the link itself names it
            String type = link.getReference().getSignature().startsWith("#") ? "" : nameOf((TypeElement) target.getEnclosingElement()) + ".";
            name = type + target.getSimpleName();
        }
        String anchor = anchors.get(target);
        if (anchor == null && environment.isIncluded(environment.getElementUtils().getPackageOf(target))) {
            // Something private: a link such as #unit finds the field and not the method unit(String)
            throw unknown(element, link);
        }
        return anchor == null ? "`" + name + "`" : "[`" + name + "`](" + pageOf(target) + "#" + anchor + ")";
    }

    /**
     * Makes the error for something this doclet cannot write.
     *
     * @param element the element the comment belongs to
     * @param tree the part of the comment
     * @return the exception to throw
     */
    private static IllegalArgumentException unknown(Element element, DocTree tree) {
        return new IllegalArgumentException("ApiReferenceDoclet cannot write this in the Javadoc of " + element + ": " + tree);
    }

    /** The option {@code -d <folder>}, which Gradle's Javadoc task always passes. */
    private final class OutputFolderOption implements Option {
        /**
         * Tells how many arguments follow the option.
         *
         * @return 1, the folder
         */
        @Override
        public int getArgumentCount() {
            return 1;
        }

        /**
         * Describes the option in the tool's help.
         *
         * @return the description
         */
        @Override
        public String getDescription() {
            return "The folder to write the pages to";
        }

        /**
         * Tells where the tool's help lists the option.
         *
         * @return the kind
         */
        @Override
        public Kind getKind() {
            return Kind.STANDARD;
        }

        /**
         * Gives the option's name.
         *
         * @return the name
         */
        @Override
        public List<String> getNames() {
            return List.of("-d");
        }

        /**
         * Describes the argument in the tool's help.
         *
         * @return the description
         */
        @Override
        public String getParameters() {
            return "<folder>";
        }

        /**
         * Takes the folder.
         *
         * @param option the option's name
         * @param arguments the folder
         * @return true, as every path is accepted
         */
        @Override
        public boolean process(String option, List<String> arguments) {
            outputFolder = Path.of(arguments.getFirst());
            return true;
        }
    }
}
