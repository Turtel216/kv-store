package raftkv.gradle;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import raftkv.gradle.rules.ModuleRulesExtension;

/**
 * Conventions for the pure modules: common, raft-core, raft-driver, kv-core and simulator.
 *
 * They get no third-party runtime libraries (RULE-1) and no access to the outside world (RULE-2).
 */
public final class PureJavaPlugin implements Plugin<Project> {

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaConventionsPlugin.class);
        project.getExtensions().getByType(ModuleRulesExtension.class).getPure().set(true);
    }
}
