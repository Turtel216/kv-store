package raftkv.gradle.rules;

/** Something a compiled class points at that a module rule may forbid. */
sealed interface Reference {

    /** A class or interface, by binary name such as java.util.Random. */
    record Type(String name) implements Reference {}

    /** A method or field of a class, such as java.lang.System and nanoTime. */
    record Member(String owner, String name) implements Reference {}

    /** A synchronized method or block. */
    record Monitor() implements Reference {}
}
