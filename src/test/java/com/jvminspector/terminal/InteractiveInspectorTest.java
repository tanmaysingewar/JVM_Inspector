package com.jvminspector.terminal;

import org.jline.utils.NonBlocking;
import org.jline.utils.NonBlockingReader;
import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InteractiveInspectorTest {
    private int key(String input) throws Exception {
        try (var reader = NonBlocking.nonBlocking("test-keys", new StringReader(input))) {
            return InteractiveInspector.readKey(reader);
        }
    }

    @Test
    void arrowsScrollInsteadOfTriggeringBack() throws Exception {
        assertEquals('k', key("\u001b[A"));
        assertEquals('j', key("\u001b[B"));
        assertEquals('k', key("\u001bOA"));
        assertEquals('j', key("\u001bOB"));
        assertEquals(27, key("\u001b"));
        assertEquals(NonBlockingReader.READ_EXPIRED, key("\u001b[C"));
        assertEquals('q', key("q"));
    }
}
