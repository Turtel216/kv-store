package raftkv.gradle.rules;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Random;

/** Small compiled classes for the scanner to read. */
final class Fixtures {

    private Fixtures() {}

    static byte[] bytesOf(Class<?> type) {
        String resource = "/" + type.getName().replace('.', '/') + ".class";
        try (InputStream in = type.getResourceAsStream(resource)) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static final class TypeOnlyInGenericField {
        List<Random> randoms = List.of();
    }

    static final class TypeOnlyInArrayField {
        File[] files = new File[0];
    }

    static final class StaticCall {
        long now() {
            return System.nanoTime();
        }
    }

    static final class SynchronizedMethod {
        synchronized void run() {}
    }

    static final class SynchronizedBlock {
        private final Object lock = new Object();

        int run() {
            synchronized (lock) {
                return 1;
            }
        }
    }

    static final class Plain {
        int add(int a, int b) {
            return a + b;
        }
    }
}
