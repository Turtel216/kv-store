package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Elections across whole clusters, with the default timings: 4-tick heartbeats, 20 to 40-tick elections. */
class ClusterElectionTest {

    private static final int ENOUGH_TICKS = 400;

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 5})
    void clusterElectsOneLeaderThatEveryNodeFollows(int size) {
        LongStream.rangeClosed(1, 100).forEach(seed -> {
            LocalCluster cluster = LocalCluster.of(size, seed);

            NodeId leader = cluster.awaitLeader(ENOUGH_TICKS);
            cluster.run(10);

            assertAll("seed " + seed,
                    () -> assertEquals(List.of(leader), cluster.leaders()),
                    () -> assertEquals(Optional.of(leader), cluster.agreedLeader()));
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {3, 5})
    void majorityElectsNewLeaderWhenTheLeaderIsCutOffAndTheOldLeaderRejoinsAsFollower(int size) {
        LocalCluster cluster = LocalCluster.of(size, 42);
        NodeId oldLeader = cluster.awaitLeader(ENOUGH_TICKS);
        long oldTerm = cluster.node(oldLeader).currentTerm();

        cluster.isolate(oldLeader);
        cluster.run(ENOUGH_TICKS);
        List<NodeId> leadersWhileCutOff = cluster.leaders();
        long newTerm = leadersWhileCutOff.isEmpty() ? 0 : cluster.node(leadersWhileCutOff.getFirst()).currentTerm();

        // the old leader steps down, and its pre-votes never push its term up while it is cut off.
        assertAll(
                () -> assertEquals(1, leadersWhileCutOff.size()),
                () -> assertNotEquals(oldLeader, leadersWhileCutOff.getFirst()),
                () -> assertTrue(newTerm > oldTerm),
                () -> assertInstanceOf(Role.PreCandidate.class, cluster.node(oldLeader).role()),
                () -> assertEquals(oldTerm, cluster.node(oldLeader).currentTerm()));

        cluster.heal();
        cluster.run(ENOUGH_TICKS);

        assertAll(
                () -> assertEquals(leadersWhileCutOff, cluster.leaders()),
                () -> assertEquals(Optional.of(leadersWhileCutOff.getFirst()), cluster.agreedLeader()),
                () -> assertEquals(newTerm, cluster.node(oldLeader).currentTerm()));
    }

    @ParameterizedTest
    @ValueSource(ints = {3, 5})
    void followerReturningFromAPartitionDoesNotDisruptTheLeader(int size) {
        LocalCluster cluster = LocalCluster.of(size, 7);
        NodeId leader = cluster.awaitLeader(ENOUGH_TICKS);
        long term = cluster.node(leader).currentTerm();
        NodeId follower = cluster.members().stream().filter(node -> !node.equals(leader)).findFirst().orElseThrow();

        cluster.isolate(follower);
        cluster.run(ENOUGH_TICKS);
        cluster.heal();
        cluster.run(ENOUGH_TICKS);

        // Without pre-vote the returning follower would arrive with a higher term and depose the leader.
        assertAll(
                () -> assertEquals(List.of(leader), cluster.leaders()),
                () -> assertEquals(term, cluster.node(leader).currentTerm()),
                () -> assertEquals(term, cluster.node(follower).currentTerm()),
                () -> assertEquals(Optional.of(leader), cluster.agreedLeader()));
    }

    @ParameterizedTest
    @ValueSource(ints = {3, 5})
    void clusterWithoutAMajorityHasNoLeaderAndKeepsItsTerm(int size) {
        LocalCluster cluster = LocalCluster.of(size, 11);
        NodeId leader = cluster.awaitLeader(ENOUGH_TICKS);
        long term = cluster.node(leader).currentTerm();

        cluster.members().forEach(cluster::isolate);
        cluster.run(ENOUGH_TICKS);

        assertAll(
                () -> assertEquals(List.of(), cluster.leaders()),
                () -> assertTrue(cluster.members().stream()
                        .allMatch(node -> cluster.node(node).currentTerm() == term)));
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3})
    void sameSeedElectsTheSameLeaderInTheSameTerm(long seed) {
        LocalCluster first = LocalCluster.of(5, seed);
        LocalCluster second = LocalCluster.of(5, seed);

        NodeId leader = first.awaitLeader(ENOUGH_TICKS);

        assertAll(
                () -> assertEquals(leader, second.awaitLeader(ENOUGH_TICKS)),
                () -> assertEquals(first.node(leader), second.node(leader)));
    }
}
