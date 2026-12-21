package raftkv.gradle.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipOutputStream;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs real Gradle builds to show that a broken module rule fails the build. */
class ModuleRulesPluginFunctionalTest {

    private static final Path CATALOG = Path.of(System.getProperty("raftkv.catalog"));

    @TempDir
    Path projectDir;

    @Test
    void forbiddenImportInPureModuleFailsTheBuild() {
        writeBuild("id(\"raftkv.pure-java\")", "");
        writeSource("raftkv/core/Dice.java", """
                package raftkv.core;

                import java.util.Random;

                final class Dice {
                    int roll() {
                        return new Random().nextInt(6);
                    }
                }
                """);

        BuildResult result = runner().buildAndFail();

        assertEquals(TaskOutcome.FAILED, result.task(":checkModuleRules").getOutcome());
        assertTrue(result.getOutput().contains("RULE-2: raftkv.core.Dice uses java.util.Random"), result.getOutput());
    }

    @Test
    void cleanPureModulePasses() {
        writeBuild("id(\"raftkv.pure-java\")", "");
        writeSource("raftkv/core/Adder.java", """
                package raftkv.core;

                import java.util.List;

                final class Adder {
                    int sum(List<Integer> values) {
                        return values.stream().mapToInt(Integer::intValue).sum();
                    }
                }
                """);

        BuildResult result = runner().build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":checkModuleRules").getOutcome());
    }

    @Test
    void entryPointPackageMayReadTheEnvironment() {
        writeBuild("id(\"raftkv.pure-java\")", """
                moduleRules {
                    entryPointPackages.add("raftkv.core.cli")
                }
                """);
        writeSource("raftkv/core/cli/Main.java", """
                package raftkv.core.cli;

                final class Main {
                    static String home() {
                        return System.getenv("HOME");
                    }
                }
                """);

        BuildResult result = runner().build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":checkModuleRules").getOutcome());
    }

    @Test
    void thirdPartyRuntimeDependencyFailsPureModule() {
        publishToLocalRepository("org.example", "lib", "1.0");
        writeBuild("id(\"raftkv.pure-java\")", """
                repositories {
                    maven { url = uri("repo") }
                }

                dependencies {
                    implementation("org.example:lib:1.0")
                }
                """);

        BuildResult result = runner().buildAndFail();

        assertTrue(result.getOutput().contains("RULE-1: third-party runtime dependency org.example:lib:1.0"),
                result.getOutput());
    }

    @Test
    void springOutsideTheSchedulerFailsTheBuild() {
        writeBuild("id(\"raftkv.java\")", "");
        // A stand in for a Spring class, so the test needs no download.
        writeSource("org/springframework/Fake.java", """
                package org.springframework;

                public final class Fake {}
                """);
        writeSource("raftkv/node/Server.java", """
                package raftkv.node;

                final class Server {
                    Object start() {
                        return new org.springframework.Fake();
                    }
                }
                """);

        BuildResult result = runner().buildAndFail();

        assertTrue(result.getOutput().contains("RULE-6: raftkv.node.Server uses org.springframework.*"),
                result.getOutput());
    }

    @Test
    void protobufTypesOutsideAllowedModulesFailTheBuild() {
        writeBuild("id(\"raftkv.java\")", "");
        writeSource("raftkv/proto/Status.java", """
                package raftkv.proto;

                public final class Status {}
                """);
        writeSource("raftkv/scheduler/Job.java", """
                package raftkv.scheduler;

                final class Job {
                    Object status() {
                        return new raftkv.proto.Status();
                    }
                }
                """);

        BuildResult result = runner().buildAndFail();

        assertTrue(result.getOutput().contains("RULE-5: raftkv.scheduler.Job uses raftkv.proto.*"),
                result.getOutput());
    }

    private GradleRunner runner() {
        return GradleRunner.create()
                .withProjectDir(projectDir.toFile())
                .withPluginClasspath()
                .withArguments("checkModuleRules", "--stacktrace");
    }

    private void writeBuild(String plugin, String extra) {
        write("settings.gradle.kts", """
                dependencyResolutionManagement {
                    versionCatalogs {
                        create("libs") {
                            from(files("%s"))
                        }
                    }
                }

                rootProject.name = "sample"
                """.formatted(CATALOG.toString().replace("\\", "/")));
        write("build.gradle.kts", """
                plugins {
                    %s
                }

                %s
                """.formatted(plugin, extra));
    }

    private void writeSource(String path, String content) {
        write("src/main/java/" + path, content);
    }

    /** Lays out a tiny Maven repository with one empty library in it. */
    private void publishToLocalRepository(String group, String name, String version) {
        String base = "repo/" + group.replace('.', '/') + "/" + name + "/" + version + "/" + name + "-" + version;
        write(base + ".pom", """
                <project>
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>%s</groupId>
                  <artifactId>%s</artifactId>
                  <version>%s</version>
                </project>
                """.formatted(group, name, version));
        try (var jar = new ZipOutputStream(Files.newOutputStream(projectDir.resolve(base + ".jar")))) {
            jar.setComment("empty");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void write(String path, String content) {
        try {
            Path file = projectDir.resolve(path);
            Files.createDirectories(file.getParent());
            Files.writeString(file, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
