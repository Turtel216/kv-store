package raftkv.raft.core;

import java.util.function.Supplier;

/**
 * The invariants one node can check on its own, run after every step. The
 * simulator checks the rest.
 */
final class Invariants {

    private Invariants() {
    }

    static void checkStep(RaftState before, RaftState after) {
        HardState old = before.hardState();
        HardState now = after.hardState();
        require(now.currentTerm() >= old.currentTerm(), "INV-6",
                () -> "term went from " + old.currentTerm() + " back to " + now.currentTerm());
        require(now.currentTerm() != old.currentTerm() || old.votedFor().isEmpty()
                || old.votedFor().equals(now.votedFor()), "INV-6",
                () -> "vote in term " + now.currentTerm() + " changed from " + old.votedFor() + " to "
                        + now.votedFor());
    }

    static void require(boolean holds, String invariant, Supplier<String> detail) {
        if (!holds) {
            throw new InvariantViolation(invariant, detail.get());
        }
    }
}
