package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static raftkv.raft.core.Fixtures.N2;
import static raftkv.raft.core.Fixtures.N3;
import static raftkv.raft.core.Fixtures.candidate;
import static raftkv.raft.core.Fixtures.follower;
import static raftkv.raft.core.Fixtures.leader;
import static raftkv.raft.core.Fixtures.preCandidate;
import static raftkv.raft.core.Fixtures.preVoteRequest;
import static raftkv.raft.core.Fixtures.receive;
import static raftkv.raft.core.Fixtures.tick;
import static raftkv.raft.core.Fixtures.voteReplyTo;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import raftkv.raft.core.RaftMessage.AppendReply;
import raftkv.raft.core.RaftMessage.AppendRequest;

class FollowingTest {

    private static AppendRequest heartbeat(long term) {
        return new AppendRequest(term, 0, 0, List.of(), 0, 7);
    }

    @Test
    void followerRecordsTheLeaderOfItsTermAndReplies() {
        StepResult result = receive(follower(4), N2, heartbeat(4));

        assertAll(
                () -> assertEquals(new Role.Follower(Optional.of(N2)), result.state().role()),
                () -> assertEquals(List.of(
                                new Action.LeaderChanged(4, N2),
                                new Action.Send(N2, new AppendReply(4, 7, 0, false, 0, 0, 0))),
                        result.actions()));
    }

    @Test
    void heartbeatFromTheLeaderResetsTheTimerAndCountsAsContact() {
        RaftState ticked = tick(tick(follower(4)).state()).state();

        RaftState after = receive(ticked, N2, heartbeat(4)).state();

        assertAll(
                () -> assertEquals(0, after.timer().electionElapsedTicks()),
                () -> assertEquals(0, after.timer().ticksSinceLeaderContact()));
    }

    @Test
    void followerInContactWithALeaderRefusesPreVotes() {
        RaftState following = receive(follower(4), N2, heartbeat(4)).state();

        assertFalse(voteReplyTo(receive(following, N3, preVoteRequest(5, RaftLog.EMPTY)), N3).granted());
    }

    @Test
    void repeatedHeartbeatsFromTheSameLeaderDoNotAnnounceANewLeader() {
        RaftState following = receive(follower(4), N2, heartbeat(4)).state();

        StepResult result = receive(following, N2, heartbeat(4));

        assertEquals(List.of(new Action.Send(N2, new AppendReply(4, 7, 0, false, 0, 0, 0))), result.actions());
    }

    @Test
    void heartbeatFromLaterTermAdoptsTheTermAndTheLeaderWithOneWrite() {
        StepResult result = receive(follower(4), N2, heartbeat(6));

        assertAll(
                () -> assertEquals(new HardState(6, Optional.empty()), result.state().hardState()),
                () -> assertEquals(Optional.of(N2), result.state().leaderId()),
                () -> assertEquals(List.of(
                                new Action.PersistHardState(6, null),
                                new Action.LeaderChanged(6, N2),
                                new Action.Send(N2, new AppendReply(6, 7, 0, false, 0, 0, 0))),
                        result.actions()));
    }

    @Test
    void preCandidateFollowsTheLeaderOfItsCurrentTerm() {
        RaftState result = receive(preCandidate(4), N2, heartbeat(4)).state();

        assertEquals(new Role.Follower(Optional.of(N2)), result.role());
    }

    @Test
    void candidateFollowsALeaderThatWonItsTerm() {
        RaftState result = receive(candidate(5), N3, heartbeat(5)).state();

        assertAll(
                () -> assertEquals(new Role.Follower(Optional.of(N3)), result.role()),
                () -> assertEquals(5, result.currentTerm()));
    }

    @Test
    void appendRequestFromOlderTermIsRejectedWithTheCurrentTerm() {
        RaftState start = follower(6);

        StepResult result = receive(start, N2, heartbeat(5));

        assertAll(
                () -> assertEquals(start, result.state()),
                () -> assertEquals(List.of(new Action.Send(N2, new AppendReply(6, 7, 0, false, 0, 0, 0))),
                        result.actions()));
    }

    @Test
    void appendRequestFromAnotherLeaderOfTheSameTermHaltsTheLeader() {
        InvariantViolation violation = assertThrows(InvariantViolation.class,
                () -> receive(leader(4), N2, heartbeat(4)));

        assertEquals("INV-1", violation.invariant());
    }

    @Test
    void appendRequestFromASecondLeaderOfTheSameTermHaltsTheFollower() {
        RaftState following = receive(follower(4), N2, heartbeat(4)).state();

        InvariantViolation violation = assertThrows(InvariantViolation.class,
                () -> receive(following, N3, heartbeat(4)));

        assertEquals("INV-1", violation.invariant());
    }
}
