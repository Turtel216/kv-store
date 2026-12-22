package raftkv.raft.core;

import java.util.Objects;
import java.util.Optional;

/** What a node is doing right now, together with the state only that role needs. */
public sealed interface Role {

    /** Follows a leader, or waits for one. */
    record Follower(Optional<NodeId> leaderId) implements Role {

        public Follower {
            Objects.requireNonNull(leaderId, "leaderId");
        }

        public static Follower withoutLeader() {
            return new Follower(Optional.empty());
        }
    }

    /** Asks for pre-votes for the next term, without changing its own term. */
    record PreCandidate(Votes votesReceived) implements Role {}

    /** Asks for votes in its current term. */
    record Candidate(Votes votesReceived) implements Role {}

    /** Leads the current term. */
    record Leader() implements Role {}
}
