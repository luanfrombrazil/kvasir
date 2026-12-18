package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteFormat;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.track.Connections;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Puts what the user accepted from the draft into the vault (M-2, M-8). A change that names a
 * card or a state still in the draft ("draft:…") takes that one with it first; once a card is
 * made, the changes left in the draft name it by its real id.
 */
public final class DraftApplier {

    /** The decks the app keeps. */
    public interface Decks {
        List<Deck> all();

        void add(Deck deck) throws IOException;

        void delete(Deck deck) throws IOException;

        /** Writes a deck that changed, as when flashcards are added to it. */
        default void save(Deck deck) throws IOException {
        }
    }

    /** What accepting did: the tracks it changed and what it could not do. */
    public record Outcome(Set<String> tracks, List<String> problems, boolean decks) {
    }

    private static final String DEFAULT_STATE_COLOR = "#8e4ec6";

    private final Vault vault;
    private final Decks decks;

    public DraftApplier(Vault vault, Decks decks) {
        this.vault = vault;
        this.decks = decks;
    }

    /** Accepts every change, in the order the AI proposed them. */
    public Outcome acceptAll(Draft draft) throws IOException {
        Set<String> tracks = new LinkedHashSet<>();
        List<String> problems = new ArrayList<>();
        boolean[] touchedDecks = {false};
        while (!draft.isEmpty()) {
            accept(draft, draft.changes().getFirst().id(), tracks, problems, touchedDecks);
        }
        return new Outcome(tracks, problems, touchedDecks[0]);
    }

    /** Accepts one change, and before it those still in the draft that it names. */
    public Outcome accept(Draft draft, String changeId) throws IOException {
        Set<String> tracks = new LinkedHashSet<>();
        List<String> problems = new ArrayList<>();
        boolean[] touchedDecks = {false};
        accept(draft, changeId, tracks, problems, touchedDecks);
        return new Outcome(tracks, problems, touchedDecks[0]);
    }

    /** Refuses a change, and those that depend on it. */
    public List<Draft.Change> refuse(Draft draft, String changeId) {
        return draft.remove(changeId);
    }

    private void accept(Draft draft, String changeId, Set<String> tracks, List<String> problems, boolean[] touchedDecks)
            throws IOException {
        Draft.Change change = draft.find(changeId);
        if (change == null) {
            return;
        }
        for (String reference : references(change)) {
            String other = reference.substring(Draft.REFERENCE.length());
            if (!other.equals(changeId) && draft.find(other) != null) {
                accept(draft, other, tracks, problems, touchedDecks);
            }
        }
        change = draft.find(changeId);
        if (change == null) {
            return;
        }
        draft.remove(change.id(), false);
        String made;
        try {
            made = apply(change, problems);
        } catch (McpException e) {
            problems.add(change.describe() + ": " + e.getMessage());
            draft.removeMentioning(Draft.REFERENCE + change.id());
            return;
        }
        if (change.trackId() != null) {
            tracks.add(change.trackId());
        }
        if (change.kind() == Draft.Kind.CREATE_DECK || change.kind() == Draft.Kind.DELETE_DECK
                || change.kind() == Draft.Kind.ADD_FLASHCARDS) {
            touchedDecks[0] = true;
        }
        if (made != null) {
            draft.rename(Draft.REFERENCE + change.id(), made);
        }
    }

    private static Set<String> references(Draft.Change change) {
        Set<String> found = new LinkedHashSet<>();
        for (Object value : change.fields().values()) {
            if (value instanceof String s && s.startsWith(Draft.REFERENCE)) {
                found.add(s);
            } else if (value instanceof List<?> list) {
                list.stream().filter(v -> v instanceof String s && s.startsWith(Draft.REFERENCE))
                        .forEach(v -> found.add((String) v));
            }
        }
        return found;
    }

