package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.vault.YamlFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** A .baralho from someone else puts only its pictures in the deck's folder, and nothing else anywhere (N-3). */
class DeckExportTest {

    @TempDir
    Path temp;

    @Test
    void onlyPicturesComeInAndOnlyToTheDecksFolder() throws Exception {
        Path vault = temp.resolve("vault");
        Files.createDirectories(vault);
        String bytes = Base64.getEncoder().encodeToString(new byte[]{1, 2, 3});
        Map<String, Object> pictures = new LinkedHashMap<>();
        pictures.put(".git/hooks/post-commit", bytes);
        pictures.put("../../fora.png", bytes);
        pictures.put("roteiro.sh", bytes);
        pictures.put("grafico.png", bytes);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", "De outra pessoa");
        data.put("flashcards", List.of(Map.of("id", "f", "front", "?", "frontImages", List.of("grafico.png", "C:foto.png"))));
        data.put("pictures", pictures);
        Path file = temp.resolve("outro.baralho");
        YamlFiles.write(file, data);

        DeckPictures kept = new DeckPictures(vault, null);
        Deck deck = DeckExport.read(file, kept, null);
        try (Stream<Path> all = Files.walk(temp)) {
            List<String> made = all.filter(Files::isRegularFile).map(p -> temp.relativize(p).toString().replace('\\', '/'))
                    .filter(p -> !p.equals("outro.baralho")).sorted().toList();
            assertEquals(List.of("vault/.kvasir/flashcards/grafico.png"), made, "a file that is not a picture of the deck came in");
        }
        assertFalse(Files.exists(vault.resolve(".git")));
        assertEquals(3, Files.size(kept.file(deck, "grafico.png")));
        assertEquals(List.of("grafico.png", "foto.png"), deck.flashcards().getFirst().frontImages(),
                "a name points out of the deck's folder");
    }
}
