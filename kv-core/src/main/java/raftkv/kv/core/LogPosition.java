package raftkv.raft.core;

import java.util.Comparator;

/**
 * Where a log ends, as used in elections to decide whose log is more up to date.
 *
 * <p>Positions compare by term first and index second. A longer log with an older last term is less up to date.
 */
public record LogPosition(long term, long index) implements Comparable<LogPosition> {

    public static final LogPosition START = new LogPosition(0, 0);

    private static final Comparator<LogPosition> UP_TO_DATE =
            Comparator.comparingLong(LogPosition::term).thenComparingLong(LogPosition::index);

    @Override
    public int compareTo(LogPosition other) {
        return UP_TO_DATE.compare(this, other);
    }

    public boolean isAtLeastAsUpToDateAs(LogPosition other) {
        return compareTo(other) >= 0;
    }
}
