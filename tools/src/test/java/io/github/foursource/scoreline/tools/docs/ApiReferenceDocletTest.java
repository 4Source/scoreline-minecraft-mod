package io.github.foursource.scoreline.tools.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import javax.lang.model.SourceVersion;
import javax.tools.DocumentationTool;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import jdk.javadoc.doclet.Doclet.Option;

public class ApiReferenceDocletTest {
    @TempDir
    private Path folder;

    private Path page(String name) {
        return folder.resolve("out/docs").resolve(name);
    }

    private String read(String name) throws IOException {
        return Files.readString(page(name)).replace("\r\n", "\n");
    }

    /** Runs the javadoc tool with the doclet over the package {@code test.api} and tells whether it succeeded; {@code messages} gets what it printed. */
    private boolean generate(StringWriter messages, String... classes) throws IOException {
        Path sources = Files.createDirectories(folder.resolve("src/test/api"));
        Files.writeString(sources.resolve("package-info.java"), "/** The package. */\npackage test.api;\n");
        for (String code : classes) {
            String name = code.replaceAll("(?s).*?\\bpublic (?:final )?(?:class|enum|interface|record) (\\w+).*", "$1");
            Files.writeString(sources.resolve(name + ".java"), "package test.api;\n" + code);
        }
        DocumentationTool tool = ToolProvider.getSystemDocumentationTool();
        try (StandardJavaFileManager files = tool.getStandardFileManager(null, null, null)) {
            List<String> options = List.of("-d", folder.resolve("out/docs").toString(), "-sourcepath", folder.resolve("src").toString());
            return tool.getTask(messages, files, null, ApiReferenceDoclet.class, options, files.getJavaFileObjectsFromPaths(sourceFiles(sources))).call();
        }
    }

    private static List<Path> sourceFiles(Path sources) throws IOException {
        try (var paths = Files.list(sources)) {
            // Against the alphabet, so the page's order is the doclet's own
            return paths.sorted(Comparator.reverseOrder()).toList();
        }
    }

    private void generated(String... classes) throws IOException {
        StringWriter messages = new StringWriter();
        assertTrue(generate(messages, classes), messages::toString);
    }

    private void assertRefused(String expectedMessage, String code) throws IOException {
        StringWriter messages = new StringWriter();
        boolean isGenerated;
        try {
            isGenerated = generate(messages, code);
        }
        catch (RuntimeException e) {
            messages.append(String.valueOf(e.getCause()));
            isGenerated = false;
        }
        assertFalse(isGenerated);
        assertTrue(messages.toString().contains(expectedMessage), messages::toString);
        assertFalse(Files.exists(page("index.md")));
    }

    /**
     * Bug: a member, a parameter or a line of the Javadoc missing from the page, a private one on it, or a link to an anchor that does not exist
     */
    @Test
    void t739_writesEveryPublicMember() throws IOException {
        String thing = """
                import java.util.Map;
                /**
                 * A thing_of [x], see {@link #make} and {@link Kind#A}.
                 * <p>
                 * It has:
                 * <ul>
                 * <li><b>One</b>, a {@code List<T>} | {@link String}.</li>
                 * <li>Two.</li>
                 * </ul>
                 * The end.
                 *
                 * @param <T> what it holds
                 */
                public final class Thing<T> {
                    /** The most. */
                    public static final int MAX = 64;
                    /** Hidden. */
                    private int hidden;
                    /** Hidden. */
                    private Thing() {}
                    /**
                     * Makes one.
                     *
                     * @param <U> its type
                     * @param name the name
                     * @param values the values
                     * @return the thing
                     * @throws IllegalStateException when full
                     */
                    public static <U> Thing<U> make(String name, Map<String, U> values) { return null; }
                    /** Makes one more, unlike {@link Thing#make}. */
                    public void make() {}
                    /** Hidden. */
                    void packagePrivate() {}
                    /** Builds one. */
                    public static final class Builder {
                        /** Hidden. */
                        private Builder() {}
                        /** Ends. */
                        public void build() {}
                    }
                    /** What it is. */
                    public enum Kind {
                        /** The first. */
                        A,
                        /** The second. */
                        B,
                    }
                }
                """;
        String provider = """
                /** Gives things. */
                public interface Provider {
                    /** Gives one. */
                    Thing<String> give();
                    /** Gives a number. */
                    default <N extends Number & Comparable<N>> N number() { return null; }
                }
                """;

        generated(thing, provider);

        assertEquals("""
                # API reference

                The package.

                | Type | Description |
                | --- | --- |
                | [`Provider`](Provider.md) | Gives things. |
                | [`Thing`](Thing.md) | A thing\\_of \\[x\\], see [`make`](Thing.md#Thing.make) and [`Thing.Kind.A`](Thing.md#Thing.Kind). |

                """, read("index.md"));
        assertEquals("""
                # `Provider` { #Provider }

                ```java
                interface Provider
                ```

                Gives things.

                ## `give()` { #Provider.give }

                ```java
                Thing<String> give()
                ```

                Gives one.

                ## `number()` { #Provider.number }

                ```java
                default <N extends Number & Comparable<N>> N number()
                ```

                Gives a number.

                """, read("Provider.md"));
        assertEquals("""
                # `Thing` { #Thing }

                ```java
                class Thing<T>
                ```

                A thing\\_of \\[x\\], see [`make`](Thing.md#Thing.make) and [`Thing.Kind.A`](Thing.md#Thing.Kind).

                It has:


                - **One**, a `List<T>` \\| `String`.
                - Two.

                The end.

                | Parameter | Description |
                | --- | --- |
                | `<T>` | what it holds |

                ## `MAX` { #Thing.MAX }

                ```java
                static int MAX
                ```

                The most.

                ## `make(name, values)` { #Thing.make }

                ```java
                static <U> Thing<U> make(String name, Map<String, U> values)
                ```

                Makes one.

                | Parameter | Description |
                | --- | --- |
                | `<U>` | its type |
                | `name` | the name |
                | `values` | the values |

                **Returns** the thing

                **Throws** `IllegalStateException` when full

                ## `make()` { #Thing.make-2 }

                ```java
                void make()
                ```

                Makes one more, unlike [`Thing.make`](Thing.md#Thing.make).

                ## `Thing.Builder` { #Thing.Builder }

                ```java
                class Thing.Builder
                ```

                Builds one.

                ### `build()` { #Thing.Builder.build }

                ```java
                void build()
                ```

                Ends.

                ## `Thing.Kind` { #Thing.Kind }

                ```java
                enum Thing.Kind
                ```

                What it is.

                | Constant | Description |
                | --- | --- |
                | `A` | The first. |
                | `B` | The second. |

                """, read("Thing.md"));
    }

