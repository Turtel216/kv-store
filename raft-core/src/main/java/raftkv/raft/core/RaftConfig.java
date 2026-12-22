package raftkv.raft.core;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * The fixed cluster membership and the timing settings of one node, all counted
 * in ticks.
 *
 * @param self             this node
 * @param members          every node in the cluster, including this one, sorted
 *                         by ID
 * @param heartbeatTicks   how often a leader sends heartbeats
 * @param minElectionTicks the shortest election timeout; also the window for
 *                         leader contact and check quorum
 * @param maxElectionTicks the longest election timeout, inclusive
 */
public record RaftConfig(
        NodeId self, List<NodeId> members, int heartbeatTicks, int minElectionTicks, int maxElectionTicks) {

    /** 100 ms heartbeats and 500 to 1,000 ms elections at 25 ms ticks. */
    public static final int DEFAULT_HEARTBEAT_TICKS = 4;
    public static final int DEFAULT_MIN_ELECTION_TICKS = 20;
    public static final int DEFAULT_MAX_ELECTION_TICKS = 40;

    public RaftConfig {
        Objects.requireNonNull(self, "self");
        // Sorted so that every loop over the members runs in the same order on every
        // run (RULE-3).
        members = members.stream().sorted().toList();
        if (members.stream().distinct().count() != members.size()) {
            throw new IllegalArgumentException("members contain a duplicate: " + members);
        }
        if (!members.contains(self)) {
            throw new IllegalArgumentException("members " + members + " do not include " + self);
        }
        if (heartbeatTicks < 1 || heartbeatTicks >= minElectionTicks || minElectionTicks > maxElectionTicks) {
            throw new IllegalArgumentException("need 1 <= heartbeat < min election <= max election, got "
                    + heartbeatTicks + ", " + minElectionTicks + ", " + maxElectionTicks);
        }
    }

    /** A configuration with the default timings. */
    public static RaftConfig of(NodeId self, Collection<NodeId> members) {
        return new RaftConfig(self, List.copyOf(members),
                DEFAULT_HEARTBEAT_TICKS, DEFAULT_MIN_ELECTION_TICKS, DEFAULT_MAX_ELECTION_TICKS);
    }

    /** The other members, sorted by ID. */
    public List<NodeId> peers() {
        return members.stream().filter(member -> !member.equals(self)).toList();
    }

    public boolean isPeer(NodeId node) {
        return !node.equals(self) && members.contains(node);
    }

    /** The smallest number of nodes, this one included, that forms a majority. */
    public int quorum() {
        return members.size() / 2 + 1;
    }
}
