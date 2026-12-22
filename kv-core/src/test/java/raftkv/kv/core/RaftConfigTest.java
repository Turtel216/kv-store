package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class RaftConfigTest {

    private static final NodeId N1 = NodeId.of("n1");
    private static final NodeId N2 = NodeId.of("n2");
    private static final NodeId N3 = NodeId.of("n3");

    @Test
    void membersAndPeersAreSortedSoLoopsRunInTheSameOrderEveryRun() {
        RaftConfig config = RaftConfig.of(N2, List.of(N3, N1, N2));

        assertAll(
                () -> assertEquals(List.of(N1, N2, N3), config.members()),
                () -> assertEquals(List.of(N1, N3), config.peers()));
    }

    @Test
    void quorumIsAMajorityOfMembers() {
        assertAll(
                () -> assertEquals(1, RaftConfig.of(N1, List.of(N1)).quorum()),
                () -> assertEquals(2, RaftConfig.of(N1, List.of(N1, N2, N3)).quorum()),
                () -> assertEquals(3, RaftConfig.of(N1, List.of(N1, N2, N3, NodeId.of("n4"), NodeId.of("n5")))
                        .quorum()));
    }

    @Test
    void onlyOtherMembersArePeers() {
        RaftConfig config = RaftConfig.of(N1, List.of(N1, N2));

        assertAll(
                () -> assertTrue(config.isPeer(N2)),
                () -> assertFalse(config.isPeer(N1)),
                () -> assertFalse(config.isPeer(N3)));
    }

    @Test
    void rejectsMembershipWithoutSelfOrWithDuplicates() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> RaftConfig.of(N1, List.of(N2, N3))),
                () -> assertThrows(IllegalArgumentException.class, () -> RaftConfig.of(N1, List.of(N1, N2, N2))));
    }

    @Test
    void heartbeatsMustBeShorterThanElectionTimeouts() {
        List<NodeId> members = List.of(N1);

        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> new RaftConfig(N1, members, 0, 20, 40)),
                () -> assertThrows(IllegalArgumentException.class, () -> new RaftConfig(N1, members, 20, 20, 40)),
                () -> assertThrows(IllegalArgumentException.class, () -> new RaftConfig(N1, members, 4, 41, 40)));
    }

    @Test
    void nodeIdsMustBeSimpleNames() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> NodeId.of("")),
                () -> assertThrows(IllegalArgumentException.class, () -> NodeId.of("n1=kv1:8001")),
                () -> assertEquals("kv-node_2", NodeId.of("kv-node_2").toString()));
    }
}
