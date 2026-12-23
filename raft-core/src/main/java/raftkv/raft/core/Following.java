package raftkv.raft.core;

import java.util.Optional;
import raftkv.raft.core.Action.Send;
import raftkv.raft.core.RaftMessage.AppendReply;
import raftkv.raft.core.RaftMessage.AppendRequest;

/** The follower's side of an append request: recognising the leader of the term. */
final class Following {

    private Following() {}

    static StepResult onAppendRequest(RaftState state, NodeId leader, AppendRequest request) {
        if (request.term() < state.currentTerm()) {
            // The sender is a leader from an older term. Our term in the reply makes it step down.
            return StepResult.of(state, new Send(leader, notAppended(state, request)));
        }
        checkSingleLeader(state, leader);
        // A valid message from the leader of our term: follow it, count it as contact and restart the timer.
        RaftState following = state.withRole(new Role.Follower(Optional.of(leader)))
                .withTimer(state.timer().leaderContact())
                .resetElectionTimer();
        // Matching and appending entries arrive with replication. Until then nothing is appended, which is what
        // the reply says; the leader only needs it as proof that this node still accepts its term.
        return StepResult.of(following, new Send(leader, notAppended(following, request)));
    }

    /** INV-1: an append request names the leader of its term, so a second one in the same term is a split. */
    private static void checkSingleLeader(RaftState state, NodeId sender) {
        long term = state.currentTerm();
        Invariants.require(!(state.role() instanceof Role.Leader), "INV-1",
                () -> state.self() + " leads term " + term + " but " + sender + " also sent append requests");
        Invariants.require(state.leaderId().map(sender::equals).orElse(true), "INV-1",
                () -> "both " + state.leaderId().orElseThrow() + " and " + sender + " lead term " + term);
    }

    private static AppendReply notAppended(RaftState state, AppendRequest request) {
        return new AppendReply(state.currentTerm(), request.round(), request.prevLogIndex(), false, 0, 0, 0);
    }
}
