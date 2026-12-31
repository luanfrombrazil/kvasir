package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.DeckExport;
import io.github.luanfrombrazil.kvasir.deck.DeckListView;
import io.github.luanfrombrazil.kvasir.deck.DeckPageView;
import io.github.luanfrombrazil.kvasir.deck.DeckStore;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.deck.FlashcardEditor;
import io.github.luanfrombrazil.kvasir.deck.FlashcardWindow;
import io.github.luanfrombrazil.kvasir.deck.StudyPrompts;
import io.github.luanfrombrazil.kvasir.deck.StudyView;
import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings;
import io.github.luanfrombrazil.kvasir.flashcard.Study;
import io.github.luanfrombrazil.kvasir.flashcard.StudySession;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Flashcards module (5.11): the list of decks, the page of one (D1), the review (R1 to R3), their menus
 * and keys. It knows the rest of the app only through its {@link Host}.
 */
final class DeckController {

    /** What the module asks of the app. */
    interface Host {
        Vault vault();

        FlashcardSettings settings();

        void attempt(MainView.Action action);

        boolean confirm(String question, String yes);

        /** The window the dialogs stand over, or null. */
        Window window();

        /** The title of a card of the vault, when it is still there. */
        Optional<String> cardTitle(String cardId);

        /** The track a new deck goes to: the open one, or the first; null when there is none. */
        Track currentTrack();

        /** Brings the Flashcards module to the front, when it is not there. */
        void showModule();

        /** A deck changed what the open graph shows. */
        void levelChanged();

        /** The flashcards the AI proposed for the deck (M-21). */
        List<DeckPageView.Proposed> proposed(Deck deck);

        void proposalAnswered(DeckPageView.Proposed proposed, boolean accept);

        void deckMenu(List<String> deckIds, Node owner, double screenX, double screenY);

        void flashcardMenu(List<String> flashcardIds, Node owner, double screenX, double screenY);
    }

    private final Host host;
    /** The decks of the vault (D-115), each in its own file. */
    private final DeckStore store;
    private final List<Deck> decks = new ArrayList<>();
    private final DeckListView deckView = new DeckListView();
    private final DeckPageView deckPage = new DeckPageView();
    /** The list of decks, or the page of one (D1). */
    private final StackPane deckArea = new StackPane(deckView);

    DeckController(Vault vault, Host host) throws IOException {
        this.host = host;
        this.store = new DeckStore(vault.root());
        decks.addAll(store.load());
        deckView.setActions(new DeckListView.Actions() {
            @Override
            public void create(String name) {
                createDeck(name);
            }

            @Override
            public void open(String deckId) {
                openDeck(deckId);
            }

            @Override
            public void study(String deckId) {
                startStudy(List.of(deckId));
            }

            @Override
            public void studyAll(List<String> deckIds) {
                startStudy(deckIds);
            }

            @Override
            public void rename(String deckId, String name) {
                deckRenamed(deckId, name);
            }

            @Override
            public void menu(List<String> deckIds, double screenX, double screenY) {
                host.deckMenu(deckIds, deckView, screenX, screenY);
            }
        });
        deckPage.setActions(new DeckPageView.Actions() {
            @Override
            public void proposalAnswered(DeckPageView.Proposed proposed, boolean accept) {
                host.proposalAnswered(proposed, accept);
            }

            @Override
            public void back() {
                closeDeck();
            }

            @Override
            public void add() {
                addFlashcards();
            }

            @Override
            public void study() {
                if (deckPage.deck() != null) {
                    startStudy(List.of(deckPage.deck().id()));
                }
            }

            @Override
            public void edit(String flashcardId) {
                editFlashcard(flashcardId);
            }

            @Override
            public void menu(List<String> flashcardIds, double screenX, double screenY) {
                host.flashcardMenu(flashcardIds, deckPage, screenX, screenY);
            }
        });
    }

    /** The decks of the vault, by name. */
    List<Deck> all() {
        return decks;
    }

    /** The deck of this id, or null. */
    Deck deck(String deckId) {
        return decks.stream().filter(d -> d.id().equals(deckId)).findFirst().orElse(null);
    }

    /** Saves a deck that changed outside of the module, as in the graph. */
    void save(Deck deck) throws IOException {
        store.save(deck);
    }

    /** A deck made outside of the module, as by the AI. */
    void add(Deck deck) throws IOException {
        store.save(deck);
        decks.add(deck);
        sortDecks();
    }

    void delete(Deck deck) throws IOException {
        store.delete(deck);
        decks.remove(deck);
    }