    /**
     * Bug: a line of exactly 90 characters broken, or a longer one left to scroll sideways
     */
    @Test
    void t740_breaksOnlyLongSignatures() throws IOException {
        // "void " + name + "(String first, int second)" has 90 characters with a name of 59
        String fits = "a".repeat(59);
        generated("/** Long. */\npublic interface Long {\n/** Fits. */\nvoid " + fits + "(String first, int second);\n/** Too long. */\nvoid b" + fits + "(String first, int second);\n}");
        String page = read("Long.md");

        assertTrue(page.contains("```java\nvoid " + fits + "(String first, int second)\n```"), page);
        assertTrue(page.contains("```java\nvoid b" + fits + "(\n        String first,\n        int second)\n```"), page);
    }

    /**
     * Bug: something the doclet cannot write left out of the page without a word
     */
    @Test
    void t741_refusesWhatItCannotWrite() throws IOException {
        assertRefused("has no Javadoc", "public interface Bad {}");
        assertRefused("cannot write this in the Javadoc of test.api.Bad: <i>", "/** An <i>unknown</i> element. */\npublic interface Bad {}");
        assertRefused("cannot write this in the Javadoc of test.api.Bad: {@literal x}", "/** A {@literal x}. */\npublic interface Bad {}");
        assertRefused("cannot write this in the Javadoc of test.api.Bad: @since 1", "/** A tag.\n * @since 1 */\npublic interface Bad {}");
        assertRefused("cannot write this in the Javadoc of test.api.Bad: {@link #gone}", "/** See {@link #gone}. */\npublic interface Bad {}");
        assertRefused("cannot write this in the Javadoc of test.api.Bad: {@link String text}", "/** See {@link String text}. */\npublic interface Bad {}");
        assertRefused("cannot write this in the Javadoc of test.api.Bad: {@link #hidden}",
                "/** See {@link #hidden}. */\npublic final class Bad {\n/** H. */\nprivate int hidden;\nprivate Bad() {}\n}");
        assertRefused("cannot write this in the Javadoc of test.api.Bad: {@link java.util}", "/** See {@link java.util}. */\npublic interface Bad {}");
        assertRefused("cannot write this in the Javadoc of test.api.Bad: {@link Hidden}", "/** See {@link Hidden}. */\npublic interface Bad {}\n/** H. */\ninterface Hidden {}");
        assertRefused("cannot write the declaration of test.api.Bad", "/** A record.\n * @param a a */\npublic record Bad(int a) {}");
        assertRefused("cannot write the declaration of test.api.Bad", "/** Extends. */\npublic class Bad extends Thread {}");
        assertRefused("cannot write the declaration of test.api.Bad", "/** Implements. */\npublic interface Bad extends Runnable {}");
        assertRefused("cannot write several lines into a table, in the Javadoc of test.api.Bad", "/** Long.\n * @param <T> one<p>two */\npublic interface Bad<T> {}");
        assertRefused("cannot write several lines into a table, in the Javadoc of A", "/** Long. */\npublic enum Bad {\n/** One<p>two. */\nA }");
        assertRefused("cannot write the constructor of test.api.Bad", "/** Open. */\npublic final class Bad {\n/** Makes one. */\npublic Bad() {}\n}");
    }

    /**
     * Bug: a folder that cannot be written passes as success, so the site is built with the old page
     */
    @Test
    void t742_failsWhenThePageCannotBeWritten() throws IOException {
        Files.createDirectories(page("index.md"));
        StringWriter messages = new StringWriter();
        boolean isGenerated;
        try {
            isGenerated = generate(messages, "/** Good. */\npublic interface Good {}");
        }
        catch (RuntimeException e) {
            messages.append(String.valueOf(e.getCause()));
            isGenerated = false;
        }

        assertFalse(isGenerated);
        assertTrue(messages.toString().contains(UncheckedIOException.class.getName()), messages::toString);
    }

    /**
     * Bug: the javadoc tool refuses the doclet or the folder Gradle passes
     */
    @Test
    void t743_describesItselfToTheTool() {
        ApiReferenceDoclet doclet = new ApiReferenceDoclet();
        assertEquals("ApiReference", doclet.getName());
        assertEquals(SourceVersion.latest(), doclet.getSupportedSourceVersion());

        Set<? extends Option> options = doclet.getSupportedOptions();
        assertEquals(1, options.size());
        Option option = options.iterator().next();
        assertEquals(List.of("-d"), option.getNames());
        assertEquals(1, option.getArgumentCount());
        assertEquals("<folder>", option.getParameters());
        assertEquals("The folder to write the pages to", option.getDescription());
        assertEquals(Option.Kind.STANDARD, option.getKind());
        assertTrue(option.process("-d", List.of("folder")));
    }
}
