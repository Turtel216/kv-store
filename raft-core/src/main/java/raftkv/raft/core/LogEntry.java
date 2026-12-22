package raftkv.raft.core;

import java.util.Objects;
import raftkv.common.Bytes;

/**
 * One entry of the replicated log. To the Raft core a command is opaque bytes.
 *
 * @param index the position in the log, starting at 1
 * @param term the term of the leader that created the entry
 * @param type whether the entry carries a command
 * @param command the command, empty for a no-op
 */
public record LogEntry(long index, long term, Type type, Bytes command) {

    /** The entry types, numbered as in the on-disk log format. */
    public enum Type {
        NO_OP,
        COMMAND
    }

    public LogEntry {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(command, "command");
        if (index < 1 || term < 1) {
            throw new IllegalArgumentException("index and term must be positive: " + index + ", " + term);
        }
        if (type == Type.NO_OP && !command.isEmpty()) {
            throw new IllegalArgumentException("a no-op entry cannot carry a command");
        }
    }

    /** The entry a new leader appends to commit entries from earlier terms. */
    public static LogEntry noOp(long index, long term) {
        return new LogEntry(index, term, Type.NO_OP, Bytes.EMPTY);
    }

    public static LogEntry command(long index, long term, Bytes command) {
        return new LogEntry(index, term, Type.COMMAND, command);
    }

    public LogPosition position() {
        return new LogPosition(term, index);
    }
}
