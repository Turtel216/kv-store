package raftkv.gradle.rules;

import java.util.function.Predicate;

/** A class, package or member that a module rule does not allow. */
record ForbiddenApi(String rule, String description, Predicate<Reference> matcher) {

    boolean matches(Reference reference) {
        return matcher.test(reference);
    }

    static ForbiddenApi type(String rule, String name) {
        return new ForbiddenApi(rule, name,
                reference -> reference instanceof Reference.Type(var type) && type.equals(name));
    }

    static ForbiddenApi inPackage(String rule, String packageName) {
        return new ForbiddenApi(rule, packageName + ".*",
                reference -> reference instanceof Reference.Type(var type) && isInPackage(type, packageName));
    }

    static ForbiddenApi member(String rule, String owner, String name) {
        return new ForbiddenApi(rule, owner + "." + name,
                reference -> reference instanceof Reference.Member(var o, var n) && o.equals(owner) && n.equals(name));
    }

    /** A member with the given name on any class in a package, such as now() on every java.time class. */
    static ForbiddenApi memberInPackage(String rule, String packageName, String name) {
        return new ForbiddenApi(rule, packageName + ".*." + name,
                reference -> reference instanceof Reference.Member(var o, var n)
                        && isInPackage(o, packageName) && n.equals(name));
    }

    static ForbiddenApi monitors(String rule) {
        return new ForbiddenApi(rule, "synchronized", Reference.Monitor.class::isInstance);
    }

    static boolean isInPackage(String className, String packageName) {
        return className.startsWith(packageName + ".");
    }
}