    /**
     * Reads the decks again from disk, as after Baixar. A deck still there takes its new version in
     * place, so the page, a review and the editors go on with it; the file is newer than what was
     * typed in the last instant, so that waits no more. A deck gone from disk leaves its page.
     */
    void reload() throws IOException {
        deckSave.stop();
        deckToSave = null;
        Map<String, Deck> mine = new HashMap<>();
        decks.forEach(d -> mine.put(d.id(), d));
        decks.clear();
        for (Deck fresh : store.load()) {
            Deck kept = mine.get(fresh.id());
            if (kept == null) {
                decks.add(fresh);
            } else {
                kept.takeFrom(fresh);
                decks.add(kept);
            }
        }
        sortDecks();
        refreshFields();
        if (study != null) {
            retakeStudy();
        }
        show();
    }

    /**
     * The fields of the flashcard last opened show it as read again, also while the module is
     * hidden, so they are right when it comes back; they close if the flashcard is gone.
     */
    private void refreshFields() {
        if (fieldsOnScreen == null) {
            return;
        }
        Flashcard flashcard = fieldsOnScreen.flashcard();
        if (decks.stream().anyMatch(d -> d.flashcards().stream().anyMatch(f -> f == flashcard))) {
            fieldsOnScreen.edit(flashcard);
            return;
        }
        fieldsOnScreen = null;
        if (study != null) {
            deckArea.getChildren().setAll(studyView);
        } else {
            deckPage.select(null);
        }
    }

    /** The review goes on over the decks as read again: each question as it is now. */
    private void retakeStudy() {
        studyDecks.clear();
        List<Study.Source> sources = new ArrayList<>();
        for (var deck : decks) {
            if (studyDeckIds.contains(deck.id())) {
                deck.flashcards().forEach(f -> studyDecks.put(f.id(), deck));
                sources.addAll(deck.sources());
            }
        }
        study.retake(sources, java.time.Instant.now());
        showQuestion();
    }

    /** The track is gone: so are its decks. */
    void forgetTrack(String trackId) throws IOException {
        store.forgetTrack(decks, trackId);
    }

    /** The view of the module: the list, the page of a deck or the review. */
    StackPane area() {
        return deckArea;
    }

    /** Draws the Flashcards module again (5.11): every deck whose track is still there. */
    void show() {
        java.time.Instant now = java.time.Instant.now();
        LocalDate today = host.settings().studyDay(now, CalendarSettings.appZone());
        Map<String, Track> tracks = new java.util.HashMap<>();
        host.vault().tracks().forEach(t -> tracks.put(t.id(), t));
        List<DeckListView.Row> rows = new ArrayList<>();
        for (var deck : decks) {
            Track track = tracks.get(deck.track());
            if (track == null) {
                continue;
            }
            var counts = deck.today(now, today, host.settings().newPerDay(), host.settings().reviewsPerDay());
            // A deleted card only stops showing, so undoing the deletion brings the link back.
            List<String> cards = deck.cards().stream().map(host::cardTitle).flatMap(java.util.Optional::stream)
                    .toList();
            rows.add(new DeckListView.Row(deck.id(), deck.name(),
                    deck.color(), track.name(), counts.fresh(), counts.learning(), counts.review(), cards));
        }
        deckView.show(rows);
        if (deckArea.getChildren().contains(deckPage)) {
            var open = deckPage.deck();
            if (open == null || !decks.contains(open) || !tracks.containsKey(open.track())) {
                closeDeck();
            } else {
                deckPage.show(open, open.today(now, today, host.settings().newPerDay(),
                        host.settings().reviewsPerDay()), now, CalendarSettings.appZone());
                deckPage.setProposed(host.proposed(open));
            }
        }
    }

    /** The page of a deck (D1) takes the place of the list. */
    void openDeck(String deckId) {
        var deck = decks.stream().filter(d -> d.id().equals(deckId)).findFirst().orElse(null);
        if (deck == null) {
            return;
        }
        java.time.Instant now = java.time.Instant.now();
        deckPage.show(deck, deck.today(now, host.settings().studyDay(now, CalendarSettings.appZone()),
                host.settings().newPerDay(), host.settings().reviewsPerDay()), now, CalendarSettings.appZone());
        deckArea.getChildren().setAll(deckPage);
        host.showModule();
    }

    /** Back to the list of decks. */
    void closeDeck() {
        deckArea.getChildren().setAll(deckView);
    }