    /** Applies one change; gives the id of what it made, if it made a card or a state. */
    private String apply(Draft.Change change, List<String> problems) throws IOException {
        return switch (change.kind()) {
            case CREATE_CARD -> createCard(change, problems);
            case UPDATE_CARD -> {
                VaultAccess.Found found = card(change.text("card"));
                Card card = found.card();
                if (change.text("title") != null) {
                    card.setTitle(change.text("title"));
                }
                if (change.text("state") != null) {
                    setState(found.track(), card, change.text("state"));
                }
                List<Card> level = level(found.track(), found.parent());
                for (Object id : change.list("removeDependencies")) {
                    card.dependencies().remove(String.valueOf(id));
                }
                connect(level, card, change.list("addDependencies"), problems);
                addDates(card, change.list("addDates"));
                addTasks(card, change.list("addTasks"));
                vault.saveCards(found.track(), level);
                yield null;
            }
            case WRITE_NOTE -> {
                VaultAccess.Found found = card(change.text("card"));
                writeNote(found.track(), found.card(), String.valueOf(change.fields().getOrDefault("text", "")));
                yield null;
            }
            case DELETE_CARD -> {
                VaultAccess.Found found = card(change.text("card"));
                if (!found.card().innerCards().isEmpty()) {
                    throw new McpException("o card tem cards internos");
                }
                List<Card> level = level(found.track(), found.parent());
                Connections.removeKeepingChain(level, found.card());
                vault.deleteCard(found.track(), found.parent(), found.card());
                vault.saveCards(found.track(), level);
                yield null;
            }
            case CREATE_STATE -> {
                Track track = track(change.trackId());
                String color = change.text("color");
                StateOption state = new StateOption(UUID.randomUUID().toString(), change.text("name"),
                        color != null && color.matches("#[0-9a-fA-F]{6}") ? color : DEFAULT_STATE_COLOR,
                        StateOption.Category.IN_PROGRESS);
                track.states().add(state);
                vault.saveTrack(track);
                yield state.id();
            }
            case CREATE_DECK -> {
                track(change.trackId());
                Deck deck = new Deck(change.trackId(), change.text("name"));
                for (Object card : change.list("cards")) {
                    if (card(String.valueOf(card)) != null) {
                        deck.cards().add(String.valueOf(card));
                    }
                }
                for (Object item : change.list("flashcards")) {
                    Flashcard flashcard = flashcard(item);
                    if (flashcard != null) {
                        deck.flashcards().add(flashcard);
                    }
                }
                decks.add(deck);
                AiOrigin.add(vault, AiOrigin.DECKS, deck.id());
                AiOrigin.add(vault, AiOrigin.FLASHCARDS, deck.flashcards().stream().map(Flashcard::id).toList());
                yield null;
            }
            case ADD_FLASHCARDS -> {
                addFlashcards(change, change.list("flashcards"));
                yield null;
            }
            case DELETE_DECK -> {
                Deck deck = decks.all().stream().filter(d -> d.id().equals(change.text("deck"))).findFirst()
                        .orElseThrow(() -> new McpException("o baralho não existe mais"));
                decks.delete(deck);
                yield null;
            }
        };
    }

    private String createCard(Draft.Change change, List<String> problems) throws IOException {
        Track track = track(change.trackId());
        Card parent = null;
        if (change.text("parent") != null) {
            VaultAccess.Found found = card(change.text("parent"));
            if (found.track() != track) {
                throw new McpException("o card pai é de outra trilha");
            }
            parent = found.card();
        }
        NoteFormat format = change.text("format") == null ? Vault.noteFormat(track) : NoteFormat.byId(change.text("format"));
        Card card = vault.createCard(track, parent, change.text("title"), format);
        if (change.text("shape") != null) {
            card.setShape(CardShape.fromKey(change.text("shape")));
        }
        if (change.text("state") != null) {
            setState(track, card, change.text("state"));
        }
        List<Card> level = level(track, parent);
        connect(level, card, change.list("dependencies"), problems);
        addDates(card, change.list("dates"));
        addTasks(card, change.list("tasks"));
        vault.saveCards(track, level);
        if (change.fields().get("note") instanceof String note && !note.isBlank()) {
            writeNote(track, card, note);
        }
        AiOrigin.add(vault, AiOrigin.CARDS, card.id());
        return card.id();
    }

    private static Flashcard flashcard(Object item) {
        if (item instanceof Map<?, ?> map && map.get("front") instanceof String front && !front.isBlank()) {
            Flashcard flashcard = new Flashcard();
            flashcard.setType(map.get("type") == null ? FlashcardType.BASIC : FlashcardType.fromKey(map.get("type")));
            flashcard.setFront(front);
            flashcard.setBack(map.get("back") instanceof String back ? back : "");
            return flashcard;
        }
        return null;
    }

    private void addFlashcards(Draft.Change change, List<Object> items) throws IOException {
        Deck deck = decks.all().stream().filter(d -> d.id().equals(change.text("deck"))).findFirst()
                .orElseThrow(() -> new McpException("o baralho não existe mais"));
        List<String> made = new ArrayList<>();
        for (Object item : items) {
            Flashcard flashcard = flashcard(item);
            if (flashcard != null) {
                deck.flashcards().add(flashcard);
                made.add(flashcard.id());
            }
        }
        decks.save(deck);
        AiOrigin.add(vault, AiOrigin.FLASHCARDS, made);
    }

    /**
     * One flashcard of those proposed for a deck that exists (M-21): accepted, it goes into the
     * deck; the others stay proposed. The change goes away with its last flashcard.
     */
    public Outcome acceptFlashcard(Draft draft, String changeId, int index) throws IOException {
        Draft.Change change = draft.find(changeId);
        if (change == null || change.kind() != Draft.Kind.ADD_FLASHCARDS || index < 0 || index >= change.list("flashcards").size()) {
            return new Outcome(Set.of(), List.of(), false);
        }
        List<String> problems = new ArrayList<>();
        try {
            addFlashcards(change, List.of(change.list("flashcards").get(index)));
        } catch (McpException e) {
            problems.add(change.describe() + ": " + e.getMessage());
            draft.remove(changeId, false);
            return new Outcome(Set.of(), problems, true);
        }
        refuseFlashcard(draft, changeId, index);
        return new Outcome(Set.of(), problems, true);
    }

