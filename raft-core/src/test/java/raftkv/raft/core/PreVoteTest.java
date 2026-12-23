package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static raftkv.raft.core.Fixtures.N1;
import static raftkv.raft.core.Fixtures.N2;
import static raftkv.raft.core.Fixtures.N3;
import static raftkv.raft.core.Fixtures.actions;
import static raftkv.raft.core.Fixtures.follower;
import static raftkv.raft.core.Fixtures.leader;
import static raftkv.raft.core.Fixtures.log;
import static raftkv.raft.core.Fixtures.preCandidate;
import static raftkv.raft.core.Fixtures.preVoteRequest;
import static raftkv.raft.core.Fixtures.receive;
import static raftkv.raft.core.Fixtures.sent;
import static raftkv.raft.core.Fixtures.tick;
import static raftkv.raft.core.Fixtures.timeOut;
import static raftkv.raft.core.Fixtures.voteReplyTo;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import raftkv.common.SplitMix64;
import raftkv.raft.core.RaftMessage.VoteReply;
import raftkv.raft.core.RaftMessage.VoteRequest;

class PreVoteTest {

    @Test
    void followerDoesNothingBeforeItsElectionTimeout() {
        RaftState start = follower(3);
        long timeout = start.timer().electionTimeoutTicks();

        StepResult beforeTimeout = Stream.iterate(tick(start), result -> tick(result.state()))
                .limit(timeout - 1)
                .reduce((first, second) -> second)
                .orElseThrow();

        assertAll(
                () -> assertTrue(beforeTimeout.actions().isEmpty()),
                () -> assertInstanceOf(Role.Follower.class, beforeTimeout.state().role()));
    }

    @Test
    void followerStartsPreVoteForNextTermWhenTimerExpiresWithoutChangingItsTerm() {
        RaftState start = follower(3).withLog(log(1, 2));

        StepResult result = timeOut(start);

        VoteRequest expected = new VoteRequest(4, true, 2, 2);
        assertAll(
                () -> assertInstanceOf(Role.PreCandidate.class, result.state().role()),
                () -> assertEquals(3, result.state().currentTerm()),
                () -> assertEquals(start.hardState(), result.state().hardState()),
                () -> assertEquals(List.of(), actions(result, Action.PersistHardState.class)),
                () -> assertEquals(List.of(new Action.Send(N2, expected), new Action.Send(N3, expected)),
                        result.actions()));
    }

    @Test
    void startingPreVoteDrawsANewTimeoutAndForgetsTheLeader() {
        RaftState start = follower(3).withRole(new Role.Follower(Optional.of(N2)));

        StepResult result = timeOut(start);

        assertAll(
                () -> assertEquals(0, result.state().timer().electionElapsedTicks()),
                () -> assertEquals(Optional.empty(), result.state().leaderId()),
                () -> assertEquals(List.of(new Action.LeaderChanged(3, null)),
                        actions(result, Action.LeaderChanged.class)));
    }

    @Test
    void preCandidateStartsPreVoteAgainWhenItsTimerExpires() {
        StepResult result = timeOut(preCandidate(3));

        assertAll(
                () -> assertInstanceOf(Role.PreCandidate.class, result.state().role()),
                () -> assertEquals(3, result.state().currentTerm()),
                () -> assertEquals(2, sent(result).size()));
    }

    @Test
    void grantsPreVoteWithoutChangingTermOrPersisting() {
        RaftState start = follower(3).withLog(log(1, 2));

        StepResult result = receive(start, N2, preVoteRequest(4, log(1, 2)));

        assertAll(
                () -> assertEquals(new VoteReply(3, 4, true, true), voteReplyTo(result, N2)),
                () -> assertEquals(start.hardState(), result.state().hardState()),
                () -> assertEquals(List.of(), actions(result, Action.PersistHardState.class)));
    }

    @Test
    void grantingPreVoteDoesNotResetTheElectionTimer() {
        RaftState ticked = tick(follower(3)).state();

        StepResult result = receive(ticked, N2, preVoteRequest(4, RaftLog.EMPTY));

        assertAll(
                () -> assertTrue(voteReplyTo(result, N2).granted()),
                () -> assertEquals(ticked.timer(), result.state().timer()));
    }

