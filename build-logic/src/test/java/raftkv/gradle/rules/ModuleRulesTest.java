package raftkv.gradle.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import raftkv.gradle.rules.ClassScanner.ScannedClass;

class ModuleRulesTest {

    private static final ModuleRules.Settings PURE = new ModuleRules.Settings(true, false, false, List.of());
    private static final ModuleRules.Settings PLAIN = new ModuleRules.Settings(false, false, false, List.of());

    private static List<String> rulesBroken(ScannedClass scanned, ModuleRules.Settings settings) {
        return ModuleRules.classViolations(scanned, settings).map(Violation::rule).sorted().toList();
    }

    private static ScannedClass classUsing(String name, Reference... references) {
        return new ScannedClass(name, Set.of(references));
    }

    @Test
    void pureModuleMustNotUseRandom() {
        var scanned = classUsing("raftkv.raft.core.Foo", new Reference.Type("java.util.Random"));

        assertEquals(List.of("RULE-2"), rulesBroken(scanned, PURE));
        assertEquals(List.of(), rulesBroken(scanned, PLAIN));
    }

    @Test
    void pureModuleMustNotReadTheClockThroughAnyJavaTimeClass() {
        var scanned = classUsing("raftkv.raft.core.Foo", new Reference.Member("java.time.LocalDateTime", "now"));

        assertEquals(List.of("RULE-2"), rulesBroken(scanned, PURE));
    }

    @Test
    void pureModuleMustNotUseAnythingFromJavaUtilConcurrent() {
        var scanned = classUsing("raftkv.raft.core.Foo",
                new Reference.Type("java.util.concurrent.locks.ReentrantLock"));

        assertEquals(List.of("RULE-2"), rulesBroken(scanned, PURE));
    }

    @Test
    void pureModuleMayUseSimilarlyNamedPackages() {
        var scanned = classUsing("raftkv.raft.core.Foo",
                new Reference.Type("java.util.concurrentish.Thing"),
                new Reference.Type("java.util.RandomAccess"));

        assertEquals(List.of(), rulesBroken(scanned, PURE));
    }

    @Test
    void entryPointPackageIsExemptFromRule2Only() {
        var settings = new ModuleRules.Settings(true, false, false, List.of("raftkv.simulator.cli"));
        var entryPoint = classUsing("raftkv.simulator.cli.Main",
                new Reference.Member("java.lang.System", "getenv"),
                new Reference.Type("org.springframework.context.ApplicationContext"));
        var other = classUsing("raftkv.simulator.Engine", new Reference.Member("java.lang.System", "getenv"));

        assertEquals(List.of("RULE-6"), rulesBroken(entryPoint, settings));
        assertEquals(List.of("RULE-2"), rulesBroken(other, settings));
    }

    @Test
    void generatedProtobufTypesNeedPermission() {
        var scanned = classUsing("raftkv.scheduler.Foo", new Reference.Type("raftkv.proto.StatusResponse"));

        assertEquals(List.of("RULE-5"), rulesBroken(scanned, PLAIN));
        assertEquals(List.of(), rulesBroken(scanned, new ModuleRules.Settings(false, true, false, List.of())));
    }

    @Test
    void springNeedsPermission() {
        var scanned = classUsing("raftkv.kv.node.Foo", new Reference.Type("org.springframework.boot.SpringApplication"));

        assertEquals(List.of("RULE-6"), rulesBroken(scanned, PLAIN));
        assertEquals(List.of(), rulesBroken(scanned, new ModuleRules.Settings(false, false, true, List.of())));
    }

    @Test
    void pureModuleMustNotHaveThirdPartyRuntimeDependencies() {
        var violations = ModuleRules.dependencyViolations(List.of("org.example:lib:1.0"), PURE).toList();

        assertEquals(List.of(new Violation("RULE-1", "third-party runtime dependency org.example:lib:1.0")),
                violations);
        assertEquals(List.of(), ModuleRules.dependencyViolations(List.of("org.example:lib:1.0"), PLAIN).toList());
    }

    @Test
    void springRuntimeDependencyNeedsPermission() {
        var springCore = List.of("org.springframework:spring-core:7.0.0");

        assertEquals(List.of("RULE-6"),
                ModuleRules.dependencyViolations(springCore, PLAIN).map(Violation::rule).toList());
        assertEquals(List.of(), ModuleRules.dependencyViolations(
                springCore, new ModuleRules.Settings(false, false, true, List.of())).toList());
    }
}
