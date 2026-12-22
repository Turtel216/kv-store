package raftkv.raft.core;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * The new state after a step, and the actions the caller must run, in order.
 *
 * <p>Steps are built by chaining small transitions with {@link #then}, which keeps each transition's actions in
 * the order the transitions ran.
 */
public record StepResult(RaftState state, List<Action> actions) {

    public StepResult {
        actions = List.copyOf(actions);
    }

    public static StepResult of(RaftState state, Action... actions) {
        return new StepResult(state, List.of(actions));
    }

    public static StepResult of(RaftState state, List<? extends Action> actions) {
        return new StepResult(state, List.copyOf(actions));
    }

    /** Runs the next transition on the new state, and appends its actions after these. */
    public StepResult then(Function<RaftState, StepResult> next) {
        StepResult after = next.apply(state);
        return new StepResult(after.state(), Stream.concat(actions.stream(), after.actions().stream()).toList());
    }
}
