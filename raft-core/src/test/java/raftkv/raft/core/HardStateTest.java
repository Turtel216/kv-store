package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class HardStateTest {

    private static final NodeId N1 = NodeId.of("n1");
    private static final NodeId N2 = NodeId.of("n2");

    @Test
    void adoptingALaterTermClearsTheVote() {
        HardState voted = new HardState(3, Optional.of(N1));

        assertEquals(new HardState(4, Optional.empty()), voted.adoptTerm(4));
    }

    @Test
    void termNeverMovesBackwards() {
        HardState state = new HardState(3, Optional.empty());

        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> state.adoptTerm(3)),
                () -> assertThrows(IllegalArgumentException.class, () -> state.adoptTerm(2)));
    }

    @Test
    void aVoteCanOnlyBeRepeatedForTheSameCandidate() {
        HardState voted = HardState.INITIAL.adoptTerm(1).voteFor(N1);

        assertAll(
                () -> assertTrue(HardState.INITIAL.canVoteFor(N2)),
                () -> assertTrue(voted.canVoteFor(N1)),
                () -> assertFalse(voted.canVoteFor(N2)));
    }
}
