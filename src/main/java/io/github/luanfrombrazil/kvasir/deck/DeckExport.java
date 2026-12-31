package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.vault.YamlFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Exportar and Importar (5.11): one .baralho file, YAML, with the deck, its flashcards with their
 * progress, and the pictures inside it, so it opens in another vault.
 */
public final class DeckExport {

    public static final String EXTENSION = ".baralho";
    private static final int VERSION = 1;

    private DeckExport() {
    }

    /** Writes the deck to the file: the graphs and the cards it links to stay behind. */
    public static void write(Deck deck, Path file, DeckPictures kept) throws IOException {
        Map<String, Object> data = deck.toData(VERSION);
        data.remove("track");
        data.remove("placements");
        data.remove("cards");
        Map<String, Object> pictures = new LinkedHashMap<>();
        for (String name : DeckPictures.of(deck.flashcards())) {
            Path picture = kept.file(deck, name);
            if (picture != null) {
                pictures.put(name, Base64.getEncoder().encodeToString(Files.readAllBytes(picture)));
            }
        }
        if (!pictures.isEmpty()) {
            data.put("pictures", pictures);
        }
        YamlFiles.write(file, data);
    }

    /**
     * Reads a deck into the track: new ids, the progress kept, the pictures in the track's folder
     * for them. A file from before the pictures went by name keeps them by their path in the vault
     * they came from: only the name is kept of it.
     */
    public static Deck read(Path file, DeckPictures kept, String track) throws IOException {
        Map<String, Object> data = YamlFiles.read(file);
        if (data == null || !(data.get("flashcards") instanceof List<?>) && data.get("name") == null) {
            throw new IOException("Não é um baralho: " + file.getFileName());
        }
        Deck read = Deck.fromData(data);
        Deck deck = new Deck(track, read.name().isBlank() ? name(file) : read.name());
        deck.setColor(read.color());
        for (Flashcard flashcard : read.flashcards()) {
            Flashcard copy = flashcard.copy(false);
            DeckPictures.rename(copy, DeckPictures::name);
            deck.flashcards().add(copy);
        }
        if (data.get("pictures") instanceof Map<?, ?> pictures) {
            // Only the pictures its flashcards show, and only in the deck's folder: nothing else of the file is written.
            Set<String> shown = DeckPictures.of(deck.flashcards());
            Path folder = kept.folder(track).toAbsolutePath().normalize();
            for (Map.Entry<?, ?> entry : pictures.entrySet()) {
                String name = DeckPictures.name(String.valueOf(entry.getKey()));
                if (!shown.contains(name) || !DeckPictures.isPicture(name)) {
                    continue;
                }
                try {
                    Path picture = folder.resolve(name).normalize();
                    if (!folder.equals(picture.getParent()) || Files.exists(picture)) {
                        continue;
                    }
                    Files.createDirectories(folder);
                    Files.write(picture, Base64.getDecoder().decode(String.valueOf(entry.getValue())));
                } catch (InvalidPathException e) {
                    Log.error("Picture name not valid here: " + entry.getKey(), e);
                }
            }
        }
        return deck;
    }

    private static String name(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(EXTENSION) ? name.substring(0, name.length() - EXTENSION.length()) : name;
    }

}
