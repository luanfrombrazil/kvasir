package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the user accepts from the draft goes into the vault; what is refused takes its dependents. */
class DraftApplierTest {

    @TempDir
    Path root;

    private final List<Deck> decks = new ArrayList<>();

    /** One editor for each track, as the app keeps them. */
    private static DraftApplier.Editors editors(Vault vault) {
        java.util.Map<io.github.luanfrombrazil.kvasir.track.Track, DraftApplier.Editor> made = new java.util.HashMap<>();
        return track -> {
            DraftApplier.Editor editor = made.get(track);
            if (editor == null) {
                editor = new io.github.luanfrombrazil.kvasir.app.LevelEditor(vault, track);
                made.put(track, editor);
            }
            return editor;
        };
    }

    private final DraftApplier.Decks deckStore = new DraftApplier.Decks() {
        @Override
        public List<Deck> all() {
            return decks;
        }

        @Override
        public void add(Deck deck) {
            decks.add(deck);
        }

        @Override
        public void delete(Deck deck) {
            decks.remove(deck);
        }
    };

    private static Map<String, Object> fields(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    @Test
    void acceptingAllMakesTheCardsTheirStateNoteAndDeck() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card limits = vault.createCard(track, null, "Limites");
            Draft draft = new Draft();
            Draft.Change state = Draft.Change.of(Draft.Kind.CREATE_STATE, track.id(), fields("name", "Revisar", "color", "#123456"));
            draft.add(state);
            Draft.Change derivatives = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Derivadas",
                    "shape", "task", "state", Draft.REFERENCE + state.id(), "dependencies", List.of(limits.id()),
                    "note", "\\begin{document}\nA derivada.\n\\end{document}",
                    "dates", List.of(Map.of("name", "Prova", "day", "2027-03-10", "time", "08:00")),
                    "tasks", List.of("Ler o capítulo 3")));
            draft.add(derivatives);
            Draft.Change chain = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Regra da cadeia",
                    "parent", Draft.REFERENCE + derivatives.id(), "format", "md", "note", "# Cadeia\n\n$f(g(x))$"));
            draft.add(chain);
            draft.add(Draft.Change.of(Draft.Kind.CREATE_DECK, track.id(), fields("name", "Derivadas",
                    "cards", List.of(Draft.REFERENCE + derivatives.id()),
                    "flashcards", List.of(Map.of("front", "d/dx x²", "back", "2x"), Map.of("type", "cloze", "front", "A derivada de {sen} é cos")))));

            DraftApplier.Outcome outcome = new DraftApplier(vault, deckStore, editors(vault)).acceptAll(draft);
            assertTrue(outcome.problems().isEmpty(), outcome.problems().toString());
            assertTrue(draft.isEmpty());
            assertTrue(outcome.decks());

            Card made = track.cards().stream().filter(c -> c.title().equals("Derivadas")).findFirst().orElseThrow();
            assertEquals(CardShape.TASK, made.shape());
            assertEquals(List.of(limits.id()), List.copyOf(made.dependencies()));
            String revisar = track.states().stream().filter(s -> s.name().equals("Revisar")).findFirst().orElseThrow().id();
            // As by hand, the rules block it while Limites is not done, and give Revisar back after.
            StateProperty madeState = made.property(StateProperty.class).orElseThrow();
            assertEquals(StateOption.Category.BLOCKED, track.option(madeState.optionId()).orElseThrow().category());
            assertEquals(revisar, madeState.previousOptionId());
            assertEquals("Prova", made.property(DateProperty.class).orElseThrow().name());
            assertEquals("Ler o capítulo 3", made.property(TasksProperty.class).orElseThrow().tasks().getFirst().text());
            assertTrue(Files.readString(vault.notePath(made)).contains("A derivada."));

            Card inner = made.innerCards().getFirst();
            assertTrue(inner.notePath().endsWith(".md"), inner.notePath());
            assertEquals("# Cadeia\n\n$f(g(x))$", Files.readString(vault.notePath(inner)));

            assertEquals(1, decks.size());
            assertEquals(List.of(made.id()), List.copyOf(decks.getFirst().cards()));
            assertEquals(2, decks.getFirst().flashcards().size());
            assertTrue(AiOrigin.of(vault, AiOrigin.CARDS).containsAll(List.of(made.id(), inner.id())));
            assertTrue(AiOrigin.of(vault, AiOrigin.DECKS).contains(decks.getFirst().id()));
            assertFalse(AiOrigin.of(vault, AiOrigin.CARDS).contains(limits.id()));

            trackId = track.id();
        }
        // Written to disk: a vault opened again has the same.
        try (Vault again = Vault.open(root)) {
            Track reread = again.tracks().stream().filter(t -> t.id().equals(trackId)).findFirst().orElseThrow();
            assertEquals(2, reread.cards().size());
            assertTrue(reread.states().stream().anyMatch(s -> s.name().equals("Revisar")));
        }
    }

    private String trackId;

    @Test
    void aCardOfEachTypeGetsItsVideosWorksTextAndRepository() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card limits = vault.createCard(track, null, "Limites");
            Draft draft = new Draft();
            draft.add(Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Vídeo", "shape", "video",
                    "videoTitle", true, "videos", List.of("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
                    "bibliography", List.of(Map.of("key", ProposedCard.OUTSIDE + "Cálculo", "title", "Cálculo", "author", "Stewart", "main", true)),
                    "text", "Capítulo 2")));
            draft.add(Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "kvasir", "shape", "project",
                    "repository", "https://github.com/luanfrombrazil/kvasir", "tasks", List.of("Ler o README"))));
            draft.add(Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Aviso", "shape", "note",
                    "color", "pink", "note", "Prova dia 10")));
            draft.add(Draft.Change.of(Draft.Kind.UPDATE_CARD, track.id(), fields("card", limits.id(),
                    "addVideos", List.of("https://youtu.be/dQw4w9WgXcQ"), "text", "Revisar")));

            DraftApplier.Outcome outcome = new DraftApplier(vault, deckStore, editors(vault)).acceptAll(draft);
            assertTrue(outcome.problems().isEmpty(), outcome.problems().toString());

            Card video = track.cards().stream().filter(c -> c.shape() == CardShape.VIDEO).findFirst().orElseThrow();
            assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                    video.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class).orElseThrow().videos().getFirst().url());
            var work = video.property(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class).orElseThrow().works().getFirst();
            assertEquals("Cálculo", work.title());
            assertTrue(work.main());
            assertEquals("Capítulo 2", video.property(io.github.luanfrombrazil.kvasir.property.TextProperty.class).orElseThrow().value());
            Card project = track.cards().stream().filter(c -> c.shape() == CardShape.PROJECT).findFirst().orElseThrow();
            assertEquals("https://github.com/luanfrombrazil/kvasir",
                    project.property(io.github.luanfrombrazil.kvasir.property.RepositoryProperty.class).orElseThrow().repository().url());
            Card note = track.cards().stream().filter(c -> c.shape() == CardShape.NOTE).findFirst().orElseThrow();
            assertEquals(io.github.luanfrombrazil.kvasir.card.NoteColor.PINK, note.noteColor());
            assertTrue(limits.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class).isPresent());
            assertTrue(outcome.media().containsAll(List.of(video.id(), project.id(), limits.id())));
            assertEquals(java.util.Set.of(video.id()), outcome.videoTitles());
        }
    }

    @Test
    void oneUndoTakesBackWhatOneAcceptanceDidAndTheOpenLevelStays() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card limits = vault.createCard(track, null, "Limites");
            Card module = vault.createCard(track, null, "Módulo");
            io.github.luanfrombrazil.kvasir.app.LevelEditor editor =
                    new io.github.luanfrombrazil.kvasir.app.LevelEditor(vault, track);
            editor.open(module);
            Draft draft = new Draft();
            draft.add(Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Derivadas",
                    "dependencies", List.of(limits.id()), "tasks", List.of("Ler", "Resolver"))));
            draft.add(Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Integrais")));
            new DraftApplier(vault, deckStore, t -> editor).acceptAll(draft);
            assertEquals(4, track.cards().size());
            assertEquals(module, editor.parent(), "the level the user had open stays open");

            assertTrue(editor.undo());
            assertEquals(List.of(limits, module), track.cards(), "one Ctrl Z undoes the whole acceptance");
            assertFalse(editor.undo());
            assertTrue(editor.redo());
            assertEquals(4, track.cards().size());
        }
    }

    @Test
    void acceptingOneTakesWhatItNamesFirstAndRefusingTakesItsDependents() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Draft draft = new Draft();
            Draft.Change parent = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Integrais"));
            Draft.Change child = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "Por partes",
                    "parent", Draft.REFERENCE + parent.id()));
            Draft.Change note = Draft.Change.of(Draft.Kind.WRITE_NOTE, null, fields("card", Draft.REFERENCE + child.id(), "text", "u dv"));
            draft.add(parent);
            draft.add(child);
            draft.add(note);

            new DraftApplier(vault, deckStore, editors(vault)).accept(draft, child.id());
            assertEquals(1, draft.changes().size());
            // The note now names the card by its real id.
            String realChild = track.cards().getFirst().innerCards().getFirst().id();
            assertEquals(realChild, draft.changes().getFirst().text("card"));

            Draft other = new Draft();
            Draft.Change a = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "A"));
            Draft.Change b = Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), fields("title", "B", "dependencies", List.of(Draft.REFERENCE + a.id())));
            other.add(a);
            other.add(b);
            assertEquals(2, new DraftApplier(vault, deckStore, editors(vault)).refuse(other, a.id()).size());
            assertTrue(other.isEmpty());
        }
    }

    @Test
    void deletingACardKeepsTheChainAndUpdatingAddsAndRemoves() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card one = vault.createCard(track, null, "Cálculo I");
            Card two = vault.createCard(track, null, "Cálculo II");
            Card three = vault.createCard(track, null, "Cálculo III");
            two.dependencies().add(one.id());
            three.dependencies().add(two.id());
            vault.saveCards(track, track.cards());
            Draft draft = new Draft();
            draft.add(Draft.Change.of(Draft.Kind.DELETE_CARD, track.id(), fields("card", two.id())));
            draft.add(Draft.Change.of(Draft.Kind.UPDATE_CARD, track.id(), fields("card", one.id(), "title", "Cálculo 1",
                    "addTasks", List.of("Lista 1"))));
            DraftApplier.Outcome outcome = new DraftApplier(vault, deckStore, editors(vault)).acceptAll(draft);
            assertTrue(outcome.problems().isEmpty(), outcome.problems().toString());
            assertFalse(track.cards().contains(two));
            assertEquals(List.of(one.id()), List.copyOf(three.dependencies()));
            assertEquals("Cálculo 1", one.title());
            assertEquals(1, one.property(TasksProperty.class).orElseThrow().tasks().size());
        }
    }

    @Test
    void flashcardsProposedForADeckAreAcceptedOrRefusedOneByOne() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Deck deck = new Deck(track.id(), "Limites");
            decks.add(deck);
            Draft draft = new Draft();
            Draft.Change change = Draft.Change.of(Draft.Kind.ADD_FLASHCARDS, track.id(), fields("deck", deck.id(),
                    "flashcards", List.of(Map.of("front", "lim 1/x", "back", "0"), Map.of("front", "lim sen x / x", "back", "1"),
                            Map.of("front", "e", "back", "2,718"))));
            draft.add(change);
            DraftApplier applier = new DraftApplier(vault, deckStore, editors(vault));

            applier.acceptFlashcard(draft, change.id(), 1);
            assertEquals(List.of("lim sen x / x"), deck.flashcards().stream().map(f -> f.front()).toList());
            assertEquals(2, draft.find(change.id()).list("flashcards").size());
            assertTrue(AiOrigin.of(vault, AiOrigin.FLASHCARDS).contains(deck.flashcards().getFirst().id()));

            DraftApplier.refuseFlashcard(draft, change.id(), 0);
            assertEquals(1, draft.find(change.id()).list("flashcards").size());
            applier.acceptFlashcard(draft, change.id(), 0);
            assertEquals(2, deck.flashcards().size());
            assertTrue(draft.isEmpty(), "the change goes with its last flashcard");
        }
    }
}
