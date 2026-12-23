package raftkv.raft.core;

import java.util.function.Function;
import java.util.stream.Stream;
import raftkv.raft.core.Action.LeaderChanged;
import raftkv.raft.core.Action.PersistHardState;
import raftkv.raft.core.RaftMessage.AppendReply;
import raftkv.raft.core.RaftMessage.AppendRequest;
import raftkv.raft.core.RaftMessage.VoteReply;
import raftkv.raft.core.RaftMessage.VoteRequest;

/**
 * The Raft protocol as one pure function: an event goes in, a new state and a
 * list of actions come out.
 *
 * <p>
 * It performs no I/O, reads no clock and starts no threads, so a real
 * node and the simulator run
 * exactly the same code.
 */
public final class RaftCore {

    private RaftCore() {
    }

    /**
     * Applies one event to the state.
     *
     * @throws InvariantViolation if the step would break an invariant; the node
     *                            must then halt
     */
    public static StepResult step(RaftState state, Event event) {
        StepResult handled = switch (event) {
            case Event.Tick() -> onTick(state);
            case Event.MessageReceived(var from, var message) -> state.config().isPeer(from)
                    ? onMessage(state, from, message)
                    : StepResult.of(state);
        };
        StepResult result = withDerivedActions(state, handled);
        Invariants.checkStep(state, result.state());
        return result;
    }

    private static StepResult onTick(RaftState state) {
        return switch (state.role()) {
            case Role.Leader leader -> Leadership.onTick(state, leader);
            case Role.Follower _,Role.PreCandidate _,Role.Candidate _ -> Elections.onTick(state);
        };
    }

    private static StepResult onMessage(RaftState state, NodeId from, RaftMessage message) {
        RaftState current = adoptLaterTerm(state, message);
        return switch (message) {
            case VoteRequest request -> Elections.onVoteRequest(current, from, request);
            case VoteReply reply -> Elections.onVoteReply(current, from, reply);
            case AppendRequest request -> Following.onAppendRequest(current, from, request);
            case AppendReply reply -> Leadership.onAppendReply(current, from, reply);

        };
    }

    /**
     * A message from a later term makes this node a follower in that term, with no
     * vote and no known leader.
     *
     * <p>
     * A pre-vote request is the exception. Its term is only proposed, and adopting
     * it would let a node that
     * cannot win an election still push the whole cluster to a new term.
     */
    private static RaftState adoptLaterTerm(RaftState state, RaftMessage message) {
        boolean preVoteRequest = message instanceof VoteRequest request && request.preVote();
        if (preVoteRequest || message.term() <= state.currentTerm()) {
            return state;
        }
        return state.withHardState(state.hardState().adoptTerm(message.term()))
                .withRole(Role.Follower.withoutLeader());
    }

    /**
     * Adds the actions every step needs, worked out from the difference between the
     * old and new state.
     *
     * <p>
     * A changed term or vote is persisted before anything else in the step. Every
     * message the step sends
     * comes after it, so no vote or reply leaves before the state it depends on is
     * durable.
     */
    private static StepResult withDerivedActions(RaftState before, StepResult handled) {
        RaftState after = handled.state();
        Stream<Action> persist = before.hardState().equals(after.hardState())
                ? Stream.empty()
                : Stream.of(new PersistHardState(after.currentTerm(), after.hardState().votedFor().orElse(null)));
        Stream<Action> leader = leaderChanged(before, after)
                ? Stream.of(new LeaderChanged(after.currentTerm(), after.leaderId().orElse(null)))
                : Stream.empty();
        return StepResult.of(after, Stream.of(persist, leader, handled.actions().stream())
                .flatMap(Function.identity())
                .toList());
    }

    /**
     * A different leader, or the same leader in a new term, which the node runtime
     * must also hear about.
     */
    private static boolean leaderChanged(RaftState before, RaftState after) {
        return !before.leaderId().equals(after.leaderId())
                || (after.leaderId().isPresent() && before.currentTerm() != after.currentTerm());
    }
}