    /** The fields of the flashcard last opened (E2), on the page or beside the review; null once closed. */
    private FlashcardEditor fieldsOnScreen;

    /** Saves the deck a little after the last change, so typing does not write the file at each key. */
    private final javafx.animation.PauseTransition deckSave = new javafx.animation.PauseTransition(
            javafx.util.Duration.millis(400));
    private Deck deckToSave;

    private void deckChanged(Deck deck) {
        if (deckToSave != null && deckToSave != deck) {
            saveDeckNow();
        }
        deckToSave = deck;
        deckSave.setOnFinished(e -> saveDeckNow());
        deckSave.playFromStart();
    }

    private void saveDeckNow() {
        deckSave.stop();
        if (deckToSave != null) {
            var deck = deckToSave;
            deckToSave = null;
            host.attempt(() -> store.save(deck));
        }
    }

    /** Adicionar (E1): the window that creates flashcards in the open deck. */
    void addFlashcards() {
        var deck = deckPage.deck();
        if (deck == null) {
            return;
        }
        var window = new FlashcardWindow(host.window(), deck.name(), flashcardPictures(deck), flashcard -> {
            deck.flashcards().add(flashcard);
            host.attempt(() -> store.save(deck));
            show();
        }, MainView.class.getResource("kvasir.css").toExternalForm());
        window.show();
    }

    /** A double click on a flashcard (E2): its fields in the side panel, saved as they change. */
    void editFlashcard(String flashcardId) {
        var deck = deckPage.deck();
        var flashcard = deck == null ? null : deck.flashcard(flashcardId);
        if (flashcard == null) {
            return;
        }
        deckPage.showEditor(flashcardPanel(deck, flashcard, () -> {
            deckPage.select(flashcardId);
            show();
        }, () -> {
            deck.flashcards().remove(flashcard);
            deckToSave = deck;
            saveDeckNow();
            deckPage.select(null);
            show();
        }));
    }

