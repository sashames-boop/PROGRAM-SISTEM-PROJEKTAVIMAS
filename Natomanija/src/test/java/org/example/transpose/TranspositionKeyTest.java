package org.example.transpose;

import org.example.transposition.Transposition;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class TranspositionKeyTest {
    private final Transposition transposition = new Transposition();

    @Test
    void normalizesSingleKeysAndPreservesMajorOrMinor() {
        assertEquals("C", transposition.normalizeKey(" c "));
        assertEquals("C#", transposition.normalizeKey("Db"));
        assertEquals("A#m", transposition.normalizeKey(" B♭m "));
        assertEquals("Am", transposition.normalizeKey("Am"));
    }

    @Test
    void rejectsChordSequencesAndSlashChordsAsKeys() {
        for (String invalid : Arrays.asList(null, "", " \t ", "C G", "C/G", "Am/E", "C7", "H")) {
            assertThrows(IllegalArgumentException.class, () -> transposition.normalizeKey(invalid));
        }
    }

    @Test
    void transpositionEndpointsStillRequireSingleKeys() {
        assertThrows(IllegalArgumentException.class, () -> transposition.transpose("C/G", "D", "C G"));
        assertThrows(IllegalArgumentException.class, () -> transposition.transpose("C", "D/A", "C G"));
        assertThrows(IllegalArgumentException.class, () -> transposition.transpositionIndex("C/G", "D"));
    }
}
