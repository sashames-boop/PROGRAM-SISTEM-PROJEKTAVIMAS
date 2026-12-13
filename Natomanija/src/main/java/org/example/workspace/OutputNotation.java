package org.example.workspace;

public enum OutputNotation {
    SHARPS, FLATS; //# or b

    // Įvestis – Transposition jau patikrintas ir diezais suformuotas tekstas.
    public String format(String canonicalText) {
        if (this == SHARPS) return canonicalText;
        return canonicalText.replace("C#", "Db")
                .replace("D#", "Eb")
                .replace("F#", "Gb")
                .replace("G#", "Ab")
                .replace("A#", "Bb");
    }
}
