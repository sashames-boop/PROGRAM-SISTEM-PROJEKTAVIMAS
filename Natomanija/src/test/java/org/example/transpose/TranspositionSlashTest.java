package org.example.transpose;

import org.example.transposition.Transposition;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

// Kokybės atributo (palaikomumo) bandymas: naujas formatas ir esamų taisyklių išlaikymas.
class TranspositionSlashTest {
    private final Transposition transposition = new Transposition();

    @Test
    void transposesMajorChordAndBassFromCToD() {
        assertEquals("D/A", transposition.transpose("C", "D", "C/G"));
    }

    @Test
    void transposesMinorChordsAndMixedProgression() {
        assertEquals("D/A Bm/F# G/D A/E",
                transposition.transpose("C", "D", "C/G Am/E F/C G/D"));
    }

    @Test
    void movesBothPartsDownUsingShortestInterval() {
        assertEquals("A/E F#m/C#", transposition.transpose("C", "A", "C/G Am/E"));
    }

    @Test
    void wrapsChordAndBassAcrossTheEndOfTheScale() {
        assertEquals("C/G C/C", transposition.transposeByStep("B/F# B/B", 1));
    }

    @Test
    void acceptsFlatSymbolsInBothPartsAndReturnsCanonicalSharps() {
        assertEquals("C#/G# A#m/F", transposition.transposeByStep("Db/Ab B♭m/F", 0));
    }

    @Test
    void preservesBothPartsForZeroAndWholeOctaves() {
        for (int steps : new int[]{0, 12, -12}) {
            assertEquals("Cm/G F#/C#", transposition.transposeByStep("Cm/G F#/C#", steps));
        }
    }

    @Test
    void rejectsMalformedChordsAndReportsTheWholeInvalidToken() {
        for (String invalid : new String[]{"C/Gm", "C/", "/G", "C//G", "C/G/E", "C/H", "H/G", "C7/G", "C/G7"}) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> transposition.transposeByStep("C/G " + invalid + " Am", 2));
            assertTrue(error.getMessage().contains(invalid), invalid);
        }
    }

    @Test
    void acceptsWhitespaceAndOrdinaryChordsAlongsideSlashChords() {
        assertEquals("D/A Bm/F# G A/E",
                transposition.transposeByStep(" \tC/G\nAm/E F \t G/D ", 2));
    }

    @Test
    void stillRejectsMissingProgressions() {
        for (String invalid : Arrays.asList(null, "", " \t\n ")) {
            assertThrows(IllegalArgumentException.class, () -> transposition.transposeByStep(invalid, 2));
        }
    }

    @Test
    void keepsTheOriginalMajorAndMinorKeyRules() {
        assertThrows(IllegalArgumentException.class, () -> transposition.transpose("C", "Am", "C/G"));
        assertEquals("Bm/F# Em/B F#/C#",
                transposition.transpose("Am", "Bm", "Am/E Dm/A E/B"));
    }
}
