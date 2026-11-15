package org.example.transpose;

import org.example.transposition.Transposition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TranspositionTest {
    protected int transposition;
    protected String startKey, endKey, progression;
    Transposition t = new Transposition();

    //test 1 - good
    @Test
    protected void transposeFromCtoE() {
        String actual = t.transpose("C", "E", "C Am F G");
        assertEquals("E C#m A B", actual);

    }

    @Test
    //test 2 - on edge
    protected void transposeFromFtoG() {
        String actual = t.transpose("F#", "G", "F# D#m B C#");
        assertEquals("G Em C D", actual);

    }

    @Test
    //test 3 - with an error
    protected void transposeWithError() {
        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class,
                () -> t.transpose("F#", "G", "F# BS B C#")
        );

        assertTrue(error.getMessage().contains("BS"));

    }

    // test 4 - additional
    @Test
    protected void transposeWithFlat() {
        assertEquals("D", t.transpose("C", "E", "B♭"));
        assertEquals("Dm", t.transpose("C", "E", "B♭m"));
    }

    // test 5 - shortest interval
    @Test
    void choosesShortestDownwardInterval() {
        assertEquals(-3, t.transpositionIndex("C", "A").intValue());
        assertEquals("A F#m D E", t.transpose("C", "A", "C Am F G"));
    }

    // test 6 -  between minus and plus chooses plus
    @Test
    void choosesPositiveSixSemitones() {
        assertEquals(6, t.transpositionIndex("C", "F#").intValue());
        assertEquals("F# D#m B C#",
                t.transpose("C", "F#", "C Am F G"));
    }

    //test 7 - doesnt allow to transpose from Major to Minor
    @Test
    void rejectsChangingMajorToMinor() {
        assertThrows(
                IllegalArgumentException.class,
                () -> t.transpose("C", "Am", "C Am F G")
        );
    }
}
