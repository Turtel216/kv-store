package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import raftkv.common.SplitMix64;

class ElectionTimerTest {

    private static final RaftConfig CONFIG =
            new RaftConfig(NodeId.of("n1"), List.of(NodeId.of("n1")), 2, 10, 20);

    private static List<Long> timeouts(long seed, int count) {
        return Stream.iterate(ElectionTimer.start(CONFIG, new SplitMix64(seed)), timer -> timer.reset(CONFIG))
                .limit(count)
                .map(ElectionTimer::electionTimeoutTicks)
                .toList();
    }

    @Test
    void timeoutsAreDrawnBetweenMinimumAndMaximumInclusive() {
        List<Long> drawn = timeouts(1, 500);

        assertAll(
                () -> assertTrue(drawn.stream().allMatch(timeout -> timeout >= 10 && timeout <= 20)),
                () -> assertEquals(11, drawn.stream().distinct().count()));
    }

    @Test
    void sameSeedGivesSameTimeouts() {
        assertAll(
                () -> assertEquals(timeouts(7, 20), timeouts(7, 20)),
                () -> assertNotEquals(timeouts(7, 20), timeouts(8, 20)));
    }

    @Test
    void expiresWhenElapsedTicksReachTheTimeout() {
        ElectionTimer timer = ElectionTimer.start(CONFIG, new SplitMix64(3));
        ElectionTimer almost = Stream.iterate(timer, ElectionTimer::tick)
                .skip(timer.electionTimeoutTicks() - 1)
                .findFirst()
                .orElseThrow();

        assertAll(
                () -> assertFalse(almost.expired()),
                () -> assertTrue(almost.tick().expired()));
    }

    @Test
    void aStartingNodeHasNotHeardFromALeader() {
        ElectionTimer timer = ElectionTimer.start(CONFIG, new SplitMix64(3));

        assertAll(
                () -> assertFalse(timer.heardFromLeaderWithin(CONFIG.minElectionTicks())),
                () -> assertTrue(timer.leaderContact().heardFromLeaderWithin(CONFIG.minElectionTicks())));
    }

    @Test
    void resetKeepsLeaderContactBecauseAVoteIsNotContact() {
        ElectionTimer timer = ElectionTimer.start(CONFIG, new SplitMix64(3)).tick().tick();

        ElectionTimer reset = timer.reset(CONFIG);

        assertAll(
                () -> assertEquals(0, reset.electionElapsedTicks()),
                () -> assertEquals(timer.ticksSinceLeaderContact(), reset.ticksSinceLeaderContact()));
    }

    @Test
    void leaderTicksDoNotAdvanceTheElectionTimer() {
        ElectionTimer timer = ElectionTimer.start(CONFIG, new SplitMix64(3));

        ElectionTimer ticked = timer.tickAsLeader();

        assertAll(
                () -> assertEquals(timer.electionElapsedTicks(), ticked.electionElapsedTicks()),
                () -> assertEquals(timer.ticksSinceLeaderContact() + 1, ticked.ticksSinceLeaderContact()));
    }
}
