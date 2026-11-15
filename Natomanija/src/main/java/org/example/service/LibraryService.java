package org.example.service;

import org.example.library.Song;
import org.example.library.SongRepository;
import org.example.transposition.Transposition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class LibraryService {
    private final SongRepository songRepository;
    public LibraryService(SongRepository songRepository) {
        this.songRepository = songRepository;
    }
    private final Transposition transposition = new Transposition();

    public List<Song> getSongs(Long userId) {
        return songRepository.findAllByUserId(userId);
    }

    public Song getSong(Long songId, Long userId) {
        return songRepository.findByIdAndUserId(songId, userId).orElseThrow(() ->
                new NoSuchElementException("Kūrinys nerastas:("));
    }

    @Transactional
    public Song renameSong(Long songId, Long userId, String title) {
        Song song = getSong(songId, userId);
        song.setTitle(validateTitle(title));
        return songRepository.save(song);
    }

    @Transactional
    public Song addSong(Long userId, String title, String artist, String originalKey, String progression) {
        String validTitle = validateTitle(title);
        String validArtist = artist == null ? "" : artist.trim();

        if (validArtist.length() > 255) {
            throw new IllegalArgumentException(
                    "Autoriaus pavadinimas negali viršyti 255 simbolių."
            );
        }
        String validProgression = transposition.transpose(
                originalKey, originalKey, progression
        );
        if (validProgression.length() > 255) {
            throw new IllegalArgumentException(
                    "Akordų seka negali viršyti 255 simbolių."
            );
        }
        Song song = new Song(userId, validTitle, validArtist, originalKey.trim(), validProgression, null);
        return songRepository.save(song);
    }


    private String validateTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException(
                    "Kūrinio pavadinimas turi būti pateiktas."
            );
        }

        String trimmed = title.trim();

        if (trimmed.length() > 255) {
            throw new IllegalArgumentException(
                    "Kūrinio pavadinimas negali viršyti 255 simbolių."
            );
        }

        return trimmed;
    }
}
