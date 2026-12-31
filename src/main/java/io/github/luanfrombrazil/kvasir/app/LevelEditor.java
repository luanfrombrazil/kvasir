package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.graph.layout.dependency.Columns;
import io.github.luanfrombrazil.kvasir.note.NoteFormat;
import io.github.luanfrombrazil.kvasir.property.Properties;
import io.github.luanfrombrazil.kvasir.property.Property;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.property.SelectionProperty;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.track.Connections;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.StateRules;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Applies the user's edits to one level of a track: saves them, runs the automatic state
 * rules and keeps the undo history. Knows nothing about the screen.
 */
public final class LevelEditor implements io.github.luanfrombrazil.kvasir.mcp.DraftApplier.Editor {

    private interface Step {
        void run() throws IOException;
    }

    private record StateValue(String option, String previous) {
    }

    private record StoredProperty(String kind, Map<String, Object> data) {
    }

    /**
     * @param chosenByUser a card whose state the user has just picked: the rules leave it alone
     */
    /** One step of the undo; wrote holds the ids of the cards it wrote, filled as it is done. */
    private record Edit(Step apply, Step revert, Map<Card, StateValue> statesBefore, Card chosenByUser,
                        Set<String> wrote) {

        Edit(Step apply, Step revert, Map<Card, StateValue> statesBefore, Card chosenByUser) {
            this(apply, revert, statesBefore, chosenByUser, new HashSet<>());
        }
    }

    private static final double PLACED_FILE_STEP = 40;

    private final Vault vault;
    private final Track track;
    private final Deque<Edit> undoStack = new ArrayDeque<>();
    private final Deque<Edit> redoStack = new ArrayDeque<>();
    private Card parent;
    /** The edits made since beginTogether, kept to become one step; null outside of it. */
    private List<Edit> together;
    private int togetherDepth;

    public LevelEditor(Vault vault, Track track) throws IOException {
        this.vault = vault;
        this.track = track;
        saveRuleChanges(null);
    }

    @Override
    public void beginTogether() {
        if (togetherDepth++ == 0) {
            together = new ArrayList<>();
        }
    }

    /** The edits made since beginTogether become one step of the undo, in their order. */
    @Override
    public void endTogether() {
        if (togetherDepth == 0 || --togetherDepth > 0) {
            return;
        }
        List<Edit> done = List.copyOf(together);
        together = null;
        if (done.isEmpty()) {
            return;
        }
        undoStack.push(new Edit(
                () -> {
                    for (Edit edit : done) {
                        edit.apply().run();
                        saveRuleChanges(edit.chosenByUser());
                    }
                },
                () -> {
                    for (int i = done.size() - 1; i >= 0; i--) {
                        done.get(i).revert().run();
                    }
                },
                done.getFirst().statesBefore(), null, wroteBy(done)));
        redoStack.clear();
    }

    private static Set<String> wroteBy(List<Edit> edits) {
        Set<String> wrote = new HashSet<>();
        edits.forEach(edit -> wrote.addAll(edit.wrote()));
        return wrote;
    }

    public Track track() {
        return track;
    }

    /** The card whose inner graph is open, or null at the root of the track. */
    public Card parent() {
        return parent;
    }

    public void open(Card newParent) {
        parent = newParent;
    }

    public List<Card> level() {
        return parent == null ? track.cards() : parent.innerCards();
    }

    public Card createCard(String title, double[] fixedPoint) throws IOException {
        return createCard(title, fixedPoint, null);
    }

    /**
     * Novo › with a type (D-117): the card is born with it, in one step that one Ctrl Z undoes.
     *
     * @param typeId {@link #NEW_SHAPE} and the type's key, {@link #NEW_VIDEO}, or null for a plain card
     */
    public Card createCard(String title, double[] fixedPoint, String typeId) throws IOException {
        CardShape shape = typeId != null && typeId.startsWith(NEW_SHAPE)
                ? CardShape.fromKey(typeId.substring(NEW_SHAPE.length())) : null;
        return createCard(title, fixedPoint, shape, null);
    }

    /** A card of the open level with a note of this format (null: the track's) and this shape (null: plain). */
    @Override
    public Card createCard(String title, io.github.luanfrombrazil.kvasir.note.NoteFormat format, CardShape shape)
            throws IOException {
        return createCard(title, null, shape, format);
    }

    private Card createCard(String title, double[] fixedPoint, CardShape shape,
                            io.github.luanfrombrazil.kvasir.note.NoteFormat format) throws IOException {
        Card owner = parent;
        Card[] created = new Card[1];
        byte[][] note = new byte[1][];
        perform(new Edit(
                () -> {
                    if (created[0] == null) {
                        created[0] = format == null ? vault.createCard(track, owner, title)
                                : vault.createCard(track, owner, title, format);
                        created[0].setFixedPoint(fixedPoint);
                        if (shape != null) {
                            // Novo › Atividade, Módulo, Nota or Vídeo: a blank card in that shape.
                            created[0].setShape(shape);
                        }
                        vault.saveCard(track, created[0], owner);
                    } else {
                        vault.restoreCard(track, owner, created[0], note[0]);
                    }
                },
                () -> note[0] = vault.deleteCard(track, owner, created[0]),
                snapshot(), null));
        return created[0];
    }

    /**
     * Duplicar (Ctrl D): a copy of the card beside it, with its type, shape, properties, links and
     * the text of its note, but no connections. A card with an inner graph is not copied.
     *
     * @return the copy, or null when the card cannot be copied
     */
    public Card duplicate(Card original) throws IOException {
        if (!original.innerCards().isEmpty() || !level().contains(original)) {
            return null;
        }
        Card owner = parent;
        String title = original.title() + " (cópia)";
        java.nio.file.Path originalNote = vault.notePath(original);
        // A Markdown note is copied as it is; a LaTeX one gets the title of the copy.
        NoteFormat format = NoteFormat.of(originalNote);
        String text = java.nio.file.Files.exists(originalNote)
                ? java.nio.file.Files.readString(originalNote, java.nio.charset.StandardCharsets.UTF_8) : null;
        String note = format == NoteFormat.MD ? (text == null ? "" : text)
                : io.github.luanfrombrazil.kvasir.note.NoteDocument.compose(track.preamble(), title, text == null
                ? io.github.luanfrombrazil.kvasir.note.NoteDocument.EMPTY_SOURCE
                : io.github.luanfrombrazil.kvasir.note.NoteDocument.source(text));
        Card[] created = new Card[1];
        byte[][] deleted = new byte[1][];
        perform(new Edit(
                () -> {
                    if (created[0] == null) {
                        Card copy = vault.createCard(track, owner, title, format);
                        copy.setShape(original.shape());
                        copy.setNoteColor(original.noteColor());
                        copy.properties().clear();
                        original.properties().forEach(p ->
                                Properties.fromData(p.kind(), p.toData()).ifPresent(copy.properties()::add));
                        copy.links().addAll(original.links());
                        double[] point = original.fixedPoint();
                        if (point != null) {
                            copy.setFixedPoint(new double[]{point[0] + 40, point[1] + 40});
                        }
                        java.nio.file.Files.writeString(vault.notePath(copy), note, java.nio.charset.StandardCharsets.UTF_8);
                        vault.saveCard(track, copy, owner);
                        created[0] = copy;
                    } else {
                        vault.restoreCard(track, owner, created[0], deleted[0]);
                    }
                },
                () -> deleted[0] = vault.deleteCard(track, owner, created[0]),
                snapshot(), null));
        return created[0];
    }

