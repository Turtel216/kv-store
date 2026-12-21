package raftkv.common;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Function;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class SplitMix64Test {

    /** Draws the given number of values, threading the generator from one draw to the next. */
    private static List<Long> draw(SplitMix64 generator, int count, Function<SplitMix64, SplitMix64.Draw> next) {
        return Stream.iterate(next.apply(generator), draw -> next.apply(draw.next()))
                .limit(count)
                .map(SplitMix64.Draw::value)
                .toList();
    }

    @Test
    void matchesThePublishedReferenceOutputForSeedZero() {
        assertEquals(
                List.of(0xE220A8397B1DCDAFL, 0x6E789E6AA1B965F4L, 0x06C45D188009454FL,
                        0xF88BB8A8724C81ECL, 0x1B39896A51A8749BL),
                draw(new SplitMix64(0), 5, SplitMix64::nextLong));
    }

    @Test
    void matchesThePublishedReferenceOutputForSeed1234567() {
        assertEquals(
                List.of(6457827717110365317L, 3203168211198807973L, -8629252141511181193L,
                        4593380528125082431L, -2037821214251327795L),
                draw(new SplitMix64(1234567), 5, SplitMix64::nextLong));
    }

    @Test
    void drawingDoesNotChangeTheGenerator() {
        SplitMix64 generator = new SplitMix64(42);

        assertEquals(generator.nextLong(), generator.nextLong());
    }

    @Test
    void boundedDrawsStayInRangeAndReachEveryValue() {
        List<Long> values = draw(new SplitMix64(7), 1_000, generator -> generator.nextLong(20, 41));

        assertAll(
                () -> assertTrue(values.stream().allMatch(value -> value >= 20 && value <= 40)),
                () -> assertEquals(LongStream.rangeClosed(20, 40).boxed().toList(),
                        values.stream().distinct().sorted().toList()));
    }

    @Test
    void powerOfTwoBoundsUseTheLowBits() {
        List<Long> values = draw(new SplitMix64(3), 200, generator -> generator.nextLong(8));

        assertTrue(values.stream().allMatch(value -> value >= 0 && value < 8));
    }

    @Test
    void boundedDrawsAreRoughlyUniform() {
        int buckets = 3;
        int draws = 30_000;
        long[] counts = new long[buckets];
        draw(new SplitMix64(11), draws, generator -> generator.nextLong(buckets))
                .forEach(value -> counts[value.intValue()]++);

        LongStream.of(counts).forEach(count ->
                assertTrue(Math.abs(count - draws / buckets) < 500, "bucket count " + count));
    }

    @Test
    void rejectsEmptyOrOverflowingRanges() {
        SplitMix64 generator = new SplitMix64(1);

        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> generator.nextLong(0)),
                () -> assertThrows(IllegalArgumentException.class, () -> generator.nextLong(5, 5)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> generator.nextLong(Long.MIN_VALUE, Long.MAX_VALUE)));
    }

    @Test
    void forkedStreamsAreIndependentAndRepeatable() {
        SplitMix64 root = new SplitMix64(99);

        assertAll(
                () -> assertEquals(root.fork(1), root.fork(1)),
                () -> assertNotEquals(root.fork(1), root.fork(2)),
                () -> assertNotEquals(root.nextLong().next(), root.fork(0)),
                () -> assertNotEquals(new SplitMix64(100).fork(1), root.fork(1)));
    }
}
