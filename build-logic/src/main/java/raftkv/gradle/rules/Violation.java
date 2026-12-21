package raftkv.gradle.rules;

import java.util.Comparator;

/** One broken module rule, ready to show to whoever ran the build. */
record Violation(String rule, String message) implements Comparable<Violation> {

    private static final Comparator<Violation> ORDER =
            Comparator.comparing(Violation::rule).thenComparing(Violation::message);

    @Override
    public int compareTo(Violation other) {
        return ORDER.compare(this, other);
    }

    @Override
    public String toString() {
        return rule + ": " + message;
    }
}
