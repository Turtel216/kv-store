package raftkv.gradle.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static raftkv.gradle.rules.Fixtures.bytesOf;

import org.junit.jupiter.api.Test;

class ClassScannerTest {

    @Test
    void reportsTheScannedClassByBinaryName() {
        var scanned = ClassScanner.scan(bytesOf(Fixtures.Plain.class));

        assertEquals(Fixtures.Plain.class.getName(), scanned.name());
    }

    @Test
    void findsTypeThatAppearsOnlyInGenericSignature() {
        var scanned = ClassScanner.scan(bytesOf(Fixtures.TypeOnlyInGenericField.class));

        assertTrue(scanned.references().contains(new Reference.Type("java.util.Random")));
    }

    @Test
    void findsTypeThatAppearsOnlyAsArrayElement() {
        var scanned = ClassScanner.scan(bytesOf(Fixtures.TypeOnlyInArrayField.class));

        assertTrue(scanned.references().contains(new Reference.Type("java.io.File")));
    }

    @Test
    void findsStaticCallThatNeedsNoImport() {
        var scanned = ClassScanner.scan(bytesOf(Fixtures.StaticCall.class));

        assertTrue(scanned.references().contains(new Reference.Member("java.lang.System", "nanoTime")));
    }

    @Test
    void findsSynchronizedMethod() {
        var scanned = ClassScanner.scan(bytesOf(Fixtures.SynchronizedMethod.class));

        assertTrue(scanned.references().contains(new Reference.Monitor()));
    }

    @Test
    void findsSynchronizedBlock() {
        var scanned = ClassScanner.scan(bytesOf(Fixtures.SynchronizedBlock.class));

        assertTrue(scanned.references().contains(new Reference.Monitor()));
    }

    @Test
    void plainClassHasNoMonitor() {
        var scanned = ClassScanner.scan(bytesOf(Fixtures.Plain.class));

        assertFalse(scanned.references().contains(new Reference.Monitor()));
    }
}
