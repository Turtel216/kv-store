package raftkv.raft.core;

import java.util.List;
import java.util.OptionalLong;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The immutable log: the entries after the last snapshot, plus the index and
 * term the snapshot ends at.
 *
 * <p>
 * For now every append copies the entry list.
 *
 * @param snapshotIndex the last index covered by the snapshot, 0 if there is
 *                      none
 * @param snapshotTerm  the term of the entry at {@code snapshotIndex}, 0 if
 *                      there is no snapshot
 * @param entries       the entries after the snapshot, with consecutive indexes
 *                      and terms that never decrease
 */
public record RaftLog(long snapshotIndex, long snapshotTerm, List<LogEntry> entries) {

    public static final RaftLog EMPTY = new RaftLog(0, 0, List.of());

    public RaftLog {
        entries = List.copyOf(entries);
        if (snapshotIndex < 0 || snapshotTerm < 0 || (snapshotIndex == 0) != (snapshotTerm == 0)) {
            throw new IllegalArgumentException("bad snapshot position " + snapshotIndex + ", " + snapshotTerm);
        }
        List<LogPosition> positions = Stream.concat(
                Stream.of(new LogPosition(snapshotTerm, snapshotIndex)),
                entries.stream().map(LogEntry::position))
                .toList();
        if (!IntStream.range(1, positions.size()).allMatch(i -> follows(positions.get(i - 1), positions.get(i)))) {
            throw new IllegalArgumentException("entries must contineu from index " + (snapshotIndex + 1)
                    + " without gaps, with terms that never decrease");
        }
    }

    public long lastIndex() {
        return snapshotIndex + entries.size();
    }

    public long lastTerm() {
        return entries.isEmpty() ? snapshotTerm : entries.getLast().term();
    }

    public LogPosition lastPosition() {
        return new LogPosition(lastTerm(), lastIndex());
    }

    /**
     * The term of the entry at the index, if this log still knows it. The snapshot
     * keeps its last term.
     */
    public OptionalLong termAt(long index) {
        if (index == snapshotIndex) {
            return OptionalLong.of(snapshotTerm);
        }
        if (index < snapshotIndex || index > lastIndex()) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(entries.get((int) (index - snapshotIndex - 1)).term());
    }

    /**
     * Returns a log with the entries added at the end. They must continue the log
     * without a gap.
     */
    public RaftLog append(List<LogEntry> newEntries) {
        return new RaftLog(snapshotIndex, snapshotTerm,
                Stream.concat(entries.stream(), newEntries.stream()).toList());
    }

    private static boolean follows(LogPosition previous, LogPosition next) {
        return next.index() == previous.index() + 1 && next.term() >= previous.term();
    }
}
