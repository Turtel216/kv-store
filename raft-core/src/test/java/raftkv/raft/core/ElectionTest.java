package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static raftkv.raft.core.Fixtures.N1;
import static raftkv.raft.core.Fixtures.N2;
import static raftkv.raft.core.Fixtures.N3;
import static raftkv.raft.core.Fixtures.actions;
import static raftkv.raft.core.Fixtures.log;
import static raftkv.raft.core.Fixtures.preCandidate;
import static raftkv.raft.core.Fixtures.receive;
import static raftkv.raft.core.Fixtures.timeOut;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import raftkv.common.SplitMix64;
import raftkv.raft.core.RaftMessage.AppendRequest;
import raftkv.raft.core.RaftMessage.VoteReply;
import raftkv.raft.core.RaftMessage.VoteRequest;

class ElectionTest {

    @Test
    void preCandidateWithMajorityOfPreVotesStartsElectionInNextTerm() {
        RaftState start = preCandidate(3).withLog(log(1, 2));

        StepResult result = receive(start, N2, new VoteReply(3, 4, true, true));

        VoteRequest expected = new VoteRequest(4, false, 2, 2);
        // INV-8: the new term and the vote for itself are durable before any vote
        // request leaves.
        assertAll(
                () -> assertInstanceOf(Role.Candidate.class, result.state().role()),
                () -> assertEquals(new HardState(4, Optional.of(N1)), result.state().hardState()),
                () -> assertEquals(List.of(
                        new Action.PersistHardState(4, N1),
                        new Action.Send(N2, expected),
                        new Action.Send(N3, expected)),
                        result.actions()));
    }

    @Test
    void startingElectionDrawsANewTimeout() {
        RaftState start = preCandidate(3);

        StepResult result = receive(start, N2, new VoteReply(3, 4, true, true));

        assertAll(
                () -> assertEquals(0, result.state().timer().electionElapsedTicks()),
                () -> assertEquals(start.timer().rngState().nextLong().next(), result.state().timer().rngState()));
    }

    @Test
    void candidateWithMajorityBecomesLeaderAppendsNoOpAndSendsHeartbeats() {
        RaftState candidate = Fixtures.candidate(4).withLog(log(1, 2));

        StepResult result = receive(candidate, N3, new VoteReply(4, 4, false, true));

        LogEntry noOp = LogEntry.noOp(3, 4);
        AppendRequest heartbeat = new AppendRequest(4, 3, 4, List.of(), 0, 0);
        assertAll(
                () -> assertInstanceOf(Role.Leader.class, result.state().role()),
                () -> assertEquals(Optional.of(N1), result.state().leaderId()),
                () -> assertEquals(new LogPosition(4, 3), result.state().log().lastPosition()),
                () -> assertEquals(List.of(
                        new Action.LeaderChanged(4, N1),
                        new Action.AppendLog(List.of(noOp)),
                        new Action.Send(N2, heartbeat),
                        new Action.Send(N3, heartbeat)),
                        result.actions()));
    }

    @Test
    void candidateStartsPreVoteAgainWhenItsTimerExpires() {
        StepResult result = timeOut(Fixtures.candidate(4));

        VoteRequest expected = new VoteRequest(5, true, 0, 0);
        assertAll(
                () -> assertInstanceOf(Role.PreCandidate.class, result.state().role()),
                () -> assertEquals(new HardState(4, Optional.of(N1)), result.state().hardState()),
                () -> assertEquals(List.of(new Action.Send(N2, expected), new Action.Send(N3, expected)),
                        result.actions()));
    }

    @Test
    void singleNodeClusterElectsItselfWhenItsTimerExpires() {
        RaftConfig alone = new RaftConfig(N1, List.of(N1), 2, 10, 20);
        RaftState start = RaftState.start(alone, new HardState(2, Optional.empty()), RaftLog.EMPTY,
                new SplitMix64(1));

        StepResult result = timeOut(start);

        assertAll(
                () -> assertInstanceOf(Role.Leader.class, result.state().role()),
                () -> assertEquals(new HardState(3, Optional.of(N1)), result.state().hardState()),
                () -> assertEquals(List.of(
                        new Action.PersistHardState(3, N1),
                        new Action.LeaderChanged(3, N1),
                        new Action.AppendLog(List.of(LogEntry.noOp(1, 3)))),
                        result.actions()));
    }

    @Test
    void anyMessageWithHigherTermMakesLeaderStepDown() {
        StepResult result = receive(Fixtures.leader(4), N2, new VoteReply(6, 2, false, false));

        assertAll(
                () -> assertEquals(Role.Follower.withoutLeader(), result.state().role()),
                () -> assertEquals(new HardState(6, Optional.empty()), result.state().hardState()),
                () -> assertEquals(List.of(new Action.PersistHardState(6, null), new Action.LeaderChanged(6, null)),
                        result.actions()));
    }

    @Test
    void higherTermMakesCandidateAFollowerWithoutVote() {
        StepResult result = receive(Fixtures.candidate(4), N3, new VoteReply(5, 4, false, false));

        assertAll(
                () -> assertEquals(Role.Follower.withoutLeader(), result.state().role()),
                () -> assertEquals(new HardState(5, Optional.empty()), result.state().hardState()),
                () -> assertEquals(List.of(new Action.PersistHardState(5, null)),
                        actions(result, Action.PersistHardState.class)));
    }

    @Test
    void invariantCheckRejectsATermThatGoesBack() {
        RaftState before = Fixtures.follower(5);

        InvariantViolation violation = assertThrows(InvariantViolation.class,
                () -> Invariants.checkStep(before, before.withHardState(new HardState(4, Optional.empty()))));

        assertEquals("INV-6", violation.invariant());
    }

    @Test
    void invariantCheckRejectsAVoteThatMovesWithinATerm() {
        RaftState before = Fixtures.follower(5).withHardState(new HardState(5, Optional.of(N2)));

        InvariantViolation violation = assertThrows(InvariantViolation.class,
                () -> Invariants.checkStep(before, before.withHardState(new HardState(5, Optional.of(N3)))));

        assertEquals("INV-6", violation.invariant());
    }
}
