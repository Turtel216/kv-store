package raftkv.gradle.rules;

import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;

/** Per module settings for the module rules check. Everything is forbidden unless a build file allows it. */
public abstract class ModuleRulesExtension {

    /** True for the modules that RULE-1 and RULE-2 cover. */
    public abstract Property<Boolean> getPure();

    /** True for proto, kv-node and kv-client (RULE-5). */
    public abstract Property<Boolean> getProtobufAllowed();

    /** True for the scheduler only (RULE-6). */
    public abstract Property<Boolean> getSpringAllowed();

    /** Packages in a pure module that may touch the outside world, such as a command line entry point. */
    public abstract ListProperty<String> getEntryPointPackages();
}
