package raftkv.common;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class BytesTest {

    @Test
    void equalContentMeansEqualValues() {
        Bytes first = Bytes.of((byte) 1, (byte) 2, (byte) 3);
        Bytes second = Bytes.of(new byte[] {1, 2, 3});

        assertAll(
                () -> assertEquals(first, second),
                () -> assertEquals(first.hashCode(), second.hashCode()),
                () -> assertNotEquals(first, Bytes.of((byte) 1, (byte) 2)));
    }

    @Test
    void recordsHoldingBytesCompareByContent() {
        record Command(Bytes key) {}

        assertEquals(new Command(Bytes.utf8("key")), new Command(Bytes.utf8("key")));
    }

    @Test
    void changingTheInputArrayDoesNotChangeTheValue() {
        byte[] input = {1, 2, 3};
        Bytes bytes = Bytes.of(input);

        input[0] = 9;

        assertEquals(1, bytes.byteAt(0));
    }

    @Test
    void changingTheOutputArrayDoesNotChangeTheValue() {
        Bytes bytes = Bytes.of((byte) 1, (byte) 2);

        bytes.toByteArray()[0] = 9;

        assertArrayEquals(new byte[] {1, 2}, bytes.toByteArray());
    }

    @Test
    void copyOfTakesTheRequestedRange() {
        byte[] input = {1, 2, 3, 4};

        assertAll(
                () -> assertEquals(Bytes.of((byte) 2, (byte) 3), Bytes.copyOf(input, 1, 2)),
                () -> assertSame(Bytes.EMPTY, Bytes.copyOf(input, 4, 0)),
                () -> assertThrows(IndexOutOfBoundsException.class, () -> Bytes.copyOf(input, 3, 2)));
    }

    @Test
    void emptyInputGivesTheSharedEmptyValue() {
        assertAll(
                () -> assertSame(Bytes.EMPTY, Bytes.of()),
                () -> assertTrue(Bytes.EMPTY.isEmpty()),
                () -> assertEquals(0, Bytes.EMPTY.size()));
    }

    @Test
    void utf8RoundTrips() {
        Bytes bytes = Bytes.utf8("schlüssel");

        assertAll(
                () -> assertEquals("schlüssel", bytes.toUtf8()),
                () -> assertEquals(10, bytes.size()));
    }

    @Test
    void ordersByUnsignedBytesThenLength() {
        List<Bytes> sorted = Stream.of(
                        Bytes.of((byte) 0xFF),
                        Bytes.of((byte) 1, (byte) 0),
                        Bytes.of((byte) 1),
                        Bytes.EMPTY)
                .sorted()
                .toList();

        assertEquals(
                List.of(Bytes.EMPTY, Bytes.of((byte) 1), Bytes.of((byte) 1, (byte) 0), Bytes.of((byte) 0xFF)),
                sorted);
    }

    @Test
    void toStringHidesTheContent() {
        String text = Bytes.utf8("secret").toString();

        assertAll(
                () -> assertEquals("Bytes[size=6]", text),
                () -> assertFalse(text.contains("secret")));
    }

    @Test
    void byteAtChecksTheIndex() {
        assertThrows(IndexOutOfBoundsException.class, () -> Bytes.of((byte) 1).byteAt(1));
    }
}
