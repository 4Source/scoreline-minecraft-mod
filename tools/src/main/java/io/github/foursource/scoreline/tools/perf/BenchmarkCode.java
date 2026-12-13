package io.github.foursource.scoreline.tools.perf;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceClassVisitor;

/**
 * Gives every benchmark of a version a fingerprint of its compiled code, so two versions can be asked whether the benchmark itself changed.
 * <p>
 * A benchmark's code is its method and everything that reaches within the benchmark classes: called methods, also through lambdas and method references, the static initializers of static fields it
 * reads, and the state it runs on, which is the instance fields, constructors, {@code @Setup} and {@code @TearDown} methods of its own class and of its parameters, inherited ones included. An object
 * of a benchmark class that is created counts with all its instance methods, because the mod calls them through an interface. The mod's own code does not count, nor do line numbers.
 */
public final class BenchmarkCode {
    private static final String BENCHMARK = "Lorg/openjdk/jmh/annotations/Benchmark;";
    private static final String SETUP = "Lorg/openjdk/jmh/annotations/Setup;";
    private static final String TEAR_DOWN = "Lorg/openjdk/jmh/annotations/TearDown;";
    private static final String CONSTRUCTOR = "<init>";
    private static final String STATIC_INITIALIZER = "<clinit>";
    /** The compiler numbers lambdas through the whole class, so one added elsewhere would change them all. */
    private static final Pattern LAMBDA = Pattern.compile("(lambda\\$\\w+)\\$\\d+");
    /** The hex digits kept of a hash; two versions of one benchmark never share them by chance. */
    private static final int FINGERPRINT_DIGITS = 12;

    /** The classes of the folder by their internal name. */
    private final Map<String, ClassNode> classes = new HashMap<>();

    private BenchmarkCode() {}

    /**
     * Finds the benchmarks in compiled classes and gives each its fingerprint.
     *
     * @param classFolder the folder with the compiled benchmark classes and nothing of the mod
     * @return qualified method name → fingerprint, sorted by name
     * @throws PerfInputException if the folder is missing or holds no benchmark
     * @throws IOException if a class file cannot be read
     * @throws IllegalArgumentException if a benchmark has no ID, or two share one
     * @throws NoSuchAlgorithmException never: every Java runtime has SHA-256
     */
    public static SortedMap<String, String> fingerprints(Path classFolder) throws PerfInputException, IOException, NoSuchAlgorithmException {
        if (!Files.isDirectory(classFolder)) {
            throw new PerfInputException(classFolder + ": not a folder", null);
        }
        BenchmarkCode code = new BenchmarkCode();
        code.readClasses(classFolder);

        SortedMap<String, String> fingerprints = new TreeMap<>();
        Map<String, String> methodsById = new HashMap<>();
        for (ClassNode owner : code.classes.values()) {
            for (MethodNode method : owner.methods) {
                if (!isAnnotated(method, BENCHMARK)) {
                    continue;
                }
                String qualifiedMethod = Type.getObjectType(owner.name).getClassName() + "." + method.name;
                String other = methodsById.put(BenchmarkName.of(qualifiedMethod).id(), qualifiedMethod);
                if (other != null) {
                    throw new IllegalArgumentException(qualifiedMethod + " and " + other + " have the same ID");
                }
                fingerprints.put(qualifiedMethod, hash(code.collect(owner, method)));
            }
        }
        if (fingerprints.isEmpty()) {
            throw new PerfInputException(classFolder + ": no benchmark found", null);
        }
        return fingerprints;
    }

