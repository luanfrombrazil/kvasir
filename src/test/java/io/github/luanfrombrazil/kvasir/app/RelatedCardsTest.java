package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty;
import io.github.luanfrombrazil.kvasir.property.VideosProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The automatic Relacionados: what joins two cards, what is left out, and the cache. */
class RelatedCardsTest {

    @TempDir
    Path root;

    @AfterEach
    void forget() {
        TrackGraphBridge.setRelated(id -> List.of(), id -> null);
    }

    private static RelatedCards.Doc doc(String id, String title, String text) {
        return new RelatedCards.Doc(id, title, text, Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Set.of(),
                Set.of(), null, Set.of());
    }

    private static List<String> ids(Map<String, List<RelatedCards.Match>> related, String id) {
        return related.get(id).stream().map(RelatedCards.Match::id).toList();
    }

    @Test
    void aLinkBetweenTheNotesWeighsMoreThanSharedWords() {
        List<RelatedCards.Doc> docs = new ArrayList<>();
        docs.add(new RelatedCards.Doc("a", "Derivadas", "regra da cadeia e derivada implícita", Set.of(), Set.of("b"),
                Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), null, Set.of()));
        docs.add(doc("b", "Integrais", "integral por partes"));
        docs.add(doc("c", "Derivada implícita", "derivada implícita com regra da cadeia"));
        for (int i = 0; i < 6; i++) {
            docs.add(doc("x" + i, "Assunto " + i, "texto sobre algo diferente número " + i));
        }
        var related = RelatedCards.compute(docs);
        assertEquals(List.of("b", "c"), ids(related, "a"));
        assertTrue(related.get("a").getFirst().reason().contains("link entre as notas"));
        assertTrue(related.get("a").get(1).reason().startsWith("termos em comum"), related.get("a").get(1).reason());
        // A link counts both ways.
        assertEquals("a", ids(related, "b").getFirst());
    }

    @Test
    void sharedWorksCitationsAndVideosJoinCards() {
        List<RelatedCards.Doc> docs = List.of(
                new RelatedCards.Doc("a", "A", "", Set.of(), Set.of(), Set.of(), Set.of("stewart.pdf", "apostol.pdf"),
                        Set.of("knuth84"), Set.of("https://youtu.be/1"), Set.of("Canal"), null, Set.of()),
                new RelatedCards.Doc("b", "B", "", Set.of(), Set.of(), Set.of(), Set.of("stewart.pdf", "apostol.pdf"),
                        Set.of(), Set.of(), Set.of(), null, Set.of()),
                new RelatedCards.Doc("c", "C", "", Set.of(), Set.of(), Set.of(), Set.of(), Set.of("knuth84"),
                        Set.of(), Set.of("Canal"), null, Set.of()),
                new RelatedCards.Doc("d", "D", "", Set.of(), Set.of(), Set.of(), Set.of(), Set.of(),
                        Set.of("https://youtu.be/1"), Set.of(), null, Set.of()),
                doc("e", "E", ""));
        var related = RelatedCards.compute(docs);
        assertEquals(List.of("b", "c", "d"), ids(related, "a"));
        assertEquals("2 obras em comum", related.get("a").getFirst().reason());
        assertEquals(List.of(), related.get("e"));
    }

    @Test
    void theTypeAndTheSelectionsAloneRelateNothing() {
        List<RelatedCards.Doc> docs = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            docs.add(new RelatedCards.Doc("c" + i, "Card " + i, "", Set.of(), Set.of(), Set.of(), Set.of(), Set.of(),
                    Set.of(), Set.of(), "t:aula", Set.of("semestre:1")));
        }
        RelatedCards.compute(docs).values().forEach(list -> assertEquals(List.of(), list));
    }

    @Test
    void directNeighboursAndManualLinksStayOutAndOnlyThreeShow() {
        List<RelatedCards.Doc> docs = new ArrayList<>();
        Set<String> all = Set.of("w");
        docs.add(new RelatedCards.Doc("a", "A", "", Set.of("p"), Set.of("m"), Set.of("m"), all, Set.of(), Set.of(),
                Set.of(), null, Set.of()));
        for (String id : List.of("p", "m", "b", "c", "d", "e")) {
            docs.add(new RelatedCards.Doc(id, id.toUpperCase(), "", id.equals("p") ? Set.of("a") : Set.of(), Set.of(),
                    Set.of(), all, Set.of(), Set.of(), Set.of(), null, Set.of()));
        }
        var related = RelatedCards.compute(docs);
        List<String> shown = ids(related, "a");
        assertEquals(RelatedCards.SHOWN, shown.size());
        assertFalse(shown.contains("p"), "a prerequisite is already an arrow");
        assertFalse(shown.contains("m"), "a manual link is listed apart");
        assertFalse(shown.contains("a"));
    }

    @Test
    void citationsAreReadFromTheNote() {
        assertEquals(Set.of("knuth84", "lamport94", "stewart"),
                RelatedCards.cites("Ver \\cite{knuth84, lamport94} e \\parencite[p. 3]{stewart}."));
    }

    @Test
    void theIndexReadsTheNotesFindsTheRelatedAndCachesThem() throws IOException {
        Track track = new Track("t", "T", "#fff", "t");
        Card chain = new Card("a", "Regra da cadeia", "t/a.tex");
        Card implicit = new Card("b", "Derivada implícita", "t/b.tex");
        Card other = new Card("c", "Lista de exercícios", "t/c.tex");
        Card unrelated = new Card("d", "Matrizes", "t/d.tex");
        chain.links().add("c");
        track.cards().addAll(List.of(chain, implicit, other, unrelated));
        Map<Card, Path> notes = new HashMap<>();
        write(notes, chain, "A derivada da composta: \\nota{b}{implícita}.");
        write(notes, implicit, "Derivada implícita usando a regra da cadeia.");
        write(notes, other, "Exercícios.");
        write(notes, unrelated, "Determinantes e matrizes inversas.");
        List<Runnable> told = new ArrayList<>();
        RelatedIndex index = new RelatedIndex(told::add);
        var related = index.computeNow(List.of(track), notes::get);
        assertEquals(List.of("b"), related.get("a").stream().map(RelatedCards.Match::id).toList());
        assertEquals(1, told.size(), "a new result is told once");
        index.computeNow(List.of(track), notes::get);
        assertEquals(1, told.size(), "nothing changed, nothing told");

        // The bridge lists the manual link first, then the automatic one, each leading to its card.
        Map<String, String> titles = Map.of("a", chain.title(), "b", implicit.title(), "c", other.title());
        TrackGraphBridge.setRelated(id -> index.current().getOrDefault(id, List.of()), titles::get);
        List<CardData.Detail> details = TrackGraphBridge.details(track, chain).stream()
                .filter(d -> "Relacionados".equals(d.section())).toList();
        assertEquals(List.of(
                new CardData.Detail("Lista de exercícios", "vínculo manual", "Relacionados", "link", null, "card:c"),
                new CardData.Detail("Derivada implícita", related.get("a").getFirst().reason(), "Relacionados", "link",
                        null, "card:b")), details);
        index.close();
    }

    @Test
    void everyCardGetsTheSectionWhateverItsShape() {
        Track track = new Track("t", "T", "#fff", "t");
        Card video = new Card("a", "Aula", "t/a.tex");
        video.setShape(io.github.luanfrombrazil.kvasir.card.CardShape.VIDEO);
        VideosProperty videos = new VideosProperty();
        videos.videos().add(new VideosProperty.Video("https://youtu.be/1", "Aula", "Canal", null, null));
        video.properties().add(videos);
        Card book = new Card("b", "Leitura", "t/b.tex");
        BibliographyProperty works = new BibliographyProperty();
        works.works().add(new BibliographyProperty.Work("stewart.pdf", "Cálculo", "Stewart", true));
        book.properties().add(works);
        track.cards().addAll(List.of(video, book));
        TrackGraphBridge.setRelated(id -> List.of(new RelatedCards.Match(id.equals("a") ? "b" : "a", 3, "mesmo canal")),
                id -> id.equals("a") ? "Aula" : "Leitura");
        var cards = TrackGraphBridge.build(track, track.cards(), c -> "").cards();
        for (String id : List.of("a", "b")) {
            assertTrue(cards.get(id).details().stream().anyMatch(d -> "Relacionados".equals(d.section())), id);
        }
    }

    private void write(Map<Card, Path> notes, Card card, String text) throws IOException {
        Path file = root.resolve(card.id() + ".tex");
        Files.writeString(file, text);
        notes.put(card, file);
    }
}
