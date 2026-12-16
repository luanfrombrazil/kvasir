package io.github.luanfrombrazil.secondbrain.deck;

import io.github.luanfrombrazil.secondbrain.vault.YamlFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
    public static void write(Deck deck, Path file, Path vaultRoot) throws IOException {
        Map<String, Object> data = deck.toData(VERSION);
        data.remove("track");
        data.remove("placements");
        data.remove("cards");
        Map<String, Object> pictures = new LinkedHashMap<>();
        for (String path : pictures(deck)) {
            Path picture = vaultRoot.resolve(path);
            if (Files.isRegularFile(picture)) {
                pictures.put(path, Base64.getEncoder().encodeToString(Files.readAllBytes(picture)));
            }
        }
        if (!pictures.isEmpty()) {
            data.put("pictures", pictures);
        }
        YamlFiles.write(file, data);
    }

    /** Reads a deck into the track: new ids, the progress kept, the pictures put back in the vault. */
    public static Deck read(Path file, Path vaultRoot, String track) throws IOException {
        Map<String, Object> data = YamlFiles.read(file);
        if (data == null || !(data.get("flashcards") instanceof List<?>) && data.get("name") == null) {
            throw new IOException("Não é um baralho: " + file.getFileName());
        }
        Deck read = Deck.fromData(data);
        Deck deck = new Deck(track, read.name().isBlank() ? name(file) : read.name());
        deck.setColor(read.color());
        read.flashcards().forEach(f -> deck.flashcards().add(f.copy(false)));
        if (data.get("pictures") instanceof Map<?, ?> pictures) {
            Path root = vaultRoot.toAbsolutePath().normalize();
            for (Map.Entry<?, ?> entry : pictures.entrySet()) {
                Path picture = root.resolve(String.valueOf(entry.getKey())).normalize();
                if (!picture.startsWith(root) || Files.exists(picture)) {
                    continue;
                }
                Files.createDirectories(picture.getParent());
                Files.write(picture, Base64.getDecoder().decode(String.valueOf(entry.getValue())));
            }
        }
        return deck;
    }

    private static String name(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(EXTENSION) ? name.substring(0, name.length() - EXTENSION.length()) : name;
    }

    private static Set<String> pictures(Deck deck) {
        Set<String> paths = new LinkedHashSet<>();
        for (Flashcard flashcard : deck.flashcards()) {
            List<String> all = new ArrayList<>(flashcard.frontImages());
            all.addAll(flashcard.backImages());
            if (flashcard.image() != null) {
                all.add(flashcard.image());
            }
            paths.addAll(all);
        }
        return paths;
    }
}