    /**
     * Importar cards (G-6): the cards of a .zip of Exportar cards come into this level, a Módulo
     * with its inner graph; undone, they go away again.
     *
     * @return the cards made in this level
     */
    public List<Card> importCards(List<io.github.luanfrombrazil.kvasir.vault.CardPackage.Entry> entries) throws IOException {
        Card owner = parent;
        List<Card> made = new ArrayList<>();
        perform(new Edit(
                () -> {
                    made.clear();
                    made.addAll(io.github.luanfrombrazil.kvasir.vault.CardPackage.bring(vault, track, owner, entries));
                },
                () -> {
                    for (Card card : made) {
                        deleteTree(owner, card);
                    }
                },
                snapshot(), null));
        return List.copyOf(made);
    }

    /** A card brought in goes away with its inner graph, the cards inside first. */
    private void deleteTree(Card owner, Card card) throws IOException {
        for (Card inner : List.copyOf(card.innerCards())) {
            deleteTree(card, inner);
        }
        vault.deleteCard(track, owner, card);
    }

    /**
     * Recortar and Colar: a card of this level goes into the inner graph of another card of the
     * track, or to its root. Its connections stay behind and the chain is relinked (D-51).
     *
     * @param to the card that receives it, or null for the root
     * @return false for a card with an inner graph, or one that is already there
     */
    public boolean moveToLevel(Card card, Card to) throws IOException {
        Card from = parent;
        List<Card> source = level();
        if (!card.innerCards().isEmpty() || card == to || from == to || !source.contains(card)) {
            return false;
        }
        Map<Card, Set<String>> before = new HashMap<>();
        source.forEach(c -> before.put(c, new java.util.LinkedHashSet<>(c.dependencies())));
        double[] fixed = card.fixedPoint();
        Integer column = card.column();
        Relinked relinked = new Relinked();
        perform(new Edit(
                () -> {
                    Connections.removeKeepingChain(source, card);
                    card.setFixedPoint(null);
                    card.setColumn(null);
                    Map<Card, String> paths = notePaths(List.of(card));
                    vault.moveCardWithin(track, from, card, to);
                    vault.saveCards(track, source);
                    relink(paths, source, relinked);
                },
                () -> {
                    Map<Card, String> paths = notePaths(List.of(card));
                    vault.moveCardWithin(track, to, card, from, relinked.names.get(card));
                    before.forEach((c, deps) -> {
                        c.dependencies().clear();
                        c.dependencies().addAll(deps);
                    });
                    card.setFixedPoint(fixed);
                    card.setColumn(column);
                    vault.saveCards(track, source);
                    relinkBack(paths, relinked);
                },
                snapshot(), null));
        return true;
    }

    /** The file names the cards had and the notes whose links a move rewrote, to be put back by the undo. */
    private static final class Relinked {
        private final Map<Card, String> names = new HashMap<>();
        private final List<java.nio.file.Path> byPath = new ArrayList<>();
        private final List<java.nio.file.Path> byName = new ArrayList<>();
    }

    private static Map<Card, String> notePaths(List<Card> cards) {
        Map<Card, String> paths = new java.util.LinkedHashMap<>();
        cards.forEach(c -> paths.put(c, io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(c.notePath())));
        return paths;
    }

