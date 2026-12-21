package raftkv.gradle.rules;

import static raftkv.gradle.rules.ForbiddenApi.inPackage;
import static raftkv.gradle.rules.ForbiddenApi.member;
import static raftkv.gradle.rules.ForbiddenApi.memberInPackage;
import static raftkv.gradle.rules.ForbiddenApi.monitors;
import static raftkv.gradle.rules.ForbiddenApi.type;

import java.util.List;
import java.util.stream.Stream;
import raftkv.gradle.rules.ClassScanner.ScannedClass;

/** The module rules from docs/design.md that the build can check. */
final class ModuleRules {

    static final String RULE_1 = "RULE-1";
    static final String RULE_2 = "RULE-2";
    static final String RULE_5 = "RULE-5";
    static final String RULE_6 = "RULE-6";

    /** RULE-2: pure modules must not touch time, threads, locks, files, sockets, randomness or the environment. */
    static final List<ForbiddenApi> OUTSIDE_WORLD = List.of(
            // System time
            member(RULE_2, "java.lang.System", "currentTimeMillis"),
            member(RULE_2, "java.lang.System", "nanoTime"),
            memberInPackage(RULE_2, "java.time", "now"),
            type(RULE_2, "java.time.Clock"),
            type(RULE_2, "java.time.InstantSource"),
            type(RULE_2, "java.util.Date"),
            type(RULE_2, "java.util.Calendar"),
            // Threads and locks
            type(RULE_2, "java.lang.Thread"),
            type(RULE_2, "java.lang.ThreadGroup"),
            type(RULE_2, "java.util.Timer"),
            inPackage(RULE_2, "java.util.concurrent"),
            member(RULE_2, "java.lang.Object", "wait"),
            member(RULE_2, "java.lang.Object", "notify"),
            member(RULE_2, "java.lang.Object", "notifyAll"),
            monitors(RULE_2),
            // Files and sockets
            type(RULE_2, "java.io.File"),
            type(RULE_2, "java.io.FileDescriptor"),
            type(RULE_2, "java.io.FileInputStream"),
            type(RULE_2, "java.io.FileOutputStream"),
            type(RULE_2, "java.io.FileReader"),
            type(RULE_2, "java.io.FileWriter"),
            type(RULE_2, "java.io.RandomAccessFile"),
            inPackage(RULE_2, "java.nio.file"),
            inPackage(RULE_2, "java.nio.channels"),
            inPackage(RULE_2, "java.net"),
            inPackage(RULE_2, "javax.net"),
            // Randomness the seed does not control
            type(RULE_2, "java.util.Random"),
            type(RULE_2, "java.util.SplittableRandom"),
            type(RULE_2, "java.security.SecureRandom"),
            inPackage(RULE_2, "java.util.random"),
            member(RULE_2, "java.lang.Math", "random"),
            member(RULE_2, "java.lang.StrictMath", "random"),
            member(RULE_2, "java.util.UUID", "randomUUID"),
            // Environment variables and system properties
            member(RULE_2, "java.lang.System", "getenv"),
            member(RULE_2, "java.lang.System", "getProperty"),
            member(RULE_2, "java.lang.System", "getProperties"),
            member(RULE_2, "java.lang.Integer", "getInteger"),
            member(RULE_2, "java.lang.Long", "getLong"),
            member(RULE_2, "java.lang.Boolean", "getBoolean"));

    /** RULE-5: generated Protobuf types, and the libraries behind them, stay in proto, kv-node and kv-client. */
    static final List<ForbiddenApi> PROTOBUF = List.of(
            inPackage(RULE_5, "raftkv.proto"),
            inPackage(RULE_5, "com.google.protobuf"),
            inPackage(RULE_5, "io.grpc"));

    /** RULE-6: only the scheduler uses Spring. */
    static final List<ForbiddenApi> SPRING = List.of(inPackage(RULE_6, "org.springframework"));

    private static final String SPRING_GROUP = "org.springframework";

    private ModuleRules() {}

    /**
     * What a module is allowed to use.
     *
     * @param pure true for the modules that RULE-1 and RULE-2 cover
     * @param entryPointPackages packages in a pure module that may still touch the outside world
     */
    record Settings(boolean pure, boolean protobufAllowed, boolean springAllowed, List<String> entryPointPackages) {

        Settings {
            entryPointPackages = List.copyOf(entryPointPackages);
        }

        boolean isEntryPoint(String className) {
            return entryPointPackages.stream()
                    .anyMatch(packageName -> ForbiddenApi.isInPackage(className, packageName));
        }
    }

    static Stream<Violation> classViolations(ScannedClass scanned, Settings settings) {
        List<ForbiddenApi> forbidden = forbiddenFor(scanned.name(), settings);
        return scanned.references().stream()
                .flatMap(reference -> forbidden.stream().filter(api -> api.matches(reference)))
                .map(api -> new Violation(api.rule(), scanned.name() + " uses " + api.description()));
    }

    /**
     * Checks the external libraries on a module's runtime classpath.
     *
     * @param externalComponents coordinates such as group:name:version
     */
    static Stream<Violation> dependencyViolations(List<String> externalComponents, Settings settings) {
        Stream<Violation> thirdParty = settings.pure()
                ? externalComponents.stream()
                        .map(component -> new Violation(RULE_1, "third-party runtime dependency " + component))
                : Stream.empty();
        Stream<Violation> spring = settings.springAllowed()
                ? Stream.empty()
                : externalComponents.stream()
                        .filter(component -> component.startsWith(SPRING_GROUP))
                        .map(component -> new Violation(RULE_6, "Spring runtime dependency " + component));
        return Stream.concat(thirdParty, spring);
    }

    private static List<ForbiddenApi> forbiddenFor(String className, Settings settings) {
        return Stream.of(
                        settings.pure() && !settings.isEntryPoint(className) ? OUTSIDE_WORLD : List.<ForbiddenApi>of(),
                        settings.protobufAllowed() ? List.<ForbiddenApi>of() : PROTOBUF,
                        settings.springAllowed() ? List.<ForbiddenApi>of() : SPRING)
                .flatMap(List::stream)
                .toList();
    }
}
