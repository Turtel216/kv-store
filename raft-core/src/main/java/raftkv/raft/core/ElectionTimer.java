package raftkv.raft.core;

import java.util.Objects;
import raftkv.common.SplitMix64;

/**
 * Election timing for one node, counted in ticks.
 *
 * <p>Leader contact is tracked apart from the election timer, because granting a vote resets the timer but is
 * not contact with a leader.
 *
 * @param electionElapsedTicks ticks since the timer was last reset
 * @param electionTimeoutTicks when the timer expires; drawn again at every reset
 * @param ticksSinceLeaderContact ticks since a valid message from the current leader
 * @param rngState the generator the next timeout is drawn from
 */
public record ElectionTimer(
        long electionElapsedTicks, long electionTimeoutTicks, long ticksSinceLeaderContact, SplitMix64 rngState) {

    public ElectionTimer {
        Objects.requireNonNull(rngState, "rngState");
    }

    /**
     * A timer for a node that has just started.
     *
     * <p>A starting node has not heard from any leader, so it may grant pre-votes straight away.
     */
    public static ElectionTimer start(RaftConfig config, SplitMix64 rng) {
        return new ElectionTimer(0, 0, config.minElectionTicks(), rng).reset(config);
    }

    /** Starts the timer again with a new random timeout between the minimum and maximum, inclusive. */
    public ElectionTimer reset(RaftConfig config) {
        SplitMix64.Draw timeout = rngState.nextLong(config.minElectionTicks(), config.maxElectionTicks() + 1L);
        return new ElectionTimer(0, timeout.value(), ticksSinceLeaderContact, timeout.next());
    }

    /** One tick for a node that is not leader. The election timer and leader contact both age. */
    public ElectionTimer tick() {
        return new ElectionTimer(electionElapsedTicks + 1, electionTimeoutTicks, ticksSinceLeaderContact + 1, rngState);
    }

    /**
     * One tick for a leader. Its election timer stands still, so after stepping down it waits a full timeout
     * before trying to lead again.
     */
    public ElectionTimer tickAsLeader() {
        return new ElectionTimer(electionElapsedTicks, electionTimeoutTicks, ticksSinceLeaderContact + 1, rngState);
    }

    public ElectionTimer leaderContact() {
        return new ElectionTimer(electionElapsedTicks, electionTimeoutTicks, 0, rngState);
    }

    public boolean expired() {
        return electionElapsedTicks >= electionTimeoutTicks;
    }

    public boolean heardFromLeaderWithin(long ticks) {
        return ticksSinceLeaderContact < ticks;
    }
}
