package org.example.library;

public interface ScoreStorage {
    String put(byte[] contents);
    byte[] read(String key);
    void delete(String key);
}
