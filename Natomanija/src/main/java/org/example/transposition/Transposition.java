package org.example.transposition;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class Transposition {
    protected Map<Integer, String> mainNotes;
    private void initialize() {
        mainNotes =
                Map.ofEntries(Map.entry(0, "C"), Map.entry(1, "C#"),
                        Map.entry(2, "D"), Map.entry(3, "D#"),
                        Map.entry(4, "E"), Map.entry(5, "F"),
                        Map.entry(6, "F#"), Map.entry(7, "G"),
                        Map.entry(8, "G#"), Map.entry(9, "A"),
                        Map.entry(10, "A#"), Map.entry(11, "B"));
    }

    public Transposition() {
        initialize();
        
    }

    // Tonacija turi vieną pagrindinę natą ir neprivalomą m; ji nėra akordų seka.
    public String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Tonacija turi būti pateikta.");
        }
        String trimmed = key.trim();
        return mainNotes.get(findNoteIndex(trimmed)) + (trimmed.endsWith("m") ? "m" : "");
    }

    public String transpose(String startKey, String endKey, String progression) {
        if (startKey == null || endKey == null || progression == null || progression.isBlank()) {
            throw new IllegalArgumentException("Tonacijos ir akordų seka turi būti pateiktos.");
        }

        startKey = startKey.trim();
        endKey = endKey.trim();

        if (startKey.endsWith("m") != endKey.endsWith("m")) {
            throw new IllegalArgumentException("Mažorinės ir minorinės tonacijos tarpusavyje netransponuojamos.");
        }

        int transposition = transpositionIndex(startKey, endKey);

        return transposeByStep(progression, transposition);

    }

    private int findNoteIndex(String chord) {
        if (chord.length() == 1) chord = chord.toUpperCase(Locale.ROOT);
        if (!chord.matches("[A-G][#b♭]?m?")) {
            throw new IllegalArgumentException("Neatpažintas akordas arba tonacija: " + chord);
        }

        String root = chord.endsWith("m") ? chord.substring(0, chord.length() - 1) : chord;
        root = switch (root) {
            case "Db", "D♭" -> "C#";
            case "Eb", "E♭" -> "D#";
            case "Gb", "G♭" -> "F#";
            case "Ab", "A♭" -> "G#";
            case "Bb", "B♭" -> "A#";
            default -> root;
        };

        for (Map.Entry<Integer, String> entry : mainNotes.entrySet()) {
            if (entry.getValue().equals(root)) {
                return entry.getKey();
            }
        }

        throw new IllegalArgumentException("Neatpažinta pagrindinė nata: " + root);
    }

    public String transposeByStep(String progression, int transposition) {
        if (progression == null || progression.isBlank()) {
            throw new IllegalArgumentException("Akordu seka turi būti pateikta.");
        }

        List<String[]> chords = new ArrayList<>();
        for (String chord : progression.trim().split("\\s+")) {
            chords.add(parseChord(chord));
        }

        StringBuilder result = new StringBuilder();
        for (String[] chord : chords) {
            if (!result.isEmpty()) {
                result.append(" ");
            }
            result.append(transposeNote(chord[0], transposition));
            if (chord.length == 2) {
                result.append("/").append(transposeNote(chord[1], transposition));
            }
        }

        return result.toString();
    }

    // Kokybes atributui – palaikomumas C/G formatas
    private String[] parseChord(String chord) {
        String[] parts = chord.split("/", -1);
        if (parts.length > 2 || (parts.length == 2 && parts[1].endsWith("m"))) {
            throw new IllegalArgumentException("Neatpažintas akordas: " + chord);
        }
        try {
            for (String part : parts) findNoteIndex(part);
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Neatpažintas akordas: " + chord);
        }
        return parts;
    }

    private String transposeNote(String note, int transposition) {
        int resultInd = Math.floorMod(findNoteIndex(note) + Math.floorMod(transposition, 12), 12);
        return mainNotes.get(resultInd) + (note.endsWith("m") ? "m" : "");
    }

    public Integer transpositionIndex(String startKey, String endKey) {
        int startInd = findNoteIndex(startKey);
        int endInd = findNoteIndex(endKey);

        int transposition = Math.floorMod(endInd - startInd, 12);
        if (transposition > 6) {
            transposition -= 12;
        }
        return transposition;
    }
}
