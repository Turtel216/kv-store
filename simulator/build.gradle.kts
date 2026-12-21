plugins {
    id("raftkv.pure-java")
}

dependencies {
    implementation(project(":raft-driver"))
    implementation(project(":kv-core"))
}

moduleRules {
    // The command line entry point is the one place allowed to read the clock and the environment (RULE-2).
    entryPointPackages.add("raftkv.simulator.cli")
}
