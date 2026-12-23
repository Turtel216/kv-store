package raftkv.raft.core;

import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import raftkv.common.SplitMix64;
import raftkv.raft.core.RaftMessage.VoteReply;
import raftkv.raft.core.RaftMessage.VoteRequest;

/**
 * Builds nodes in a known role for unit tests. The node under test is always n1
 * in a cluster of three.
 */
final class Fixtures {

    static final NodeId N1 = NodeId.of("n1");
    static final NodeId N2 = NodeId.of("n2");
    static final NodeId N3 = NodeId.of("n3");

    /**
     * Short timings keep tests fast: heartbeats every 2 ticks, election timeouts of
     * 10 to 20 ticks.
     */
    static final RaftConfig CONFIG = new RaftConfig(N1, List.of(N1, N2, N3), 2, 10, 20);

    private Fixtures() {
    }

    static RaftState follower(long term) {
        return RaftState.start(CONFIG, new HardState(term, Optional.empty()), RaftLog.EMPTY, new SplitMix64(1));
    }

    /** A log whose entries have the given terms, starting at index 1. */
    static RaftLog log(long... terms) {
        return RaftLog.EMPTY.append(LongStream.range(0, terms.length)
                .mapToObj(i -> LogEntry.noOp(i + 1, terms[(int) i]))
                .toList());
    }

    static StepResult tick(RaftState state) {
        return RaftCore.step(state, new Event.Tick());
    }

    static StepResult receive(RaftState state, NodeId from, RaftMessage message) {
        return RaftCore.step(state, new Event.MessageReceived(from, message));
    }

    /**
     * Ticks until the node acts on its own, which for a node that is not leader
     * means its timer expired.
     */
    static StepResult timeOut(RaftState state) {
        return Stream.iterate(tick(state), result -> tick(result.state()))
                .limit(CONFIG.maxElectionTicks() + 1L)
                .filter(result -> !result.actions().isEmpty())
                .findFirst()
                .orElseThrow(() -> new AssertionError("the node never timed out"));
    }

    /** A node asking for pre-votes for {@code term + 1}. */
    static RaftState preCandidate(long term) {
        return timeOut(follower(term)).state();
    }

    /** A node asking for votes in {@code term}. */
    static RaftState candidate(long term) {
        return receive(preCandidate(term - 1), N2, new VoteReply(term - 1, term, true, true)).state();
    }

    /** A node that has just won {@code term}. */
    static RaftState leader(long term) {
        return receive(candidate(term), N2, new VoteReply(term, term, false, true)).state();
    }

    static VoteRequest voteRequest(long term, RaftLog candidateLog) {
        return new VoteRequest(term, false, candidateLog.lastIndex(), candidateLog.lastTerm());
    }

    static VoteRequest preVoteRequest(long term, RaftLog candidateLog) {
        return new VoteRequest(term, true, candidateLog.lastIndex(), candidateLog.lastTerm());
    }

    /** The actions of one kind, in order. */
    static <T extends Action> List<T> actions(StepResult result, Class<T> kind) {
        return result.actions().stream().filter(kind::isInstance).map(kind::cast).toList();
    }

    /** The messages sent, in order. */
    static List<RaftMessage> sent(StepResult result) {
        return actions(result, Action.Send.class).stream().map(Action.Send::message).toList();
    }

    /** The single reply sent to the given node. */
    static VoteReply voteReplyTo(StepResult result, NodeId to) {
        return actions(result, Action.Send.class).stream()
                .filter(send -> send.to().equals(to))
                .map(Action.Send::message)
                .map(VoteReply.class::cast)
                .reduce((first, second) -> {
                    throw new AssertionError("more than one reply to " + to);
                })
                .orElseThrow(() -> new AssertionError("no reply to " + to));
    }
}
