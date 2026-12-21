pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "raftkv"

include(
    "common",
    "raft-core",
    "raft-driver",
    "kv-core",
    "storage",
    "proto",
    "kv-node",
    "kv-client",
    "simulator",
    "cluster-tests",
    "scheduler",
)