    /** One proposed flashcard refused: it leaves the change, and the change goes when it is empty. */
    public static void refuseFlashcard(Draft draft, String changeId, int index) {
        Draft.Change change = draft.find(changeId);
        if (change == null || change.kind() != Draft.Kind.ADD_FLASHCARDS || index < 0 || index >= change.list("flashcards").size()) {
            return;
        }
        List<Object> left = new ArrayList<>(change.list("flashcards"));
        left.remove(index);
        if (left.isEmpty()) {
            draft.remove(changeId, false);
        } else {
            draft.replace(change.with("flashcards", left));
        }
    }

    private void setState(Track track, Card card, String stateId) {
        StateOption option = track.option(stateId)
                .orElseThrow(() -> new McpException("a trilha não tem o estado " + stateId));
        card.property(StateProperty.class).ifPresentOrElse(state -> {
            state.setPreviousOptionId(state.optionId());
            state.setOptionId(option.id());
        }, () -> card.properties().add(new StateProperty(option.id())));
    }

    private static void connect(List<Card> level, Card card, List<Object> dependencies, List<String> problems) {
        for (Object id : dependencies) {
            Card prerequisite = level.stream().filter(c -> c.id().equals(String.valueOf(id))).findFirst().orElse(null);
            if (prerequisite == null) {
                problems.add(card.title() + ": a dependência " + id + " não está no mesmo grafo e ficou de fora");
            } else if (Connections.canConnect(level, prerequisite, card)) {
                Connections.connect(level, prerequisite, card);
            } else {
                problems.add(card.title() + ": depender de " + prerequisite.title() + " faria um ciclo e ficou de fora");
            }
        }
    }

    private static void addDates(Card card, List<Object> dates) {
        for (Object item : dates) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            try {
                String name = map.get("name") instanceof String n && !n.isBlank() ? n.strip() : "Data";
                LocalDate day = LocalDate.parse(String.valueOf(map.get("day")).strip());
                LocalTime time = map.get("time") instanceof String t && !t.isBlank() ? LocalTime.parse(t.strip()) : null;
                LocalTime end = map.get("end") instanceof String e && !e.isBlank() ? LocalTime.parse(e.strip()) : null;
                card.properties().add(time == null ? DateProperty.onDay(name, day)
                        : end == null ? DateProperty.at(name, day, time) : DateProperty.between(name, day, time, end));
            } catch (DateTimeParseException e) {
                throw new McpException("data inválida: " + map);
            }
        }
    }

    private static void addTasks(Card card, List<Object> tasks) {
        if (tasks.isEmpty()) {
            return;
        }
        TasksProperty property = card.property(TasksProperty.class).orElseGet(() -> {
            TasksProperty created = new TasksProperty();
            card.properties().add(created);
            return created;
        });
        tasks.stream().map(String::valueOf).filter(t -> !t.isBlank())
                .forEach(t -> property.tasks().add(new TasksProperty.Task(t.strip(), false)));
    }

    private void writeNote(Track track, Card card, String text) throws IOException {
        if (card.notePath() == null) {
            throw new McpException("o card não tem nota");
        }
        Path file = vault.root().resolve(card.notePath());
        String content = NoteFormat.of(card.notePath()) == NoteFormat.MD
                ? text
                : NoteDocument.compose(track.preamble(), card.title(), NoteDocument.source(text));
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private Track track(String trackId) {
        return vault.tracks().stream().filter(t -> t.id().equals(trackId)).findFirst()
                .orElseThrow(() -> new McpException("a trilha não existe mais"));
    }

    private VaultAccess.Found card(String cardId) {
        VaultAccess.Found found = VaultAccess.find(vault.tracks(), cardId);
        if (found == null) {
            throw new McpException("o card " + cardId + " não existe mais");
        }
        return found;
    }

    private static List<Card> level(Track track, Card parent) {
        return parent == null ? track.cards() : parent.innerCards();
    }

    /** The fields of a proposal the user may edit before accepting (M-16). */
    public static Map<String, String> editable(Draft.Change change) {
        Map<String, String> fields = new LinkedHashMap<>();
        switch (change.kind()) {
            case CREATE_CARD -> {
                fields.put("title", "Título");
                fields.put("note", "Nota");
            }
            case UPDATE_CARD -> fields.put("title", "Novo título");
            case WRITE_NOTE -> fields.put("text", "Nota");
            case CREATE_STATE, CREATE_DECK -> fields.put("name", "Nome");
            default -> {
            }
        }
        return fields;
    }
}