    /**
     * Reads every class file below a folder, without line numbers and local variable names.
     *
     * @param classFolder the folder
     * @throws IOException if a file cannot be read
     */
    private void readClasses(Path classFolder) throws IOException {
        List<Path> files;
        try (Stream<Path> entries = Files.walk(classFolder)) {
            files = entries.filter(file -> file.toString().endsWith(".class")).toList();
        }
        for (Path file : files) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            classes.put(node.name, node);
        }
    }

    /**
     * Collects the text of everything that belongs to one benchmark.
     *
     * @param owner the benchmark's class
     * @param benchmark the benchmark method
     * @return the texts, sorted, so the order in the class files does not matter
     */
    private Set<String> collect(ClassNode owner, MethodNode benchmark) {
        Set<String> texts = new TreeSet<>();
        Deque<Member> work = new ArrayDeque<>();
        work.add(new Member(owner.name, benchmark.name, benchmark.desc));
        addState(owner.name, texts, work);
        for (Type parameter : Type.getArgumentTypes(benchmark.desc)) {
            addState(parameter.getInternalName(), texts, work);
        }

        Set<Member> seen = new HashSet<>();
        while (!work.isEmpty()) {
            Member member = work.remove();
            if (!seen.add(member)) {
                continue;
            }
            // A superclass's method of the same name counts as well: it runs when the subclass's calls it or is missing
            for (ClassNode declaring : withSuperclasses(member.owner())) {
                for (MethodNode method : declaring.methods) {
                    if (method.name.equals(member.name()) && method.desc.equals(member.descriptor())) {
                        texts.add(declaring.name + " " + text(method::accept));
                        method.instructions.forEach(instruction -> addReached(instruction, work));
                    }
                }
            }
        }
        return texts;
    }

    /**
     * Adds what JMH prepares before it calls a benchmark: the state's fields and the methods that fill it.
     *
     * @param state the internal name of the state's class; one outside the folder, such as JMH's {@code Blackhole}, adds nothing
     * @param texts gets the fields
     * @param work gets the constructors, the setup and the tear-down methods
     */
    private void addState(String state, Set<String> texts, Deque<Member> work) {
        for (ClassNode node : withSuperclasses(state)) {
            for (FieldNode field : node.fields) {
                // A static field's value is part of the code that reads it
                if ((field.access & Opcodes.ACC_STATIC) == 0) {
                    texts.add(node.name + " " + text(field::accept));
                }
            }
            for (MethodNode method : node.methods) {
                if (method.name.equals(CONSTRUCTOR) || isAnnotated(method, SETUP) || isAnnotated(method, TEAR_DOWN)) {
                    work.add(new Member(node.name, method.name, method.desc));
                }
            }
        }
    }

    /**
     * Adds the methods one instruction leads to.
     *
     * @param instruction the instruction
     * @param work gets the methods
     */
    private void addReached(AbstractInsnNode instruction, Deque<Member> work) {
        if (instruction instanceof MethodInsnNode call) {
            work.add(new Member(call.owner, call.name, call.desc));
        }
        else if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC) {
            work.add(new Member(field.owner, STATIC_INITIALIZER, "()V"));
        }
        else if (instruction instanceof TypeInsnNode type && type.getOpcode() == Opcodes.NEW) {
            addInstanceMethods(type.desc, work);
        }
        else if (instruction instanceof InvokeDynamicInsnNode dynamic) {
            for (Object argument : dynamic.bsmArgs) {
                if (argument instanceof Handle handle) {
                    work.add(new Member(handle.getOwner(), handle.getName(), handle.getDesc()));
                    // A reference to a constructor (Fake::new) creates an object as well
                    if (handle.getTag() == Opcodes.H_NEWINVOKESPECIAL) {
                        addInstanceMethods(handle.getOwner(), work);
                    }
                }
            }
        }
    }

    /**
     * Adds every method an object can be called with from outside the folder.
     *
     * @param created the internal name of the created object's class
     * @param work gets the methods
     */
    private void addInstanceMethods(String created, Deque<Member> work) {
        for (ClassNode node : withSuperclasses(created)) {
            for (MethodNode method : node.methods) {
                if ((method.access & Opcodes.ACC_STATIC) == 0) {
                    work.add(new Member(node.name, method.name, method.desc));
                }
            }
        }
    }

    /**
     * Follows a class upwards.
     *
     * @param name a class's internal name
     * @return the class and its superclasses, as far as they are in the folder
     */
    private List<ClassNode> withSuperclasses(String name) {
        List<ClassNode> chain = new ArrayList<>();
        for (ClassNode node = classes.get(name); node != null; node = classes.get(node.superName)) {
            chain.add(node);
        }
        return chain;
    }

    /**
     * Looks for an annotation.
     *
     * @param method the method
     * @param annotation the annotation's descriptor
     * @return whether the method carries it
     */
    private static boolean isAnnotated(MethodNode method, String annotation) {
        List<AnnotationNode> annotations = method.visibleAnnotations == null ? List.of() : method.visibleAnnotations;
        return annotations.stream().anyMatch(node -> node.desc.equals(annotation));
    }

    /**
     * Prints a method or a field as text, its annotations included.
     *
     * @param member hands the member to a visitor
     * @return the text, with lambdas named without their number
     */
    private static String text(Consumer<ClassVisitor> member) {
        Textifier textifier = new Textifier();
        member.accept(new TraceClassVisitor(null, textifier, null));
        StringWriter text = new StringWriter();
        textifier.print(new PrintWriter(text));
        return LAMBDA.matcher(text.toString()).replaceAll("$1");
    }

    /**
     * Shortens a benchmark's code to its fingerprint.
     *
     * @param texts the texts of one benchmark
     * @return the first digits of their SHA-256
     * @throws NoSuchAlgorithmException never: every Java runtime has SHA-256
     */
    private static String hash(Set<String> texts) throws NoSuchAlgorithmException {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(String.join("\n", texts).getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest).substring(0, FINGERPRINT_DIGITS);
    }

    /**
     * A method as an instruction names it.
     *
     * @param owner the internal name of the class it is called on, which need not declare it
     * @param name the method's name
     * @param descriptor its parameters and return type
     */
    private record Member(String owner, String name, String descriptor) {}
}
