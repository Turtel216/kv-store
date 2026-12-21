plugins {
    id("raftkv.java")
}

dependencies {
    implementation(project(":raft-driver"))
    implementation(project(":kv-core"))
}