    private static String fileName(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /**
     * After cards went to another folder: a link written with a card's old path takes the new one
     * in every note of the track, and when the file name had to change too, a link by the name
     * takes the new name in the notes of the level the card left.
     */
    private void relink(Map<Card, String> oldPaths, List<Card> left, Relinked relinked) throws IOException {
        Map<String, String> byPath = new java.util.LinkedHashMap<>();
        Map<String, String> byName = new java.util.LinkedHashMap<>();
        relinked.names.clear();
        oldPaths.forEach((card, old) -> {
            relinked.names.put(card, fileName(old));
            String now = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
            if (!now.equals(old)) {
                byPath.put(old, now);
            }
            if (!fileName(now).equals(fileName(old))) {
                byName.put(fileName(old), fileName(now));
            }
        });
        relinked.byPath.clear();
        relinked.byName.clear();
        if (!byPath.isEmpty()) {
            relinked.byPath.addAll(vault.replaceLinks(track, byPath, null));
        }
        if (!byName.isEmpty()) {
            relinked.byName.addAll(vault.replaceLinks(track, byName, left.stream()
                    .filter(c -> !oldPaths.containsKey(c)).map(vault::notePath).toList()));
        }
    }

    /** Puts back what relink rewrote, once the cards are back where they were. */
    private void relinkBack(Map<Card, String> movedPaths, Relinked relinked) throws IOException {
        Map<String, String> byPath = new java.util.LinkedHashMap<>();
        Map<String, String> byName = new java.util.LinkedHashMap<>();
        movedPaths.forEach((card, moved) -> {
            String now = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
            byPath.put(moved, now);
            byName.put(fileName(moved), fileName(now));
        });
        vault.replaceLinks(track, byPath, relinked.byPath);
        vault.replaceLinks(track, byName, relinked.byName);
    }

    /**
     * Agrupar num Módulo novo: the cards go into the inner graph of a new Módulo card, keeping
     * the connections among them. What came into them from outside comes into the Módulo, and
     * what left them leaves the Módulo, unless it would close a cycle. Cards with an inner graph
     * stay where they are.
     *
     * @return the Módulo, or null when none of the cards can move
     */
    public Card groupIntoModule(List<Card> chosen) throws IOException {
        Card owner = parent;
        List<Card> level = level();
        List<Card> moving = chosen.stream().filter(c -> c.innerCards().isEmpty() && level.contains(c)).distinct().toList();
        if (moving.isEmpty()) {
            return null;
        }
        Set<String> ids = new HashSet<>();
        moving.forEach(c -> ids.add(c.id()));
        Map<Card, Set<String>> before = new HashMap<>();
        level.forEach(c -> before.put(c, new java.util.LinkedHashSet<>(c.dependencies())));
        Map<Card, double[]> fixedBefore = new HashMap<>();
        Map<Card, Integer> columnBefore = new HashMap<>();
        moving.forEach(c -> {
            fixedBefore.put(c, c.fixedPoint());
            columnBefore.put(c, c.column());
        });
        double[] point = moving.stream().map(Card::fixedPoint).filter(Objects::nonNull).findFirst().orElse(null);
        Card[] module = new Card[1];
        Relinked relinked = new Relinked();
        perform(new Edit(
                () -> {
                    Map<Card, String> paths = notePaths(moving);
                    module[0] = vault.createCard(track, owner, "Módulo");
                    module[0].setShape(CardShape.CONTAINER);
                    Set<String> prerequisites = new java.util.LinkedHashSet<>();
                    moving.forEach(c -> c.dependencies().stream().filter(d -> !ids.contains(d)).forEach(prerequisites::add));
                    List<Card> dependents = level.stream()
                            .filter(c -> !ids.contains(c.id()) && c != module[0] && c.dependencies().stream().anyMatch(ids::contains))
                            .toList();
                    for (Card c : moving) {
                        c.dependencies().removeIf(d -> !ids.contains(d));
                        c.setFixedPoint(null);
                        c.setColumn(null);
                    }
                    dependents.forEach(c -> c.dependencies().removeAll(ids));
                    module[0].dependencies().addAll(prerequisites);
                    if (prerequisites.isEmpty()) {
                        module[0].setFixedPoint(point);
                    }
                    for (Card dependent : dependents) {
                        if (Connections.canConnect(level, module[0], dependent)) {
                            dependent.dependencies().add(module[0].id());
                        }
                    }
                    for (Card c : moving) {
                        vault.moveCardWithin(track, owner, c, module[0]);
                    }
                    vault.saveCards(track, level);
                    vault.saveCards(track, moving);
                    relink(paths, level, relinked);
                },
                () -> {
                    Map<Card, String> paths = notePaths(moving);
                    for (Card c : moving) {
                        vault.moveCardWithin(track, module[0], c, owner, relinked.names.get(c));
                    }
                    relinkBack(paths, relinked);
                    vault.deleteCard(track, owner, module[0]);
                    before.forEach((c, deps) -> {
                        c.dependencies().clear();
                        c.dependencies().addAll(deps);
                    });
                    fixedBefore.forEach(Card::setFixedPoint);
                    columnBefore.forEach(Card::setColumn);
                    vault.saveCards(track, level);
                },
                snapshot(), null));
        return module[0];
    }

    /** Novo › a shape: not a type, only a blank card with that shape ("shape:task"). */
    static final String NEW_SHAPE = "shape:";
    static final String NEW_VIDEO = NEW_SHAPE + CardShape.VIDEO.key();

    /** Files dropped on a card: added to the vault and linked to the card by hand. */
    public void addFiles(Card card, List<java.nio.file.Path> files, boolean move) throws IOException {
        List<io.github.luanfrombrazil.kvasir.vault.FileElement> added = new ArrayList<>();
        List<Card> touched = List.of(card);
        perform(new Edit(
                () -> {
                    added.clear();
                    for (java.nio.file.Path file : files) {
                        var element = vault.addFile(card, file, move);
                        added.add(element);
                        card.links().add(element.id());
                    }
                    vault.saveCards(track, touched);
                },
                () -> {
                    for (int i = 0; i < added.size(); i++) {
                        card.links().remove(added.get(i).id());
                        vault.removeFile(added.get(i), files.get(i));
                    }
                    vault.saveCards(track, touched);
                },
                snapshot(), null));
    }

    /** Files dropped on empty space: each one placed there on its own, slightly apart. */
    public void placeFiles(List<java.nio.file.Path> files, boolean move, double x, double y) throws IOException {
        Card owner = parent;
        List<io.github.luanfrombrazil.kvasir.vault.FileElement> added = new ArrayList<>();
        perform(new Edit(
                () -> {
                    added.clear();
                    for (int i = 0; i < files.size(); i++) {
                        added.add(vault.placeFile(track, owner, files.get(i), move,
                                new double[]{x + i * PLACED_FILE_STEP, y + i * PLACED_FILE_STEP}));
                    }
                },
                () -> {
                    for (int i = 0; i < added.size(); i++) {
                        vault.removeFile(added.get(i), files.get(i));
                    }
                },
                snapshot(), null));
    }

    /** Takes a placed file out of the graph and out of the cards linked to it. The file stays on disk. */
    public void forgetFile(String elementId) throws IOException {
        var element = vault.elements().get(elementId);
        if (element == null) {
            return;
        }
        List<Card> linking = new ArrayList<>();
        CardTree.all(track.cards()).forEach(card -> {
            if (card.links().contains(elementId)) {
                linking.add(card);
            }
        });
        perform(new Edit(
                () -> {
                    vault.forgetFile(element);
                    linking.forEach(card -> card.links().remove(elementId));
                    vault.saveCards(track, linking);
                },
                () -> {
                    vault.saveElement(element);
                    linking.forEach(card -> card.links().add(elementId));
                    vault.saveCards(track, linking);
                },
                snapshot(), null));
    }

    /** Links a card to a file or to another card: only a link, never a dependency. */
    public void link(Card card, String otherId) throws IOException {
        if (card.links().contains(otherId)) {
            return;
        }
        List<Card> touched = List.of(card);
        perform(new Edit(
                () -> {
                    card.links().add(otherId);
                    vault.saveCards(track, touched);
                },
                () -> {
                    card.links().remove(otherId);
                    vault.saveCards(track, touched);
                },
                snapshot(), null));
    }

    /** Takes off a link made by hand, whichever card holds it; a link written in a note stays. */
    public boolean unlink(String a, String b) throws IOException {
        Card first = inLevel(level(), a);
        Card second = inLevel(level(), b);
        Card holder = first != null && first.links().contains(b) ? first
                : second != null && second.links().contains(a) ? second : null;
        if (holder == null) {
            return false;
        }
        String other = holder == first ? b : a;
        List<Card> touched = List.of(holder);
        perform(new Edit(
                () -> {
                    holder.links().remove(other);
                    vault.saveCards(track, touched);
                },
                () -> {
                    holder.links().add(other);
                    vault.saveCards(track, touched);
                },
                snapshot(), null));
        return true;
    }

    /** Whether the link between the two was made by hand, and so can be taken off. */
    public boolean linkedByHand(String a, String b) {
        Card first = inLevel(level(), a);
        Card second = inLevel(level(), b);
        return first != null && first.links().contains(b) || second != null && second.links().contains(a);
    }

    /** Whether the connection can turn the other way without closing a cycle. */
    public boolean canReverse(String prerequisiteId, String dependentId) {
        List<Card> level = level();
        Card prerequisite = inLevel(level, prerequisiteId);
        Card dependent = inLevel(level, dependentId);
        if (prerequisite == null || dependent == null || !dependent.dependencies().contains(prerequisiteId)) {
            return false;
        }
        List<String> before = List.copyOf(dependent.dependencies());
        dependent.dependencies().remove(prerequisiteId);
        try {
            return Connections.canConnect(level, dependent, prerequisite);
        } finally {
            dependent.dependencies().clear();
            dependent.dependencies().addAll(before);
        }
    }

    /** Inverter direção: the dependent becomes the prerequisite; Ctrl Z turns it back. */
    public boolean reverse(String prerequisiteId, String dependentId) throws IOException {
        if (!canReverse(prerequisiteId, dependentId)) {
            return false;
        }
        Card prerequisite = find(level(), prerequisiteId);
        Card dependent = find(level(), dependentId);
        List<String> dependentBefore = List.copyOf(dependent.dependencies());
        List<String> prerequisiteBefore = List.copyOf(prerequisite.dependencies());
        List<Card> touched = List.of(prerequisite, dependent);
        perform(new Edit(
                () -> {
                    dependent.dependencies().remove(prerequisiteId);
                    prerequisite.dependencies().add(dependentId);
                    vault.saveCards(track, touched);
                },
                () -> {
                    dependent.dependencies().clear();
                    dependent.dependencies().addAll(dependentBefore);
                    prerequisite.dependencies().clear();
                    prerequisite.dependencies().addAll(prerequisiteBefore);
                    vault.saveCards(track, touched);
                },
                snapshot(), null));
        return true;
    }

    /** A ghost became a card: it goes into the inner graph of the card whose heading it was. */
    public Card createInnerCard(Card owner, String title) throws IOException {
        Card open = parent;
        parent = owner;
        try {
            return createCard(title, null);
        } finally {
            parent = open;
        }
    }

    /**
     * A suggestion taken (a section of the note): a card of its own beside the one that suggested
     * it, in the same graph, each linked to the other. One Ctrl Z takes it all back.
     */
    public Card createFromSuggestion(Card from, String title) throws IOException {
        Card owner = parent;
        Card[] created = new Card[1];
        byte[][] note = new byte[1][];
        List<Card> suggesting = List.of(from);
        perform(new Edit(
                () -> {
                    if (created[0] == null) {
                        created[0] = vault.createCard(track, owner, title);
                    } else {
                        vault.restoreCard(track, owner, created[0], note[0]);
                    }
                    if (!created[0].links().contains(from.id())) {
                        created[0].links().add(from.id());
                    }
                    from.links().add(created[0].id());
                    vault.saveCard(track, created[0], owner);
                    vault.saveCards(track, suggesting);
                },
                () -> {
                    from.links().remove(created[0].id());
                    vault.saveCards(track, suggesting);
                    note[0] = vault.deleteCard(track, owner, created[0]);
                },
                snapshot(), null));
        return created[0];
    }

    /**
     * A ghost post-it taken: the note of the reader becomes a Nota beside the card whose note names it,
     * in the same graph. Its file is named by the note's id, so the \nota{…} of that card links to it.
     */
    public Card createBookNote(String id, String note, String quote, String work) throws IOException {
        Card owner = parent;
        Card[] created = new Card[1];
        byte[][] content = new byte[1][];
        perform(new Edit(
                () -> {
                    if (created[0] == null) {
                        created[0] = vault.createBookNote(track, owner, id, note, quote, work);
                    } else {
                        vault.restoreCard(track, owner, created[0], content[0]);
                    }
                },
                () -> content[0] = vault.deleteCard(track, owner, created[0]),
                snapshot(), null));
        return created[0];
    }

    public void refuseSection(Card card, String title) throws IOException {
        editCard(card, c -> c.refusedSections().add(title), false);
    }

    /** @return false if the connection is not allowed; nothing changes then */
    public boolean connect(String prerequisiteId, String dependentId) throws IOException {
        List<Card> level = level();
        Card prerequisite = find(level, prerequisiteId);
        Card dependent = find(level, dependentId);
        if (!Connections.canConnect(level, prerequisite, dependent)) {
            return false;
        }
        double[] prerequisitePoint = prerequisite.fixedPoint();
        double[] dependentPoint = dependent.fixedPoint();
        // The new prerequisite goes right before the dependent, and its chain steps left with it (D-83).
        Map<Card, Integer> columnsAfter = new HashMap<>();
        Columns.forConnection(TrackGraphBridge.build(track, level, c -> "").graph(), prerequisiteId, dependentId)
                .forEach((id, column) -> columnsAfter.put(find(level, id), column));
        Map<Card, Integer> columnsBefore = new HashMap<>();
        columnsAfter.keySet().forEach(card -> columnsBefore.put(card, card.column()));
        Set<Card> touchedSet = new java.util.LinkedHashSet<>(List.of(prerequisite, dependent));
        touchedSet.addAll(columnsAfter.keySet());
        List<Card> touched = List.copyOf(touchedSet);
        perform(new Edit(
                () -> {
                    Connections.connect(level, prerequisite, dependent);
                    columnsAfter.forEach(Card::setColumn);
                    vault.saveCards(track, touched);
                },
                () -> {
                    Connections.disconnect(prerequisite, dependent);
                    prerequisite.setFixedPoint(prerequisitePoint);
                    dependent.setFixedPoint(dependentPoint);
                    columnsBefore.forEach(Card::setColumn);
                    vault.saveCards(track, touched);
                },
                snapshot(), null));
        return true;
    }

    /** Whether one of the two cards of the level depends directly on the other. */
    public boolean linked(String a, String b) {
        Card first = inLevel(level(), a);
        Card second = inLevel(level(), b);
        return first != null && second != null
                && (second.dependencies().contains(a) || first.dependencies().contains(b));
    }

    /**
     * Undoes the dependency between the two cards, whichever way it goes; the states follow, and
     * Ctrl Z brings it back.
     *
     * @return false when there was none
     */
    public boolean disconnect(String a, String b) throws IOException {
        if (!linked(a, b)) {
            return false;
        }
        Card first = find(level(), a);
        Card second = find(level(), b);
        Card dependent = second.dependencies().contains(a) ? second : first;
        Card prerequisite = dependent == second ? first : second;
        List<Card> touched = List.of(dependent);
        perform(new Edit(
                () -> {
                    Connections.disconnect(prerequisite, dependent);
                    vault.saveCards(track, touched);
                },
                () -> {
                    dependent.dependencies().add(prerequisite.id());
                    vault.saveCards(track, touched);
                },
                snapshot(), null));
        return true;
    }

    /** Devolver à disposição: the card leaves the point and the column it was put in, and the layout places it. */
    public void release(Card card) throws IOException {
        Integer column = card.column();
        double[] point = card.fixedPoint();
        if (column == null && point == null) {
            return;
        }
        List<Card> touched = List.of(card);
        perform(new Edit(
                () -> {
                    card.setColumn(null);
                    card.setFixedPoint(null);
                    vault.saveCards(track, touched);
                },
                () -> {
                    card.setColumn(column);
                    card.setFixedPoint(point);
                    vault.saveCards(track, touched);
                },
                snapshot(), null));
    }

    /** The column the user dragged the card to in the dependency layout; null lets the layout choose (D-83). */
    public void setColumn(Card card, Integer column) throws IOException {
        Integer before = card.column();
        double[] pointBefore = card.fixedPoint();
        if (Objects.equals(before, column) && (column == null || pointBefore == null)) {
            return;
        }
        List<Card> touched = List.of(card);
        perform(new Edit(
                () -> {
                    card.setColumn(column);
                    // A loose card dragged into a column leaves the point where it was created.
                    if (column != null) {
                        card.setFixedPoint(null);
                    }
                    vault.saveCards(track, touched);
                },
                () -> {
                    card.setColumn(before);
                    card.setFixedPoint(pointBefore);
                    vault.saveCards(track, touched);
                },
                snapshot(), null));
    }

    /**
     * Deletes the card and, with it, its whole inner graph; every note goes to the system trash
     * (D-34). One Ctrl Z brings them all back, in their places.
     *
     * @return true; kept for the callers that once had to handle a card that could not go
     */
    public boolean deleteCard(String id) throws IOException {
        Card owner = parent;
        List<Card> level = level();
        Card card = find(level, id);
        List<Card> dependents = level.stream().filter(c -> c.dependencies().contains(id)).toList();
        List<Card[]> removed = new ArrayList<>();
        List<byte[]> notes = new ArrayList<>();
        perform(new Edit(
                () -> {
                    removed.clear();
                    notes.clear();
                    removeDeep(owner, card, removed, notes);
                    dependents.forEach(c -> c.dependencies().remove(id));
                    vault.saveCards(track, dependents);
                },
                () -> {
                    // The card comes back first, then what was inside it, in the order it had.
                    for (int i = removed.size() - 1; i >= 0; i--) {
                        vault.restoreCard(track, removed.get(i)[0], removed.get(i)[1], notes.get(i));
                    }
                    dependents.forEach(c -> c.dependencies().add(id));
                    vault.saveCards(track, dependents);
                },
                snapshot(), null));
        return true;
    }

    /** The inner cards first, the last one first, so that undoing in reverse keeps their order. */
    private void removeDeep(Card owner, Card card, List<Card[]> removed, List<byte[]> notes) throws IOException {
        List<Card> inner = card.innerCards();
        for (int i = inner.size() - 1; i >= 0; i--) {
            removeDeep(card, inner.get(i), removed, notes);
        }
        notes.add(vault.deleteCard(track, owner, card));
        removed.add(new Card[]{owner, card});
    }

    /**
     * Moves a card of this track, from the given level, to the root of another track (2.4): its
     * connections leave with it and the chain is relinked, its prerequisites passing to its
     * dependents. The state keeps its category, and a type or selection the other track does not
     * have is matched by name or left out. Undo puts everything back.
     *
     * @return false for a card with an inner graph, which cannot move yet
     */
    public boolean moveToTrack(Card owner, Card card, Track to) throws IOException {
        if (!card.innerCards().isEmpty() || to == track) {
            return false;
        }
        List<Card> from = owner == null ? track.cards() : owner.innerCards();
        Map<Card, Set<String>> dependenciesBefore = new HashMap<>();
        from.forEach(c -> dependenciesBefore.put(c, new java.util.LinkedHashSet<>(c.dependencies())));
        // Kept as data, because the state property is changed in place when the card moves.
        List<StoredProperty> propertiesBefore = new ArrayList<>();
        card.properties().forEach(p -> propertiesBefore.add(new StoredProperty(p.kind(), p.toData())));
        String noteBefore = Vault.baseName(card);
        double[] fixedBefore = card.fixedPoint();
        Integer columnBefore = card.column();
        perform(new Edit(
                () -> {
                    // The note moves first: a move refused leaves the card and the connections as they were.
                    vault.moveCard(track, owner, card, to, null);
                    Connections.removeKeepingChain(from, card);
                    adoptTrackValues(card, to);
                    card.setFixedPoint(null);
                    card.setColumn(null);
                    vault.saveCards(to, List.of(card));
                    StateRules.reevaluate(to, null).forEach(change -> {
                        try {
                            vault.saveCards(to, List.of(change.card()));
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    });
                    vault.saveCards(track, from);
                },
                () -> {
                    // Back to its level, the folder of its Módulo, with the name its note had.
                    vault.moveCard(to, null, card, track, owner, noteBefore);
                    card.properties().clear();
                    propertiesBefore.forEach(p -> Properties.fromData(p.kind(), p.data()).ifPresent(card.properties()::add));
                    card.setFixedPoint(fixedBefore);
                    card.setColumn(columnBefore);
                    dependenciesBefore.forEach((c, deps) -> {
                        c.dependencies().clear();
                        c.dependencies().addAll(deps);
                    });
                    vault.saveCards(track, from);
                },
                snapshot(), null));
        return true;
    }

    /** States by category and selections by name: what the other track calls the same thing. */
    private void adoptTrackValues(Card card, Track to) {
        if (track.states().isEmpty() && card.property(StateProperty.class).isEmpty()) {
            // Out of the inbox, which has no states.
            to.firstOption(io.github.luanfrombrazil.kvasir.track.StateOption.Category.AVAILABLE)
                    .ifPresent(option -> card.properties().add(new StateProperty(option.id())));
        }
        card.property(StateProperty.class).ifPresent(state -> {
            var category = track.option(state.optionId()).map(io.github.luanfrombrazil.kvasir.track.StateOption::category);
            var target = to.option(state.optionId()).or(() -> category.flatMap(to::firstOption));
            if (target.isPresent()) {
                state.setOptionId(target.get().id());
            } else {
                card.properties().remove(state);
            }
        });
        card.properties().replaceAll(property -> {
            if (!(property instanceof SelectionProperty selection)) {
                return property;
            }
            var mine = track.selections().stream().filter(s -> s.id().equals(selection.selectionId())).findFirst();
            var theirs = mine.flatMap(m -> to.selections().stream().filter(s -> s.name().equals(m.name())).findFirst());
            var optionName = mine.flatMap(m -> m.options().stream()
                    .filter(o -> o.id().equals(selection.optionId())).map(Selection.Option::name).findFirst());
            var option = theirs.flatMap(t -> optionName.flatMap(n -> t.options().stream()
                    .filter(o -> o.name().equals(n)).findFirst()));
            return theirs.isPresent() && option.isPresent()
                    ? new SelectionProperty(theirs.get().id(), option.get().id()) : null;
        });
        card.properties().removeIf(Objects::isNull);
    }

    /** The title renames the note too, and the links to it in the other notes are rewritten (D-49). */
    public void setTitle(Card card, String title) throws IOException {
        String oldTitle = card.title();
        String oldBase = Vault.baseName(card);
        String oldPath = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
        String newBase = vault.freeNoteName(card, title);
        List<java.nio.file.Path> rewritten = new ArrayList<>();
        perform(new Edit(
                () -> {
                    card.setTitle(title);
                    try {
                        // Written with the note's new name; a rename refused leaves the title as it was.
                        vault.renameNote(track, card, newBase);
                    } catch (IOException refused) {
                        card.setTitle(oldTitle);
                        throw refused;
                    }
                    String newPath = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
                    rewritten.clear();
                    rewritten.addAll(vault.replaceLinks(track, linkRenames(oldPath, newPath, oldBase, newBase), null));
                },
                () -> {
                    String newPath = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
                    card.setTitle(oldTitle);
                    vault.renameNote(track, card, oldBase);
                    vault.replaceLinks(track, linkRenames(newPath, oldPath, newBase, oldBase), rewritten);
                },
                snapshot(), null));
    }

    /** The full path first, so a link written with it is not touched by the short name. */
    private static Map<String, String> linkRenames(String fromPath, String toPath, String fromBase, String toBase) {
        Map<String, String> renames = new java.util.LinkedHashMap<>();
        renames.put(fromPath, toPath);
        renames.put(fromBase, toBase);
        return renames;
    }

    /** The type of this card (D-105, D-117), when the card can have it (D-111). */
    public void setShape(Card card, CardShape shape) throws IOException {
        if (!ShapeRules.allowed(card, shape)) {
            return;
        }
        editCard(card, c -> c.setShape(shape), false);
    }

    /** @param color the note's color, or null for grey */
    public void setNoteColor(Card card, NoteColor color) throws IOException {
        editCard(card, c -> c.setNoteColor(color), false);
    }

    /** @param optionId the new state, or null for a card with no state */
    public void setState(Card card, String optionId) throws IOException {
        editCard(card, c -> replace(c, StateProperty.class::isInstance,
                optionId == null ? null : new StateProperty(optionId)), true);
    }

    /**
     * Marks the card done, or no longer: it goes back to the state it had, and the rules of the
     * prerequisites run for it and for the cards that depend on it.
     */
    public void setDone(Card card, boolean done) throws IOException {
        StateProperty now = card.property(StateProperty.class).orElse(null);
        String before = now == null ? null : done ? now.optionId() : now.previousOptionId();
        // A block is not a state to go back to: the rules put it again if there is still a reason.
        boolean free = before != null && track.option(before).map(StateOption::category)
                .filter(c -> c == StateOption.Category.AVAILABLE || c == StateOption.Category.IN_PROGRESS).isPresent();
        String available = track.firstOption(StateOption.Category.AVAILABLE).map(StateOption::id).orElse(null);
        String next = done ? track.firstOption(StateOption.Category.DONE).map(StateOption::id).orElse(null)
                : free ? before : available;
        if (next == null) {
            return;
        }
        editCard(card, c -> {
            StateProperty state = new StateProperty(next);
            state.setPreviousOptionId(done && free ? before : null);
            replace(c, StateProperty.class::isInstance, state);
        }, false);
    }

    /**
     * A card without tasks used its videos, its books or its note: the state follows them
     * ({@link StateRules#sourcesChanged}), as an edit that can be undone; nothing when it would not change.
     *
     * @return whether the state changed
     */
    public boolean followSources(Card card, boolean started, java.util.function.Function<String, Boolean> bookRead)
            throws IOException {
        StateProperty state = card.property(StateProperty.class).orElse(null);
        if (state == null) {
            return false;
        }
        String option = state.optionId();
        String previous = state.previousOptionId();
        boolean changes = !StateRules.sourcesChanged(track, card, started, bookRead).isEmpty();
        state.setOptionId(option);
        state.setPreviousOptionId(previous);
        if (changes) {
            editCard(card, c -> StateRules.sourcesChanged(track, c, started, bookRead), false);
        }
        return changes;
    }

    /** A video of the card marked watched, or no longer; with the last one, a card without tasks is done. One step. */
    public void watchVideo(Card card, int index, boolean watched, java.util.function.Function<String, Boolean> bookRead)
            throws IOException {
        beginTogether();
        try {
            change(card, PropertyKind.VIDEOS, p -> p.setWatched(index, watched));
            followSources(card, false, bookRead);
        } finally {
            endTogether();
        }
    }

    /** The first task gives the card its tasks and its progress bar; nothing is added before that. */
    public void addTask(Card card, String text) throws IOException {
        add(card, PropertyKind.TASKS, p -> p.add(text));
    }

    /**
     * Changes the card's property of that kind (A4), which the card gains, with the kinds that come
     * with it, when it has none. With no item left, it goes as {@link #removeAll} takes it.
     */
    public <P extends Property> void add(Card card, PropertyKind<P> kind, Consumer<P> change) throws IOException {
        editCard(card, c -> {
            P property = ensure(c, kind);
            change.accept(property);
            settle(c, kind, property);
        }, false);
    }

    /** The same for a card that already has the property; one that has none is left as it is. */
    public <P extends Property> void change(Card card, PropertyKind<P> kind, Consumer<P> change) throws IOException {
        editCard(card, c -> c.property(kind.type()).ifPresent(property -> {
            change.accept(property);
            settle(c, kind, property);
        }), false);
    }

    /** The card's one property of that kind becomes this one, at the end; null takes it away. */
    public <P extends Property> void put(Card card, PropertyKind<P> kind, P property) throws IOException {
        editCard(card, c -> replace(c, kind.type()::isInstance, property), false);
    }

    /**
     * Takes a kind of property off the card, with the kinds that came with it (the checklist with
     * its progress bar, every date); a card whose shape needed it goes back to the plain card (D-111).
     */
    public void removeAll(Card card, PropertyKind<?> kind) throws IOException {
        editCard(card, c -> drop(c, kind), false);
    }

    /** A property of which a card may have several, such as a text or a date. */
    public void addProperty(Card card, Property property) throws IOException {
        editCard(card, c -> c.properties().add(property), false);
    }

    /** One of the card's properties, changed in place, such as the value of a text. */
    public void replaceProperty(Card card, Property old, Property with) throws IOException {
        int index = card.properties().indexOf(old);
        if (index < 0) {
            return;
        }
        editCard(card, c -> c.properties().set(index, with), false);
    }

    /** The card's property of this kind, added at the end, with its companions, when it has none. */
    private static <P extends Property> P ensure(Card card, PropertyKind<P> kind) {
        P found = card.property(kind.type()).orElseGet(() -> {
            P created = kind.create();
            card.properties().add(created);
            return created;
        });
        for (PropertyKind<?> companion : kind.companions()) {
            ensure(card, companion);
        }
        return found;
    }

    /** After a change: an empty field is no property, and the checklist moves the state. */
    private <P extends Property> void settle(Card card, PropertyKind<P> kind, P property) {
        if (kind.isEmpty(property)) {
            if (kind == PropertyKind.TASKS) {
                drop(card, kind);
            } else {
                // Only that one: a card may still have others of a kind that has no companions.
                card.properties().remove(property);
                fallBack(card, kind);
            }
        }
        if (kind == PropertyKind.TASKS) {
            StateRules.tasksChanged(track, card);
        }
    }

    private void drop(Card card, PropertyKind<?> kind) {
        card.properties().removeIf(kind.type()::isInstance);
        for (PropertyKind<?> companion : kind.companions()) {
            card.properties().removeIf(companion.type()::isInstance);
        }
        fallBack(card, kind);
    }

    /** A Vídeo with no video left, or a Projeto with no repository, goes back to the plain card (D-111). */
    private void fallBack(Card card, PropertyKind<?> kind) {
        CardShape needs = ShapeRules.needing(kind);
        if (needs != null && TrackGraphBridge.shape(track, card) == needs) {
            card.setShape(CardShape.TOPIC);
        }
    }

    /**
     * The data fetched for the repository. Not an edit of the user's, so it is not undone; a
     * repository taken away or changed in the meantime is left as it is.
     *
     * @return whether the card changed
     */
    public boolean learnRepository(Card card, io.github.luanfrombrazil.kvasir.property.RepositoryProperty.Repository learned)
            throws IOException {
        var property = card.property(io.github.luanfrombrazil.kvasir.property.RepositoryProperty.class).orElse(null);
        if (property == null || !property.repository().url().equals(learned.url())
                || property.repository().equals(learned)) {
            return false;
        }
        property.setRepository(learned);
        vault.saveCards(track, List.of(card));
        return true;
    }

    /** The folder of the vault, where the files a card points at are. */
    public java.nio.file.Path vaultRoot() {
        return vault.root();
    }

    /**
     * The data fetched for a link: title, channel, date and thumbnail. Not an edit of the user's,
     * so it is not undone; a link removed in the meantime stays removed.
     *
     * @return whether the card changed
     */
    public boolean learnVideo(Card card, io.github.luanfrombrazil.kvasir.property.VideosProperty.Video learned)
            throws IOException {
        var videos = card.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class).orElse(null);
        if (videos == null) {
            return false;
        }
        boolean changed = false;
        for (int i = 0; i < videos.videos().size(); i++) {
            var video = videos.videos().get(i);
            if (video.url().equals(learned.url()) && !video.equals(learned)) {
                videos.videos().set(i, learned);
                changed = true;
            }
        }
        if (changed) {
            vault.saveCards(track, List.of(card));
        }
        return changed;
    }

    /** A new date on the card, such as one dropped on a day of the calendar. */
    public void addDate(Card card, io.github.luanfrombrazil.kvasir.property.DateProperty date) throws IOException {
        addProperty(card, date);
    }

    /** Replaces the card's date that has the same uid: a new name, day or time. */
    public void updateDate(Card card, io.github.luanfrombrazil.kvasir.property.DateProperty date) throws IOException {
        editCard(card, c -> c.properties().replaceAll(p ->
                p instanceof io.github.luanfrombrazil.kvasir.property.DateProperty d && d.uid().equals(date.uid())
                        ? date : p), false);
    }

    public void removeDate(Card card, String uid) throws IOException {
        editCard(card, c -> c.properties().removeIf(p ->
                p instanceof io.github.luanfrombrazil.kvasir.property.DateProperty d && d.uid().equals(uid)), false);
    }

    public void removeProperty(Card card, Property property) throws IOException {
        int index = card.properties().indexOf(property);
        if (index < 0) {
            return;
        }
        editCard(card, c -> c.properties().remove(index), false);
    }

    /** @param optionId the chosen option, or null to clear this selection on the card */
    public void setSelection(Card card, String selectionId, String optionId) throws IOException {
        editCard(card, c -> replace(c, p -> p instanceof SelectionProperty s && s.selectionId().equals(selectionId),
                optionId == null ? null : new SelectionProperty(selectionId, optionId)), false);
    }

    public Selection createSelection(String name, List<String> optionNames) throws IOException {
        List<Selection.Option> options = optionNames.stream()
                .map(option -> new Selection.Option(UUID.randomUUID().toString(), option))
                .toList();
        Selection selection = new Selection(UUID.randomUUID().toString(), name, options);
        track.selections().add(selection);
        vault.saveTrack(track);
        return selection;
    }

    public boolean undo() throws IOException {
        if (undoStack.isEmpty()) {
            return false;
        }
        Edit edit = undoStack.pop();
        Map<Card, StateValue> current = snapshot();
        edit.revert().run();
        restore(edit.statesBefore());
        saveStatesThatDiffer(current);
        redoStack.push(edit);
        return true;
    }

    public boolean redo() throws IOException {
        if (redoStack.isEmpty()) {
            return false;
        }
        Edit edit = redoStack.pop();
        edit.apply().run();
        saveRuleChanges(edit.chosenByUser());
        undoStack.push(edit);
        return true;
    }

    /** Takes away the properties that match and puts this one at the end, or none when it is null. */
    private static void replace(Card card, java.util.function.Predicate<Property> old, Property with) {
        card.properties().removeIf(old);
        if (with != null) {
            card.properties().add(with);
        }
    }

    private void editCard(Card card, Consumer<Card> change, boolean stateChosenByUser) throws IOException {
        String title = card.title();
        var noteColor = card.noteColor();
        var shape = card.shape();
        java.util.Set<String> refused = new java.util.LinkedHashSet<>(card.refusedSections());
        List<StoredProperty> properties = new ArrayList<>();
        card.properties().forEach(p -> properties.add(new StoredProperty(p.kind(), p.toData())));
        List<Card> touched = List.of(card);
        perform(new Edit(
                () -> {
                    java.time.LocalDate doneBefore = doneOn(card);
                    change.accept(card);
                    stampDone(card, doneBefore);
                    vault.saveCards(track, touched);
                },
                () -> {
                    card.setTitle(title);
                    card.setNoteColor(noteColor);
                    card.setShape(shape);
                    card.refusedSections().clear();
                    card.refusedSections().addAll(refused);
                    card.properties().clear();
                    properties.forEach(p -> Properties.fromData(p.kind(), p.data()).ifPresent(card.properties()::add));
                    vault.saveCards(track, touched);
                },
                snapshot(), stateChosenByUser ? card : null));
    }

    /** The day the card became done, when it is done now; null when it is not. */
    private java.time.LocalDate doneOn(Card card) {
        return card.property(StateProperty.class)
                .filter(s -> track.option(s.optionId()).map(StateOption::category)
                        .filter(c -> c == StateOption.Category.DONE).isPresent())
                .map(s -> s.doneOn() == null ? java.time.LocalDate.MIN : s.doneOn()).orElse(null);
    }

    /**
     * The day of the conclusion (shown under ENTREGUE): today when the card has just become done,
     * the same day when it was done already, and none once it is not done.
     */
    private void stampDone(Card card, java.time.LocalDate before) {
        card.property(StateProperty.class).ifPresent(state -> {
            boolean done = track.option(state.optionId()).map(StateOption::category)
                    .filter(c -> c == StateOption.Category.DONE).isPresent();
            if (!done) {
                state.setDoneOn(null);
            } else if (before == null) {
                state.setDoneOn(CalendarSettings.today());
            } else {
                state.setDoneOn(before == java.time.LocalDate.MIN ? null : before);
            }
        });
    }

    private void perform(Edit edit) throws IOException {
        edit.wrote().addAll(vault.cardsWrittenBy(() -> {
            edit.apply().run();
            saveRuleChanges(edit.chosenByUser());
        }));
        if (together != null) {
            together.add(edit);
            return;
        }
        undoStack.push(edit);
        redoStack.clear();
    }

    /**
     * The track was read again from disk, with these cards changed or gone. Ctrl Z goes on, but
     * never over what came: the states it puts back leave those cards alone, and a step that wrote
     * one of them goes, with the steps before it. The rules of the states run over what came.
     */
    public void readAgain(Set<String> changed) throws IOException {
        if (!changed.isEmpty()) {
            redoStack.clear();
            List<Edit> kept = new ArrayList<>();
            for (Edit edit : undoStack) {
                if (edit.wrote().stream().anyMatch(changed::contains)) {
                    break;
                }
                kept.add(edit);
            }
            undoStack.clear();
            kept.reversed().forEach(undoStack::push);
            undoStack.forEach(edit -> edit.statesBefore().keySet().removeIf(card -> changed.contains(card.id())));
        }
        saveRuleChanges(null);
    }

    private void saveRuleChanges(Card chosenByUser) throws IOException {
        Set<Card> changed = new HashSet<>();
        StateRules.reevaluate(track, chosenByUser).forEach(change -> changed.add(change.card()));
        vault.saveCards(track, changed);
    }

    private Map<Card, StateValue> snapshot() {
        Map<Card, StateValue> values = new HashMap<>();
        CardTree.all(track.cards()).forEach(card -> card.property(StateProperty.class).ifPresent(
                state -> values.put(card, new StateValue(state.optionId(), state.previousOptionId()))));
        return values;
    }

    private static void restore(Map<Card, StateValue> values) {
        values.forEach((card, value) -> card.property(StateProperty.class).ifPresent(state -> {
            state.setOptionId(value.option());
            state.setPreviousOptionId(value.previous());
        }));
    }

    private void saveStatesThatDiffer(Map<Card, StateValue> before) throws IOException {
        List<Card> changed = new ArrayList<>();
        CardTree.all(track.cards()).forEach(card -> card.property(StateProperty.class).ifPresent(state -> {
            StateValue old = before.get(card);
            if (old == null || !Objects.equals(old.option(), state.optionId())
                    || !Objects.equals(old.previous(), state.previousOptionId())) {
                changed.add(card);
            }
        }));
        vault.saveCards(track, changed);
    }

    private static Card find(List<Card> level, String id) {
        Card card = inLevel(level, id);
        if (card == null) {
            throw new IllegalArgumentException("Unknown card: " + id);
        }
        return card;
    }

    /**
     * The card of the level with that id, or null: an arrow's end may be a proposal, a file or a deck,
     * and a question about the arrow is then answered no.
     */
    private static Card inLevel(List<Card> level, String id) {
        return level.stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
    }
}
