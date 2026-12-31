package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import io.github.luanfrombrazil.kvasir.vault.YamlFiles;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The decks of a vault (2.4, D-115): one file each, with its flashcards and their schedules, in
 * the .properties/decks of its track's folder, so it travels with the track; a deck of no track
 * stays in .kvasir/decks. The notes never hold a flashcard (D-28).
 */
public final class DeckStore {

    private static final int VERSION = 2;
    private static final String DECKS = "decks";

    private final Path root;
    private final DeckPictures pictures;
    /** Where each deck's file is, so that a deck moved to another track leaves no copy. */
    private final Map<String, Path> files = new HashMap<>();

    public DeckStore(Path vaultRoot) {
        this(vaultRoot, null);
    }

    /** @param library the Biblioteca outside the vault, where pictures were kept before, or null */
    public DeckStore(Path vaultRoot, Path library) {
        this.root = vaultRoot;
        this.pictures = new DeckPictures(vaultRoot, library);
    }

    /** The pictures of the flashcards, beside the decks of each track. */
    public DeckPictures pictures() {
        return pictures;
    }

    /**
     * Every deck, by name. A file that cannot be read is left out. A deck from before version 2,
     * in .kvasir/decks, goes to its track's folder here, and the pictures of a deck from before
     * they went by name come beside it ({@link DeckPictures#settle}).
     */
    public List<Deck> load() throws IOException {
        List<Deck> decks = new ArrayList<>();
        files.clear();
        Path legacy = folder(null);
        for (Path folder : Vault.dataFolders(root)) {
            Path directory = folder.resolve(DECKS);
            if (!Files.isDirectory(directory)) {
                continue;
            }
            List<Path> found = new ArrayList<>();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*.yaml")) {
                stream.forEach(found::add);
            }
            {
                for (Path file : found.stream().sorted().toList()) {
                    try {
                        Map<String, Object> data = YamlFiles.read(file);
                        if (data.isEmpty()) {
                            // Empty, as a sync half done leaves it: no deck, and nothing is written over it.
                            Log.warn("Baralho vazio não lido: " + file);
                            continue;
                        }
                        Deck deck = Deck.fromData(data);
                        if (files.containsKey(deck.id())) {
                            continue;
                        }
                        decks.add(deck);
                        files.put(deck.id(), file);
                        boolean elsewhere = directory.equals(legacy) && deck.track() != null
                                && !folder(deck.track()).equals(legacy);
                        if (pictures.settle(deck) || elsewhere) {
                            save(deck);
                        }
                    } catch (IOException | RuntimeException e) {
                        // A broken file does not hide the other decks.
                        Log.error("Deck not read: " + file, e);
                    }
                }
            }
        }
        decks.sort(Comparator.comparing(Deck::name, String.CASE_INSENSITIVE_ORDER));
        return decks;
    }

    public void save(Deck deck) throws IOException {
        Path file = folder(deck.track()).resolve(deck.id() + ".yaml");
        Path known = files.get(deck.id());
        if (known != null && deck.track() != null && file.startsWith(folder(null)) && Files.isRegularFile(known)) {
            // Its track cannot be read now (a git done outside left its marks): the deck stays where it is.
            // A track folder that is gone is not made again: the deck goes to .kvasir, where it is seen.
            file = known;
        }
        YamlFiles.write(file, deck.toData(VERSION));
        Path before = files.put(deck.id(), file);
        if (before != null && !before.equals(file)) {
            Files.deleteIfExists(before);
        }
    }

    public void delete(Deck deck) throws IOException {
        Path file = files.remove(deck.id());
        Files.deleteIfExists(file != null ? file : folder(deck.track()).resolve(deck.id() + ".yaml"));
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

    private Path folder(String trackId) {
        return Vault.dataFolder(root, trackId).resolve(DECKS);
    }
}
