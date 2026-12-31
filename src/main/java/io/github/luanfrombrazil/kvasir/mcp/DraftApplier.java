package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteFormat;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.Property;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.property.TextProperty;
import io.github.luanfrombrazil.kvasir.property.VideosProperty;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Trash;
import io.github.luanfrombrazil.kvasir.vault.Vault;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Puts what the user accepted from the draft into the vault (M-2, M-8). A change that names a
 * card or a state still in the draft ("draft:…") takes that one with it first; once a card is
 * made, the changes left in the draft name it by its real id. The cards change through the
 * {@link Editor} of their track, as the user's own edits do: the state rules run, the columns
 * follow the connections, and one Ctrl Z undoes what one acceptance did in the track.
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

    /** The edits of one track, as the app makes them; each call is one step of its undo. */
    public interface Editor {
        /** The card whose inner graph is open, or null at the root. */
        Card parent();

        void open(Card parent);

        /** Until {@link #endTogether}, the edits are one step that one Ctrl Z undoes; calls nest. */
        void beginTogether();

        void endTogether();

        /** A card of the open level, in that format and shape (null for the plain card). */
        Card createCard(String title, NoteFormat format, CardShape shape) throws IOException;

        void setTitle(Card card, String title) throws IOException;

        void setState(Card card, String optionId) throws IOException;

        /** @return false when the connection would make a cycle; nothing changes then */
        boolean connect(String prerequisiteId, String dependentId) throws IOException;

        boolean disconnect(String a, String b) throws IOException;

        void addDate(Card card, DateProperty date) throws IOException;

        void addTask(Card card, String text) throws IOException;

        /** Changes the card's property of that kind, which the card gains when it has none. */
        <P extends Property> void add(Card card, PropertyKind<P> kind, java.util.function.Consumer<P> change) throws IOException;

        void addProperty(Card card, Property property) throws IOException;

        void setNoteColor(Card card, NoteColor color) throws IOException;

        boolean deleteCard(String id) throws IOException;
    }

    /** The editor of each track. */
    public interface Editors {
        Editor of(Track track) throws IOException;
    }

    /**
     * What accepting did: the tracks it changed and what it could not do, and the cards whose
     * videos or repository the app still has to fetch, with the Vídeos that take their video's title.
     */
    public record Outcome(Set<String> tracks, List<String> problems, boolean decks, Set<String> media,
                          Set<String> videoTitles) {
    }

    private static final String DEFAULT_STATE_COLOR = "#8e4ec6";

    private final Vault vault;
    private final Decks decks;
    private final Editors editors;
    /** The editors of the acceptance under way, each holding its edits together. */
    private final Set<Editor> together = new LinkedHashSet<>();
    private final Set<String> media = new LinkedHashSet<>();
    private final Set<String> videoTitles = new LinkedHashSet<>();

    public DraftApplier(Vault vault, Decks decks, Editors editors) {
        this.vault = vault;
        this.decks = decks;
        this.editors = editors;
    }

    private interface Accepting {
        void run(Set<String> tracks, List<String> problems, boolean[] touchedDecks) throws IOException;
    }

    /** One acceptance: whatever it does in a track is one step of that track's undo. */
    private Outcome accepting(Accepting body) throws IOException {
        Set<String> tracks = new LinkedHashSet<>();
        List<String> problems = new ArrayList<>();
        boolean[] touchedDecks = {false};
        media.clear();
        videoTitles.clear();
        try {
            body.run(tracks, problems, touchedDecks);
        } finally {
            together.forEach(Editor::endTogether);
            together.clear();
        }
        return new Outcome(tracks, problems, touchedDecks[0], Set.copyOf(media), Set.copyOf(videoTitles));
    }

    /** Accepts every change, in the order the AI proposed them. */
    public Outcome acceptAll(Draft draft) throws IOException {
        return accepting((tracks, problems, touchedDecks) -> {
            while (!draft.isEmpty()) {
                accept(draft, draft.changes().getFirst().id(), tracks, problems, touchedDecks);
            }
        });
    }

    /** Accepts one change, and before it those still in the draft that it names. */
    public Outcome accept(Draft draft, String changeId) throws IOException {
        return accept(draft, List.of(changeId));
    }

    /** Accepts these changes, in this order, as one acceptance. */
    public Outcome accept(Draft draft, List<String> changeIds) throws IOException {
        return accepting((tracks, problems, touchedDecks) -> {
            for (String id : changeIds) {
                accept(draft, id, tracks, problems, touchedDecks);
            }
        });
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
                String state = change.text("state") == null ? null : state(found.track(), change.text("state"));
                List<DateProperty> dates = dates(change.list("addDates"));
                at(found.track(), found.parent(), editor -> {
                    if (change.text("title") != null) {
                        editor.setTitle(card, change.text("title"));
                    }
                    for (Object id : change.list("removeDependencies")) {
                        if (card.dependencies().contains(String.valueOf(id))) {
                            editor.disconnect(String.valueOf(id), card.id());
                        }
                    }
                    connect(editor, level(found.track(), found.parent()), card, change.list("addDependencies"), problems);
                    if (state != null) {
                        editor.setState(card, state);
                    }
                    for (DateProperty date : dates) {
                        editor.addDate(card, date);
                    }
                    addTasks(editor, card, change.list("addTasks"));
                    addVideos(editor, card, change.list("addVideos"));
                    if (!change.list("addVideos").isEmpty()) {
                        media.add(card.id());
                    }
                    addWorks(editor, card, ProposedCard.works(change.list("addBibliography")));
                    if (change.text("text") != null) {
                        editor.addProperty(card, new TextProperty(ProposedCard.TEXT, change.text("text")));
                    }
                });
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
                Card card = found.card();
                List<Card> level = level(found.track(), found.parent());
                at(found.track(), found.parent(), editor -> {
                    // The chain is kept: its prerequisites pass to its dependents.
                    List<String> prerequisites = List.copyOf(card.dependencies());
                    for (Card dependent : List.copyOf(level)) {
                        if (dependent.dependencies().contains(card.id())) {
                            for (String prerequisite : prerequisites) {
                                if (level.stream().anyMatch(c -> c.id().equals(prerequisite))) {
                                    editor.connect(prerequisite, dependent.id());
                                }
                            }
                        }
                    }
                    editor.deleteCard(card.id());
                });
                yield null;
            }
            case CREATE_STATE -> {
                Track track = track(change.trackId());
                String color = change.text("color");
                StateOption state = new StateOption(UUID.randomUUID().toString(), change.text("name"),
                        color != null && color.matches("#[0-9a-fA-F]{6}") ? color : DEFAULT_STATE_COLOR,
                        change.text("category") == null ? StateOption.Category.IN_PROGRESS
                                : StateOption.Category.valueOf(change.text("category").toUpperCase(Locale.ROOT).replace('-', '_')));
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
        CardShape shape = change.text("shape") == null ? null : CardShape.fromKey(change.text("shape"));
        String state = change.text("state") == null ? null : state(track, change.text("state"));
        List<DateProperty> dates = dates(change.list("dates"));
        Card owner = parent;
        Card[] made = new Card[1];
        at(track, owner, editor -> {
            Card card = editor.createCard(change.text("title"), format, shape);
            made[0] = card;
            // The state last, as chosen by the user: the rules of the connections leave it as it is.
            connect(editor, level(track, owner), card, change.list("dependencies"), problems);
            if (state != null) {
                editor.setState(card, state);
            }
            for (DateProperty date : dates) {
                editor.addDate(card, date);
            }
            addTasks(editor, card, change.list("tasks"));
            // The rest as the card editor adds it: the videos and works join those of the card.
            for (Property property : ProposedCard.properties(change, true)) {
                switch (property) {
                    case VideosProperty videos -> addVideos(editor, card,
                            videos.videos().stream().map(v -> (Object) v.url()).toList());
                    case BibliographyProperty works -> addWorks(editor, card, works.works());
                    default -> editor.addProperty(card, property);
                }
            }
            if (change.text("color") != null) {
                editor.setNoteColor(card, NoteColor.fromKey(change.text("color")));
            }
        });
        Card card = made[0];
        if (!change.list("videos").isEmpty() || change.text("repository") != null) {
            media.add(card.id());
        }
        if (Boolean.TRUE.equals(change.fields().get("videoTitle"))) {
            videoTitles.add(card.id());
        }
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
            return new Outcome(Set.of(), List.of(), false, Set.of(), Set.of());
        }
        List<String> problems = new ArrayList<>();
        try {
            addFlashcards(change, List.of(change.list("flashcards").get(index)));
        } catch (McpException e) {
            problems.add(change.describe() + ": " + e.getMessage());
            draft.remove(changeId, false);
            return new Outcome(Set.of(), problems, true, Set.of(), Set.of());
        }
        refuseFlashcard(draft, changeId, index);
        return new Outcome(Set.of(), problems, true, Set.of(), Set.of());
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

    private interface Edits {
        void run(Editor editor) throws IOException;
    }

    /** Edits in a level of the track through its editor, which shows the level it had before. */
    private void at(Track track, Card parent, Edits edits) throws IOException {
        Editor editor = editors.of(track);
        if (together.add(editor)) {
            editor.beginTogether();
        }
        Card shown = editor.parent();
        editor.open(parent);
        try {
            edits.run(editor);
        } finally {
            editor.open(shown);
        }
    }

    private static String state(Track track, String stateId) {
        return track.option(stateId).map(StateOption::id)
                .orElseThrow(() -> new McpException("a trilha não tem o estado " + stateId));
    }

    private static void connect(Editor editor, List<Card> level, Card card, List<Object> dependencies,
                                List<String> problems) throws IOException {
        for (Object id : dependencies) {
            Card prerequisite = level.stream().filter(c -> c.id().equals(String.valueOf(id))).findFirst().orElse(null);
            if (prerequisite == null) {
                problems.add(card.title() + ": a dependência " + id + " não está no mesmo grafo e ficou de fora");
            } else if (!editor.connect(prerequisite.id(), card.id())) {
                problems.add(card.title() + ": depender de " + prerequisite.title() + " faria um ciclo e ficou de fora");
            }
        }
    }

    private static void addVideos(Editor editor, Card card, List<Object> urls) throws IOException {
        for (Object url : urls) {
            editor.add(card, PropertyKind.VIDEOS, p -> p.add(String.valueOf(url).strip()));
        }
    }

    private static void addWorks(Editor editor, Card card, List<BibliographyProperty.Work> works) throws IOException {
        if (!works.isEmpty()) {
            editor.add(card, PropertyKind.BIBLIOGRAPHY, p -> works.forEach(p::add));
        }
    }

    static List<DateProperty> dates(List<Object> dates) {
        List<DateProperty> read = new ArrayList<>();
        for (Object item : dates) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            try {
                String name = map.get("name") instanceof String n && !n.isBlank() ? n.strip() : "Data";
                LocalDate day = LocalDate.parse(String.valueOf(map.get("day")).strip());
                LocalTime time = map.get("time") instanceof String t && !t.isBlank() ? LocalTime.parse(t.strip()) : null;
                LocalTime end = map.get("end") instanceof String e && !e.isBlank() ? LocalTime.parse(e.strip()) : null;
                read.add(time == null ? DateProperty.onDay(name, day)
                        : end == null ? DateProperty.at(name, day, time) : DateProperty.between(name, day, time, end));
            } catch (DateTimeParseException e) {
                throw new McpException("data inválida: " + map);
            }
        }
        return read;
    }

    private static void addTasks(Editor editor, Card card, List<Object> tasks) throws IOException {
        for (Object task : tasks) {
            String text = String.valueOf(task);
            if (!text.isBlank()) {
                editor.addTask(card, text.strip());
            }
        }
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
        // The note as it was goes to the system trash first: accepting the AI's text can be undone from there.
        if (Files.exists(file)) {
            String before = Files.readString(file, StandardCharsets.UTF_8);
            if (before.equals(content)) {
                return;
            }
            if (!before.isBlank() && !before.equals(Vault.noteTemplate(track, card.title(), NoteFormat.of(card.notePath())))) {
                try {
                    Trash.move(file);
                } catch (IOException noTrash) {
                    // Without a trash, a copy beside it, out of the explorer (hidden).
                    Files.copy(file, file.resolveSibling("." + file.getFileName() + ".antes-da-ia"),
                            StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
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
                if (ProposedCard.fields(ProposedCard.shape(change)).contains(ProposedCard.Field.NOTE)) {
                    fields.put("note", "Nota");
                }
                fields.put("text", "Texto");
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
