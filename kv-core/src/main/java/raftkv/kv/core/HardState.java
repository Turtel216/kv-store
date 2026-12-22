package raftkv.raft.core;

import java.util.Objects;
import java.util.Optional;

/**
 * The part of the Raft state that must survive a restart besides the log.
 *
 * @param currentTerm the latest term this node has seen
 * @param votedFor the candidate this node voted for in the current term, if any
 */
public record HardState(long currentTerm, Optional<NodeId> votedFor) {

    public static final HardState INITIAL = new HardState(0, Optional.empty());

    public HardState {
        Objects.requireNonNull(votedFor, "votedFor");
        if (currentTerm < 0) {
            throw new IllegalArgumentException("term cannot be negative: " + currentTerm);
        }
    }

    /** Moves to a later term, which clears the vote. */
    public HardState adoptTerm(long term) {
        if (term <= currentTerm) {
            throw new IllegalArgumentException("term " + term + " is not later than " + currentTerm);
        }
        return new HardState(term, Optional.empty());
    }

    public HardState voteFor(NodeId candidate) {
        return new HardState(currentTerm, Optional.of(candidate));
    }

    /** True if this node may still vote for the candidate in the current term (INV-6). */
    public boolean canVoteFor(NodeId candidate) {
        return votedFor.map(candidate::equals).orElse(true);
    }
}
