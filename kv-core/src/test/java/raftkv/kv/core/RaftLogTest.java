package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import raftkv.common.Bytes;

class RaftLogTest {

    @Test
    void emptyLogEndsAtTheStart() {
        assertAll(
                () -> assertEquals(0, RaftLog.EMPTY.lastIndex()),
                () -> assertEquals(0, RaftLog.EMPTY.lastTerm()),
                () -> assertEquals(LogPosition.START, RaftLog.EMPTY.lastPosition()),
                () -> assertEquals(OptionalLong.of(0), RaftLog.EMPTY.termAt(0)));
    }

    @Test
    void appendAddsEntriesAndLeavesTheOriginalUnchanged() {
        RaftLog log = RaftLog.EMPTY.append(List.of(LogEntry.noOp(1, 1)));

        RaftLog longer = log.append(List.of(LogEntry.command(2, 1, Bytes.utf8("a")), LogEntry.noOp(3, 2)));

        assertAll(
                () -> assertEquals(1, log.lastIndex()),
                () -> assertEquals(new LogPosition(2, 3), longer.lastPosition()),
                () -> assertEquals(OptionalLong.of(1), longer.termAt(2)),
                () -> assertEquals(OptionalLong.empty(), longer.termAt(4)));
    }

    @Test
    void snapshotKeepsItsLastTermButForgetsEarlierOnes() {
        RaftLog log = new RaftLog(10, 3, List.of(LogEntry.noOp(11, 4)));

        assertAll(
                () -> assertEquals(OptionalLong.empty(), log.termAt(9)),
                () -> assertEquals(OptionalLong.of(3), log.termAt(10)),
                () -> assertEquals(OptionalLong.of(4), log.termAt(11)),
                () -> assertEquals(new LogPosition(3, 10), new RaftLog(10, 3, List.of()).lastPosition()));
    }

    @Test
    void rejectsGapsAndFallingTerms() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> RaftLog.EMPTY.append(List.of(LogEntry.noOp(2, 1)))),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> RaftLog.EMPTY.append(List.of(LogEntry.noOp(1, 2), LogEntry.noOp(2, 1)))),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new RaftLog(5, 3, List.of(LogEntry.noOp(6, 2)))),
                () -> assertThrows(IllegalArgumentException.class, () -> new RaftLog(5, 0, List.of())));
    }

    @Test
    void laterLastTermWinsOverLongerLog() {
        LogPosition shortButNewer = new LogPosition(3, 5);
        LogPosition longButOlder = new LogPosition(2, 50);

        assertAll(
                () -> assertTrue(shortButNewer.isAtLeastAsUpToDateAs(longButOlder)),
                () -> assertFalse(longButOlder.isAtLeastAsUpToDateAs(shortButNewer)),
                () -> assertTrue(new LogPosition(3, 6).isAtLeastAsUpToDateAs(shortButNewer)),
                () -> assertTrue(shortButNewer.isAtLeastAsUpToDateAs(shortButNewer)));
    }

    @Test
    void noOpEntriesCannotCarryACommand() {
        assertThrows(IllegalArgumentException.class,
                () -> new LogEntry(1, 1, LogEntry.Type.NO_OP, Bytes.utf8("x")));
    }
}
