package raftkv.raft.core;

import java.util.List;
import raftkv.raft.core.Action.Send;
import raftkv.raft.core.RaftMessage.VoteReply;
import raftkv.raft.core.RaftMessage.VoteRequest;

/**
 * Election timeouts, pre-votes and votes: everything that moves a node towards
 * leading a term.
 */
final class Elections {

    private Elections() {
    }

    /**
     * A tick for a node that is not leader. When its timer expires, it starts a
     * pre-vote.
     */
    static StepResult onTick(RaftState state) {
        RaftState ticked = state.withTimer(state.timer().tick());
        return ticked.timer().expired() ? startPreVote(ticked) : StepResult.of(ticked);
    }

    /**
     * Asks the peers whether they would vote for this node in the next term. The
     * term itself does not change and
     * nothing is persisted, so a node cut off from the cluster cannot push the term
     * up while it retries.
     */
    static StepResult startPreVote(RaftState state) {
        RaftState preCandidate = state.withRole(new Role.PreCandidate(Votes.self(state.self())))
                .resetElectionTimer();
        return StepResult.of(preCandidate, requestVotes(preCandidate, state.currentTerm() + 1, true))
                .then(Elections::countVotes);
    }

    /**
     * Moves to the next term, votes for itself and asks the peers for their votes.
     */
    static StepResult startElection(RaftState state) {
        long term = state.currentTerm() + 1;
        RaftState candidate = state.withHardState(state.hardState().adoptTerm(term).voteFor(state.self()))
                .withRole(new Role.Candidate(Votes.self(state.self())))
                .resetElectionTimer();
        return StepResult.of(candidate, requestVotes(candidate, term, false))
                .then(Elections::countVotes);
    }

    static StepResult onVoteRequest(RaftState state, NodeId candidate, VoteRequest request) {
        boolean granted = request.preVote() ? grantsPreVote(state, request) : grantsVote(state, candidate, request);
        // Only a real vote is recorded, and it restarts the timer so this node does not
        // compete with the
        // candidate it just voted for. It is not leader contact.
        RaftState next = granted && !request.preVote()
                ? state.withHardState(state.hardState().voteFor(candidate)).resetElectionTimer()
                : state;
        VoteReply reply = new VoteReply(next.currentTerm(), request.term(), request.preVote(), granted);
        return StepResult.of(next, new Send(candidate, reply));
    }

    static StepResult onVoteReply(RaftState state, NodeId voter, VoteReply reply) {
        if (!reply.granted()) {
            return StepResult.of(state);
        }
        // The echoed request term tells a reply to this round apart from a late reply
        // to an earlier one.
        return switch (state.role()) {
            case Role.PreCandidate(var votes) when answersPreVote(state, reply) ->
                countVotes(state.withRole(new Role.PreCandidate(votes.add(voter))));
            case Role.Candidate(var votes) when answersVote(state, reply) ->
                countVotes(state.withRole(new Role.Candidate(votes.add(voter))));
            case Role.Follower _,Role.PreCandidate _,Role.Candidate _,Role.Leader _ -> StepResult.of(state);
        };
    }

        /** A reply to the pre-vote this node is running now. The echoed term tells it apart from a late reply. */
    private static boolean answersPreVote(RaftState state, VoteReply reply) {
        return reply.preVote() && reply.requestTerm() == state.currentTerm() + 1;
    }

    /** A reply to the election this node is running now. The echoed term tells it apart from a late reply. */
    private static boolean answersVote(RaftState state, VoteReply reply) {
        return !reply.preVote() && reply.requestTerm() == state.currentTerm();
    }



    /**
     * A real vote: same term, no vote for anyone else yet, and a log at least as up
     * to date as ours.
     */
    private static boolean grantsVote(RaftState state, NodeId candidate, VoteRequest request) {
        return request.term() == state.currentTerm()
                && state.hardState().canVoteFor(candidate)
                && request.lastLogPosition().isAtLeastAsUpToDateAs(state.log().lastPosition());
    }

    /**
     * A pre-vote: a later term, a log at least as up to date, and no word from a
     * leader for at least the minimum
     * election timeout. A leader always refuses, so a node returning from a
     * partition cannot disrupt it.
     */
    private static boolean grantsPreVote(RaftState state, VoteRequest request) {
        return request.term() > state.currentTerm()
                && !(state.role() instanceof Role.Leader)
                && !state.timer().heardFromLeaderWithin(state.config().minElectionTicks())
                && request.lastLogPosition().isAtLeastAsUpToDateAs(state.log().lastPosition());
    }

    /**
     * Moves on once a majority agrees. A single-node cluster gets there on its own
     * vote.
     */
    private static StepResult countVotes(RaftState state) {
        int quorum = state.config().quorum();
        return switch (state.role()) {
            case Role.PreCandidate(var votes) when votes.reach(quorum) -> startElection(state);
            case Role.Candidate(var votes) when votes.reach(quorum) -> Leadership.becomeLeader(state);
            case Role.Follower _,Role.PreCandidate _,Role.Candidate _,Role.Leader _ -> StepResult.of(state);
        };
    }

    private static List<Action> requestVotes(RaftState state, long term, boolean preVote) {
        LogPosition last = state.log().lastPosition();
        VoteRequest request = new VoteRequest(term, preVote, last.index(), last.term());
        return state.config().peers().stream()
                .<Action>map(peer -> new Send(peer, request))
                .toList();
    }
}