    /** The fields of a flashcard (E2), saved as they change; remove may be null. */
    private javafx.scene.Node flashcardPanel(Deck deck,
                                             Flashcard flashcard,
                                             Runnable closed, Runnable remove) {
        var fields = new FlashcardEditor(flashcardPictures(deck),
                () -> deckChanged(deck));
        fields.edit(flashcard);
        fieldsOnScreen = fields;
        Button close = new Button();
        close.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon("close", 14));
        close.getStyleClass().add("deck-back");
        close.setOnAction(e -> {
            saveDeckNow();
            fieldsOnScreen = null;
            closed.run();
        });
        javafx.scene.layout.Pane space = new javafx.scene.layout.Pane();
        HBox.setHgrow(space, javafx.scene.layout.Priority.ALWAYS);
        HBox head = new HBox(4, space);
        if (remove != null) {
            Button trash = new Button();
            trash.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon("trash", 14));
            trash.getStyleClass().add("deck-back");
            trash.setTooltip(new javafx.scene.control.Tooltip("Excluir"));
            trash.setOnAction(e -> remove.run());
            head.getChildren().add(trash);
        }
        head.getChildren().add(close);
        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(fields);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("shelf-scroll");
        javafx.scene.layout.VBox.setVgrow(scroll, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.layout.VBox panel = new javafx.scene.layout.VBox(8, head, scroll);
        javafx.application.Platform.runLater(fields::focusFirst);
        return panel;
    }

    // The menus of the Flashcards module and their keys (5.11).
    private List<String> copiedDecks = List.of();
    private List<Flashcard> copiedFlashcards = List.of();
    private Runnable undoDelete;

    /** The keys of the list and of the page of a deck; the review takes its own. */
    boolean key(KeyEvent event) {
        if (deckArea.getChildren().contains(deckView)) {
            List<String> ids = deckView.chosen();
            if (event.getCode() == KeyCode.ENTER && !ids.isEmpty() && anyDue(ids)) {
                startStudy(ids);
            } else if (Shortcuts.matches(Shortcuts.NEW_NOTE, event) && ids.size() == 1) {
                newFlashcard(ids.getFirst());
            } else if (Shortcuts.matches(Shortcuts.RENAME, event) && ids.size() == 1) {
                renameDeck(ids.getFirst());
            } else if (Shortcuts.matches(Shortcuts.COPY, event) && !ids.isEmpty()) {
                copyDecks(ids);
            } else if (Shortcuts.matches(Shortcuts.PASTE, event) && hasCopiedDecks()) {
                pasteDecks();
            } else if (Shortcuts.matches(Shortcuts.SELECT_ALL, event)) {
                selectAllDecks();
            } else if (Shortcuts.matches(Shortcuts.DELETE, event) && !ids.isEmpty()) {
                deleteDecks(ids);
            } else {
                return false;
            }
            return true;
        }
        if (deckArea.getChildren().contains(deckPage)) {
            List<String> ids = deckPage.chosen();
            if (event.getCode() == KeyCode.ENTER && ids.size() == 1) {
                editFlashcard(ids.getFirst());
            } else if (Shortcuts.matches(Shortcuts.NEW_NOTE, event)) {
                addFlashcards();
            } else if (Shortcuts.matches(Shortcuts.COPY, event) && !ids.isEmpty()) {
                copyFlashcards(ids);
            } else if (Shortcuts.matches(Shortcuts.PASTE, event) && hasCopiedFlashcards()) {
                pasteFlashcards();
            } else if (Shortcuts.matches(Shortcuts.SELECT_ALL, event)) {
                selectAllFlashcards();
            } else if (Shortcuts.matches(Shortcuts.DELETE, event) && !ids.isEmpty()) {
                deleteFlashcards(ids);
            } else if (Shortcuts.matches(Shortcuts.UNDO, event) && undoDelete != null) {
                undoDelete.run();
            } else {
                return false;
            }
            return true;
        }
        return false;
    }

    private java.util.Set<String> trackIds() {
        java.util.Set<String> ids = new java.util.HashSet<>();
        host.vault().tracks().forEach(t -> ids.add(t.id()));
        return ids;
    }

    boolean anyDue(List<String> deckIds) {
        java.time.Instant now = java.time.Instant.now();
        LocalDate today = host.settings().studyDay(now, CalendarSettings.appZone());
        return deckIds.stream().map(this::deck).filter(java.util.Objects::nonNull).anyMatch(d -> d.today(now, today,
                host.settings().newPerDay(), host.settings().reviewsPerDay()).total() > 0);
    }

    /** Novo flashcard: the page of the deck and the window to create. */
    void newFlashcard(String deckId) {
        openDeck(deckId);
        addFlashcards();
    }

    /** Renomear: the name becomes a field in the list. */
    void renameDeck(String deckId) {
        host.showModule();
        closeDeck();
        deckView.startRenaming(deckId);
    }

    private void deckRenamed(String deckId, String name) {
        var deck = deck(deckId);
        if (deck == null) {
            return;
        }
        deck.setName(name);
        host.attempt(() -> store.save(deck));
        sortDecks();
        show();
        host.levelChanged();
    }

    private void sortDecks() {
        decks.sort(java.util.Comparator.comparing(Deck::name,
                String.CASE_INSENSITIVE_ORDER));
    }

    void startNamingDeck() {
        deckView.startNaming();
    }

    void selectAllDecks() {
        deckView.selectAll();
    }

    void copyDecks(List<String> deckIds) {
        copiedDecks = List.copyOf(deckIds);
    }

    boolean hasCopiedDecks() {
        return copiedDecks.stream().anyMatch(id -> deck(id) != null);
    }

    /** Colar: each copied deck again, in its track, with every flashcard new. */
    void pasteDecks() {
        List<String> pasted = new ArrayList<>();
        for (String id : copiedDecks) {
            var deck = deck(id);
            if (deck == null || !trackIds().contains(deck.track())) {
                continue;
            }
            var copy = deck.copy(deck.track(), deck.name() + " (cópia)");
            host.attempt(() -> store.save(copy));
            decks.add(copy);
            pasted.add(copy.id());
        }
        sortDecks();
        show();
        deckView.choose(pasted);
    }

    boolean deckPlaced(String deckId) {
        var deck = deck(deckId);
        return deck != null && !deck.placements().isEmpty();
    }

    String deckTrack(String deckId) {
        var deck = deck(deckId);
        return deck == null ? null : deck.track();
    }

    /** Mover: the deck goes to the other track, out of the graphs and the cards of this one. */
    void moveDeck(String deckId, String trackId) {
        var deck = deck(deckId);
        if (deck == null) {
            return;
        }
        deck.setTrack(trackId);
        deck.placements().clear();
        deck.cards().clear();
        host.attempt(() -> store.save(deck));
        show();
        host.levelChanged();
    }

    /** Exportar: the deck in one .baralho file, its pictures inside. */
    void exportDeck(String deckId) {
        var deck = deck(deckId);
        if (deck == null) {
            return;
        }
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setInitialFileName(deck.name().replaceAll("[\\\\/:*?\"<>|]", "_")
                + DeckExport.EXTENSION);
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Baralho",
                "*" + DeckExport.EXTENSION));
        java.io.File file = chooser.showSaveDialog(host.window());
        if (file != null) {
            host.attempt(() -> DeckExport.write(deck, file.toPath(), host.vault().root()));
        }
    }

    /** Importar: a .baralho file becomes a deck of the open track, or of the first one. */
    void importDeck() {
        Track track = host.currentTrack();
        if (track == null) {
            return;
        }
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Baralho",
                "*" + DeckExport.EXTENSION));
        java.io.File file = chooser.showOpenDialog(host.window());
        if (file != null) {
            importDeck(file.toPath(), track);
        }
    }

    void importDeck(Path file, Track track) {
        host.attempt(() -> {
            var deck = DeckExport.read(file, host.vault().root(), track.id());
            store.save(deck);
            decks.add(deck);
        });
        sortDecks();
        show();
    }

    /** Excluir: asks first, because the flashcards go with the deck. */
    void deleteDecks(List<String> deckIds) {
        List<Deck> gone = deckIds.stream().map(this::deck)
                .filter(java.util.Objects::nonNull).toList();
        if (gone.isEmpty()) {
            return;
        }
        int flashcards = gone.stream().mapToInt(d -> d.flashcards().size()).sum();
        String what = gone.size() == 1 ? "“" + gone.getFirst().name() + "”" : gone.size() + " baralhos";
        String question = flashcards == 0 ? "Excluir " + what + "?"
                : "Excluir " + what + " e " + (flashcards == 1 ? "1 flashcard" : flashcards + " flashcards") + "?";
        if (!host.confirm(question, "Excluir")) {
            return;
        }
        for (var deck : gone) {
            host.attempt(() -> store.delete(deck));
            decks.remove(deck);
        }
        show();
        host.levelChanged();
    }

    String openDeckId() {
        var deck = deckPage.deck();
        return deck == null ? null : deck.id();
    }

    private List<Flashcard> pageFlashcards(List<String> ids) {
        var deck = deckPage.deck();
        return deck == null ? List.of() : ids.stream().map(deck::flashcard).filter(java.util.Objects::nonNull).toList();
    }

    private void pageChanged() {
        var deck = deckPage.deck();
        if (deck != null) {
            host.attempt(() -> store.save(deck));
        }
        show();
    }

    boolean anyActive(List<String> ids) {
        return pageFlashcards(ids).stream().anyMatch(f -> !f.suspended());
    }

    void markStudied(List<String> ids, boolean studied) {
        java.time.Instant now = java.time.Instant.now();
        pageFlashcards(ids).forEach(f -> f.markStudied(studied, now));
        pageChanged();
    }

    void suspend(List<String> ids, boolean suspended) {
        pageFlashcards(ids).forEach(f -> f.setSuspended(suspended));
        pageChanged();
    }

    void resetFlashcards(List<String> ids) {
        pageFlashcards(ids).forEach(Flashcard::reset);
        pageChanged();
    }

    void copyFlashcards(List<String> ids) {
        copiedFlashcards = pageFlashcards(ids).stream().map(f -> f.copy(true)).toList();
    }

    boolean hasCopiedFlashcards() {
        return !copiedFlashcards.isEmpty();
    }

    /** Colar: the copied flashcards, new, at the end of the open deck. */
    void pasteFlashcards() {
        var deck = deckPage.deck();
        if (deck == null) {
            return;
        }
        copiedFlashcards.forEach(f -> deck.flashcards().add(f.copy(true)));
        pageChanged();
    }

    void selectAllFlashcards() {
        deckPage.selectAll();
    }

    /** Mover: to the end of the other deck, with their progress. */
    void moveFlashcards(List<String> ids, String deckId) {
        var from = deckPage.deck();
        var to = deck(deckId);
        if (from == null || to == null) {
            return;
        }
        var moving = pageFlashcards(ids);
        from.flashcards().removeAll(moving);
        to.flashcards().addAll(moving);
        host.attempt(() -> store.save(to));
        deckPage.select(null);
        pageChanged();
    }

    void flashcardHistory(String id) {
        deckPage.select(id);
        deckPage.setHistory(true);
    }

    /** Excluir: no question; Desfazer, below, or Ctrl Z, puts them back where they were. */
    void deleteFlashcards(List<String> ids) {
        var deck = deckPage.deck();
        if (deck == null) {
            return;
        }
        List<Flashcard> before = new ArrayList<>(deck.flashcards());
        var gone = pageFlashcards(ids);
        if (gone.isEmpty()) {
            return;
        }
        deck.flashcards().removeAll(gone);
        deckPage.select(null);
        pageChanged();
        undoDelete = () -> {
            undoDelete = null;
            deck.flashcards().clear();
            deck.flashcards().addAll(before);
            host.attempt(() -> store.save(deck));
            show();
            hideDeckToast();
        };
        showDeckToast(gone.size() == 1 ? "Flashcard excluído" : gone.size() + " flashcards excluídos");
    }

    private javafx.scene.Node deckToast;
    private final javafx.animation.PauseTransition deckToastTime = new javafx.animation.PauseTransition(
            javafx.util.Duration.seconds(8));

    private void showDeckToast(String text) {
        hideDeckToast();
        Label label = new Label(text);
        Button undo = new Button("Desfazer");
        undo.getStyleClass().add("deck-new");
        Runnable action = undoDelete;
        undo.setOnAction(e -> {
            if (action != null) {
                action.run();
            }
        });
        HBox toast = new HBox(14, label, undo);
        toast.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        toast.getStyleClass().add("deck-toast");
        toast.setMaxSize(javafx.scene.layout.Region.USE_PREF_SIZE, javafx.scene.layout.Region.USE_PREF_SIZE);
        javafx.scene.layout.StackPane.setAlignment(toast, javafx.geometry.Pos.BOTTOM_CENTER);
        javafx.scene.layout.StackPane.setMargin(toast, new Insets(0, 0, 24, 0));
        deckToast = toast;
        deckArea.getChildren().add(toast);
        deckToastTime.setOnFinished(e -> {
            hideDeckToast();
            undoDelete = null;
        });
        deckToastTime.playFromStart();
    }

    private void hideDeckToast() {
        deckToastTime.stop();
        if (deckToast != null) {
            deckArea.getChildren().remove(deckToast);
            deckToast = null;
        }
    }

    // The review (R1 to R3, 5.11): the questions due today of one deck, or of all of them.
    private final StudyView studyView =
            new StudyView();
    private StudySession study;
    private final Map<String, Deck> studyDecks = new java.util.HashMap<>();
    private List<String> studyDeckIds = List.of();
    private java.time.Instant studyStart;
    private int studyAnswered;
    private int studyRight;

    /** Estudar: the line of today of these decks, in the place of the list or the page. */
    void startStudy(List<String> deckIds) {
        java.time.Instant now = java.time.Instant.now();
        ZoneId zone = CalendarSettings.appZone();
        LocalDate today = host.settings().studyDay(now, zone);
        java.util.Set<String> trackIds = new java.util.HashSet<>();
        host.vault().tracks().forEach(t -> trackIds.add(t.id()));
        studyDecks.clear();
        List<Study.Source> sources = new ArrayList<>();
        List<String> chosen = new ArrayList<>();
        for (var deck : decks) {
            if (deckIds.contains(deck.id()) && trackIds.contains(deck.track())) {
                chosen.add(deck.id());
                deck.flashcards().forEach(f -> studyDecks.put(f.id(), deck));
                sources.addAll(deck.sources());
            }
        }
        var line = Study.queue(sources, now, today,
                host.settings().newPerDay(), host.settings().reviewsPerDay(), host.settings().newOrder(),
                host.settings().shuffle());
        if (line.isEmpty()) {
            return;
        }
        studyDeckIds = List.copyOf(chosen);
        study = new StudySession(line,
                host.settings().schedulerInUse(), zone);
        studyStart = now;
        studyAnswered = 0;
        studyRight = 0;
        studyView.setKeys(host.settings().numberKeys(), host.settings().spaceGood());
        studyView.setActions(new StudyView.Actions() {
            @Override
            public void answer(Answer answer) {
                studyAnswered(answer);
            }

            @Override
            public void bury() {
                studyBuried();
            }

            @Override
            public void edit() {
                studyEdit();
            }

            @Override
            public void end() {
                endStudy();
            }

            @Override
            public void backToDeck() {
                endStudy();
            }

            @Override
            public void studyNext() {
                String next = nextDueDeck();
                if (next != null) {
                    startStudy(List.of(next));
                }
            }
        });
        deckArea.getChildren().setAll(studyView);
        host.showModule();
        showQuestion();
    }

    /** For tests: the review on screen. */
    StudyView studyView() {
        return studyView;
    }

    private void showQuestion() {
        var entry = study.current();
        while (entry != null && flashcardOf(entry) == null) {
            study.bury(java.time.Instant.now());
            entry = study.current();
        }
        if (entry == null) {
            showStudyEnd();
            return;
        }
        var deck = studyDecks.get(entry.flashcardId());
        java.time.Instant now = java.time.Instant.now();
        studyView.show(StudyPrompts.prompt(deck.name(),
                flashcardOf(entry), entry.item().key(), study.position() + " de " + study.total() + " hoje",
                host.settings().showWaits() ? study.waits(now) : java.util.Map.of(), path -> {
                    Path file = host.vault().root().resolve(path);
                    return java.nio.file.Files.exists(file) ? file.toUri().toString() : null;
                }));
        studyView.requestFocus();
    }

    private Flashcard flashcardOf(
            Study.Entry entry) {
        var deck = studyDecks.get(entry.flashcardId());
        return deck == null ? null : deck.flashcard(entry.flashcardId());
    }

    /** Each answer goes into the flashcard and the deck is saved at once. */
    private void studyAnswered(Answer answer) {
        if (study == null || study.current() == null) {
            return;
        }
        java.time.Instant now = java.time.Instant.now();
        var entry = study.current();
        var deck = studyDecks.get(entry.flashcardId());
        var flashcard = flashcardOf(entry);
        var next = study.answer(answer, now);
        flashcard.answered(next.item(), answer, now);
        var settings = host.settings();
        if (answer == Answer.AGAIN && entry.item().phase() == io.github.luanfrombrazil.kvasir.flashcard.Phase.REVIEW
                && settings.leech(next.item().lapses())) {
            // A sanguessuga: forgotten too often, it is marked, or suspended until the user sees to it.
            if (io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings.SUSPEND.equals(settings.leechAction())) {
                flashcard.setSuspended(true);
                study.drop(flashcard.id());
            } else {
                flashcard.setLeech(true);
            }
        }
        studyAnswered++;
        if (answer != Answer.AGAIN) {
            studyRight++;
        }
        host.attempt(() -> store.save(deck));
        showQuestion();
    }

    /** Sepultar até amanhã: the question waits, saved as it was. */
    private void studyBuried() {
        if (study == null || study.current() == null) {
            return;
        }
        var entry = study.current();
        var deck = studyDecks.get(entry.flashcardId());
        var flashcard = flashcardOf(entry);
        var buried = study.bury(java.time.Instant.now());
        flashcard.setItem(buried.item());
        host.attempt(() -> store.save(deck));
        showQuestion();
    }

    /** Editar: the fields of the flashcard beside the review; closing shows the question again. */
    private void studyEdit() {
        if (study == null || study.current() == null) {
            return;
        }
        var entry = study.current();
        var deck = studyDecks.get(entry.flashcardId());
        var flashcard = flashcardOf(entry);
        javafx.scene.Node panel = flashcardPanel(deck, flashcard, () -> {
            deckArea.getChildren().setAll(studyView);
            showQuestion();
        }, null);
        javafx.scene.layout.StackPane side = new javafx.scene.layout.StackPane(panel);
        side.getStyleClass().add("deck-side");
        side.setPrefWidth(420);
        side.setMinWidth(420);
        HBox.setHgrow(studyView, javafx.scene.layout.Priority.ALWAYS);
        deckArea.getChildren().setAll(new HBox(studyView, side));
    }

    /** R3: the decks are up to date. */
    private void showStudyEnd() {
        saveDeckNow();
        java.time.Instant now = java.time.Instant.now();
        ZoneId zone = CalendarSettings.appZone();
        LocalDate tomorrow = host.settings().studyDay(now, zone).plusDays(1);
        java.time.Instant endOfTomorrow = tomorrow.plusDays(1).atStartOfDay(zone)
                .plusHours(host.settings().dayStartHour()).toInstant().minusSeconds(1);
        List<Deck> studied = decks.stream()
                .filter(d -> studyDeckIds.contains(d.id())).toList();
        int dueTomorrow = studied.stream().mapToInt(d -> d.today(endOfTomorrow, tomorrow,
                host.settings().newPerDay(), host.settings().reviewsPerDay()).total()).sum();
        String name = studied.size() == 1 ? studied.getFirst().name() : "Tudo";
        String nextId = nextDueDeck();
        var nextDeck = nextId == null ? null : deck(nextId);
        int nextDue = nextDeck == null ? 0 : nextDeck.today(now, host.settings().studyDay(now, zone),
                host.settings().newPerDay(), host.settings().reviewsPerDay()).total();
        long minutes = Math.max(1, java.time.Duration.between(studyStart, now).toMinutes());
        int right = studyAnswered == 0 ? 100 : Math.round(100f * studyRight / studyAnswered);
        studyView.showEnd(new StudyView.End(name, studyAnswered, minutes,
                right, dueTomorrow == 0 ? null
                : "Próxima revisão amanhã · " + dueTomorrow + (dueTomorrow == 1 ? " carta" : " cartas"),
                nextDeck == null ? null : nextDeck.name(), nextDue));
        study = null;
    }

    /** The first deck, in the order of the list, with something due today. */
    private String nextDueDeck() {
        java.time.Instant now = java.time.Instant.now();
        LocalDate today = host.settings().studyDay(now, CalendarSettings.appZone());
        java.util.Set<String> trackIds = new java.util.HashSet<>();
        host.vault().tracks().forEach(t -> trackIds.add(t.id()));
        return decks.stream().filter(d -> trackIds.contains(d.track()))
                .filter(d -> d.today(now, today, host.settings().newPerDay(),
                        host.settings().reviewsPerDay()).total() > 0)
                .map(Deck::id).findFirst().orElse(null);
    }

    /** Encerrar sessão, or Voltar ao baralho: the page of the deck, or the list when there were several. */
    void endStudy() {
        saveDeckNow();
        study = null;
        if (studyDeckIds.size() == 1 && deck(studyDeckIds.getFirst()) != null) {
            openDeck(studyDeckIds.getFirst());
        } else {
            closeDeck();
        }
        show();
    }

    /**
     * The pictures of a deck go with its track, in .properties/flashcards: they travel with the
     * track (a .zip, its repository) as the deck does. A deck of no track keeps them in the
     * Biblioteca, in Flashcards.
     */
    private Path picturesFolder(Deck deck) throws IOException {
        var vault = host.vault();
        return vault.tracks().stream().filter(t -> t.id().equals(deck.track())).findFirst()
                .map(track -> vault.root().resolve(track.folder()).resolve(Vault.PROPERTIES)
                        .resolve("flashcards"))
                .orElse(vault.libraryFolder().resolve("Flashcards"));
    }

    private FlashcardEditor.Pictures flashcardPictures(Deck deck) {
        return new FlashcardEditor.Pictures() {
            @Override
            public String store(javafx.scene.image.Image image) {
                try {
                    Path folder = picturesFolder(deck);
                    java.nio.file.Files.createDirectories(folder);
                    Path file = folder.resolve(java.util.UUID.randomUUID() + ".png");
                    int w = (int) image.getWidth();
                    int h = (int) image.getHeight();
                    java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h,
                            java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                        }
                    }
                    javax.imageio.ImageIO.write(output, "png", file.toFile());
                    return inVault(file);
                } catch (IOException | RuntimeException e) {
                    return null;
                }
            }

            @Override
            public String choose() {
                javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
                chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Imagens",
                        "*.png", "*.jpg", "*.jpeg"));
                java.io.File chosen = chooser.showOpenDialog(host.window());
                if (chosen == null) {
                    return null;
                }
                try {
                    Path folder = picturesFolder(deck);
                    java.nio.file.Files.createDirectories(folder);
                    Path file = folder.resolve(java.util.UUID.randomUUID() + "-" + chosen.getName());
                    java.nio.file.Files.copy(chosen.toPath(), file);
                    return inVault(file);
                } catch (IOException e) {
                    return null;
                }
            }

            @Override
            public javafx.scene.image.Image load(String path) {
                Path file = host.vault().root().resolve(path);
                return java.nio.file.Files.exists(file) ? new javafx.scene.image.Image(file.toUri().toString()) : null;
            }
        };
    }

    /** A path of the vault, with / as on every system, or the absolute path when it is outside. */
    private String inVault(Path file) {
        Path absolute = file.toAbsolutePath().normalize();
        Path root = host.vault().root().toAbsolutePath().normalize();
        return absolute.startsWith(root) ? root.relativize(absolute).toString().replace('\\', '/') : absolute.toString();
    }

    /** Novo baralho: in the open track, or the first one. */
    void createDeck(String name) {
        Track track = host.currentTrack();
        if (track == null) {
            return;
        }
        var deck = new Deck(track.id(), name);
        host.attempt(() -> store.save(deck));
        decks.add(deck);
        sortDecks();
        show();
    }
}
