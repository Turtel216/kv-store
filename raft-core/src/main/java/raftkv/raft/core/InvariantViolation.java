package raftkv.raft.core;

import java.io.Serial;

/**
 * Thrown when a step would break an invariant. The node must halt: recovery from disk is safer
 * than continuing with a state that is known to be wrong.
 */
public final class InvariantViolation extends IllegalStateException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String invariant;

    public InvariantViolation(String invariant, String detail) {
        super(invariant + " violated: " + detail);
        this.invariant = invariant;
    }

    /** The invariant ID, such as INV-6. */
    public String invariant() {
        return invariant;
    }
}
