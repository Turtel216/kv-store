package raftkv.gradle.rules;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.constantpool.ClassEntry;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.classfile.constantpool.PoolEntry;
import java.lang.classfile.constantpool.Utf8Entry;
import java.lang.classfile.instruction.MonitorInstruction;
import java.lang.reflect.AccessFlag;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Lists everything a compiled class refers to.
 *
 * Working on bytecode instead of source catches fully qualified names and calls
 * such as System.nanoTime() that need no import.
 */
final class ClassScanner {

    /** A class name inside a descriptor or generic signature, such as Ljava/util/Random; */
    private static final Pattern DESCRIPTOR_TYPE = Pattern.compile("L([^;<>()\\[\\]]+)[;<]");

    private ClassScanner() {}

    record ScannedClass(String name, Set<Reference> references) {}

    static ScannedClass scan(byte[] classFile) {
        ClassModel model = ClassFile.of().parse(classFile);
        Set<Reference> references = Stream.concat(poolReferences(model), monitorReferences(model))
                .collect(Collectors.toUnmodifiableSet());
        return new ScannedClass(binaryName(model.thisClass().asInternalName()), references);
    }

    /**
     * The constant pool holds every class, field and method the code uses, and
     * every descriptor and signature, so walking it finds all of them at once.
     */
    private static Stream<Reference> poolReferences(ClassModel model) {
        return StreamSupport.stream(model.constantPool().spliterator(), false)
                .flatMap(ClassScanner::references);
    }

    private static Stream<Reference> references(PoolEntry entry) {
        return switch (entry) {
            case ClassEntry type -> typesIn(type.asInternalName());
            case MemberRefEntry member -> Stream.of(new Reference.Member(
                    binaryName(member.owner().asInternalName()), member.name().stringValue()));
            case Utf8Entry text -> typesInDescriptor(text.stringValue());
            default -> Stream.empty();
        };
    }

    /** A class entry is a plain name, or a descriptor when it names an array type. */
    private static Stream<Reference> typesIn(String internalName) {
        return internalName.startsWith("[")
                ? typesInDescriptor(internalName)
                : Stream.of(new Reference.Type(binaryName(internalName)));
    }

    private static Stream<Reference> typesInDescriptor(String text) {
        return DESCRIPTOR_TYPE.matcher(text).results()
                .map(match -> new Reference.Type(binaryName(match.group(1))));
    }

    private static Stream<Reference> monitorReferences(ClassModel model) {
        return model.methods().stream()
                .filter(ClassScanner::usesMonitor)
                .map(method -> new Reference.Monitor());
    }

    private static boolean usesMonitor(MethodModel method) {
        return method.flags().has(AccessFlag.SYNCHRONIZED)
                || method.code().stream()
                        .flatMap(CodeModel::elementStream)
                        .anyMatch(MonitorInstruction.class::isInstance);
    }

    private static String binaryName(String internalName) {
        return internalName.replace('/', '.');
    }
}
