package raftkv.raft.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import raftkv.common.SplitMix64;

class StepResultTest {

    private static final NodeId N1 = NodeId.of("n1");
    private static final NodeId N2 = NodeId.of("n2");

    @Test
    void thenRunsTheNextTransitionOnTheNewStateAndKeepsActionOrder() {
        RaftState start = RaftState.start(RaftConfig.of(N1, List.of(N1, N2)), HardState.INITIAL, RaftLog.EMPTY,
                new SplitMix64(1));
        Action first = new Action.LeaderChanged(1, N2);
        Action second = new Action.PersistHardState(2, null);

        StepResult result = StepResult.of(start.withHardState(HardState.INITIAL.adoptTerm(2)), first)
                .then(state -> StepResult.of(state, new Action.PersistHardState(state.currentTerm(), null)));

        assertAll(
                () -> assertEquals(2, result.state().currentTerm()),
                () -> assertEquals(List.of(first, second), result.actions()));
    }
}