    @Test
    void preVoteRequestWithHigherTermNeverChangesTheReceiversTerm() {
        RaftState start = follower(3);

        StepResult result = receive(start, N2, preVoteRequest(9, RaftLog.EMPTY));

        assertAll(
                () -> assertEquals(3, result.state().currentTerm()),
                () -> assertEquals(new VoteReply(3, 9, true, true), voteReplyTo(result, N2)));
    }

    @Test
    void refusesPreVoteForTermThatIsNotHigher() {
        StepResult result = receive(follower(3), N2, preVoteRequest(3, RaftLog.EMPTY));

        assertFalse(voteReplyTo(result, N2).granted());
    }

    @Test
    void refusesPreVoteForLessUpToDateLog() {
        StepResult result = receive(follower(3).withLog(log(1, 2)), N2, preVoteRequest(4, log(1, 1, 1)));

        assertFalse(voteReplyTo(result, N2).granted());
    }

    @Test
    void refusesPreVoteWhenItHeardFromALeaderWithinTheMinimumElectionTimeout() {
        RaftState start = follower(3);
        RaftState inContact = start.withTimer(start.timer().leaderContact());

        StepResult result = receive(inContact, N2, preVoteRequest(4, RaftLog.EMPTY));

        assertFalse(voteReplyTo(result, N2).granted());
    }

    @Test
    void grantsPreVoteOnceLeaderContactIsOlderThanTheMinimumElectionTimeout() {
        RaftState start = follower(3);
        ElectionTimer contact = start.timer().leaderContact();
        ElectionTimer stale = Stream.iterate(contact, ElectionTimer::tick)
                .skip(Fixtures.CONFIG.minElectionTicks())
                .findFirst()
                .orElseThrow();

        StepResult result = receive(start.withTimer(stale), N2, preVoteRequest(4, RaftLog.EMPTY));

        assertTrue(voteReplyTo(result, N2).granted());
    }

    @Test
    void leaderAlwaysRefusesPreVote() {
        RaftState leader = leader(4);

        StepResult result = receive(leader, N2, preVoteRequest(9, leader.log()));

        assertAll(
                () -> assertFalse(voteReplyTo(result, N2).granted()),
                () -> assertInstanceOf(Role.Leader.class, result.state().role()),
                () -> assertEquals(4, result.state().currentTerm()));
    }

    @Test
    void preCandidateCountsEachGrantedPreVoteOnce() {
        RaftConfig fiveNodes = new RaftConfig(N1,
                List.of(N1, N2, N3, NodeId.of("n4"), NodeId.of("n5")), 2, 10, 20);
        RaftState start = timeOut(RaftState.start(fiveNodes, new HardState(3, Optional.empty()), RaftLog.EMPTY,
                new SplitMix64(1))).state();
        VoteReply granted = new VoteReply(3, 4, true, true);

        StepResult result = receive(receive(start, N2, granted).state(), N2, granted);

        assertAll(
                () -> assertInstanceOf(Role.PreCandidate.class, result.state().role()),
                () -> assertEquals(3, result.state().currentTerm()));
    }

    @Test
    void preCandidateIgnoresRepliesToAnEarlierPreVoteOrToARealVote() {
        RaftState start = preCandidate(3);

        assertAll(
                () -> assertEquals(start, receive(start, N2, new VoteReply(3, 3, true, true)).state()),
                () -> assertEquals(start, receive(start, N2, new VoteReply(3, 4, false, true)).state()),
                () -> assertEquals(start, receive(start, N2, new VoteReply(3, 4, true, false)).state()));
    }

    @Test
    void preCandidateAdoptsTheHigherTermOfARefusal() {
        StepResult result = receive(preCandidate(3), N2, new VoteReply(7, 4, true, false));

        assertAll(
                () -> assertEquals(new HardState(7, Optional.empty()), result.state().hardState()),
                () -> assertInstanceOf(Role.Follower.class, result.state().role()),
                () -> assertEquals(List.of(new Action.PersistHardState(7, null)), result.actions()));
    }
}
