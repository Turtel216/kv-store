package raftkv.raft.core;

import java.util.Objects;
import java.util.Optional;
import raftkv.common.SplitMix64;

/**
 * The whole state of one Raft node. It is immutable: each step returns a new state and the caller replaces its
 * reference.
 *
 * @param config the cluster and timing settings
 * @param hardState the term and vote, which survive a restart
 * @param log the log, which survives a restart
 * @param role the current role and its own state
 * @param commitIndex the highest index known to be committed
 * @param timer the election timer and leader contact
 */
public record RaftState(
        RaftConfig config, HardState hardState, RaftLog log, Role role, long commitIndex, ElectionTimer timer) {

    public RaftState {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(hardState, "hardState");
        Objects.requireNonNull(log, "log");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(timer, "timer");
    }

    /**
     * The state of a node after a start or restart: a follower that knows no leader.
     *
     * @param rng the node's own random stream; the caller chooses the seed because the core cannot (RULE-2)
     */
    public static RaftState start(RaftConfig config, HardState hardState, RaftLog log, SplitMix64 rng) {
        return new RaftState(config, hardState, log, Role.Follower.withoutLeader(), log.snapshotIndex(),
                ElectionTimer.start(config, rng));
    }

    public long currentTerm() {
        return hardState.currentTerm();
    }

    public NodeId self() {
        return config.self();
    }

    /** The leader of the current term, if this node knows it. */
    public Optional<NodeId> leaderId() {
        return switch (role) {
            case Role.Follower follower -> follower.leaderId();
            case Role.Leader _ -> Optional.of(config.self());
            case Role.PreCandidate _, Role.Candidate _ -> Optional.empty();
        };
    }

    public RaftState withHardState(HardState newHardState) {
        return new RaftState(config, newHardState, log, role, commitIndex, timer);
    }

    public RaftState withLog(RaftLog newLog) {
        return new RaftState(config, hardState, newLog, role, commitIndex, timer);
    }

    public RaftState withRole(Role newRole) {
        return new RaftState(config, hardState, log, newRole, commitIndex, timer);
    }

    public RaftState withTimer(ElectionTimer newTimer) {
        return new RaftState(config, hardState, log, role, commitIndex, newTimer);
    }

    /** Draws a new election timeout and starts counting from zero. */
    public RaftState resetElectionTimer() {
        return withTimer(timer.reset(config));
    }
}
