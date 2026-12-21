package raftkv.common;

/**
 * The SplitMix64 random generator as an immutable value.
 *
 *  Each draw returns the value together with the generator to use next,
 *  which lets immutable state such as the Raft state hold a
 *  generator as a plain field.
 *
 * The algorithm follows Steele, Lea and Flood, "Fast splittable pseudorandom number generators" (2014),
 * with the published constants, so its output matches other SplitMix64 implementations.
 *
 * @param state the internal state; the same state always produces the same values
 */
public record SplitMix64(long state) {

    private static final long GOLDEN_GAMMA = 0x9E3779B97F4A7C15L;

    /** A value drawn from a generator, and the generator to draw from next. */
    public record Draw(long value, SplitMix64 next) {}

    /** Draws a value from the full range of long. */
    public Draw nextLong() {
        long nextState = state + GOLDEN_GAMMA;
        return new Draw(mix64(nextState), new SplitMix64(nextState));
    }

    /** Draws a value from 0 inclusive to bound exclusive, with every value equally likely. */
    public Draw nextLong(long bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound must be positive: " + bound);
        }
        long mask = bound - 1;
        Draw draw = nextLong();
        if ((bound & mask) == 0) {
            return new Draw(draw.value() & mask, draw.next());
        }
        // Rejection sampling, as in the JDK: retry the few values that would make small results more likely.
        long candidate = draw.value() >>> 1;
        long result = candidate % bound;
        while (candidate + mask - result < 0) {
            draw = draw.next().nextLong();
            candidate = draw.value() >>> 1;
            result = candidate % bound;
        }
        return new Draw(result, draw.next());
    }

    /** Draws a value from origin inclusive to bound exclusive, with every value equally likely. */
    public Draw nextLong(long origin, long bound) {
        long size = bound - origin;
        if (origin >= bound || size <= 0) {
            throw new IllegalArgumentException("need origin < bound in a range that fits in a long: ["
                    + origin + ", " + bound + ")");
        }
        Draw draw = nextLong(size);
        return new Draw(origin + draw.value(), draw.next());
    }

    /**
     * Derives an independent generator for a named stream, without drawing from this one.
     *
     * The simulator gives the network, faults, workload and each node their own stream. Because forking draws
     * nothing, adding a draw to one stream never shifts the values of another.
     */
    public SplitMix64 fork(long streamId) {
        return new SplitMix64(mix64(state ^ mix64(streamId + GOLDEN_GAMMA)));
    }

    private static long mix64(long value) {

        long z = value;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
