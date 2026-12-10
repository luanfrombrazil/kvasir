package io.github.luanfrombrazil.secondbrain.deck;

import io.github.luanfrombrazil.secondbrain.vault.YamlFiles;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The decks of a vault (2.4, D-115): one file each, in .secondbrain/decks/&lt;id&gt;.yaml, with its
 * flashcards and their schedules. The notes never hold a flashcard (D-28).
 */
public final class DeckStore {

    private static final int VERSION = 1;

    private final Path folder;

    public DeckStore(Path vaultRoot) {
        this.folder = vaultRoot.resolve(".secondbrain").resolve("decks");
    }

    /** Every deck, by name. A file that cannot be read is left out. */
    public List<Deck> load() throws IOException {
        List<Deck> decks = new ArrayList<>();
        if (!Files.isDirectory(folder)) {
            return decks;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.yaml")) {
            for (Path file : files) {
                try {
                    Map<String, Object> data = YamlFiles.read(file);
                    if (data != null) {
                        decks.add(Deck.fromData(data));
                    }
                } catch (IOException | RuntimeException e) {
                    // A broken file does not hide the other decks.
                }
            }
        }
        decks.sort(Comparator.comparing(Deck::name, String.CASE_INSENSITIVE_ORDER));
        return decks;
    }

    public void save(Deck deck) throws IOException {
        YamlFiles.write(file(deck.id()), deck.toData(VERSION));
    }

    public void delete(Deck deck) throws IOException {
        Files.deleteIfExists(file(deck.id()));
    }

    /** A track was deleted: its decks go with it. */
    public void forgetTrack(List<Deck> decks, String trackId) throws IOException {
        for (Deck deck : List.copyOf(decks)) {
            if (trackId.equals(deck.track())) {
                delete(deck);
                decks.remove(deck);
            }
        }
    }

    private Path file(String id) {
        return folder.resolve(id + ".yaml");
    }
}
