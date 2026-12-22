package raftkv.raft.core;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The name of a node, such as {@code n1}.
 *
 * <p>
 * IDs sort by name, so collections of them iterate in the same order in every
 * JVM (RULE-3).
 */
public record NodeId(String value) implements Comparable<NodeId> {

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    public NodeId {
        Objects.requireNonNull(value, "value");
        if (!VALID.matcher(value).matches()) {
            throw new IllegalArgumentException("node ID must be 1 to 64 letters, digits, '-' or '_': " + value);
        }
    }

    public static NodeId of(String value) {
        return new NodeId(value);
    }

    @Override
    public int compareTo(NodeId other) {
        return value.compareTo(other.value);
    }

    @Override
    public String toString() {
        return value;
    }
}
