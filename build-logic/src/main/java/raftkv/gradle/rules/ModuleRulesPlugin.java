package raftkv.gradle.rules;

import java.util.List;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.ArtifactCollection;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.ResolvableDependencies;
import org.gradle.api.artifacts.component.ComponentArtifactIdentifier;
import org.gradle.api.artifacts.component.ComponentIdentifier;
import org.gradle.api.artifacts.component.ModuleComponentIdentifier;
import org.gradle.api.artifacts.result.ResolvedArtifactResult;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.SourceSet;
import org.gradle.language.base.plugins.LifecycleBasePlugin;

/** Adds the checkModuleRules task and runs it as part of check. */
public final class ModuleRulesPlugin implements Plugin<Project> {

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaPlugin.class);

        var rules = project.getExtensions().create("moduleRules", ModuleRulesExtension.class);
        rules.getPure().convention(false);
        rules.getProtobufAllowed().convention(false);
        rules.getSpringAllowed().convention(false);
        rules.getEntryPointPackages().convention(List.of());

        var main = project.getExtensions().getByType(JavaPluginExtension.class)
                .getSourceSets()
                .named(SourceSet.MAIN_SOURCE_SET_NAME);

        var task = project.getTasks().register("checkModuleRules", CheckModuleRules.class, check -> {
            check.setGroup(LifecycleBasePlugin.VERIFICATION_GROUP);
            check.setDescription("Checks the module rules from docs/design.md.");
            check.getClassesDirs().from(main.map(sourceSet -> sourceSet.getOutput().getClassesDirs()));
            check.getExternalRuntimeDependencies().set(externalComponents(project));
            check.getPure().set(rules.getPure());
            check.getProtobufAllowed().set(rules.getProtobufAllowed());
            check.getSpringAllowed().set(rules.getSpringAllowed());
            check.getEntryPointPackages().set(rules.getEntryPointPackages());
            check.getReport().set(project.getLayout().getBuildDirectory().file("reports/module-rules.txt"));
        });

        project.getTasks().named(LifecycleBasePlugin.CHECK_TASK_NAME).configure(check -> check.dependsOn(task));
    }

    /** External libraries on the runtime classpath, as group:name:version. Project dependencies are left out. */
    private static Provider<List<String>> externalComponents(Project project) {
        return project.getConfigurations()
                .named(JavaPlugin.RUNTIME_CLASSPATH_CONFIGURATION_NAME)
                .map(Configuration::getIncoming)
                .map(ResolvableDependencies::getArtifacts)
                .flatMap(ArtifactCollection::getResolvedArtifacts)
                .map(artifacts -> artifacts.stream()
                        .map(ResolvedArtifactResult::getId)
                        .map(ComponentArtifactIdentifier::getComponentIdentifier)
                        .filter(ModuleComponentIdentifier.class::isInstance)
                        .map(ComponentIdentifier::getDisplayName)
                        .distinct()
                        .sorted()
                        .toList());
    }
}
