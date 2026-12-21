package raftkv.common;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

/**
 * An immutable sequence of bytes that compares by content.
 *
 * <p>A raw {@code byte[]} inside a record compares by reference, so two equal commands would look different.
 * This class copies on the way in and on the way out, so no caller can change it after the fact.
 *
 * <p>{@link #toString()} shows only the size. Keys and values must never end up in logs.
 */
public final class Bytes implements Comparable<Bytes> {

    public static final Bytes EMPTY = new Bytes(new byte[0]);

    private final byte[] data;

    private Bytes(byte[] data) {
        this.data = data;
    }

    /** Copies the given bytes. */
    public static Bytes of(byte... bytes) {
        Objects.requireNonNull(bytes, "bytes");
        return bytes.length == 0 ? EMPTY : new Bytes(bytes.clone());
    }

    /** Copies {@code length} bytes of {@code bytes}, starting at {@code offset}. */
    public static Bytes copyOf(byte[] bytes, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, bytes.length);
        return length == 0 ? EMPTY : new Bytes(Arrays.copyOfRange(bytes, offset, offset + length));
    }

    /** Encodes the text as UTF-8. Handy for tests and readable keys. */
    public static Bytes utf8(String text) {
        return new Bytes(text.getBytes(StandardCharsets.UTF_8));
    }

    public int size() {
        return data.length;
    }

    public boolean isEmpty() {
        return data.length == 0;
    }

    public byte byteAt(int index) {
        return data[Objects.checkIndex(index, data.length)];
    }

    /** Returns a fresh copy, so changing it does not change this value. */
    public byte[] toByteArray() {
        return data.clone();
    }

    public String toUtf8() {
        return new String(data, StandardCharsets.UTF_8);
    }

    /** Orders by unsigned bytes, the same order a sorted key space would use. */
    @Override
    public int compareTo(Bytes other) {
        return Arrays.compareUnsigned(data, other.data);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Bytes bytes && Arrays.equals(data, bytes.data);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(data);
    }

    @Override
    public String toString() {
        return "Bytes[size=" + data.length + "]";
    }
}
