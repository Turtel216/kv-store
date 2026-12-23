package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static raftkv.raft.core.Fixtures.CONFIG;
import static raftkv.raft.core.Fixtures.N2;
import static raftkv.raft.core.Fixtures.N3;
import static raftkv.raft.core.Fixtures.leader;
import static raftkv.raft.core.Fixtures.receive;
import static raftkv.raft.core.Fixtures.sent;
import static raftkv.raft.core.Fixtures.tick;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import raftkv.raft.core.RaftMessage.AppendReply;
import raftkv.raft.core.RaftMessage.AppendRequest;

class LeadershipTest {

    /**
     * Runs {@code count} steps, each one starting from the state the previous one
     * left.
     */
    private static List<StepResult> run(RaftState start, int count, UnaryOperator<RaftState> before) {
        return Stream.iterate(tick(before.apply(start)), result -> tick(before.apply(result.state())))
                .limit(count)
                .toList();
    }

    private static RaftState replyFrom(RaftState state, NodeId follower) {
        return receive(state, follower, new AppendReply(state.currentTerm(), 0, 0, false, 0, 0, 0)).state();
    }

    @Test
    void leaderSendsHeartbeatsEveryHeartbeatInterval() {
        List<StepResult> steps = run(leader(4), 6, state -> replyFrom(state, N2));

        AppendRequest heartbeat = new AppendRequest(4, 1, 4, List.of(), 0, 0);
        // Heartbeats every 2 ticks: nothing on the first tick, both peers on the
        // second.
        assertAll(
                () -> assertEquals(List.of(0, 2, 0, 2, 0, 2),
                        steps.stream().map(step -> sent(step).size()).toList()),
                () -> assertEquals(List.of(heartbeat, heartbeat), sent(steps.get(1))));
    }

    @Test
    void leaderStaysWhileAMajorityKeepsReplying() {
        List<StepResult> steps = run(leader(4), 3 * CONFIG.maxElectionTicks(), state -> replyFrom(state, N3));

        assertInstanceOf(Role.Leader.class, steps.getLast().state().role());
    }

    @Test
    void leaderStepsDownWithoutRepliesFromAMajorityWithinTheMinimumElectionTimeout() {
        List<StepResult> steps = run(leader(4), CONFIG.minElectionTicks(), UnaryOperator.identity());
        StepResult last = steps.getLast();

        assertAll(
                () -> assertTrue(steps.subList(0, steps.size() - 1).stream()
                        .allMatch(step -> step.state().role() instanceof Role.Leader)),
                () -> assertEquals(Role.Follower.withoutLeader(), last.state().role()),
                () -> assertEquals(4, last.state().currentTerm()),
                () -> assertEquals(List.of(new Action.LeaderChanged(4, null)), last.actions()));
    }

    @Test
    void replyFromAnEarlierTermDoesNotCountAsContact() {
        RaftState leader = leader(4);

        RaftState afterStaleReply = receive(leader, N2, new AppendReply(3, 0, 0, true, 0, 0, 0)).state();

        assertEquals(leader, afterStaleReply);
    }

    @Test
    void replyInTheLeadersTermCountsAsContactEvenWhenItRejects() {
        RaftState aged = tick(tick(leader(4)).state()).state();

        RaftState replied = replyFrom(aged, N2);

        Role.Leader role = (Role.Leader) replied.role();
        assertAll(
                () -> assertEquals(0, role.followers().get(N2).ticksSinceReply()),
                () -> assertEquals(2, role.followers().get(N3).ticksSinceReply()));
    }

    @Test
    void leaderStepsDownWhenAReplyCarriesAHigherTerm() {
        StepResult result = receive(leader(4), N2, new AppendReply(5, 0, 0, false, 0, 0, 0));

        assertAll(
                () -> assertEquals(Role.Follower.withoutLeader(), result.state().role()),
                () -> assertEquals(List.of(new Action.PersistHardState(5, null), new Action.LeaderChanged(5, null)),
                        result.actions()));
    }

    @Test
    void leaderElectionTimerStandsStillSoItWaitsAFullTimeoutAfterSteppingDown() {
        RaftState leader = leader(4);

        RaftState steppedDown = run(leader, CONFIG.minElectionTicks(), UnaryOperator.identity()).getLast().state();

        assertEquals(leader.timer().electionElapsedTicks(), steppedDown.timer().electionElapsedTicks());
    }
}
