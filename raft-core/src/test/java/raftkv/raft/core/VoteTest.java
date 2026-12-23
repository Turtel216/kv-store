package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static raftkv.raft.core.Fixtures.N1;
import static raftkv.raft.core.Fixtures.N2;
import static raftkv.raft.core.Fixtures.N3;
import static raftkv.raft.core.Fixtures.follower;
import static raftkv.raft.core.Fixtures.log;
import static raftkv.raft.core.Fixtures.preVoteRequest;
import static raftkv.raft.core.Fixtures.receive;
import static raftkv.raft.core.Fixtures.tick;
import static raftkv.raft.core.Fixtures.voteReplyTo;
import static raftkv.raft.core.Fixtures.voteRequest;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import raftkv.raft.core.RaftMessage.VoteReply;

class VoteTest {

    @Test
    void grantsVoteAndPersistsItBeforeReplying() {
        StepResult result = receive(follower(3), N2, voteRequest(3, RaftLog.EMPTY));

        // INV-8: the vote is durable before the reply that announces it.
        assertAll(
                () -> assertEquals(new HardState(3, Optional.of(N2)), result.state().hardState()),
                () -> assertEquals(List.of(
                        new Action.PersistHardState(3, N2),
                        new Action.Send(N2, new VoteReply(3, 3, false, true))),
                        result.actions()));
    }

    @Test
    void refusesSecondCandidateInTheSameTerm() {
        RaftState voted = receive(follower(3), N2, voteRequest(3, RaftLog.EMPTY)).state();

        StepResult result = receive(voted, N3, voteRequest(3, RaftLog.EMPTY));

        // INV-6: the vote never moves to another node within a term.
        assertAll(
                () -> assertFalse(voteReplyTo(result, N3).granted()),
                () -> assertEquals(Optional.of(N2), result.state().hardState().votedFor()),
                () -> assertEquals(List.of(), Fixtures.actions(result, Action.PersistHardState.class)));
    }

    @Test
    void grantsVoteAgainToTheSameCandidateWithoutPersistingAgain() {
        RaftState voted = receive(follower(3), N2, voteRequest(3, RaftLog.EMPTY)).state();

        StepResult result = receive(voted, N2, voteRequest(3, RaftLog.EMPTY));

        assertAll(
                () -> assertTrue(voteReplyTo(result, N2).granted()),
                () -> assertEquals(List.of(), Fixtures.actions(result, Action.PersistHardState.class)));
    }

    @Test
    void refusesCandidateWhoseLastTermIsOlderEvenIfItsLogIsLonger() {
        StepResult result = receive(follower(3).withLog(log(1, 2)), N2, voteRequest(3, log(1, 1, 1, 1)));

        assertAll(
                () -> assertFalse(voteReplyTo(result, N2).granted()),
                () -> assertEquals(Optional.empty(), result.state().hardState().votedFor()));
    }

    @Test
    void refusesCandidateWithShorterLogAndTheSameLastTerm() {
        StepResult result = receive(follower(3).withLog(log(1, 2, 2)), N2, voteRequest(3, log(1, 2)));

        assertFalse(voteReplyTo(result, N2).granted());
    }

    @Test
    void grantsCandidateWithNewerLastTermEvenIfItsLogIsShorter() {
        StepResult result = receive(follower(3).withLog(log(1, 1, 1)), N2, voteRequest(3, log(2)));

        assertTrue(voteReplyTo(result, N2).granted());
    }

    @Test
    void refusesVoteFromOlderTermAndRepliesWithCurrentTerm() {
        RaftState start = follower(5);

        StepResult result = receive(start, N2, voteRequest(4, RaftLog.EMPTY));

        assertAll(
                () -> assertEquals(new VoteReply(5, 4, false, false), voteReplyTo(result, N2)),
                () -> assertEquals(start, result.state()));
    }

    @Test
    void grantingVoteResetsTheElectionTimer() {
        RaftState ticked = tick(tick(follower(3)).state()).state();

        StepResult result = receive(ticked, N2, voteRequest(3, RaftLog.EMPTY));

        assertAll(
                () -> assertEquals(0, result.state().timer().electionElapsedTicks()),
                () -> assertNotEquals(ticked.timer().rngState(), result.state().timer().rngState()));
    }

    @Test
    void refusingVoteDoesNotResetTheElectionTimer() {
        RaftState ticked = tick(follower(3).withLog(log(3))).state();

        StepResult result = receive(ticked, N2, voteRequest(3, RaftLog.EMPTY));

        assertAll(
                () -> assertFalse(voteReplyTo(result, N2).granted()),
                () -> assertEquals(ticked.timer(), result.state().timer()));
    }

    @Test
    void grantingVoteIsNotLeaderContact() {
        RaftState voted = receive(follower(3), N2, voteRequest(3, RaftLog.EMPTY)).state();

        StepResult result = receive(voted, N3, preVoteRequest(4, RaftLog.EMPTY));

        assertTrue(voteReplyTo(result, N3).granted());
    }

    @Test
    void candidateRefusesOtherCandidatesInItsTerm() {
        RaftState candidate = Fixtures.candidate(4);

        StepResult result = receive(candidate, N2, voteRequest(4, candidate.log()));

        assertAll(
                () -> assertFalse(voteReplyTo(result, N2).granted()),
                () -> assertEquals(Optional.of(N1), result.state().hardState().votedFor()));
    }

    @Test
    void higherTermVoteRequestIsGrantedWithOneHardStateWrite() {
        RaftState start = receive(follower(3), N3, voteRequest(3, RaftLog.EMPTY)).state();

        StepResult result = receive(start, N2, voteRequest(6, RaftLog.EMPTY));

        assertAll(
                () -> assertEquals(new HardState(6, Optional.of(N2)), result.state().hardState()),
                () -> assertEquals(List.of(
                        new Action.PersistHardState(6, N2),
                        new Action.Send(N2, new VoteReply(6, 6, false, true))),
                        result.actions()));
    }

    @Test
    void ignoresMessagesFromNodesOutsideTheCluster() {
        RaftState start = follower(3);

        StepResult result = receive(start, NodeId.of("n9"), voteRequest(9, RaftLog.EMPTY));

        assertAll(
                () -> assertEquals(start, result.state()),
                () -> assertEquals(List.of(), result.actions()));
    }

    @Test
    void ignoresMessagesThatClaimToComeFromItself() {
        RaftState start = follower(3);

        assertEquals(List.of(), receive(start, N1, voteRequest(9, RaftLog.EMPTY)).actions());
    }

    @Test
    void candidateIgnoresRefusalsAndRepliesForOtherTerms() {
        RaftState candidate = Fixtures.candidate(4);

        assertAll(
                () -> assertEquals(candidate, receive(candidate, N2, new VoteReply(4, 4, false, false)).state()),
                () -> assertEquals(candidate, receive(candidate, N2, new VoteReply(4, 3, false, true)).state()),
                () -> assertEquals(candidate, receive(candidate, N2, new VoteReply(4, 5, true, true)).state()),
                () -> assertInstanceOf(Role.Candidate.class, candidate.role()));
    }
}
