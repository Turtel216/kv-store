package raftkv.gradle.rules;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.IgnoreEmptyDirectories;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/** Fails the build when a module's main classes or runtime dependencies break a module rule. */
@CacheableTask
public abstract class CheckModuleRules extends DefaultTask {

    @InputFiles
    @IgnoreEmptyDirectories
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getClassesDirs();

    /** Coordinates of the external libraries on the runtime classpath. */
    @Input
    public abstract ListProperty<String> getExternalRuntimeDependencies();

    @Input
    public abstract Property<Boolean> getPure();

    @Input
    public abstract Property<Boolean> getProtobufAllowed();

    @Input
    public abstract Property<Boolean> getSpringAllowed();

    @Input
    public abstract ListProperty<String> getEntryPointPackages();

    /** Lists what was checked, so the task can be skipped when nothing changed. */
    @OutputFile
    public abstract RegularFileProperty getReport();

    @TaskAction
    void check() throws IOException {
        var settings = new ModuleRules.Settings(
                getPure().get(),
                getProtobufAllowed().get(),
                getSpringAllowed().get(),
                getEntryPointPackages().get());
        List<File> classFiles = getClassesDirs().getAsFileTree()
                .matching(pattern -> pattern.include("**/*.class"))
                .getFiles().stream()
                .sorted()
                .toList();

        List<Violation> violations = Stream.concat(
                        classFiles.stream()
                                .map(file -> ClassScanner.scan(read(file)))
                                .flatMap(scanned -> ModuleRules.classViolations(scanned, settings)),
                        ModuleRules.dependencyViolations(getExternalRuntimeDependencies().get(), settings))
                .distinct()
                .sorted()
                .toList();

        Files.writeString(getReport().get().getAsFile().toPath(),
                "Checked %d classes and %d external dependencies.%n".formatted(
                        classFiles.size(), getExternalRuntimeDependencies().get().size()));

        if (!violations.isEmpty()) {
            throw new GradleException(violations.stream()
                    .map(violation -> "  " + violation)
                    .collect(Collectors.joining(System.lineSeparator(),
                            "Module rules broken (see docs/design.md, Module rules):" + System.lineSeparator(),
                            "")));
        }
    }

    private static byte[] read(File file) {
        try {
            return Files.readAllBytes(file.toPath());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
