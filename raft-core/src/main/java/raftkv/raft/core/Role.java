package raftkv.raft.core;

import java.util.Collections;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * What a node is doing right now, together with the state only that role needs.
 */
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
    record PreCandidate(Votes votesReceived) implements Role {
    }

    /** Asks for votes in its current term. */
    record Candidate(Votes votesReceived) implements Role {
    }

    /**
     * Leads the current term.
     *
     * @param followers             what the leader knows about each peer, sorted by
     *                              ID
     * @param heartbeatElapsedTicks ticks since the last heartbeat went out
     * @param round                 the read round, carried by every append request
     */
    record Leader(SortedMap<NodeId, FollowerProgress> followers, long heartbeatElapsedTicks, long round)
            implements Role {

        public Leader {
            followers = Collections.unmodifiableSortedMap(new TreeMap<>(followers));
        }

        /**
         * A new leader. Every follower starts fresh, so it has a full election timeout
         * to hear from a majority.
         */
        public static Leader start(RaftConfig config) {
            SortedMap<NodeId, FollowerProgress> followers = config.peers().stream()
                    .collect(Collectors.toMap(peer -> peer, _ -> FollowerProgress.START, (first, _) -> first,
                            TreeMap::new));
            return new Leader(followers, 0, 0);
        }

        /** One tick: every follower's last reply and the last heartbeat grow older. */
        public Leader tick() {
            return new Leader(mapFollowers(FollowerProgress::tick), heartbeatElapsedTicks + 1, round);
        }

        public Leader replyFrom(NodeId follower) {
            TreeMap<NodeId, FollowerProgress> updated = new TreeMap<>(followers);
            updated.computeIfPresent(follower, (_, progress) -> progress.replied());
            return new Leader(updated, heartbeatElapsedTicks, round);
        }

        public Leader heartbeatSent() {
            return new Leader(followers, 0, round);
        }

        public boolean heartbeatDue(RaftConfig config) {
            return heartbeatElapsedTicks >= config.heartbeatTicks();
        }

        /**
         * True if a majority, this leader included, replied within the minimum election
         * timeout.
         */
        public boolean heardFromMajority(RaftConfig config) {
            long recent = followers.values().stream()
                    .filter(progress -> progress.ticksSinceReply() < config.minElectionTicks())
                    .count();
            return 1 + recent >= config.quorum();
        }

        private SortedMap<NodeId, FollowerProgress> mapFollowers(UnaryOperator<FollowerProgress> change) {
            TreeMap<NodeId, FollowerProgress> updated = new TreeMap<>(followers);
            updated.replaceAll((_, progress) -> change.apply(progress));
            return updated;
        }
    }

    /**
     * What a leader knows about one follower. Replication adds the next and match
     * indexes here.
     *
     * @param ticksSinceReply ticks since the follower last replied in the leader's
     *                        term
     */
    record FollowerProgress(long ticksSinceReply) {

        public static final FollowerProgress START = new FollowerProgress(0);

        public FollowerProgress tick() {
            return new FollowerProgress(ticksSinceReply + 1);
        }

        public FollowerProgress replied() {
            return START;
        }
    }
}
