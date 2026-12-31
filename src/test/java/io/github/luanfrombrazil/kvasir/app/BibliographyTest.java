package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.bibliography.BibFile;
import io.github.luanfrombrazil.kvasir.bibliography.Reference;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work;
import io.github.luanfrombrazil.kvasir.property.Properties;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BibliographyTest {

    @TempDir
    Path root;

    private static final Work STEWART = new Work("Calculo/stewart.pdf", "Cálculo, vol. 1", "James Stewart", false);
    private static final Work STRANG = new Work("Calculo/strang.pdf", "Álgebra Linear", null, false);

    @Test
    void theWorksSurviveTheCardFile() {
        BibliographyProperty bibliography = new BibliographyProperty();
        bibliography.works().add(STEWART.withMain(true));
        bibliography.works().add(STRANG);
        var read = (BibliographyProperty) Properties.fromData(bibliography.kind(), bibliography.toData()).orElseThrow();
        assertEquals(bibliography.works(), read.works());
    }

    @Test
    void theCardGainsBibliografiaWithItsFirstWorkAndLosesItWithTheLast() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card card = editor.createCard("Derivadas", null);
            assertTrue(card.property(BibliographyProperty.class).isEmpty());
            editor.add(card, PropertyKind.BIBLIOGRAPHY, p -> p.add(STEWART));
            editor.add(card, PropertyKind.BIBLIOGRAPHY, p -> p.add(STRANG));
            editor.add(card, PropertyKind.BIBLIOGRAPHY, p -> p.add(STEWART));
            assertEquals(List.of(STEWART, STRANG), card.property(BibliographyProperty.class).orElseThrow().works());
            editor.change(card, PropertyKind.BIBLIOGRAPHY, p -> p.works().set(0, p.works().get(0).withMain(true)));
            assertTrue(card.property(BibliographyProperty.class).orElseThrow().works().getFirst().main());
            editor.change(card, PropertyKind.BIBLIOGRAPHY, p -> p.works().remove((int) 1));
            editor.change(card, PropertyKind.BIBLIOGRAPHY, p -> p.works().remove((int) 0));
            assertTrue(card.property(BibliographyProperty.class).isEmpty());
            editor.undo();
            assertEquals(List.of(STEWART.withMain(true)), card.property(BibliographyProperty.class).orElseThrow().works());
        }
    }

    @Test
    void theCiteKeyIsTheSurnameOfTheFirstAuthorAndTheYear() {
        assertEquals("stewart2013", key("James Stewart", "2013"));
        assertEquals("stewart2013", key("Stewart, James", "2013"));
        assertEquals("vaswani2017", key("Vaswani et al.", "2017"));
        assertEquals("marquez1967", key("G. García Márquez", "1967"));
        assertEquals("cormen", key("Thomas Cormen and Charles Leiserson", null));
        assertEquals("anon", key(null, null));
        assertEquals("2020", key(";", "2020"));
        assertEquals("item", key(" and ", null));
    }

    private static String key(String author, String year) {
        return ShelfBridge.citeKey(new io.github.luanfrombrazil.kvasir.library.LibraryItem(Path.of("a.pdf"),
                io.github.luanfrombrazil.kvasir.library.LibraryItem.Kind.BOOK,
                io.github.luanfrombrazil.kvasir.library.LibraryItem.Format.PDF, "A", author, null, year, 0, null, null));
    }

    @Test
    void twoWorksOfTheSameAuthorAndYearAreCitedByTheKeysOfTheBib() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Reference first = new Reference("Livros/silva-a.pdf", "Análise", "João Silva", null, "2020", null, null, false, true);
            Reference second = new Reference("Livros/silva-b.pdf", "Topologia", "João Silva", null, "2020", null, null, false, true);
            BibliographyBridge bibliography = new BibliographyBridge(vault, () -> List.of(first, second));
            assertEquals("silva2020b", bibliography.key(second.id(), track).orElseThrow());
            assertEquals("silva2020b", bibliography.key(second.id(), null).orElseThrow());
            // A .bib that already knows the work by another key keeps it.
            BibFile bib = new BibFile("");
            bib.add("topologia", second);
            bib.save(vault.bibFile(track));
            assertEquals("topologia", bibliography.key(second.id(), track).orElseThrow());
            assertEquals("silva2020", bibliography.key(first.id(), track).orElseThrow());
        }
    }

    @Test
    void theShelfCitesABookByTheKeyOfTheTrackItIsIn() throws Exception {
        try (Vault vault = Vault.open(root)) {
            vault.createTrack("Álgebra");
            Track topology = vault.createTrack("Topologia");
            Reference work = new Reference("Livros/silva-b.pdf", "Topologia", "João Silva", null, "2020", null, null, false, true);
            LevelEditor editor = new LevelEditor(vault, topology);
            Card card = editor.createCard("Espaços métricos", null);
            editor.add(card, PropertyKind.BIBLIOGRAPHY, p -> p.add(new Work(work.id(), work.title(), work.author(), false)));
            BibFile bib = new BibFile("");
            bib.add("topologia", work);
            bib.save(vault.bibFile(topology));
            Track shown = ShelfBridge.track(null, work.id(), vault.tracks(), vault.elements(), vault::location);
            assertEquals(topology, shown);
            assertEquals("topologia", new BibliographyBridge(vault, () -> List.of(work)).key(work.id(), shown).orElseThrow());
        }
    }

    @Test
    void aWorkWhoseFileWentAwayIsAGhostWithNoLink() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card card = editor.createCard("Derivadas", null);
            editor.add(card, PropertyKind.BIBLIOGRAPHY, p -> p.add(STEWART));
            editor.add(card, PropertyKind.BIBLIOGRAPHY, p -> p.add(STRANG));
            var context = new TrackGraphBridge.Context(null, () -> {
            }, key -> key.equals(STEWART.key()), id -> List.of(), id -> null);
            List<CardData.Detail> details = TrackGraphBridge.details(track, card, context).stream()
                    .filter(d -> "Bibliografia".equals(d.section())).toList();
            assertEquals(2, details.size());
            assertEquals("James Stewart", details.getFirst().value());
            assertEquals(TrackGraphBridge.WORK_LINK + STEWART.key(), details.getFirst().link());
            assertFalse(details.getFirst().ghost());
            assertTrue(details.get(1).ghost());
            assertNull(details.get(1).link());
        }
    }
}
