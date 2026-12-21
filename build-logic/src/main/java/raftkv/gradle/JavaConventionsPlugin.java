package raftkv.gradle;

import java.util.List;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.MinimalExternalModuleDependency;
import org.gradle.api.artifacts.VersionConstraint;
import org.gradle.api.artifacts.VersionCatalog;
import org.gradle.api.artifacts.VersionCatalogsExtension;
import org.gradle.api.artifacts.dsl.DependencyHandler;
import org.gradle.api.plugins.JavaLibraryPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.api.tasks.testing.Test;
import org.gradle.jvm.toolchain.JavaLanguageVersion;
import raftkv.gradle.rules.ModuleRulesPlugin;

/** Settings shared by every Java module: toolchain, compiler flags, JUnit and the module rules check. */
public final class JavaConventionsPlugin implements Plugin<Project> {

    private static final List<String> COMPILER_ARGS = List.of("-Xlint:all", "-Werror", "-parameters");

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaLibraryPlugin.class);
        project.getPluginManager().apply(ModuleRulesPlugin.class);
        var libs = Catalog.of(project);

        project.getExtensions().getByType(JavaPluginExtension.class)
                .getToolchain()
                .getLanguageVersion()
                .set(JavaLanguageVersion.of(libs.version("java")));

        project.getTasks().withType(JavaCompile.class).configureEach(task -> {
            task.getOptions().setEncoding("UTF-8");
            task.getOptions().getCompilerArgs().addAll(COMPILER_ARGS);
        });

        DependencyHandler dependencies = project.getDependencies();
        dependencies.add("testImplementation", dependencies.platform(libs.library("junit-bom")));
        dependencies.add("testImplementation", libs.library("junit-jupiter"));
        dependencies.add("testRuntimeOnly", libs.library("junit-launcher"));

        project.getTasks().withType(Test.class).configureEach(Test::useJUnitPlatform);
    }

    /** Small helper so plugins can read the shared version catalog by name. */
    record Catalog(VersionCatalog catalog) {

        static Catalog of(Project project) {
            return new Catalog(project.getExtensions()
                    .getByType(VersionCatalogsExtension.class)
                    .named("libs"));
        }

        String version(String alias) {
            return catalog.findVersion(alias)
                    .map(VersionConstraint::getRequiredVersion)
                    .orElseThrow(() -> new IllegalStateException("No version '" + alias + "' in the catalog"));
        }

        Provider<MinimalExternalModuleDependency> library(String alias) {
            return catalog.findLibrary(alias)
                    .orElseThrow(() -> new IllegalStateException("No library '" + alias + "' in the catalog"));
        }
    }
}
