package io.github.luanfrombrazil.kvasir.vault;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.DeckStore;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each track keeps its data in .properties in its own folder, so the folder can travel. */
class TrackFolderTest {

    @TempDir
    Path root;

    @TempDir
    Path away;

    @Test
    void theTrackAndItsCardsLiveInTheTracksFolder() throws Exception {
        String cardId;
        String innerId;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Limites");
            Card inner = vault.createCard(track, card, "Definição");
            cardId = card.id();
            innerId = inner.id();
            Path properties = root.resolve(track.folder()).resolve(Vault.PROPERTIES);
            assertTrue(Files.exists(properties.resolve("track.yaml")));
            String yaml = Files.readString(properties.resolve("cards/" + inner.id() + ".yaml"));
            assertTrue(yaml.contains("note: limites/definicao.tex"), yaml);
            assertFalse(Files.exists(root.resolve(".kvasir/tracks")));
            assertFalse(Files.exists(root.resolve(".kvasir/cards")));
            assertEquals(properties.resolve("track.bib"), vault.bibFile(track));
        }
        try (Vault vault = Vault.open(root)) {
            Track track = vault.tracks().getFirst();
            Card card = track.cards().getFirst();
            assertEquals(cardId, card.id());
            assertEquals(innerId, card.innerCards().getFirst().id());
            assertEquals("calculo/limites/definicao.tex", card.innerCards().getFirst().notePath());
        }
    }

    @Test
    void aCardMovedToAnotherTrackLeavesNoCopy() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track a = vault.createTrack("A");
            Track b = vault.createTrack("B");
            Card card = vault.createCard(a, null, "Solto");
            vault.moveCard(a, null, card, b, null);
            assertFalse(Files.exists(root.resolve("a/.properties/cards/" + card.id() + ".yaml")));
            assertTrue(Files.exists(root.resolve("b/.properties/cards/" + card.id() + ".yaml")));
        }
        try (Vault vault = Vault.open(root)) {
            assertEquals(0, vault.tracks().get(0).cards().size());
            assertEquals(1, vault.tracks().get(1).cards().size());
        }
    }

    @Test
    void aVaultFromBeforeMovesToTheTracksFoldersAndKeepsACopy() throws Exception {
        Path app = Files.createDirectories(root.resolve(".kvasir"));
        Files.createDirectories(root.resolve("matematica/algebra"));
        Files.writeString(root.resolve("matematica/algebra.tex"), "a");
        Files.writeString(root.resolve("matematica/algebra/vetores.tex"), "v");
        YamlFiles.write(app.resolve("tracks/t1.yaml"), Map.of("version", 1, "id", "t1", "name", "Matemática",
                "color", "#4f8fea", "folder", "matematica", "preamble", "\\documentclass{article}\n",
                "states", List.of(Map.of("id", "done", "name", "Concluído", "color", "#3a8f5c", "category", "DONE"))));
        Files.writeString(app.resolve("tracks/t1.bib"), "@book{x}");
        YamlFiles.write(app.resolve("cards/c1.yaml"), Map.of("version", 1, "id", "c1", "track", "t1",
                "title", "Álgebra", "note", "matematica/algebra.tex",
                "properties", List.of(Map.of("kind", "state", "option", "done"))));
        YamlFiles.write(app.resolve("cards/c2.yaml"), Map.of("version", 1, "id", "c2", "track", "t1", "parent", "c1",
                "title", "Vetores", "note", "matematica/algebra/vetores.tex", "properties", List.of()));
        YamlFiles.write(app.resolve("cards/c3.yaml"), Map.of("version", 1, "id", "c3", "track", "inbox",
                "title", "Ideia", "note", "Caixa de entrada/ideia.tex", "properties", List.of()));
        Deck deck = new Deck("d1", "t1", "Fórmulas");
        YamlFiles.write(app.resolve("decks/d1.yaml"), Map.of("version", 1, "id", "d1", "track", "t1", "name", "Fórmulas"));
        try (Vault vault = Vault.open(root)) {
            Track track = vault.tracks().getFirst();
            assertEquals("matematica", track.folder());
            Card algebra = track.cards().getFirst();
            assertEquals("matematica/algebra/vetores.tex", algebra.innerCards().getFirst().notePath());
            assertTrue(algebra.property(StateProperty.class).isPresent());
            assertEquals(1, vault.inbox().cards().size(), "the inbox stays in .kvasir");
            List<Deck> decks = new DeckStore(root).load();
            assertEquals(deck.id(), decks.getFirst().id());
        }
        Path properties = root.resolve("matematica/.properties");
        assertTrue(Files.exists(properties.resolve("track.yaml")));
        assertEquals("@book{x}", Files.readString(properties.resolve("track.bib")));
        assertTrue(Files.readString(properties.resolve("cards/c2.yaml")).contains("note: algebra/vetores.tex"));
        assertTrue(Files.exists(properties.resolve("decks/d1.yaml")));
        assertFalse(Files.exists(app.resolve("tracks/t1.yaml")));
        assertFalse(Files.exists(app.resolve("cards/c1.yaml")));
        assertFalse(Files.exists(app.resolve("decks/d1.yaml")));
        assertTrue(Files.exists(app.resolve("cards/c3.yaml")));
        assertTrue(Files.exists(app.resolve("migrated-v1/tracks/t1.yaml")));
        assertTrue(Files.exists(app.resolve("migrated-v1/cards/c2.yaml")));
        assertTrue(Files.exists(app.resolve("migrated-v1/decks/d1.yaml")));
        try (Vault vault = Vault.open(root)) {
            assertEquals(1, vault.tracks().size());
            assertEquals(1, vault.tracks().getFirst().cards().getFirst().innerCards().size());
        }
    }

    @Test
    void anExportedTrackComesBackInAnotherVault() throws Exception {
        Path zip = away.resolve("calculo.zip");
        String deckId;
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = vault.createCard(track, null, "Limites");
            vault.createCard(track, card, "Definição");
            DeckStore decks = new DeckStore(root);
            Deck deck = new Deck(track.id(), "Fórmulas");
            decks.save(deck);
            deckId = deck.id();
            Files.createDirectories(root.resolve(track.folder()).resolve(".git"));
            Files.writeString(root.resolve(track.folder()).resolve(".git/HEAD"), "ref");
            TrackPackage.export(root.resolve(track.folder()), zip);
            // The same track again in the same vault is refused.
            Path again = TrackPackage.unzip(zip, away);
            IllegalStateException none = null;
            assertThrows(java.io.IOException.class, () -> vault.importTrack(again));
            assertEquals(null, none);
        }
        Path other = Files.createDirectories(away.resolve("outro"));
        try (Vault vault = Vault.open(other)) {
            Files.createDirectories(other.resolve("calculo"));
            Path folder = TrackPackage.unzip(zip, away);
            assertFalse(Files.exists(folder.resolve(".git")), "git's folder does not go in the .zip");
            Track track = vault.importTrack(folder);
            assertEquals("Cálculo", track.name());
            assertEquals("calculo-2", track.folder(), "a free folder");
            Card card = track.cards().getFirst();
            assertEquals("calculo-2/limites/definicao.tex", card.innerCards().getFirst().notePath());
            assertTrue(Files.exists(vault.notePath(card.innerCards().getFirst())));
            assertEquals(deckId, new DeckStore(other).load().getFirst().id());
        }
        try (Vault vault = Vault.open(other)) {
            assertEquals("calculo-2", vault.tracks().getFirst().folder());
        }
    }

    @Test
    void theZipCarriesThePropertiesFolderAndLeavesGitOut() throws Exception {
        Path zip = away.resolve("fisica.zip");
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Física");
            vault.createCard(track, null, "Cinemática");
            Path folder = root.resolve(track.folder());
            Files.createDirectories(folder.resolve(".git"));
            Files.writeString(folder.resolve(".git/HEAD"), "ref");
            TrackPackage.export(folder, zip);
        }
        List<String> names = new java.util.ArrayList<>();
        try (var entries = new java.util.zip.ZipInputStream(Files.newInputStream(zip))) {
            for (var entry = entries.getNextEntry(); entry != null; entry = entries.getNextEntry()) {
                names.add(entry.getName());
            }
        }
        assertTrue(names.contains("fisica/.properties/track.yaml"), names.toString());
        assertTrue(names.stream().anyMatch(n -> n.startsWith("fisica/.properties/cards/") && n.endsWith(".yaml")), names.toString());
        assertTrue(names.stream().anyMatch(n -> n.endsWith(".tex") || n.endsWith(".md")), names.toString());
        assertFalse(names.stream().anyMatch(n -> n.contains("/.git/") || n.endsWith("/.git")), names.toString());
        assertFalse(names.stream().anyMatch(n -> n.contains(".kvasir")), "the library stays out");
    }

    @Test
    @org.junit.jupiter.api.Timeout(20)
    void aZipSavedInsideTheTrackLeavesItselfOut() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Física");
            vault.createCard(track, null, "Cinemática");
            Path folder = root.resolve(track.folder());
            Path zip = folder.resolve("fisica.zip");
            TrackPackage.export(folder, zip);
            TrackPackage.export(folder, zip);
            List<String> names = new java.util.ArrayList<>();
            try (var entries = new java.util.zip.ZipInputStream(Files.newInputStream(zip))) {
                for (var entry = entries.getNextEntry(); entry != null; entry = entries.getNextEntry()) {
                    names.add(entry.getName());
                }
            }
            assertTrue(names.contains("fisica/.properties/track.yaml"), names.toString());
            assertFalse(names.stream().anyMatch(n -> n.endsWith(".zip") || n.endsWith(".tmp")), names.toString());
        }
    }

    @Test
    void aFolderWithNoTrackIsRefused() throws Exception {
        Path zip = away.resolve("nada.zip");
        Path folder = Files.createDirectories(away.resolve("solta"));
        Files.writeString(folder.resolve("nota.tex"), "x");
        TrackPackage.export(folder, zip);
        assertThrows(java.io.IOException.class, () -> TrackPackage.unzip(zip, away));
    }
}
