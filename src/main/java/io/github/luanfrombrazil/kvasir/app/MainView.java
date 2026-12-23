package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.filter.Filter;
import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.layout.Layouts;
import io.github.luanfrombrazil.kvasir.graph.view.GraphEditor;
import io.github.luanfrombrazil.kvasir.graph.view.GraphView;
import io.github.luanfrombrazil.kvasir.graph.view.ViewParameters;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrop;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrops;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteEditorPane;
import io.github.luanfrombrazil.kvasir.note.NoteSections;
import io.github.luanfrombrazil.kvasir.note.NoteLinks;
import io.github.luanfrombrazil.kvasir.note.NotePaper;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import io.github.luanfrombrazil.kvasir.vault.VaultWatcher;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import io.github.luanfrombrazil.kvasir.kanban.KanbanEditor;
import io.github.luanfrombrazil.kvasir.calendar.CalendarEntry;
import io.github.luanfrombrazil.kvasir.calendar.CalendarSource;
import io.github.luanfrombrazil.kvasir.calendar.CalendarView;
import io.github.luanfrombrazil.kvasir.kanban.KanbanView;
import javafx.scene.control.Label;
import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The main screen: explorer on the left, the graph of the open level in the middle. */
final class MainView extends BorderPane implements GraphEditor, KanbanEditor, CalendarSource {

    /** A row of the explorer. */
    private record Entry(Track track, Card card, Card parent) {
        String label() {
            return card == null ? (track == null ? "" : track.name()) : card.title();
        }
    }

    private final Vault vault;
    /** The decks of the vault (D-115), each in its own file. */
    private final io.github.luanfrombrazil.kvasir.deck.DeckStore deckStore;
    private final List<io.github.luanfrombrazil.kvasir.deck.Deck> decks = new ArrayList<>();
    private final List<Layout> layouts = Layouts.createAll();
    private final ViewParameters parameters = new ViewParameters();
    private final GraphView graphView = new GraphView(parameters, layouts.getFirst());
    private final ContextMenus contextMenus = new ContextMenus(this);
    private final Map<Track, LevelEditor> editors = new HashMap<>();
    private final TreeView<Entry> explorer = new TreeView<>();
    private final HBox path = new HBox(4);
    private final Pane overlay = new Pane();
    private final StackPane graphArea = new StackPane(graphView, overlay);
    private final BorderPane noteArea = new BorderPane();
    private final Label status = new Label();
    /** The item that shows a file in the system's file manager, on any system. */
    static final String SHOW_IN_FOLDER = "Mostrar na pasta";
    private static final String SHOW_INNER_CARDS = "explorerShowsInnerCards";
    private static final String FLASHCARD_SETTINGS = "flashcards";
    private static final int MAX_GHOSTS = 4;
    private static final String FILE_DROP = "fileDrop";

    /** What to do with a file dropped on a card (D-60). */
    enum FileDrop {
        ASK("Perguntar"), MOVE("Mover para a Biblioteca"), PATH_ONLY("Copiar caminho");

        private final String label;

        FileDrop(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private FileDrop fileDrop = FileDrop.ASK;

    private final java.util.Set<Card> openPath = new java.util.HashSet<>();
    private boolean showInnerCards;
    private io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings flashcardSettings =
            io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings.DEFAULT;
    private Card explorerLevel;
    private LevelEditor editor;
    private final VaultWatcher watcher;
    private final java.util.Set<java.nio.file.Path> externalChanges = new java.util.HashSet<>();
    private final javafx.animation.PauseTransition externalPause =
            new javafx.animation.PauseTransition(javafx.util.Duration.millis(300));
    private CardEditorPane cardEditor;
    private NoteEditorPane noteEditor;

    // The board: another view of the same level, with its grouping and order saved per track.
    private static final String KANBAN = "kanban";
    private final KanbanView kanbanView = new KanbanView();
    private final io.github.luanfrombrazil.kvasir.deck.DeckListView deckView = new io.github.luanfrombrazil.kvasir.deck.DeckListView();
    private final io.github.luanfrombrazil.kvasir.deck.DeckPageView deckPage = new io.github.luanfrombrazil.kvasir.deck.DeckPageView();
    /** The Flashcards module: the list of decks, or the page of one (D1). */
    private final javafx.scene.layout.StackPane deckArea = new javafx.scene.layout.StackPane(deckView);
    private final Map<String, Map<String, Object>> kanbanChoices = new HashMap<>();
    private final ComboBox<KanbanBridge.Grouping> grouping = new ComboBox<>();
    private final ComboBox<KanbanBridge.Sort> sorting = new ComboBox<>();
    private final ToggleButton descending = new ToggleButton("↓");
    /** The module shown in the center (graph, kanban, calendar...), or null for the start page. */
    private String openView;
    /** Open documents, in the order of their tabs; the start page of a new tab is one too. */
    private final List<Doc> docs = new ArrayList<>();
    /** The document showing in the center, or null while a module shows. */
    private Doc activeDoc;
    private final BorderPane workspace = new BorderPane();
    private final StackPane sidePanel = new StackPane();
    private boolean sideCollapsed;
    private boolean barOnRight;
    private boolean panelOnRight;
    private final io.github.luanfrombrazil.kvasir.shell.DocumentTabs documentTabs =
            new io.github.luanfrombrazil.kvasir.shell.DocumentTabs(new io.github.luanfrombrazil.kvasir.shell.DocumentTabs.Host() {
                @Override
                public void select(String key) {
                    docs.stream().filter(d -> d.key().equals(key)).findFirst().ifPresent(MainView.this::showDoc);
                }

                @Override
                public void close(String key) {
                    docs.stream().filter(d -> d.key().equals(key)).findFirst().ifPresent(MainView.this::closeDoc);
                }

                @Override
                public void add() {
                    openHome();
                }

                @Override
                public void menu(String key, javafx.scene.Node owner, double screenX, double screenY) {
                    tabMenu(key, owner, screenX, screenY);
                }
            });
    private io.github.luanfrombrazil.kvasir.home.HomeView homeView;
    private io.github.luanfrombrazil.kvasir.search.SearchPanel searchPanel;
    private io.github.luanfrombrazil.kvasir.shell.ModuleBar moduleBar;
    private final javafx.scene.layout.Region pathDivider = new javafx.scene.layout.Region();
    private final HBox moduleTools = new HBox(8);

    /**
     * An open document: the start page of a new tab (card null) or the note of a card.
     */
    private record Doc(String key, Card card, String book) {
        static final String HOME = "home";

        boolean home() {
            return card == null && book == null;
        }

        boolean note() {
            return card != null;
        }

        boolean reading() {
            return book != null;
        }
    }

    // The calendar shows the dates of every track; each track can be hidden, as in "Meus calendários".
    private static final String CALENDAR_HIDDEN = "calendarHiddenTracks";
    private static final String HIDDEN_MODULES = "hiddenModules";
    private static final String BAR_ON_RIGHT = "moduleBarOnRight";
    private static final String PANEL_ON_RIGHT = "sidePanelOnRight";
    private static final String SIDE_COLLAPSED = "sidePanelCollapsed";
    /** What a track without its own display uses, and what a new track starts with (item 19). */
    private static final String DEFAULT_DISPLAY = "defaultDisplay";
    private Track.Display defaultDisplay = Track.Display.NONE;
    private static final String CALENDAR_MODE = "calendarMode";
    private final CalendarView calendarView = new CalendarView();
    private final java.util.Set<String> hiddenCalendars = new java.util.HashSet<>();
    private final HBox graphTools = new HBox(8);
    private final HBox kanbanTools = new HBox(8);
    // The Lista module (5.6) and, on the graph, the board and the list, the saved views and their filter (2.3.1).
    private static final String LIST = "list";
    private final io.github.luanfrombrazil.kvasir.list.CardListView listView =
            new io.github.luanfrombrazil.kvasir.list.CardListView();
    private final HBox listTools = new HBox(8);
    private final HBox viewTools = new HBox(6);
    private final Button filterButton = iconButton("filter", "Filtro");
    private javafx.stage.Popup filterPopup;
    /** Set while the board's controls are filled in by code, so they do not count as the user's choice. */
    private boolean fillingKanbanTools;

    MainView(Vault vault) throws IOException {
        io.github.luanfrombrazil.kvasir.ui.Fonts.load();
        getStyleClass().add("app-frame");
        // Maximized or in full screen the window has no border: the buttons reach the corner of the screen.
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.onMaximizedChanged(this, edgeToEdge ->
                pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("maximized"), edgeToEdge));
        this.vault = vault;
        this.deckStore = new io.github.luanfrombrazil.kvasir.deck.DeckStore(vault.root());
        decks.addAll(deckStore.load());
        startVideos();
        Map<String, Object> saved = vault.readSettings();
        GraphSettingsWindow.apply(saved, layouts, parameters);
        showInnerCards = Boolean.TRUE.equals(saved.get(SHOW_INNER_CARDS));
        flashcardSettings = io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings.fromData(saved.get(FLASHCARD_SETTINGS));
        if (saved.get(FILE_DROP) instanceof String mode) {
            fileDrop = FileDrop.valueOf(mode);
        }
        if (saved.get(KANBAN) instanceof Map<?, ?> choices) {
            choices.forEach((track, choice) -> {
                if (choice instanceof Map<?, ?> values) {
                    Map<String, Object> copy = new HashMap<>();
                    values.forEach((key, value) -> copy.put(String.valueOf(key), value));
                    kanbanChoices.put(String.valueOf(track), copy);
                }
            });
        }
        java.util.Set<String> hiddenModules = new java.util.LinkedHashSet<>();
        if (saved.get(HIDDEN_MODULES) instanceof List<?> modules) {
            modules.forEach(module -> hiddenModules.add(String.valueOf(module)));
        }
        ai = new AiBridge(vault, aiHost(), AiBridge.fxExecutor());
        ai.onProposalsChanged(this::proposalsChanged);
        aiCards = io.github.luanfrombrazil.kvasir.mcp.AiOrigin.of(vault, io.github.luanfrombrazil.kvasir.mcp.AiOrigin.CARDS);
        FilterBridge.setAiCards(() -> aiCards);
        ai.startIfOn();
        externalLibrary = vault.externalLibrary();
        libraryFolder = vault.libraryFolder();
        // Files left inside the tracks, from before D-96 or put there by hand, go to the Biblioteca.
        int brought = vault.moveFilesToLibrary();
        if (brought > 0) {
            System.err.println(brought + " arquivo(s) das trilhas foram para a Biblioteca.");
        }
        bibliography = new BibliographyBridge(vault, () -> libraryFolder == null ? List.of()
                : libraryItems.stream().map(item -> BibliographyBridge.reference(item, libraryFolder)).toList());
        composer = new Composer(vault, graphView, graphArea, bibliography, new Composer.Host() {
            @Override
            public void show(java.nio.file.Path pdf, io.github.luanfrombrazil.kvasir.note.PdfView.PointHandler point) {
                NotePaper paper = NotePaper.document(pdf, () -> openOutside(pdf), () -> workspace.setRight(null));
                paper.setOnPoint(point);
                workspace.setRight(paper);
            }

            @Override
            public void openNote(Card card, int line) {
                openNoteEditor(card);
                if (noteEditor != null) {
                    NoteEditorPane opened = noteEditor;
                    javafx.application.Platform.runLater(() -> opened.showLine(line));
                }
            }

            @Override
            public void ended() {
                fadeFiltered();
            }
        });
        reading.putAll(vault.readData(READING));
        kinds.putAll(vault.readData(KINDS));
        readerSettings = io.github.luanfrombrazil.kvasir.reader.ReaderSettings.of(saved.get(READER_SETTINGS));
        articleStyle = io.github.luanfrombrazil.kvasir.reader.ReaderSettings.style(saved.get(ARTICLE_STYLE),
                io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style.LATEX);
        Shortcuts.load(saved.get(SHORTCUTS) instanceof Map<?, ?> keys ? keys : Map.of());
        io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.load(saved.get(WHEEL_KEYS));
        GhostPause.load(saved.get(GHOSTS_HIDDEN_UNTIL));
        CardActions.load(saved.get(CARD_ACTIONS));
        io.github.luanfrombrazil.kvasir.ui.Menus.setShortcutsShown(!Boolean.FALSE.equals(saved.get(MENU_SHORTCUTS)));
        io.github.luanfrombrazil.kvasir.note.NoteDocument.setAuthor(saved.get(NOTE_AUTHOR) instanceof String author ? author : "");
        io.github.luanfrombrazil.kvasir.note.NoteFormat.setPreferred(io.github.luanfrombrazil.kvasir.note.NoteFormat
                .byId(saved.get(NOTE_FORMAT) instanceof String format ? format : "tex"));
        io.github.luanfrombrazil.kvasir.note.TectonicCompiler.setEngine(
                io.github.luanfrombrazil.kvasir.note.TectonicCompiler.Engine.of(saved.get(LATEX_ENGINE)));
        io.github.luanfrombrazil.kvasir.note.NoteEditorPane.setVimOn(Boolean.TRUE.equals(saved.get(VIM)));
        barOnRight = Boolean.TRUE.equals(saved.get(BAR_ON_RIGHT));
        panelOnRight = Boolean.TRUE.equals(saved.get(PANEL_ON_RIGHT));
        sideCollapsed = Boolean.TRUE.equals(saved.get(SIDE_COLLAPSED));
        if (saved.get(DEFAULT_DISPLAY) instanceof Map<?, ?> shown) {
            defaultDisplay = new Track.Display(shown.get("layout") instanceof String l ? l : null,
                    shown.get("backdrop") instanceof String b ? b : null,
                    shown.get("connections") instanceof Boolean c ? c : null,
                    shown.get("links") instanceof Boolean k ? k : null);
        }
        if (saved.get(CALENDAR_HIDDEN) instanceof List<?> hidden) {
            hidden.forEach(id -> hiddenCalendars.add(String.valueOf(id)));
        }
        if ("WEEK".equals(saved.get(CALENDAR_MODE))) {
            calendarView.setMode(CalendarView.Mode.WEEK);
        }
        graphView.setEditor(this);
        kanbanView.setEditor(this);
        deckView.setActions(new io.github.luanfrombrazil.kvasir.deck.DeckListView.Actions() {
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
                contextMenus.deckMenu(deckIds, deckView, screenX, screenY);
            }
        });
        deckPage.setActions(new io.github.luanfrombrazil.kvasir.deck.DeckPageView.Actions() {
            @Override
            public void proposalAnswered(io.github.luanfrombrazil.kvasir.deck.DeckPageView.Proposed proposed, boolean accept) {
                if (accept) {
                    ai.acceptFlashcard(proposed.changeId(), proposed.index());
                } else {
                    ai.refuseFlashcard(proposed.changeId(), proposed.index());
                }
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
                contextMenus.flashcardMenu(flashcardIds, deckPage, screenX, screenY);
            }
        });
        listView.setEditor(new io.github.luanfrombrazil.kvasir.list.ListEditor() {
            @Override
            public void cardSelected(String cardId) {
                MainView.this.cardSelected(cardId);
            }

            @Override
            public void editCard(String cardId) {
                MainView.this.editCard(cardId);
            }

            @Override
            public void createCard() {
                createCardInList();
            }

            @Override
            public void columnsChanged(List<String> columns) {
                changeView(LIST, view -> view.withOption("columns", List.copyOf(columns)));
            }

            @Override
            public void sortChanged(String column, boolean descending) {
                changeView(LIST, view -> view.withOption("sort", column).withOption("descending", column == null ? null : descending));
            }

            @Override
            public void cardMenu(String cardId, double screenX, double screenY) {
                contextMenus.listCard(cardId, listView, screenX, screenY);
            }
        });
        calendarView.setSource(this);
        calendarView.setOnModeChange(() -> {
            saveSettings();
            changeView(CALENDAR, view -> view.withOption("mode", calendarView.mode().name()));
        });
        overlay.setPickOnBounds(false);
        // The name field of a new card closes, and nothing is created, at any click outside it:
        // the canvas never takes the focus, so losing it is not enough.
        addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            if (!overlay.getChildren().isEmpty() && !(e.getTarget() instanceof javafx.scene.Node node && isInside(node, overlay))) {
                overlay.getChildren().clear();
            }
        });

        moduleBar = new io.github.luanfrombrazil.kvasir.shell.ModuleBar(modules(), hiddenModules,
                new io.github.luanfrombrazil.kvasir.shell.ModuleBar.Host() {
                    @Override
                    public void open(io.github.luanfrombrazil.kvasir.shell.BarModule module) {
                        openModule(module);
                    }

                    @Override
                    public void expandPanel() {
                        setExplorerCollapsed(false);
                    }

                    @Override
                    public void hiddenChanged(java.util.Set<String> hidden) {
                        moduleHidden(hidden);
                    }

                    @Override
                    public void barOnRight(boolean right) {
                        barOnRight = right;
                        arrangeSides();
                        saveSettings();
                    }

                    @Override
                    public void panelOnRight(boolean right) {
                        panelOnRight = right;
                        arrangeSides();
                        saveSettings();
                    }
                });
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.makeDraggable(moduleBar);
        day = new DayBridge(vault, dayHost(), java.time.LocalDateTime.now());
        getChildren().add(day.board());
        homeView = new io.github.luanfrombrazil.kvasir.home.HomeView(homeActions());
        searchPanel = new io.github.luanfrombrazil.kvasir.search.SearchPanel(
                query -> SearchBridge.find(vault.tracks(), query, this::readNote, aiCards), id -> {
                    runner.hide();
                    openCardInGraph(id);
                });
        searchPanel.getStyleClass().add("runner");
        searchPanel.setPrefSize(560, 420);
        runner.getContent().setAll(searchPanel);
        runner.setAutoHide(true);
        topBarNode = topBar();
        workspace.setTop(topBarNode);
        expandedExplorer = explorerPanel();
        sidePanel.getChildren().setAll(expandedExplorer);
        arrangeSides();
        moduleBar.showPanelButton(sideCollapsed);
        // The center shrinks before the side panel and the module bar, which keep their width.
        workspace.setMinWidth(0);
        noteArea.setMinWidth(0);
        sidePanel.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        javafx.scene.shape.Rectangle workspaceClip = new javafx.scene.shape.Rectangle();
        workspaceClip.widthProperty().bind(workspace.widthProperty());
        workspaceClip.heightProperty().bind(workspace.heightProperty());
        workspace.setClip(workspaceClip);
        setCenter(workspace);
        // No status or warning text on screen (the interface stays minimal): what is not allowed
        // is simply not offered. Real errors still go to the log.
        status.textProperty().addListener((o, before, now) -> {
            if (now != null && now.startsWith("Erro")) {
                System.err.println(now);
            }
        });

        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        externalPause.setOnFinished(e -> applyExternalChanges());
        watcher = new VaultWatcher(vault.root(), path -> javafx.application.Platform.runLater(() -> {
            externalChanges.add(path);
            externalPause.playFromStart();
        }));
        rebuildExplorer();
        if (!vault.tracks().isEmpty()) {
            openTrack(vault.tracks().getFirst());
        } else {
            status.setText("Crie uma trilha para começar.");
        }
        // The app opens on the start page (Início B), in a tab of its own.
        openHome();
        scanLibrary();
    }

    /** The Foco, the reminders and the inbox. */
    private final DayBridge day;

    DayBridge day() {
        return day;
    }

    /** The notices sit in the corner, over whatever the window shows. */
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        if (day != null) {
            javafx.scene.layout.Region board = day.board();
            board.autosize();
            board.relocate(getWidth() - board.getWidth() - 16, getHeight() - board.getHeight() - 16);
        }
    }

    private DayBridge.Host dayHost() {
        return new DayBridge.Host() {
            @Override
            public void ring(double progress, javafx.scene.paint.Color color) {
                moduleBar.setRing(FOCUS, progress, color);
            }

            @Override
            public void dialog(javafx.scene.Parent box) {
                showDialog(box);
            }

            @Override
            public void showWindow() {
                if (getScene() != null && getScene().getWindow() instanceof Stage stage) {
                    stage.show();
                    stage.setIconified(false);
                    stage.toFront();
                    stage.requestFocus();
                }
            }

            @Override
            public boolean windowFocused() {
                return getScene() != null && getScene().getWindow() != null && getScene().getWindow().isFocused();
            }

            @Override
            public void openCard(String id) {
                openCardNote(id);
            }

            @Override
            public void moveCard(String id, Track to) {
                moveCardToTrack(id, to);
            }

            @Override
            public void changed() {
                rebuildExplorer();
                if (editor != null && editor.track() == vault.inbox()) {
                    showLevel(false);
                }
                calendarView.refresh();
            }

            @Override
            public void failed(IOException error) {
                status.setText("Erro: " + error.getMessage());
            }
        };
    }

    private final javafx.stage.Popup dialog = new javafx.stage.Popup();
    /** A dialog that came up with the window closed or minimized waits for it. */
    private javafx.scene.Parent waitingDialog;

    /** A box over the whole window, which goes dark; null takes it away. */
    private void showDialog(javafx.scene.Parent box) {
        dialog.hide();
        waitingDialog = null;
        if (box == null) {
            return;
        }
        if (getScene() == null || !(getScene().getWindow() instanceof Stage stage) || !stage.isShowing() || stage.isIconified()) {
            waitingDialog = box;
            return;
        }
        StackPane shade = new StackPane(new javafx.scene.Group(box));
        shade.getStyleClass().addAll("root", "library-search-shade");
        shade.getStylesheets().setAll(getScene().getStylesheets());
        shade.setPrefSize(getWidth(), getHeight());
        dialog.setAutoFix(false);
        dialog.getContent().setAll(shade);
        javafx.geometry.Bounds bounds = localToScreen(getBoundsInLocal());
        dialog.show(this, bounds.getMinX(), bounds.getMinY());
    }

    /** Once a second, while the app runs. */
    void tick(java.time.LocalDateTime now) {
        day.tick(now);
        if (waitingDialog != null) {
            showDialog(waitingDialog);
        }
    }

    /** The note of today in the Diário, made the first time it is asked for. */
    private void openTodayNote() {
        attempt(() -> {
            Card note = vault.diaryNote(java.time.LocalDate.now());
            rebuildExplorer();
            openCardNote(note.id());
        });
    }

    /** For tests: whether a note and a card are open for editing. */
    boolean editingNoteWithCard() {
        return noteEditor != null && cardEditor != null && workspace.getCenter() == noteArea;
    }

    /** For tests: whether the name field of a new card is open. */
    boolean creatingCard() {
        return !overlay.getChildren().isEmpty();
    }

    TreeView<?> explorer() {
        return explorer;
    }

    List<Layout> layoutsForTest() {
        return layouts;
    }

    GraphView graphView() {
        return graphView;
    }

    KanbanView kanbanView() {
        return kanbanView;
    }

    /** For tests: the rows of the explorer, by name, in order, with two spaces for each level. */
    List<String> explorerLabels() {
        List<String> labels = new ArrayList<>();
        addLabels(explorer.getRoot(), -1, labels);
        return labels;
    }

    private static void addLabels(TreeItem<Entry> item, int depth, List<String> into) {
        if (item == null) {
            return;
        }
        if (depth >= 0 && item.getValue() != null) {
            into.add("  ".repeat(depth) + item.getValue().label());
        }
        for (TreeItem<Entry> child : item.getChildren()) {
            addLabels(child, depth + 1, into);
        }
    }

    // What the right-click menus (ContextMenus) use.

    KanbanBridge.Grouping kanbanGrouping() {
        return grouping.getValue();
    }

    LevelEditor levelEditor() {
        return editor;
    }

    /** For tests: the card editor shown, or null. */
    CardEditorPane cardEditor() {
        return cardEditor;
    }

    Vault vault() {
        return vault;
    }

    /** An edit to the open track; the views follow it, and a disk problem goes to the status bar. */
    void edit(Action action) {
        attempt(() -> {
            action.run();
            afterEdit();
        });
    }

    void run(Action action) {
        attempt(action);
    }

    void tell(String text) {
        status.setText(text);
    }

    /** Opens the level where the card lives, without changing what the center shows. */
    boolean goToLevelOf(String id) {
        java.util.Optional<Located> found = locate(id);
        if (found.isEmpty()) {
            return false;
        }
        attempt(() -> {
            if (editor == null || editor.track() != found.get().track()) {
                openTrack(found.get().track());
            }
            if (editor.parent() != found.get().parent()) {
                editor.open(found.get().parent());
                showLevel(true);
            }
        });
        return editor != null && editor.level().contains(found.get().card());
    }

    /** Back to the level above the inner graph that is open (Alt ←). */
    void levelUp() {
        if (editor == null || editor.parent() == null) {
            return;
        }
        Card above = locate(editor.parent().id()).map(Located::parent).orElse(null);
        closeNoteEditor();
        closeCardEditor();
        editor.open(above);
        showLevel(true);
    }

    /** Mostrar no explorador: the explorer opens with the card's row selected. */
    void revealInExplorer(String id) {
        setExplorerCollapsed(false);
        TreeItem<Entry> row = findRow(explorer.getRoot(), id);
        if (row == null && editor != null) {
            boolean before = showInnerCards;
            showInnerCards = true;
            rebuildExplorer();
            showInnerCards = before;
            row = findRow(explorer.getRoot(), id);
        }
        if (row != null) {
            for (TreeItem<Entry> up = row.getParent(); up != null; up = up.getParent()) {
                up.setExpanded(true);
            }
            explorer.getSelectionModel().clearSelection();
            explorer.getSelectionModel().select(row);
            explorer.scrollTo(Math.max(0, explorer.getRow(row) - 3));
            explorer.requestFocus();
        }
    }

    private static TreeItem<Entry> findRow(TreeItem<Entry> item, String id) {
        if (item == null) {
            return null;
        }
        if (item.getValue() != null && item.getValue().card() != null && item.getValue().card().id().equals(id)) {
            return item;
        }
        for (TreeItem<Entry> child : item.getChildren()) {
            TreeItem<Entry> found = findRow(child, id);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** Mostrar na pasta: the folder opens with the file selected. */
    /** Ordenar and Exibir in the menu of a track: how the explorer lists its cards, kept in the track. */
    void changeExplorerOrder(Track track, java.util.function.Consumer<Track> change) {
        attempt(() -> {
            change.accept(track);
            if (track != vault.inbox()) {
                vault.saveTrack(track);
            }
            rebuildExplorer();
        });
    }

    void showInFolder(java.nio.file.Path file) {
        Thread.ofVirtual().start(() -> {
            try {
                io.github.luanfrombrazil.kvasir.system.OperatingSystem.current().showInFolder(file);
            } catch (IOException | RuntimeException e) {
                javafx.application.Platform.runLater(() -> status.setText("Não foi possível abrir: " + e.getMessage()));
            }
        });
    }

    static void copyText(String text) {
        javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
        content.putString(text);
        javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
    }

    List<Layout> layouts() {
        return layouts;
    }

    boolean showsConnections() {
        return showsConnections;
    }

    boolean showsLinks() {
        return showsLinks;
    }

    void setShowsConnections(boolean shown) {
        showsConnections = shown;
        graphView.setShowConnections(shown);
        keepDisplay(d -> d.withConnections(shown));
    }

    void setShowsLinks(boolean shown) {
        showsLinks = shown;
        graphView.setShowLinks(shown);
        keepDisplay(d -> d.withLinks(shown));
    }

    /** Shows the board or the graph of the open level, as their icons on the module bar do. */
    void showKanban(boolean shown) {
        showView(shown ? "kanban" : "graph");
    }

    void showCalendar() {
        showView("calendar");
    }

    CalendarView calendarView() {
        return calendarView;
    }

    io.github.luanfrombrazil.kvasir.shell.ModuleBar moduleBar() {
        return moduleBar;
    }

    /** For tests: what the center shows: a module's id, "home", or "note". */
    String centerShows() {
        if (activeDoc != null) {
            return activeDoc.home() ? "home" : activeDoc.reading() ? "book" : "note";
        }
        return openView == null ? "home" : openView;
    }

    // The modules of the bar (D-84). Each one is its own package; the app only wires them.
    private static final String EXPLORER = "explorer";
    private static final String SETTINGS = "settings";
    private static final String VAULT = "vault";
    private static final String FOCUS = "focus";
    private static final String SHELF = "shelf";
    private static final String DECK = "deck";
    private static final String VERSIONS = "versions";
    private static final List<String> VIEWS = List.of(EXPLORER, "graph", "kanban", LIST, "calendar", SHELF, DECK, VERSIONS);
    /** The views of a track, where the card editor and the filter belong. */
    private static final List<String> TRACK_VIEWS = List.of("graph", "kanban", LIST, DECK);
    private static final String CALENDAR = "calendar";

    private static List<io.github.luanfrombrazil.kvasir.shell.BarModule> modules() {
        var view = io.github.luanfrombrazil.kvasir.shell.BarModule.Kind.VIEW;
        var panel = io.github.luanfrombrazil.kvasir.shell.BarModule.Kind.PANEL;
        var action = io.github.luanfrombrazil.kvasir.shell.BarModule.Kind.ACTION;
        return List.of(
                new io.github.luanfrombrazil.kvasir.shell.BarModule(EXPLORER, "Explorador", "folder", shift(KeyCode.E), view, false),
                new io.github.luanfrombrazil.kvasir.shell.BarModule("graph", "Grafo", "graph", shift(KeyCode.G), view, false),
                new io.github.luanfrombrazil.kvasir.shell.BarModule("kanban", "Kanban", "kanban", shift(KeyCode.K), view, false),
                new io.github.luanfrombrazil.kvasir.shell.BarModule(LIST, "Lista", "list", shift(KeyCode.I), view, false),
                new io.github.luanfrombrazil.kvasir.shell.BarModule("calendar", "Calendário", "calendar", shift(KeyCode.C), view, false),
                new io.github.luanfrombrazil.kvasir.shell.BarModule(SHELF, "Estante", "shelf", shift(KeyCode.L), view, false),
                new io.github.luanfrombrazil.kvasir.shell.BarModule(DECK, "Flashcards", "deck", shift(KeyCode.B), view, false),
                new io.github.luanfrombrazil.kvasir.shell.BarModule(VERSIONS, "Versões", "sync", null, view, false),
                new io.github.luanfrombrazil.kvasir.shell.BarModule(FOCUS, "Foco", "tomato", null, action, true),
                new io.github.luanfrombrazil.kvasir.shell.BarModule(VAULT, "Acervo", "vault", null, action, true),
                new io.github.luanfrombrazil.kvasir.shell.BarModule(SETTINGS, "Configurações", "sliders", null, action, true));
    }

    private static KeyCombination shift(KeyCode key) {
        return new KeyCodeCombination(key, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN);
    }

    private void openModule(io.github.luanfrombrazil.kvasir.shell.BarModule module) {
        switch (module.kind()) {
            case VIEW -> showView(module.id());
            case PANEL -> togglePanel(module.id());
            case ACTION -> {
                if (SETTINGS.equals(module.id())) {
                    openSettings();
                } else if (VAULT.equals(module.id())) {
                    vaultMenu();
                } else if (FOCUS.equals(module.id())) {
                    moduleBar.withButton(FOCUS, button -> day.focus().open(button, barOnRight));
                }
            }
        }
    }

    /** Explorer and search swap the side panel; clicking the one already open collapses it (5.1). */
    private void togglePanel(String id) {
        javafx.scene.Node wanted = expandedExplorer;
        boolean showing = !sideCollapsed && sidePanel.getChildren().contains(wanted);
        if (showing) {
            setExplorerCollapsed(true);
            return;
        }
        sidePanel.getChildren().setAll(wanted);
        setExplorerCollapsed(false);
    }

    /** Shows a module in the center, in place of what was there. Modules do not open tabs. */
    void showView(String id) {
        if (filterPopup != null) {
            filterPopup.hide();
        }
        if (!VIEWS.contains(id)) {
            return;
        }
        leaveNote();
        openView = id;
        activeDoc = null;
        if (CALENDAR.equals(id)) {
            refreshCalendar();
        } else if (SHELF.equals(id)) {
            scanLibrary();
        } else if (EXPLORER.equals(id)) {
            refreshExplorerView();
        } else if (VERSIONS.equals(id)) {
            versionsView().refresh(true);
        }
        showCenter(viewArea());
    }

    /**
     * The Explorador in the center (D-113): the files of the vault in detail. A row works as in
     * the side panel: a card opens with its note, a track in the graph, a file in its program.
     */
    private final io.github.luanfrombrazil.kvasir.explorer.ExplorerView explorerView =
            new io.github.luanfrombrazil.kvasir.explorer.ExplorerView(new io.github.luanfrombrazil.kvasir.explorer.ExplorerView.Host() {
                @Override
                public void open(io.github.luanfrombrazil.kvasir.explorer.ExplorerView.Item item) {
                    Object ref = explorerRefs.get(item.id());
                    if (ref instanceof Card card) {
                        openCardNote(card.id());
                    } else if (ref instanceof Track track) {
                        attempt(() -> openTrack(track));
                        showView("graph");
                    } else if (ref instanceof java.nio.file.Path file) {
                        openOutside(file);
                    }
                }

                @Override
                public void menu(io.github.luanfrombrazil.kvasir.explorer.ExplorerView.Item item, javafx.scene.Node at,
                                 double screenX, double screenY) {
                    Object ref = explorerRefs.get(item.id());
                    if (ref instanceof Card card) {
                        contextMenus.explorerCard(card.id(), at, screenX, screenY);
                    } else if (ref instanceof Track track && track != vault.inbox()) {
                        contextMenus.explorerTrack(track, at, screenX, screenY);
                    } else if (ref instanceof java.nio.file.Path file) {
                        Menus.menu(List.of(Menus.main("Abrir com o programa padrão", null, () -> openOutside(file)),
                                Menus.item("Mostrar na pasta", () -> showInFolder(file)),
                                Menus.item("Copiar caminho", () -> copyText(file.toString())))).show(at, screenX, screenY);
                    } else {
                        contextMenus.explorerSpace(at, screenX, screenY);
                    }
                }

                @Override
                public void spaceMenu(javafx.scene.Node at, double screenX, double screenY) {
                    contextMenus.explorerSpace(at, screenX, screenY);
                }
            });
    private Map<String, Object> explorerRefs = Map.of();

    private void refreshExplorerView() {
        java.nio.file.Path library;
        try {
            library = vault.libraryFolder();
        } catch (IOException e) {
            library = null;
        }
        ExplorerBridge.Rows rows = ExplorerBridge.build(vault.root(), tracksAndInbox().stream()
                .filter(t -> t != vault.inbox() || !t.cards().isEmpty()).toList(), library);
        explorerRefs = rows.refs();
        explorerView.show(rows.items());
    }

    // Versões (D-87): the vault and each track as git repositories, one row per track.
    private io.github.luanfrombrazil.kvasir.versions.VersionsView versionsView;

    io.github.luanfrombrazil.kvasir.versions.VersionsView versionsView() {
        if (versionsView == null) {
            var versions = new io.github.luanfrombrazil.kvasir.versions.VaultVersions(vault.root(),
                    io.github.luanfrombrazil.kvasir.config.UserConfig::githubTokenOrEnvironment,
                    io.github.luanfrombrazil.kvasir.note.NoteDocument::author);
            versionsView = new io.github.luanfrombrazil.kvasir.versions.VersionsView(versions,
                    new io.github.luanfrombrazil.kvasir.versions.VersionsView.Host() {
                        @Override
                        public List<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Line> lines() {
                            return versionLines();
                        }

                        @Override
                        public void importTrack() {
                            MainView.this.importTrack();
                        }

                        @Override
                        public java.util.Optional<String> publishLink(String name) {
                            return askPublishLink(name);
                        }

                        @Override
                        public void changed(String trackId) {
                            afterDownload(trackId);
                        }

                        @Override
                        public String cardTitle(String trackId, String cardId) {
                            // Asked away from the window: a look at the cards, which only the window changes.
                            Track track = vault.tracks().stream().filter(t -> t.id().equals(trackId)).findFirst().orElse(null);
                            if (track == null) {
                                return null;
                            }
                            java.util.ArrayDeque<Card> pending = new java.util.ArrayDeque<>(track.cards());
                            while (!pending.isEmpty()) {
                                Card card = pending.pop();
                                if (card.id().equals(cardId)) {
                                    return card.title();
                                }
                                pending.addAll(card.innerCards());
                            }
                            return null;
                        }
                    });
        }
        return versionsView;
    }

    // The AI (MCP, M-1 to M-12)

    private AiBridge ai;

    /** Compartilhar com IA, in the menu of a track (M-3). */
    void setAiVisible(Track track, boolean visible) {
        track.setAiVisible(visible);
        attempt(() -> vault.saveTrack(track));
    }

    private AiBridge.Host aiHost() {
        return new AiBridge.Host() {
            @Override
            public List<io.github.luanfrombrazil.kvasir.deck.Deck> all() {
                return decks;
            }

            @Override
            public void add(io.github.luanfrombrazil.kvasir.deck.Deck deck) throws IOException {
                deckStore.save(deck);
                decks.add(deck);
                sortDecks();
            }

            @Override
            public void delete(io.github.luanfrombrazil.kvasir.deck.Deck deck) throws IOException {
                deckStore.delete(deck);
                decks.remove(deck);
            }

            @Override
            public void save(io.github.luanfrombrazil.kvasir.deck.Deck deck) throws IOException {
                deckStore.save(deck);
            }

            @Override
            public java.nio.file.Path libraryFolder() {
                return libraryFolder;
            }

            @Override
            public List<io.github.luanfrombrazil.kvasir.library.LibraryItem> libraryItems() {
                return libraryItems;
            }

            @Override
            public Map<String, Object> reading() {
                return reading;
            }

            @Override
            public void tracksChanged(java.util.Set<String> trackIds, boolean changedDecks) {
                // Read again from disk, as after Baixar: the graph, the editor and the decks.
                trackIds.forEach(MainView.this::afterDownload);
                if (trackIds.isEmpty() && changedDecks) {
                    rebuildExplorer();
                }
                if (DECK.equals(openView)) {
                    showDeck();
                }
            }

            @Override
            public void problem(String text) {
                status.setText(text);
            }

            @Override
            public javafx.stage.Window window() {
                return MainView.this.window();
            }
        };
    }

    /** For tests: the bridge of the AI. */
    AiBridge ai() {
        return ai;
    }

    /** The cards the AI made and the user accepted (M-14), for the filter and the search. */
    private java.util.Set<String> aiCards = java.util.Set.of();

    /** The AI proposed, or the user answered a proposal: the graph and the deck page draw them again. */
    private void proposalsChanged() {
        aiCards = io.github.luanfrombrazil.kvasir.mcp.AiOrigin.of(vault, io.github.luanfrombrazil.kvasir.mcp.AiOrigin.CARDS);
        if (editor != null) {
            showLevel(false);
        } else {
            showDeck();
        }
    }

    /** The flashcards the AI proposed for a deck that exists (M-21), for its page. */
    private List<io.github.luanfrombrazil.kvasir.deck.DeckPageView.Proposed> proposedFlashcards(
            io.github.luanfrombrazil.kvasir.deck.Deck deck) {
        List<io.github.luanfrombrazil.kvasir.deck.DeckPageView.Proposed> proposed = new ArrayList<>();
        if (ai == null || deck == null) {
            return proposed;
        }
        for (var change : ai.draft().changes()) {
            if (change.kind() == io.github.luanfrombrazil.kvasir.mcp.Draft.Kind.ADD_FLASHCARDS && deck.id().equals(change.text("deck"))) {
                List<Object> items = change.list("flashcards");
                for (int i = 0; i < items.size(); i++) {
                    if (items.get(i) instanceof Map<?, ?> item) {
                        proposed.add(new io.github.luanfrombrazil.kvasir.deck.DeckPageView.Proposed(change.id(), i,
                                io.github.luanfrombrazil.kvasir.flashcard.FlashcardType.fromKey(
                                        item.get("type") == null ? "basic" : item.get("type")).label(),
                                String.valueOf(item.get("front"))));
                    }
                }
            }
        }
        return proposed;
    }

    /** The check or the X of proposals in the graph (M-16 to M-20). */
    @Override
    public void proposalsAnswered(List<String> changeIds, boolean accept) {
        if (accept) {
            ai.accept(changeIds);
        } else {
            ai.refuse(changeIds);
        }
    }

    /** The tracks as the versions see them, with the note of each card inside the track's folder. */
    private List<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Line> versionLines() {
        List<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Line> lines = new ArrayList<>();
        for (Track track : vault.tracks()) {
            java.nio.file.Path folder = vault.root().resolve(track.folder());
            Map<String, String> notes = new HashMap<>();
            java.util.ArrayDeque<Card> pending = new java.util.ArrayDeque<>(track.cards());
            while (!pending.isEmpty()) {
                Card card = pending.pop();
                pending.addAll(card.innerCards());
                java.nio.file.Path note = vault.notePath(card);
                if (note.startsWith(folder)) {
                    notes.put(folder.relativize(note).toString().replace('\\', '/'), card.id());
                }
            }
            lines.add(new io.github.luanfrombrazil.kvasir.versions.VaultVersions.Line(track.id(), track.name(), folder, notes));
        }
        return lines;
    }

    /**
     * Publicar: a repository made on GitHub with the name the user types (private unless the box
     * says otherwise), or the link of an empty repository made elsewhere.
     */
    private java.util.Optional<String> askPublishLink(String name) {
        var dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(window(), "Publicar " + name);
        String token = io.github.luanfrombrazil.kvasir.config.UserConfig.githubTokenOrEnvironment();
        boolean github = token != null && !token.isBlank();
        TextField repository = new TextField(io.github.luanfrombrazil.kvasir.versions.GitHubRepositories
                .repositoryName(name.equals("Acervo geral") ? "acervo" : name));
        repository.setPromptText("Nome do repositório");
        Label final_ = new Label();
        final_.getStyleClass().add("home-meta");
        Runnable showName = () -> {
            String typed = repository.getText() == null ? "" : repository.getText().strip();
            String used = io.github.luanfrombrazil.kvasir.versions.GitHubRepositories.repositoryName(typed);
            final_.setText(typed.isEmpty() || used.equals(typed) ? "" : used);
        };
        repository.textProperty().addListener((o, was, now) -> showName.run());
        CheckBox hidden = new CheckBox("Privado (só você vê)");
        hidden.setSelected(true);
        TextField link = new TextField();
        link.setPromptText("Link de um repositório vazio");
        VBox content = new VBox(8);
        if (github) {
            content.getChildren().addAll(repository, final_, hidden, link);
        } else {
            content.getChildren().add(link);
        }
        dialog.content(content);
        dialog.cancel();
        if (github) {
            Button create = dialog.button("github", "Criar no GitHub", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.PRIMARY);
            create.disableProperty().bind(repository.textProperty().isEmpty().or(link.textProperty().isNotEmpty()));
        }
        Button publish = dialog.button("link", "Publicar no link", github
                ? io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.SECONDARY : io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.PRIMARY);
        publish.disableProperty().bind(link.textProperty().isEmpty());
        String answer = dialog.showAndWait().orElse("");
        if (answer.equals("link")) {
            return java.util.Optional.of(link.getText().strip());
        }
        if (answer.equals("github")) {
            try {
                return java.util.Optional.of(new io.github.luanfrombrazil.kvasir.versions.GitHubRepositories()
                        .create(token, repository.getText().strip(), hidden.isSelected()));
            } catch (IOException e) {
                status.setText(e.getMessage());
            }
        }
        return java.util.Optional.empty();
    }

    /**
     * After Baixar, the files on disk are newer than the app's: the track is read again, and so are
     * the decks; a Baixar of the vault may bring whole tracks.
     */
    private void afterDownload(String trackId) {
        attempt(() -> {
            if (trackId == null) {
                vault.readNewTracks();
            } else {
                Track old = vault.tracks().stream().filter(t -> t.id().equals(trackId)).findFirst().orElse(null);
                if (old != null) {
                    boolean open = editor != null && editor.track() == old;
                    Track fresh = vault.reloadTrack(old);
                    editors.remove(old);
                    if (open) {
                        closeNoteEditor();
                        closeCardEditor();
                        editor = new LevelEditor(vault, fresh);
                        editors.put(fresh, editor);
                        editor.open(null);
                        showLevel(true);
                    }
                }
            }
            decks.clear();
            decks.addAll(deckStore.load());
            sortDecks();
            rebuildExplorer();
        });
    }

    /** The vault with no track: Nova trilha and Importar trilha, in the middle of the space. */
    javafx.scene.Node emptyState() {
        Button add = new Button("Nova trilha", io.github.luanfrombrazil.kvasir.ui.Icons.icon("plus", 16));
        add.getStyleClass().add("empty-state-button");
        add.setOnAction(e -> createTrack());
        Button bring = new Button("Importar trilha", io.github.luanfrombrazil.kvasir.ui.Icons.icon("git-branch", 16));
        bring.getStyleClass().add("empty-state-button");
        bring.setOnAction(e -> importTrack());
        HBox both = new HBox(12, add, bring);
        both.setAlignment(javafx.geometry.Pos.CENTER);
        StackPane pane = new StackPane(both);
        pane.getStyleClass().add("empty-state");
        return pane;
    }

    /** For tests: the Explorador in the center. */
    io.github.luanfrombrazil.kvasir.explorer.ExplorerView explorerView() {
        return explorerView;
    }

    private javafx.scene.Node viewArea() {
        if (openView == null) {
            return homeView;
        }
        // With no track, the views of a track and an empty Explorador show only the way to make one.
        if (editor == null && TRACK_VIEWS.contains(openView)
                || EXPLORER.equals(openView) && vault.tracks().isEmpty()) {
            return emptyState();
        }
        return switch (openView) {
            case "calendar" -> calendarView;
            case "kanban" -> kanbanView;
            case LIST -> listView;
            case SHELF -> shelfView;
            case DECK -> deckArea;
            case EXPLORER -> explorerView;
            case VERSIONS -> versionsView();
            default -> graphArea;
        };
    }

    /** Puts a view or a document in the center and brings the bar on top in line with it. */
    private void showCenter(javafx.scene.Node node) {
        // What was picked on the start page takes the place of its tab, as in a browser.
        if (replacingHome != null && node != homeView) {
            int place = docs.indexOf(replacingHome);
            docs.remove(replacingHome);
            if (place >= 0 && activeDoc != null && docs.remove(activeDoc)) {
                docs.add(Math.min(place, docs.size()), activeDoc);
            }
            replacingHome = null;
        }
        if (node == homeView) {
            refreshHome();
        }
        // Leaving the book on the whole screen, by any way, gives the window back as it was.
        if (readerFullScreen && node != fullScreenReader) {
            exitReaderFullScreen();
        }
        workspace.setCenter(node);
        // Theater mode (D-86): around the book, the interface goes almost black.
        pseudoClassStateChanged(THEATER, node instanceof io.github.luanfrombrazil.kvasir.reader.ReaderView);
        // The card editor belongs to the views of the track; the start page and the calendar stand alone.
        if (node == graphArea || node == kanbanView || node == listView) {
            if (workspace.getRight() == null) {
                workspace.setRight(cardEditor);
            }
        } else if (node != noteArea) {
            workspace.setRight(null);
        }
        boolean onTrack = shownModule() != null && editor != null;
        path.setVisible(onTrack);
        path.setManaged(onTrack);
        pathDivider.setVisible(onTrack);
        pathDivider.setManaged(onTrack);
        boolean graph = activeDoc == null && "graph".equals(openView);
        boolean board = activeDoc == null && "kanban".equals(openView);
        graphTools.setVisible(graph);
        graphTools.setManaged(graph);
        kanbanTools.setVisible(board);
        kanbanTools.setManaged(board);
        boolean list = activeDoc == null && LIST.equals(openView);
        listTools.setVisible(list);
        listTools.setManaged(list);
        boolean views = filteredModule() != null && editor != null;
        viewTools.setVisible(views);
        viewTools.setManaged(views);
        if (views) {
            refreshViewTools();
        }
        if (!views && filterPopup != null) {
            filterPopup.hide();
        }
        refreshBarMark();
        documentTabs.setTabs(docs.stream().map(this::tab).toList(), activeDoc == null ? null : activeDoc.key());
    }

    /** The blue mark: the module in the center; none on the start page and documents (D-113). */
    private void refreshBarMark() {
        moduleBar.setActive(activeDoc == null ? openView : null);
    }

    private io.github.luanfrombrazil.kvasir.shell.DocumentTabs.Tab tab(Doc doc) {
        if (doc.reading()) {
            return new io.github.luanfrombrazil.kvasir.shell.DocumentTabs.Tab(doc.key(),
                    libraryItem(doc.book()).map(i -> i.title()).orElse(doc.book()), "book");
        }
        return doc.home() ? new io.github.luanfrombrazil.kvasir.shell.DocumentTabs.Tab(doc.key(), "Nova aba", null)
                : new io.github.luanfrombrazil.kvasir.shell.DocumentTabs.Tab(doc.key(), doc.card().title(), "document");
    }

    /** The start page whose tab goes away once one of its options opens something. */
    private Doc replacingHome;

    /** Runs an option of the start page: what it opens replaces the tab "Nova aba". */
    private void fromHome(Runnable action) {
        replacingHome = activeDoc != null && activeDoc.home() ? activeDoc : null;
        action.run();
    }

    /** The + of the tabs: the start page in a tab; there is never more than one of those. */
    private void openHome() {
        replacingHome = null;
        Doc home = docs.stream().filter(Doc::home).findFirst().orElseGet(() -> {
            Doc doc = new Doc(Doc.HOME, null, null);
            docs.add(doc);
            return doc;
        });
        showDoc(home);
    }

    private void showDoc(Doc doc) {
        if (doc.home()) {
            leaveNote();
            activeDoc = doc;
            showCenter(homeView);
            return;
        }
        if (doc.reading()) {
            showReader(doc);
            return;
        }
        if (noteEditor == null || cardEditor == null || cardEditor.card() != doc.card()) {
            openNoteOf(doc.card());
        } else {
            activeDoc = doc;
            showCenter(noteArea);
        }
    }

    /** The tabs closed, the last on top, for Reabrir aba fechada. */
    private final java.util.Deque<Doc> closedDocs = new java.util.ArrayDeque<>();

    /** Ctrl Shift T: the last tab closed opens again, if its card or book is still there. */
    private void reopenDoc() {
        while (!closedDocs.isEmpty()) {
            Doc doc = closedDocs.pop();
            if (doc.reading() && libraryItem(doc.book()).isPresent()) {
                openBook(doc.book());
                return;
            }
            if (doc.note() && locate(doc.card().id()).isPresent()) {
                locate(doc.card().id()).ifPresent(where -> run(() -> {
                    if (editor == null || editor.track() != where.track()) {
                        openTrack(where.track());
                    }
                }));
                openNoteEditor(doc.card());
                return;
            }
        }
    }

    /** Right click on a tab (menus de contexto, 3). */
    private void tabMenu(String key, javafx.scene.Node owner, double screenX, double screenY) {
        List<javafx.scene.control.MenuItem> items = tabItems(key);
        if (!items.isEmpty()) {
            Menus.menu(items).show(owner, screenX, screenY);
        }
    }

    private List<javafx.scene.control.MenuItem> tabItems(String key) {
        Doc doc = docs.stream().filter(d -> d.key().equals(key)).findFirst().orElse(null);
        if (doc == null) {
            return List.of();
        }
        int index = docs.indexOf(doc);
        List<javafx.scene.control.MenuItem> items = new ArrayList<>();
        items.add(Menus.item("Fechar", Shortcuts.CLOSE_TAB, () -> closeDoc(doc)));
        items.add(Menus.disabled(Menus.item("Fechar as outras", () -> List.copyOf(docs).stream()
                .filter(d -> d != doc).forEach(this::closeDoc)), docs.size() < 2));
        items.add(Menus.disabled(Menus.item("Fechar à direita", () -> List.copyOf(docs.subList(index + 1, docs.size()))
                .forEach(this::closeDoc)), index == docs.size() - 1));
        items.add(Menus.item("Fechar todas", () -> List.copyOf(docs).forEach(this::closeDoc)));
        items.add(Menus.disabled(Menus.item("Reabrir aba fechada", Shortcuts.REOPEN_TAB, this::reopenDoc), closedDocs.isEmpty()));
        java.nio.file.Path file = null;
        if (doc.note()) {
            String id = doc.card().id();
            file = vault.notePath(doc.card());
            items.add(Menus.line());
            items.add(Menus.item("Mostrar no grafo", () -> {
                showView("graph");
                openCardInGraph(id);
            }));
            items.add(Menus.item("Mostrar no explorador", () -> revealInExplorer(id)));
        } else if (doc.reading()) {
            file = libraryItem(doc.book()).map(io.github.luanfrombrazil.kvasir.library.LibraryItem::file).orElse(null);
            items.add(Menus.line());
            items.add(Menus.item("Mostrar na estante", () -> showView(SHELF)));
        }
        if (file != null) {
            java.nio.file.Path path = file;
            items.add(Menus.item("Copiar caminho", Shortcuts.COPY_PATH, () -> copyText(path.toString())));
            items.add(Menus.item(MainView.SHOW_IN_FOLDER, Shortcuts.SHOW_IN_FOLDER, () -> showInFolder(path)));
        }
        return items;
    }

    /** The × of a tab: the document closes; the next tab, or the module that was open, takes its place. */
    private void closeDoc(Doc doc) {
        int index = docs.indexOf(doc);
        docs.remove(doc);
        if (!doc.home()) {
            closedDocs.push(doc);
        }
        if (doc.reading()) {
            var reader = readers.remove(doc.book());
            if (reader != null) {
                reader.close();
            }
        }
        if (doc != activeDoc) {
            showCenter(workspace.getCenter());
            return;
        }
        if (doc.note()) {
            leaveNote();
            closeCardEditor();
        }
        activeDoc = null;
        if (!docs.isEmpty() && openView == null) {
            showDoc(docs.get(Math.max(0, index - 1)));
        } else {
            showCenter(viewArea());
        }
    }

    private void refreshHome() {
        java.util.function.Function<Card, java.time.Instant> changed = vault::lastChanged;
        homeView.show(HomeBridge.recent(vault.tracks(), changed, java.time.Instant.now()),
                HomeBridge.upcoming(vault.tracks(), java.time.LocalDateTime.now()),
                ShelfBridge.continueReading(shelfBooks(), reading, 3));
    }

    // The Estante (D-85): the Biblioteca is a folder outside the vault, chosen once.
    // The Biblioteca (D-96) is a fixed folder inside .kvasir/, ignored by git.
    private static final String READING = "reading";
    private static final String LIBRARY_CACHE = "library-cache";
    private java.nio.file.Path libraryFolder;
    private List<io.github.luanfrombrazil.kvasir.library.LibraryItem> libraryItems = List.of();
    /** Where the reading stopped in each document, by its path inside the Biblioteca. */
    private final Map<String, Object> reading = new HashMap<>();
    private final io.github.luanfrombrazil.kvasir.shelf.ShelfView shelfView =
            new io.github.luanfrombrazil.kvasir.shelf.ShelfView(new io.github.luanfrombrazil.kvasir.shelf.ShelfView.Host() {
                @Override
                public void open(String id) {
                    openBook(id);
                }

                @Override
                public void openFolder() {
                    openLibraryFolder();
                }

                @Override
                public java.nio.file.Path file(String id) {
                    return libraryItem(id).map(io.github.luanfrombrazil.kvasir.library.LibraryItem::file).orElse(null);
                }

                @Override
                public void copy(String text) {
                    javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
                    content.putString(text);
                    javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
                }

                @Override
                public void classify(String id, io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind kind) {
                    kinds.put(id, ShelfBridge.kind(kind).name());
                    attempt(() -> vault.saveData(KINDS, kinds));
                    showShelf();
                }

                @Override
                public void filesDropped(List<java.nio.file.Path> files,
                                         io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind kind) {
                    dropIntoLibrary(files, kind);
                }

                @Override
                public void reveal(String id) {
                    libraryItem(id).ifPresent(item -> showInFolder(item.file()));
                }

                @Override
                public void openOutside(String id) {
                    libraryItem(id).ifPresent(item -> MainView.this.openOutside(item.file()));
                }
            });
    private boolean scanning;
    private boolean scanAgain;

    /**
     * Files dropped on the shelf move into the Biblioteca (D-96): into Slides or Artigos when that
     * kind is the one being looked at, so they are already sorted. A folder brings its documents.
     */
    void dropIntoLibrary(List<java.nio.file.Path> files, io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind kind) {
        if (libraryFolder == null) {
            return;
        }
        java.nio.file.Path target = kind == io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind.SLIDES
                ? libraryFolder.resolve("Slides")
                : kind == io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind.ARTICLE ? libraryFolder.resolve("Artigos") : libraryFolder;
        attempt(() -> {
            Files.createDirectories(target);
            for (java.nio.file.Path file : files) {
                java.nio.file.Path source = file.toAbsolutePath().normalize();
                if (source.startsWith(libraryFolder.toAbsolutePath().normalize())) {
                    continue;
                }
                String name = source.getFileName().toString();
                java.nio.file.Path destination = target.resolve(name);
                for (int i = 2; Files.exists(destination); i++) {
                    int dot = name.lastIndexOf('.');
                    destination = target.resolve(dot > 0 ? name.substring(0, dot) + "-" + i + name.substring(dot) : name + "-" + i);
                }
                Files.move(source, destination);
            }
        });
        scanLibrary();
    }
    /** The real cover of each document that has one, by its key; the others get a drawn cover. */
    private Map<String, java.nio.file.Path> covers = Map.of();
    /** Livro, Slides or Artigo chosen on the shelf, by key; kept in .kvasir/library-kinds.yaml. */
    private final Map<String, Object> kinds = new HashMap<>();
    private static final String KINDS = "library-kinds";

    /** For tests: whether the Biblioteca or its covers are still being read. */
    boolean libraryBusy() {
        return scanning;
    }

    io.github.luanfrombrazil.kvasir.shelf.ShelfView shelfView() {
        return shelfView;
    }

    private List<io.github.luanfrombrazil.kvasir.shelf.ShelfView.Book> shelfBooks() {
        if (libraryFolder == null) {
            return List.of();
        }
        return ShelfBridge.books(libraryFolder, libraryItems, covers, kinds, reading, vault.tracks(), vault.elements(), vault::location);
    }

    private java.util.Optional<io.github.luanfrombrazil.kvasir.library.LibraryItem> libraryItem(String key) {
        var loose = looseBooks.get(key);
        if (loose != null) {
            return java.util.Optional.of(loose);
        }
        return libraryItems.stream().filter(item -> item.key(libraryFolder).equals(key)).findFirst();
    }

    /** Documents opened in the reader from outside the Biblioteca, such as a PDF placed on the graph. */
    private final Map<String, io.github.luanfrombrazil.kvasir.library.LibraryItem> looseBooks = new HashMap<>();

    /** Opens any PDF or EPUB in a tab of the reader: as the book of the Biblioteca it is, or on its own. */
    void openInReader(java.nio.file.Path file) {
        java.nio.file.Path absolute = file.toAbsolutePath().normalize();
        var format = io.github.luanfrombrazil.kvasir.library.LibraryItem.Format.of(absolute);
        if (format == null) {
            openOutside(file);
            return;
        }
        String key = libraryFolder == null ? null : libraryItems.stream()
                .filter(item -> item.file().toAbsolutePath().normalize().equals(absolute))
                .map(item -> item.key(libraryFolder)).findFirst().orElse(null);
        if (key == null) {
            key = "file:" + absolute;
            String name = absolute.getFileName().toString();
            looseBooks.putIfAbsent(key, new io.github.luanfrombrazil.kvasir.library.LibraryItem(absolute,
                    io.github.luanfrombrazil.kvasir.library.LibraryItem.Kind.BOOK, format,
                    name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name, null, null, null, 0, null, null));
        }
        openBook(key);
    }

    /** Reads the Biblioteca in the background: opening every PDF takes a while the first time. */
    void scanLibrary() {
        showShelf();
        if (libraryFolder == null) {
            return;
        }
        if (scanning) {
            // Files arrived while reading: read again once this pass ends.
            scanAgain = true;
            return;
        }
        scanning = true;
        java.nio.file.Path folder = libraryFolder;
        Thread worker = new Thread(() -> {
            try {
                var scan = io.github.luanfrombrazil.kvasir.library.LibraryScanner.scan(folder, vault.readData(LIBRARY_CACHE));
                vault.saveData(LIBRARY_CACHE, scan.cache());
                javafx.application.Platform.runLater(() -> {
                    if (folder.equals(libraryFolder)) {
                        libraryItems = scan.items();
                        showShelf();
                        if (workspace.getCenter() == homeView) {
                            refreshHome();
                        }
                    }
                });
                // Then the real covers, a few at a time; a document without one keeps the drawn cover.
                java.nio.file.Path cache = vault.cacheFolder("covers");
                Map<String, java.nio.file.Path> found = new HashMap<>();
                int count = 0;
                for (var item : scan.items()) {
                    java.nio.file.Path cover = io.github.luanfrombrazil.kvasir.library.Covers.cover(item, cache);
                    if (cover != null) {
                        found.put(item.key(folder), cover);
                    }
                    if (++count % 6 == 0 || count == scan.items().size()) {
                        Map<String, java.nio.file.Path> ready = Map.copyOf(found);
                        javafx.application.Platform.runLater(() -> {
                            if (folder.equals(libraryFolder)) {
                                covers = ready;
                                showShelf();
                                if (workspace.getCenter() == homeView) {
                                    refreshHome();
                                }
                            }
                        });
                    }
                }
                completeLibrary(folder, scan);
                javafx.application.Platform.runLater(() -> {
                    scanning = false;
                    if (scanAgain) {
                        scanAgain = false;
                        scanLibrary();
                    }
                });
            } catch (IOException | RuntimeException e) {
                javafx.application.Platform.runLater(() -> {
                    scanning = false;
                    status.setText("Erro ao ler a Biblioteca: " + e.getMessage());
                });
            }
        }, "library-scan");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Then what the files do not say (author, publisher, year), from the online search, once per
     * file: what was found, or that nothing was, stays in the cache. Without internet the
     * documents keep what they have and are asked again the next time.
     */
    private void completeLibrary(java.nio.file.Path folder, io.github.luanfrombrazil.kvasir.library.LibraryScanner.Scan scan) {
        List<io.github.luanfrombrazil.kvasir.library.LibraryItem> items = new ArrayList<>(scan.items());
        Map<String, Object> cache = scan.cache();
        boolean changed = false;
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            String key = item.key(folder);
            if (!io.github.luanfrombrazil.kvasir.bibliography.MissingDetails.lacking(item)
                    || io.github.luanfrombrazil.kvasir.library.LibraryScanner.searched(cache, key)) {
                continue;
            }
            io.github.luanfrombrazil.kvasir.library.LibraryItem filled;
            try {
                filled = io.github.luanfrombrazil.kvasir.bibliography.MissingDetails.complete(item, bookSource);
            } catch (IOException | RuntimeException offline) {
                break;
            }
            io.github.luanfrombrazil.kvasir.library.LibraryScanner.remember(cache, key, filled);
            changed = true;
            if (!filled.equals(item)) {
                items.set(i, filled);
                List<io.github.luanfrombrazil.kvasir.library.LibraryItem> ready = List.copyOf(items);
                javafx.application.Platform.runLater(() -> {
                    if (folder.equals(libraryFolder)) {
                        libraryItems = ready;
                        showShelf();
                        if (workspace.getCenter() == homeView) {
                            refreshHome();
                        }
                    }
                });
            }
        }
        if (changed) {
            try {
                vault.saveData(LIBRARY_CACHE, cache);
            } catch (IOException | RuntimeException ignored) {
                // Only the cache: the search is asked again the next time.
            }
        }
    }

    private void showShelf() {
        shelfView.show(shelfBooks(), libraryFolder != null);
    }

    /** A folder outside the vault chosen in the settings for the Biblioteca, or null for the default (D-96). */
    private java.nio.file.Path externalLibrary;

    /**
     * Configurações › Biblioteca: by default the folder inside .kvasir/; the user may point
     * it at a folder outside the vault, and come back to the default.
     */
    private javafx.scene.Node libraryOption() {
        Label title = new Label("Biblioteca");
        title.getStyleClass().add("label-text");
        Label where = new Label();
        where.setWrapText(true);
        Runnable refresh = () -> where.setText(externalLibrary == null
                ? "Pasta do acervo" : externalLibrary.toString());
        refresh.run();
        Button choose = new Button("Usar uma pasta externa…");
        choose.setOnAction(e -> {
            javafx.stage.DirectoryChooser chooser = new javafx.stage.DirectoryChooser();
            chooser.setTitle("Pasta externa da Biblioteca");
            java.io.File folder = chooser.showDialog(choose.getScene().getWindow());
            if (folder != null) {
                changeLibrary(folder.toPath());
                refresh.run();
            }
        });
        Button reset = new Button("Voltar à pasta do acervo");
        reset.setOnAction(e -> {
            changeLibrary(null);
            refresh.run();
        });
        return new VBox(6, title, where, new HBox(8, choose, reset));
    }

    /** Points the Biblioteca at another folder; nothing is moved, the shelf only reads the new one. */
    private void changeLibrary(java.nio.file.Path external) {
        externalLibrary = external;
        saveSettings();
        attempt(() -> libraryFolder = vault.libraryFolder());
        libraryItems = List.of();
        readers.values().forEach(io.github.luanfrombrazil.kvasir.reader.ReaderView::close);
        readers.clear();
        docs.removeIf(Doc::reading);
        if (activeDoc != null && activeDoc.reading()) {
            activeDoc = null;
            showCenter(viewArea());
        }
        scanLibrary();
    }

    /** The Biblioteca is a fixed folder of the vault (D-96): this opens it so files can be put there. */
    private void openLibraryFolder() {
        if (libraryFolder != null) {
            openOutside(libraryFolder);
        }
    }

    /** Continuar leitura: the document opens in the reader (D-86), in a tab of its own, where it stopped. */
    void openBook(String id) {
        if (libraryItem(id).isEmpty()) {
            return;
        }
        String key = "book:" + id;
        Doc doc = docs.stream().filter(d -> d.key().equals(key)).findFirst().orElseGet(() -> {
            Doc created = new Doc(key, null, id);
            int at = activeDoc == null ? docs.size() : docs.indexOf(activeDoc) + 1;
            docs.add(at, created);
            return created;
        });
        showDoc(doc);
    }

    private final Map<String, io.github.luanfrombrazil.kvasir.reader.ReaderView> readers = new HashMap<>();
    private static final String READER_SETTINGS = "reader";
    private static final String SHORTCUTS = "shortcuts";
    private static final String MENU_SHORTCUTS = "menuShortcuts";
    private static final String WHEEL_KEYS = "wheelKeys";
    private static final String GHOSTS_HIDDEN_UNTIL = "ghostsHiddenUntil";
    private static final String CARD_ACTIONS = "cardActions";
    private static final String NOTE_AUTHOR = "note-author";
    private static final String NOTE_FORMAT = "note-format";
    private static final String LATEX_ENGINE = "latex-engine";
    private static final String VIM = "vim";
    private static final String ARTICLE_STYLE = "reader-article-style";
    /** The articles have a page style of their own; the other choices are the same for every document. */
    private io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style articleStyle =
            io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style.LATEX;
    private io.github.luanfrombrazil.kvasir.reader.ReaderSettings readerSettings =
            io.github.luanfrombrazil.kvasir.reader.ReaderSettings.DEFAULT;
    private final javafx.animation.PauseTransition readingPause = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(1));

    /** For tests: the reader of an open document. */
    io.github.luanfrombrazil.kvasir.reader.ReaderView reader(String id) {
        return readers.get(id);
    }

    private boolean isArticle(String id) {
        if (kinds.get(id) instanceof String chosen) {
            return chosen.equals(io.github.luanfrombrazil.kvasir.library.LibraryItem.Kind.ARTICLE.name());
        }
        return libraryItem(id).map(i -> i.kind() == io.github.luanfrombrazil.kvasir.library.LibraryItem.Kind.ARTICLE).orElse(false);
    }

    private void showReader(Doc doc) {
        var item = libraryItem(doc.book()).orElse(null);
        if (item == null) {
            return;
        }
        var reader = readers.get(doc.book());
        if (reader == null) {
            Map<String, Object> entry = readingEntry(doc.book());
            int chapter = entry.get("chapter") instanceof Number n ? n.intValue() : 0;
            double fraction = entry.get("fraction") instanceof Number f ? f.doubleValue()
                    : entry.get("page") instanceof Number p && item.format() == io.github.luanfrombrazil.kvasir.library.LibraryItem.Format.PDF
                    ? Math.max(0, p.intValue() - 1) : 0;
            try {
                reader = io.github.luanfrombrazil.kvasir.reader.ReaderView.open(item.file(), item.title(),
                        isArticle(doc.book()) ? readerSettings.with(articleStyle) : readerSettings,
                        chapter, fraction, readerHost(doc.book()));
            } catch (IOException | RuntimeException e) {
                status.setText("Erro ao abrir o livro: " + e.getMessage());
                openOutside(item.file());
                return;
            }
            readers.put(doc.book(), reader);
            reader.setMarks(savedMarks(doc.book(), "marks"));
            reader.setBookmarks(savedMarks(doc.book(), "bookmarks"));
            reader.setView(new io.github.luanfrombrazil.kvasir.reader.Pages.View(
                    "height".equals(entry.get("fit")) ? io.github.luanfrombrazil.kvasir.reader.Pages.Fit.HEIGHT
                            : "width".equals(entry.get("fit")) ? io.github.luanfrombrazil.kvasir.reader.Pages.Fit.WIDTH : null,
                    entry.get("turns") instanceof Number turns ? turns.intValue() : 0));
            reader.setCenteredOnWindow(true);
        }
        leaveNote();
        activeDoc = doc;
        Map<String, Object> entry = readingEntry(doc.book());
        entry.put("opened", System.currentTimeMillis());
        reading.put(doc.book(), entry);
        saveReading();
        showCenter(reader);
        reader.requestFocus();
    }

    private io.github.luanfrombrazil.kvasir.reader.ReaderView.Host readerHost(String id) {
        return new io.github.luanfrombrazil.kvasir.reader.ReaderView.Host() {
            @Override
            public void back() {
                showView(SHELF);
            }

            @Override
            public void moved(int chapter, double fraction, int page, int pages, double progress) {
                Map<String, Object> entry = readingEntry(id);
                entry.put("chapter", chapter);
                entry.put("fraction", fraction);
                entry.put("progress", progress);
                if (page > 0) {
                    entry.put("page", page);
                    entry.put("pages", pages);
                }
                if (progress >= 0.999) {
                    entry.put("done", true);
                }
                reading.put(id, entry);
                readingPause.setOnFinished(e -> saveReading());
                readingPause.playFromStart();
            }

            @Override
            public void settingsChanged(io.github.luanfrombrazil.kvasir.reader.ReaderSettings settings) {
                if (isArticle(id)) {
                    articleStyle = settings.style();
                    readerSettings = settings.with(readerSettings.style());
                } else {
                    readerSettings = settings;
                }
                saveSettings();
            }

            @Override
            public void theater(boolean on) {
                pseudoClassStateChanged(THEATER, on);
                var reader = readers.get(id);
                if (reader != null) {
                    reader.setCenteredOnWindow(on);
                }
            }

            @Override
            public void marksChanged(List<io.github.luanfrombrazil.kvasir.reader.Pages.Mark> marks) {
                Map<String, Object> entry = readingEntry(id);
                var reader = readers.get(id);
                int chapters = reader == null ? 1 : Math.max(1, reader.chapterCount());
                List<Map<String, Object>> kept = new ArrayList<>();
                for (var mark : marks) {
                    Map<String, Object> data = new HashMap<>();
                    data.put("chapter", mark.chapter());
                    data.put("block", mark.block());
                    data.put("start", mark.start());
                    data.put("end", mark.end());
                    data.put("color", mark.color());
                    data.put("text", mark.text());
                    if (mark.note() != null) {
                        data.put("note", mark.note());
                    }
                    // Where it is in the book, from 0 to 1, for the little tab on the cover in the Estante.
                    data.put("at", Math.min(1, (mark.chapter() + 0.5) / chapters));
                    kept.add(data);
                }
                entry.put("marks", kept);
                reading.put(id, entry);
                saveReading();
            }

            @Override
            public void bookmarksChanged(List<io.github.luanfrombrazil.kvasir.reader.Pages.Mark> bookmarks) {
                Map<String, Object> entry = readingEntry(id);
                List<Map<String, Object>> kept = new ArrayList<>();
                for (var bookmark : bookmarks) {
                    Map<String, Object> saved = new HashMap<>(Map.of("chapter", bookmark.chapter(), "block", bookmark.block(),
                            "start", bookmark.start(), "end", bookmark.end()));
                    if (bookmark.note() != null) {
                        saved.put("note", bookmark.note());
                    }
                    kept.add(saved);
                }
                entry.put("bookmarks", kept);
                reading.put(id, entry);
                saveReading();
            }

            @Override
            public void viewChanged(io.github.luanfrombrazil.kvasir.reader.Pages.View view) {
                Map<String, Object> entry = readingEntry(id);
                if (view.fit() == null) {
                    entry.remove("fit");
                } else {
                    entry.put("fit", view.fit().name().toLowerCase(java.util.Locale.ROOT));
                }
                entry.put("turns", view.turns());
                reading.put(id, entry);
                saveReading();
            }

            @Override
            public void fullScreen() {
                toggleReaderFullScreen();
            }
        };
    }

    private static final javafx.css.PseudoClass THEATER = javafx.css.PseudoClass.getPseudoClass("theater");
    private boolean readerFullScreen;
    private javafx.scene.Node fullScreenReader;
    private javafx.scene.Node topBarNode;

    /**
     * The corners of the reader: the book alone on the whole screen, with no bar, explorer or tabs;
     * the same button, or Esc, brings everything back.
     */
    void toggleReaderFullScreen() {
        if (!(getScene() != null && getScene().getWindow() instanceof Stage stage)) {
            return;
        }
        if (!readerFullScreen) {
            readerFullScreen = true;
            fullScreenReader = workspace.getCenter();
            setLeft(null);
            setRight(null);
            workspace.setTop(null);
            stage.setFullScreenExitHint("");
            stage.fullScreenProperty().addListener(new javafx.beans.value.ChangeListener<>() {
                @Override
                public void changed(javafx.beans.value.ObservableValue<? extends Boolean> o, Boolean was, Boolean now) {
                    if (!now) {
                        stage.fullScreenProperty().removeListener(this);
                        leaveReaderFullScreen();
                    }
                }
            });
            stage.setFullScreen(true);
        } else {
            stage.setFullScreen(false);
            leaveReaderFullScreen();
        }
    }

    private void exitReaderFullScreen() {
        if (getScene() != null && getScene().getWindow() instanceof Stage stage && stage.isFullScreen()) {
            stage.setFullScreen(false);
        }
        leaveReaderFullScreen();
    }

    private void leaveReaderFullScreen() {
        if (!readerFullScreen) {
            return;
        }
        readerFullScreen = false;
        fullScreenReader = null;
        workspace.setTop(topBarNode);
        arrangeSides();
    }

    private Map<String, Object> readingEntry(String id) {
        Map<String, Object> entry = new HashMap<>();
        if (reading.get(id) instanceof Map<?, ?> old) {
            old.forEach((k, v) -> entry.put(String.valueOf(k), v));
        }
        return entry;
    }

    /** The marks or the bookmarks kept for a book in reading.yaml, as the reader takes them. */
    private List<io.github.luanfrombrazil.kvasir.reader.Pages.Mark> savedMarks(String id, String list) {
        List<io.github.luanfrombrazil.kvasir.reader.Pages.Mark> marks = new ArrayList<>();
        if (readingEntry(id).get(list) instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> m && m.get("chapter") instanceof Number chapter
                        && m.get("block") instanceof Number block && m.get("start") instanceof Number start
                        && m.get("end") instanceof Number end) {
                    String color = m.get("color") instanceof String c && c.startsWith("#") ? c : "#F2D16B";
                    marks.add(new io.github.luanfrombrazil.kvasir.reader.Pages.Mark(chapter.intValue(),
                            block.intValue(), start.intValue(), end.intValue(), color,
                            m.get("note") instanceof String note ? note : null,
                            m.get("text") instanceof String text ? text : ""));
                }
            }
        }
        return marks;
    }

    private void saveReading() {
        attempt(() -> vault.saveData(READING, reading));
    }

    private io.github.luanfrombrazil.kvasir.home.HomeView.Actions homeActions() {
        return new io.github.luanfrombrazil.kvasir.home.HomeView.Actions() {
            @Override
            public void newNote() {
                fromHome(MainView.this::newNote);
            }

            @Override
            public void newTrack() {
                fromHome(MainView.this::createTrack);
            }

            @Override
            public void today() {
                fromHome(MainView.this::openTodayNote);
            }

            @Override
            public void goToFile() {
                fromHome(MainView.this::goToFileSearch);
            }

            @Override
            public void commands() {
                fromHome(() -> showCommands(homeView));
            }

            @Override
            public void openCard(String id) {
                fromHome(() -> openCardNote(id));
            }

            @Override
            public void openBook(String id) {
                fromHome(() -> MainView.this.openBook(id));
            }
        };
    }

    /** Nova nota: a card at the root of the open track, with its title ready to be typed. */
    private void newNote() {
        if (editor == null) {
            createTrack();
            return;
        }
        showView("graph");
        createCardInTrack(editor.track());
    }

    /** Ctrl Espaço, Ir para arquivo: the runner, a box in the middle of the window that finds cards and passages of notes in every track. */
    private final javafx.stage.Popup runner = new javafx.stage.Popup();

    private void goToFileSearch() {
        if (getScene() == null) {
            return;
        }
        javafx.stage.Window window = getScene().getWindow();
        searchPanel.getStylesheets().setAll(getScene().getStylesheets());
        runner.show(window, window.getX() + (window.getWidth() - 560) / 2, window.getY() + 120);
        searchPanel.focusField();
    }

    private final BibliographyBridge bibliography;
    private final Composer composer;

    /** Compor documento, from the cards selected in the graph. */
    void composeDocument() {
        if (editor == null) {
            return;
        }
        List<String> selected = selectedCards();
        showView("graph");
        closeCardEditor();
        workspace.setRight(null);
        composer.start(editor.track(), editor.level(),
                editor.parent() == null ? editor.track().name() : editor.parent().title(), selected);
    }

    private static io.github.luanfrombrazil.kvasir.bibliography.BookSource bookSource =
            new io.github.luanfrombrazil.kvasir.bibliography.OnlineBooks();

    /** For tests: what answers instead of the network. */
    static void useBookSource(io.github.luanfrombrazil.kvasir.bibliography.BookSource source) {
        bookSource = source;
    }

    private final javafx.stage.Popup librarySearch = new javafx.stage.Popup();

    /** Buscar livro: for a card, what is picked joins its bibliography; with no card, it opens. */
    void searchLibrary(Card card, String text) {
        if (getScene() == null || editor == null) {
            return;
        }
        io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch panel =
                new io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch(
                        card == null ? editor.track().name() : card.title(), text,
                        new io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch.Host() {
            @Override
            public List<io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch.Row> works() {
                Map<String, Integer> uses = bibliography.uses();
                var mine = card == null ? null : card.property(
                        io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class).orElse(null);
                return bibliography.works().stream()
                        .map(work -> new io.github.luanfrombrazil.kvasir.bibliography.LibrarySearch.Row(work,
                                uses.getOrDefault(work.id(), 0), mine != null && mine.has(work.id()),
                                covers.containsKey(work.id()) ? covers.get(work.id()).toUri().toString() : null))
                        .toList();
            }

            @Override
            public List<io.github.luanfrombrazil.kvasir.bibliography.Reference> online(String query) throws IOException {
                return bookSource.find(query);
            }

            @Override
            public void pick(io.github.luanfrombrazil.kvasir.bibliography.Reference work) {
                librarySearch.hide();
                if (card == null) {
                    openWork(work.id());
                } else {
                    link(work);
                }
            }

            @Override
            public void add(io.github.luanfrombrazil.kvasir.bibliography.Reference work) {
                attempt(() -> bibliography.add(work));
                if (card != null) {
                    link(work);
                }
            }

            private void link(io.github.luanfrombrazil.kvasir.bibliography.Reference work) {
                attempt(() -> {
                    editor.addWork(card, new io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work(
                            work.id(), work.title(), work.author(), false));
                    afterEdit();
                });
                if (cardEditor != null && cardEditor.card() == card) {
                    cardEditor.refresh();
                }
            }

            @Override
            public void remove(io.github.luanfrombrazil.kvasir.bibliography.Reference work) {
                attempt(() -> bibliography.remove(work.id()));
                if (cardEditor != null) {
                    cardEditor.refresh();
                }
            }

            @Override
            public void close() {
                librarySearch.hide();
            }
        });
        // Over the whole window, which goes dark; a click outside the box closes it.
        StackPane shade = new StackPane(panel);
        shade.getStyleClass().addAll("root", "library-search-shade");
        shade.getStylesheets().setAll(getScene().getStylesheets());
        shade.setPrefSize(getWidth(), getHeight());
        StackPane.setAlignment(panel, javafx.geometry.Pos.TOP_CENTER);
        StackPane.setMargin(panel, new Insets(90, 0, 0, 0));
        shade.setOnMouseClicked(e -> {
            if (e.getTarget() == shade) {
                librarySearch.hide();
            }
        });
        librarySearch.setAutoHide(true);
        librarySearch.getContent().setAll(shade);
        javafx.geometry.Bounds box = localToScreen(getBoundsInLocal());
        librarySearch.show(this, box.getMinX(), box.getMinY());
        panel.focusField();
    }

    /** Comandos: every action of the app in one menu. */
    private void showCommands(javafx.scene.Node near) {
        List<javafx.scene.control.MenuItem> items = new ArrayList<>(List.of(heading("Comandos")));
        items.add(command("Nova nota", "Ctrl N", this::newNote));
        items.add(command("Nova trilha", "Ctrl Shift N", this::createTrack));
        items.add(command("Ir para arquivo", "Ctrl Space", this::goToFileSearch));
        for (var module : moduleBar.modules()) {
            if (module.kind() == io.github.luanfrombrazil.kvasir.shell.BarModule.Kind.VIEW && moduleBar.isShown(module.id())) {
                items.add(command("Abrir " + module.name(), module.shortcut() == null ? ""
                        : module.shortcut().getDisplayText().replace('+', ' '), () -> openModule(module)));
            }
        }
        if (editor != null) {
            items.add(command("Buscar livro", "", () -> searchLibrary(null, "")));
            items.add(command("Compor documento", "", this::composeDocument));
        }
        if (editor != null) {
            items.add(command("Preâmbulo da trilha", "", this::editPreamble));
        }
        items.add(command("Configurações", "", this::openSettings));
        // What the right-click menus offer here: the selected cards, the graph, the open tab (rule 7).
        List<javafx.scene.control.MenuItem> actions = new ArrayList<>(paletteActions());
        if (!actions.isEmpty()) {
            items.add(heading("Ações"));
            for (javafx.scene.control.MenuItem action : actions) {
                items.add(command(action.getText(), action.getAccelerator() == null ? "" : Shortcuts.text(action.getAccelerator()),
                        action::fire));
            }
        }
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
        menu.getItems().setAll(items);
        javafx.geometry.Bounds box = near.localToScreen(near.getBoundsInLocal());
        if (box != null) {
            menu.show(near, box.getMinX() + box.getWidth() / 2 - 140, box.getMinY() + 150);
        }
    }

    /** The items of the menus that apply now, flattened for the palette. */
    List<javafx.scene.control.MenuItem> paletteActions() {
        List<javafx.scene.control.MenuItem> actions = new ArrayList<>();
        if (activeDoc == null && "graph".equals(openView) && editor != null) {
            actions.addAll(contextMenus.paletteItems());
        }
        if (activeDoc != null) {
            ContextMenus.flatten(tabItems(activeDoc.key()), "Aba › ", actions);
        }
        ContextMenus.flatten(List.of(Menus.item("Recolher tudo no explorador", this::collapseExplorer)), "", actions);
        ContextMenus.flatten(viewItems(), "", actions);
        return actions;
    }

    private static javafx.scene.control.MenuItem command(String name, String keys, Runnable action) {
        Label label = new Label(name);
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        Label hint = new Label(keys);
        hint.getStyleClass().add("menu-shortcut");
        HBox row = new HBox(10, label, space, hint);
        row.setMinWidth(280);
        javafx.scene.control.CustomMenuItem item = new javafx.scene.control.CustomMenuItem(row);
        item.setOnAction(e -> action.run());
        return item;
    }

    /** A card of the start page: its note opens straight away, in a tab, with the card beside it. */
    void openCardNote(String id) {
        java.util.Optional<Located> found = locate(id);
        if (found.isEmpty()) {
            return;
        }
        attempt(() -> {
            if (editor == null || editor.track() != found.get().track()) {
                openTrack(found.get().track());
            }
            if (editor.parent() != found.get().parent()) {
                editor.open(found.get().parent());
                showLevel(true);
            }
        });
        graphView.focusCard(id);
        openNoteEditor(found.get().card());
    }

    /** Clicking a card of the start page or of the search: its track opens and the camera flies to it. */
    void openCardInGraph(String id) {
        java.util.Optional<Located> found = locate(id);
        if (found.isEmpty()) {
            return;
        }
        attempt(() -> {
            if (editor == null || editor.track() != found.get().track()) {
                openTrack(found.get().track());
            }
            if (editor.parent() != found.get().parent()) {
                editor.open(found.get().parent());
                showLevel(true);
            }
        });
        showView("graph");
        graphView.focusCard(id);
    }

    private void openSettings() {
        openSettings(SettingsWindow.GENERAL, null);
    }

    private SettingsWindow settingsWindow;
    /** The track whose states and preamble the settings show. */
    private Track settingsTrack;

    /** Configurações in its own window, at that category, for that track when it has one. */
    void openSettings(String category, Track track) {
        if (track != null) {
            settingsTrack = track;
        }
        if (settingsWindow == null) {
            Map<String, java.util.function.Supplier<javafx.scene.Node>> pages = new java.util.LinkedHashMap<>();
            pages.put(SettingsWindow.GENERAL, this::generalPage);
            pages.put(SettingsWindow.STATES, () -> trackPage(this::statesPage));
            // Editor and LaTeX are one page: what the editor does, then how the notes compile.
            pages.put(SettingsWindow.EDITOR, () -> new VBox(14, editorPage(), SettingsPages.heading("LaTeX"),
                    SettingsPages.latexPage(this::saveSettings), SettingsPages.heading("Trilha"),
                    trackPage(this::latexPage)));
            pages.put(SettingsWindow.ACTIONS, this::actionsPage);
            pages.put(SettingsWindow.DEFAULT_VIEW, this::defaultViewPage);
            pages.put(SettingsWindow.GRAPH, () -> GraphSettingsWindow.pane(layouts, parameters,
                    this::onLayoutSetting, this::onViewSetting));
            pages.put(SettingsWindow.CALENDAR, this::calendarPage);
            pages.put(SettingsWindow.FLASHCARDS, this::flashcardsPage);
            pages.put(SettingsWindow.MODULES, this::modulesPage);
            pages.put(SettingsWindow.LIBRARY, this::libraryOption);
            pages.put(SettingsWindow.AI, () -> ai.page(java.nio.file.Path.of(System.getProperty("user.home"))));
            pages.put(SettingsWindow.APPEARANCE, this::appearancePage);
            pages.put(SettingsWindow.SHORTCUTS, this::shortcutsPage);
            settingsWindow = new SettingsWindow(getScene().getWindow(), getScene().getStylesheets(), pages);
        }
        settingsWindow.show(category);
    }

    /** For tests: the settings window, once it was opened. */
    SettingsWindow settingsWindow() {
        return settingsWindow;
    }

    /** The track the settings show: the one chosen there, or the open one, or the first. */
    private Track settingsTrack() {
        if (settingsTrack == null || !vault.tracks().contains(settingsTrack)) {
            settingsTrack = editor != null ? editor.track() : vault.tracks().isEmpty() ? null : vault.tracks().getFirst();
        }
        return settingsTrack;
    }

    /** A page about one track: the track to choose on top, and the page of the chosen one. */
    private javafx.scene.Node trackPage(java.util.function.Function<Track, javafx.scene.Node> page) {
        Track track = settingsTrack();
        if (track == null) {
            Button add = new Button("Nova trilha", io.github.luanfrombrazil.kvasir.ui.Icons.icon("plus", 16));
            add.getStyleClass().addAll("empty-state-button", "settings-empty");
            add.setOnAction(e -> {
                settingsWindow.hide();
                createTrack();
            });
            return new VBox(add);
        }
        ComboBox<Track> choice = new ComboBox<>();
        choice.getItems().setAll(vault.tracks());
        choice.setConverter(named(Track::name));
        choice.setValue(track);
        choice.getStyleClass().add("chip");
        choice.setOnAction(e -> {
            if (choice.getValue() != null && choice.getValue() != settingsTrack) {
                settingsTrack = choice.getValue();
                settingsWindow.refresh();
            }
        });
        return new VBox(14, choice, page.apply(track));
    }

    /** Editor: the Vim mode of the note editor. */
    private javafx.scene.Node editorPage() {
        CheckBox vim = new CheckBox();
        vim.setSelected(NoteEditorPane.vimOn());
        vim.setOnAction(e -> {
            NoteEditorPane.setVimOn(vim.isSelected());
            if (noteEditor != null) {
                noteEditor.vimChanged();
            }
            saveSettings();
        });
        CheckBox suggestions = new CheckBox();
        suggestions.setSelected(!GhostPause.hidden(System.currentTimeMillis()));
        suggestions.setOnAction(e -> {
            if (suggestions.isSelected()) {
                GhostPause.show();
            } else {
                GhostPause.hide(System.currentTimeMillis(), null);
            }
            graphView.setGhosts(ghosts());
            saveSettings();
        });
        return new VBox(0, SettingsPages.row("Modo Vim", vim), SettingsPages.row("Sugestões de cards", suggestions));
    }

    /** Ações (D-118): what the double click and Enter do on each type, on a file and on a deck. */
    private javafx.scene.Node actionsPage() {
        VBox page = new VBox(14);
        for (CardActions.Target target : CardActions.Target.values()) {
            List<CardActions.Action> options = target.options();
            page.getChildren().add(SettingsPages.row(target.title(), SettingsPages.segmented(options,
                    options.stream().map(CardActions.Action::title).toList(), CardActions.of(target), List.of(),
                    action -> {
                        CardActions.set(target, action);
                        saveSettings();
                    })));
        }
        return page;
    }

    /** Geral: the vault, the author of the notes, what a dropped file does, the orphan notes. */
    private javafx.scene.Node generalPage() {
        Label root = new Label(vault.root().toString());
        root.getStyleClass().add("settings-path");
        root.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS);
        root.setMinWidth(0);
        TextField author = new TextField(io.github.luanfrombrazil.kvasir.note.NoteDocument.author());
        author.setPrefColumnCount(18);
        Runnable keepAuthor = () -> {
            if (!author.getText().strip().equals(io.github.luanfrombrazil.kvasir.note.NoteDocument.author())) {
                io.github.luanfrombrazil.kvasir.note.NoteDocument.setAuthor(author.getText());
                saveSettings();
            }
        };
        author.setOnAction(e -> keepAuthor.run());
        author.focusedProperty().addListener((o, was, now) -> {
            if (!now) {
                keepAuthor.run();
            }
        });
        HBox drop = SettingsPages.segmented(List.of(FileDrop.values()),
                java.util.Arrays.stream(FileDrop.values()).map(FileDrop::toString).toList(), fileDrop, List.of(),
                chosen -> {
                    fileDrop = chosen;
                    saveSettings();
                });
        CheckBox inner = new CheckBox();
        inner.setSelected(showInnerCards);
        inner.setOnAction(e -> {
            showInnerCards = inner.isSelected();
            rebuildExplorer();
            saveSettings();
        });
        List<SettingsPages.Orphan> orphans = SettingsPages.orphans(vault.tracks(), vault::notePath);
        Label count = new Label(String.valueOf(orphans.size()));
        count.getStyleClass().add("settings-path");
        HBox orphansRow = SettingsPages.row("Propriedades órfãs", count);
        orphansRow.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("alert"), !orphans.isEmpty());
        return new VBox(0, SettingsPages.row("Pasta do acervo", root),
                SettingsPages.row("Autor padrão", author),
                SettingsPages.row("Ao adicionar arquivos", drop),
                SettingsPages.row("Cards internos no explorador", inner),
                SettingsPages.githubToken(token -> {
                    try {
                        return new io.github.luanfrombrazil.kvasir.project.GitHubSource().check(token);
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }), orphansRow,
                SettingsPages.orphansList(orphans, this::relink));
    }

    /** Religar: the user picks the note that is the card's now; the card points at it from then on. */
    private void relink(SettingsPages.Orphan orphan) {
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setTitle("Nota de " + orphan.card().title());
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Nota", "*.tex", "*.md"));
        java.nio.file.Path folder = vault.notePath(orphan.card()).getParent();
        while (folder != null && !java.nio.file.Files.isDirectory(folder)) {
            folder = folder.getParent();
        }
        if (folder != null && folder.startsWith(vault.root())) {
            chooser.setInitialDirectory(folder.toFile());
        }
        java.io.File chosen = chooser.showOpenDialog(getScene().getWindow());
        if (chosen == null) {
            return;
        }
        java.nio.file.Path note = chosen.toPath().toAbsolutePath();
        if (!note.startsWith(vault.root().toAbsolutePath())) {
            status.setText("A nota precisa estar dentro do acervo.");
            return;
        }
        attempt(() -> {
            orphan.card().setNotePath(vault.root().toAbsolutePath().relativize(note).toString().replace('\\', '/'));
            vault.saveCards(orphan.track(), List.of(orphan.card()));
            optionsChanged();
            settingsWindow.refresh();
        });
    }

    /** After a change made in Configurações: the open level and the explorer show it. */
    private void optionsChanged() {
        if (editor != null) {
            afterEdit();
        } else {
            rebuildExplorer();
        }
    }

    private javafx.scene.Node statesPage(Track track) {
        return SettingsPages.statesPage(track, new TrackOptions(vault, track), change -> attempt(() -> {
            change.run();
            optionsChanged();
        }), () -> settingsWindow.refresh());
    }

    /** LaTeX: the track's preamble, what comes before the document in every note (D-78). */
    private javafx.scene.Node latexPage(Track track) {
        HBox format = SettingsPages.segmented(List.of("md", "tex"), List.of(".md", ".tex"),
                io.github.luanfrombrazil.kvasir.vault.Vault.noteFormat(track).id(), List.of(),
                chosen -> attempt(() -> {
                    track.setNoteFormat(chosen);
                    vault.saveTrack(track);
                }));
        TextArea text = new TextArea(track.preamble());
        text.setPrefRowCount(18);
        Button save = new Button("Salvar");
        save.setDisable(true);
        text.textProperty().addListener((o, was, now) -> save.setDisable(now.equals(track.preamble())));
        save.setOnAction(e -> attempt(() -> {
            track.setPreamble(text.getText());
            vault.saveTrack(track);
            save.setDisable(true);
        }));
        return new VBox(8, SettingsPages.row("Formato da nota", format), SettingsPages.row("Preâmbulo", null), text, save);
    }

    /** Visualização padrão: what a track without its own display shows, and a new track starts with. */
    private javafx.scene.Node defaultViewPage() {
        ComboBox<Layout> layout = new ComboBox<>();
        layout.getItems().setAll(layouts);
        layout.setConverter(named(Layout::name));
        layout.setValue(layouts.stream().filter(l -> l.name().equals(defaultDisplay.layout())).findFirst()
                .orElse(layouts.getFirst()));
        layout.setOnAction(e -> {
            defaultDisplay = defaultDisplay.withLayout(layout.getValue().name());
            saveSettings();
        });
        ComboBox<Backdrop> backdrop = new ComboBox<>();
        backdrop.getItems().setAll(Backdrops.ALL);
        backdrop.setConverter(named(Backdrop::name));
        backdrop.setValue(Backdrops.ALL.stream().filter(b -> b.name().equals(defaultDisplay.backdrop())).findFirst()
                .orElse(Backdrops.DEFAULT));
        backdrop.setOnAction(e -> {
            defaultDisplay = defaultDisplay.withBackdrop(backdrop.getValue().name());
            saveSettings();
        });
        CheckBox connections = new CheckBox("Conexões");
        connections.setSelected(defaultDisplay.connections() == null || defaultDisplay.connections());
        connections.setOnAction(e -> {
            defaultDisplay = defaultDisplay.withConnections(connections.isSelected());
            saveSettings();
        });
        CheckBox links = new CheckBox("Links");
        links.setSelected(defaultDisplay.links() == null || defaultDisplay.links());
        links.setOnAction(e -> {
            defaultDisplay = defaultDisplay.withLinks(links.isSelected());
            saveSettings();
        });
        return new VBox(10, labeled("Disposição", layout), labeled("Fundo", backdrop), connections, links);
    }

    private javafx.scene.Node calendarPage() {
        ComboBox<CalendarView.Mode> mode = new ComboBox<>();
        mode.getItems().setAll(CalendarView.Mode.values());
        mode.setConverter(named(m -> m == CalendarView.Mode.WEEK ? "Semana" : "Mês"));
        mode.setValue(calendarView.mode());
        mode.setOnAction(e -> {
            calendarView.setMode(mode.getValue());
            saveSettings();
        });
        VBox shown = new VBox(6);
        for (Track track : vault.tracks()) {
            CheckBox box = new CheckBox(track.name());
            box.setSelected(!hiddenCalendars.contains(track.id()));
            box.setOnAction(e -> trackShown(track.id(), box.isSelected()));
            shown.getChildren().add(box);
        }
        return new VBox(10, labeled("Visualização", mode), labeled("Trilhas no calendário", shown));
    }

    private javafx.scene.Node modulesPage() {
        VBox page = new VBox(6);
        for (var module : moduleBar.modules()) {
            if (SETTINGS.equals(module.id())) {
                continue;
            }
            CheckBox box = new CheckBox(module.name());
            box.setSelected(moduleBar.isShown(module.id()));
            box.setOnAction(e -> moduleBar.setHidden(module.id(), !box.isSelected()));
            page.getChildren().add(box);
        }
        return page;
    }

    private javafx.scene.Node appearancePage() {
        CheckBox bar = new CheckBox();
        bar.setSelected(barOnRight);
        bar.setOnAction(e -> {
            barOnRight = bar.isSelected();
            arrangeSides();
            saveSettings();
        });
        CheckBox panel = new CheckBox();
        panel.setSelected(panelOnRight);
        panel.setOnAction(e -> {
            panelOnRight = panel.isSelected();
            arrangeSides();
            saveSettings();
        });
        return SettingsPages.appearancePage(List.of(SettingsPages.row("Barra de módulos à direita", bar),
                SettingsPages.row("Painel lateral à direita", panel)));
    }

    private javafx.scene.Node shortcutsPage() {
        CheckBox shown = new CheckBox();
        shown.setSelected(io.github.luanfrombrazil.kvasir.ui.Menus.shortcutsShown());
        shown.setOnAction(e -> {
            io.github.luanfrombrazil.kvasir.ui.Menus.setShortcutsShown(shown.isSelected());
            saveSettings();
        });
        VBox wheel = new VBox(14);
        Runnable[] drawWheel = new Runnable[1];
        drawWheel[0] = () -> {
            List<io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.Key> keys =
                    List.of(io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.Key.values());
            List<String> names = keys.stream().map(Object::toString).toList();
            wheel.getChildren().setAll(
                    SettingsPages.row("Mover na horizontal com a roda", SettingsPages.segmented(keys, names,
                            io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.horizontal(), List.of(), key -> {
                                io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.setHorizontal(key);
                                saveSettings();
                                drawWheel[0].run();
                            })),
                    SettingsPages.row("Mover na vertical com a roda", SettingsPages.segmented(keys, names,
                            io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.vertical(), List.of(), key -> {
                                io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.setVertical(key);
                                saveSettings();
                                drawWheel[0].run();
                            })),
                    SettingsPages.row("Zoom com a roda", SettingsPages.segmented(keys, names,
                            io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.zoom(), List.of(), key -> {
                                io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.setZoom(key);
                                saveSettings();
                                drawWheel[0].run();
                            })));
        };
        drawWheel[0].run();
        return new VBox(14, SettingsPages.row("Mostrar nos menus", shown), wheel,
                SettingsPages.shortcutsPage(this::saveSettings));
    }

    private static javafx.scene.Node labeled(String text, javafx.scene.Node control) {
        Label label = new Label(text);
        label.getStyleClass().add("label-text");
        return new VBox(6, label, control);
    }

    /** The vault icon: where the vault is, and a way to open its folder. */
    private void vaultMenu() {
        javafx.scene.control.MenuItem open = new javafx.scene.control.MenuItem("Abrir a pasta do acervo");
        open.setOnAction(e -> openOutside(vault.root()));
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu(
                heading(vault.root().getFileName() + "  ·  " + vault.tracks().size() + " trilhas"), open);
        moduleBar.withButton(VAULT, button -> menu.show(button, javafx.geometry.Side.RIGHT, 4, 0));
    }

    /** A module taken out of the bar: if it was showing, the start page takes its place. */
    private void moduleHidden(java.util.Set<String> hidden) {
        if (openView != null && hidden.contains(openView)) {
            openView = null;
            if (activeDoc == null) {
                showCenter(viewArea());
            }
        }
        saveSettings();
    }

    /** "Posição da barra" and "Mover painel lateral": the bar and the side panel on either edge. */
    private void arrangeSides() {
        HBox left = new HBox();
        HBox right = new HBox();
        javafx.scene.Node panel = sideCollapsed ? null : sidePanel;
        if (!barOnRight) {
            left.getChildren().add(moduleBar);
        }
        if (panel != null) {
            (panelOnRight ? right : left).getChildren().add(panel);
        }
        if (barOnRight) {
            right.getChildren().add(moduleBar);
        }
        sidePanel.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("right"), panelOnRight);
        moduleBar.setSides(barOnRight, panelOnRight);
        setLeft(left.getChildren().isEmpty() ? null : left);
        setRight(right.getChildren().isEmpty() ? null : right);
    }

    /** For tests: the modules shown on the bar. */
    List<String> visibleViews() {
        return moduleBar.shownIds().stream().filter(VIEWS::contains).toList();
    }

    /** Hides a module from the bar or shows it again, as its box in the right click menu does. */
    void setViewHidden(String view, boolean hidden) {
        moduleBar.setHidden(view, hidden);
    }

    private void kanbanTools() {
        grouping.setConverter(named(g -> editor == null ? "" : "Agrupar por: " + g.name(editor.track())));
        grouping.setOnAction(e -> kanbanChoiceChanged());
        sorting.getItems().setAll(KanbanBridge.Sort.values());
        sorting.setConverter(named(s -> "Ordenar: " + s));
        sorting.setOnAction(e -> kanbanChoiceChanged());
        descending.setOnAction(e -> {
            descending.setText(descending.isSelected() ? "↑" : "↓");
            kanbanChoiceChanged();
        });
        // As in the screens, the board's choices sit behind icon buttons; the combos only keep the values.
        Button group = iconButton("group", "Agrupar por");
        group.setOnAction(e -> {
            ToggleGroup choices = new ToggleGroup();
            List<javafx.scene.control.MenuItem> items = new ArrayList<>(List.of(heading("Agrupar por")));
            for (KanbanBridge.Grouping option : grouping.getItems()) {
                javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(option.name(editor.track()));
                item.setToggleGroup(choices);
                item.setSelected(option.equals(grouping.getValue()));
                item.setOnAction(a -> {
                    grouping.setValue(option);
                    kanbanChoiceChanged();
                });
                items.add(item);
            }
            showMenu(group, items);
        });
        Button sort = iconButton("sort", "Ordenar");
        sort.setOnAction(e -> {
            ToggleGroup by = new ToggleGroup();
            List<javafx.scene.control.MenuItem> items = new ArrayList<>(List.of(heading("Ordenar por")));
            for (KanbanBridge.Sort option : KanbanBridge.Sort.values()) {
                javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(option.toString());
                item.setToggleGroup(by);
                item.setSelected(option == sorting.getValue());
                item.setOnAction(a -> {
                    sorting.setValue(option);
                    kanbanChoiceChanged();
                });
                items.add(item);
            }
            items.add(new javafx.scene.control.SeparatorMenuItem());
            ToggleGroup direction = new ToggleGroup();
            for (boolean down : new boolean[]{false, true}) {
                javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(down ? "Decrescente" : "Crescente");
                item.setToggleGroup(direction);
                item.setSelected(descending.isSelected() == down);
                item.setOnAction(a -> {
                    descending.setSelected(down);
                    kanbanChoiceChanged();
                });
                items.add(item);
            }
            showMenu(sort, items);
        });
        kanbanTools.getChildren().setAll(group, sort);
        kanbanTools.setVisible(false);
        kanbanTools.setManaged(false);
    }

    private Backdrop currentBackdrop = Backdrops.DEFAULT;

    /** The menu of the bar applies the choice at once, without a combo box in between. */
    void chooseLayout(Layout layout) {
        if (layout != graphView.currentLayout()) {
            graphView.reorganize(layout);
        }
        keepDisplay(d -> d.withLayout(layout.name()));
    }

    void chooseBackdrop(Backdrop backdrop) {
        currentBackdrop = backdrop;
        graphView.setBackdrop(backdrop);
        keepDisplay(d -> d.withBackdrop(backdrop.name()));
    }

    /** Each track keeps its own layout, backdrop and what it draws (item 19). */
    private void keepDisplay(java.util.function.UnaryOperator<Track.Display> change) {
        if (editor == null) {
            return;
        }
        Track track = editor.track();
        track.setDisplay(change.apply(track.display()));
        keepGraphChoices(views("graph"));
        attempt(() -> vault.saveTrack(track));
    }

    /** The graph's view holds what the graph shows now, so another view of it can be different. */
    private void keepGraphChoices(SavedViews saved) {
        Track.Display display = editor.track().display();
        Map<String, Object> data = new HashMap<>();
        data.put("layout", display.layout());
        data.put("backdrop", display.backdrop());
        data.put("connections", display.connections());
        data.put("links", display.links());
        data.values().removeIf(java.util.Objects::isNull);
        saved.update(saved.current().withOption("display", data));
    }

    /** Another view of the module was chosen: its choices come with it, besides its filter. */
    private void viewChosen(String module) {
        Track track = editor.track();
        if ("graph".equals(module) && views(module).current().options().get("display") instanceof Map<?, ?> data) {
            track.setDisplay(new Track.Display(data.get("layout") instanceof String l ? l : null,
                    data.get("backdrop") instanceof String b ? b : null,
                    data.get("connections") instanceof Boolean c ? c : null,
                    data.get("links") instanceof Boolean l ? l : null));
            Layout before = graphView.currentLayout();
            applyDisplay(track);
            if (graphView.currentLayout() != before) {
                graphView.reorganize(graphView.currentLayout());
            }
        } else if (KANBAN.equals(module)) {
            fillKanbanTools();
        }
        attempt(() -> vault.saveTrack(track));
        applyView(module);
    }

    /** The track's display, field by field, or the default of the settings, or the app's own. */
    private void applyDisplay(Track track) {
        Track.Display own = track.display();
        String layoutName = own.layout() != null ? own.layout() : defaultDisplay.layout();
        Layout layout = layouts.stream().filter(l -> l.name().equals(layoutName)).findFirst().orElse(layouts.getFirst());
        graphView.useLayout(layout);
        String backdropName = own.backdrop() != null ? own.backdrop() : defaultDisplay.backdrop();
        currentBackdrop = Backdrops.ALL.stream().filter(b -> b.name().equals(backdropName)).findFirst()
                .orElse(Backdrops.DEFAULT);
        graphView.setBackdrop(currentBackdrop);
        showsConnections = own.connections() != null ? own.connections()
                : defaultDisplay.connections() == null || defaultDisplay.connections();
        showsLinks = own.links() != null ? own.links() : defaultDisplay.links() == null || defaultDisplay.links();
        graphView.setShowConnections(showsConnections);
        graphView.setShowLinks(showsLinks);
    }

    /** A square button with one of the screens' icons and a tooltip. */
    static Button iconButton(String icon, String tip) {
        Button button = new Button();
        button.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon(icon,
                io.github.luanfrombrazil.kvasir.ui.Icons.TOOLBAR));
        button.getStyleClass().add("icon-button");
        button.setTooltip(new javafx.scene.control.Tooltip(tip));
        button.setAccessibleText(tip);
        return button;
    }

    private static javafx.scene.control.MenuItem heading(String text) {
        javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(text);
        item.setDisable(true);
        item.getStyleClass().add("menu-heading");
        return item;
    }

    private static void showMenu(Button under, List<javafx.scene.control.MenuItem> items) {
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
        menu.getItems().setAll(items);
        menu.show(under, javafx.geometry.Side.BOTTOM, 0, 4);
    }

    private static void showMenu(Button under, List<javafx.scene.control.MenuItem> items, javafx.geometry.Side side) {
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
        menu.getItems().setAll(items);
        menu.show(under, side, 0, -4);
    }

    private void kanbanChoiceChanged() {
        if (fillingKanbanTools || editor == null || grouping.getValue() == null || sorting.getValue() == null) {
            return;
        }
        changeView(KANBAN, view -> view.withOption("group", grouping.getValue().key())
                .withOption("sort", sorting.getValue().name()).withOption("descending", descending.isSelected()));
    }

    /** Fills the board's controls with the open track's selections and its saved choice. */
    private void fillKanbanTools() {
        fillingKanbanTools = true;
        Track track = editor.track();
        // Kept in the view; before there were views, it was in the settings.
        Map<String, Object> choice = views(KANBAN).current().options();
        if (!choice.containsKey("group")) {
            choice = kanbanChoices.getOrDefault(track.id(), Map.of());
        }
        List<KanbanBridge.Grouping> options = new ArrayList<>(List.of(KanbanBridge.Grouping.STATE));
        track.selections().forEach(s -> options.add(KanbanBridge.Grouping.selection(s.id())));
        options.add(KanbanBridge.Grouping.TYPE);
        grouping.getItems().setAll(options);
        grouping.setValue(KanbanBridge.Grouping.fromKey((String) choice.get("group"), track));
        KanbanBridge.Sort sort = KanbanBridge.Sort.TITLE;
        if (choice.get("sort") instanceof String name) {
            try {
                sort = KanbanBridge.Sort.valueOf(name);
            } catch (IllegalArgumentException unknown) {
                // keeps the title
            }
        }
        sorting.setValue(sort);
        descending.setSelected(Boolean.TRUE.equals(choice.get("descending")));
        descending.setText(descending.isSelected() ? "↑" : "↓");
        fillingKanbanTools = false;
    }

    private void showBoard() {
        kanbanView.show(KanbanBridge.build(editor.track(), filtered(KANBAN), grouping.getValue(), sorting.getValue(),
                descending.isSelected(), this::readNote));
    }

    /** The saved views of a module of the open track; each module starts with one, named after it. */
    private SavedViews views(String module) {
        String first = switch (module) {
            case KANBAN -> "Kanban";
            case LIST -> "Lista";
            case DECK -> "Flashcards";
            case CALENDAR -> "Calendário";
            default -> "Grafo";
        };
        return SavedViews.of(editor.track(), module, first);
    }

    /** The module shown in the center, when it has views and a filter. */
    private String filteredModule() {
        return activeDoc == null && CALENDAR.equals(openView) ? CALENDAR : shownModule();
    }

    private void refreshCalendar() {
        if (editor != null && views(CALENDAR).current().options().get("mode") instanceof String mode
                && !mode.equals(calendarView.mode().name())) {
            calendarView.setMode("WEEK".equals(mode) ? CalendarView.Mode.WEEK : CalendarView.Mode.MONTH);
        } else {
            calendarView.refresh();
        }
    }

    /** The module shown in the center, when it is one of the track's views. */
    private String shownModule() {
        return activeDoc == null && openView != null && TRACK_VIEWS.contains(openView) ? openView : null;
    }

    /** Changes the view shown of a module, keeps it in the track's file and shows the result. */
    void changeView(String module, java.util.function.UnaryOperator<SavedViews.View> change) {
        if (editor == null) {
            return;
        }
        SavedViews saved = views(module);
        saved.update(change.apply(saved.current()));
        Track track = editor.track();
        attempt(() -> vault.saveTrack(track));
        applyView(module);
    }

    /** Shows a module again as its view says: the filter, and the list's columns and order. */
    private void applyView(String module) {
        switch (module) {
            case KANBAN -> showBoard();
            case LIST -> showList();
            case CALENDAR -> refreshCalendar();
            case DECK -> showDeck();
            default -> fadeFiltered();
        }
        refreshViewTools();
    }

    /** The cards of the open level that pass the filter of the module's view. */
    private List<Card> filtered(String module) {
        Filter.Group filter = views(module).current().filter();
        Track track = editor.track();
        return editor.level().stream().filter(card -> FilterBridge.accepts(filter, track, card)).toList();
    }

    /** In the graph, the cards the filter leaves out stay in their place, faded (the layout does not change). */
    private void fadeFiltered() {
        if (editor == null) {
            graphView.setFaded(java.util.Set.of());
            return;
        }
        if (composer.active()) {
            composer.fade();
            return;
        }
        java.util.Set<String> kept = filtered("graph").stream().map(Card::id).collect(java.util.stream.Collectors.toSet());
        graphView.setFaded(editor.level().stream().map(Card::id).filter(id -> !kept.contains(id))
                .collect(java.util.stream.Collectors.toSet()));
    }

    /** For tests: the decks of the vault. */
    List<io.github.luanfrombrazil.kvasir.deck.Deck> decks() {
        return decks;
    }

    /** Draws the Flashcards module again (5.11): every deck whose track is still there. */
    private void showDeck() {
        java.time.Instant now = java.time.Instant.now();
        java.time.LocalDate today = now.atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        Map<String, Track> tracks = new java.util.HashMap<>();
        vault.tracks().forEach(t -> tracks.put(t.id(), t));
        List<io.github.luanfrombrazil.kvasir.deck.DeckListView.Row> rows = new ArrayList<>();
        for (var deck : decks) {
            Track track = tracks.get(deck.track());
            if (track == null) {
                continue;
            }
            var counts = deck.today(now, today, flashcardSettings.newPerDay(), flashcardSettings.reviewsPerDay());
            // A deleted card only stops showing, so undoing the deletion brings the link back.
            List<String> cards = deck.cards().stream().map(this::locate).flatMap(java.util.Optional::stream)
                    .map(found -> found.card().title()).toList();
            rows.add(new io.github.luanfrombrazil.kvasir.deck.DeckListView.Row(deck.id(), deck.name(),
                    deck.color(), track.name(), counts.fresh(), counts.learning(), counts.review(), cards));
        }
        deckView.show(rows);
        if (deckArea.getChildren().contains(deckPage)) {
            var open = deckPage.deck();
            if (open == null || !decks.contains(open) || !tracks.containsKey(open.track())) {
                closeDeck();
            } else {
                deckPage.show(open, open.today(now, today, flashcardSettings.newPerDay(),
                        flashcardSettings.reviewsPerDay()), now, java.time.ZoneId.systemDefault());
                deckPage.setProposed(proposedFlashcards(open));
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
        deckPage.show(deck, deck.today(now, now.atZone(java.time.ZoneId.systemDefault()).toLocalDate(),
                flashcardSettings.newPerDay(), flashcardSettings.reviewsPerDay()), now, java.time.ZoneId.systemDefault());
        deckArea.getChildren().setAll(deckPage);
        if (!DECK.equals(openView) || activeDoc != null) {
            showView(DECK);
        }
    }

    /** Back to the list of decks. */
    void closeDeck() {
        deckArea.getChildren().setAll(deckView);
    }

    /** Saves the deck a little after the last change, so typing does not write the file at each key. */
    private final javafx.animation.PauseTransition deckSave = new javafx.animation.PauseTransition(
            javafx.util.Duration.millis(400));
    private io.github.luanfrombrazil.kvasir.deck.Deck deckToSave;

    private void deckChanged(io.github.luanfrombrazil.kvasir.deck.Deck deck) {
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
            attempt(() -> deckStore.save(deck));
        }
    }

    /** Adicionar (E1): the window that creates flashcards in the open deck. */
    void addFlashcards() {
        var deck = deckPage.deck();
        if (deck == null) {
            return;
        }
        var window = new io.github.luanfrombrazil.kvasir.deck.FlashcardWindow(getScene() == null ? null
                : getScene().getWindow(), deck.name(), flashcardPictures(), flashcard -> {
            deck.flashcards().add(flashcard);
            attempt(() -> deckStore.save(deck));
            showDeck();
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
            showDeck();
        }, () -> {
            deck.flashcards().remove(flashcard);
            deckToSave = deck;
            saveDeckNow();
            deckPage.select(null);
            showDeck();
        }));
    }

    /** The fields of a flashcard (E2), saved as they change; remove may be null. */
    private javafx.scene.Node flashcardPanel(io.github.luanfrombrazil.kvasir.deck.Deck deck,
                                             io.github.luanfrombrazil.kvasir.deck.Flashcard flashcard,
                                             Runnable closed, Runnable remove) {
        var fields = new io.github.luanfrombrazil.kvasir.deck.FlashcardEditor(flashcardPictures(),
                () -> deckChanged(deck));
        fields.edit(flashcard);
        Button close = new Button();
        close.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon("close", 14));
        close.getStyleClass().add("deck-back");
        close.setOnAction(e -> {
            saveDeckNow();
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
    private List<io.github.luanfrombrazil.kvasir.deck.Flashcard> copiedFlashcards = List.of();
    private Runnable undoDelete;

    /** The keys of the list and of the page of a deck; the review takes its own. */
    private boolean deckKey(KeyEvent event) {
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
        vault.tracks().forEach(t -> ids.add(t.id()));
        return ids;
    }

    boolean anyDue(List<String> deckIds) {
        java.time.Instant now = java.time.Instant.now();
        java.time.LocalDate today = now.atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        return deckIds.stream().map(this::deck).filter(java.util.Objects::nonNull).anyMatch(d -> d.today(now, today,
                flashcardSettings.newPerDay(), flashcardSettings.reviewsPerDay()).total() > 0);
    }

    /** Novo flashcard: the page of the deck and the window to create. */
    void newFlashcard(String deckId) {
        openDeck(deckId);
        addFlashcards();
    }

    /** Renomear: the name becomes a field in the list. */
    void renameDeck(String deckId) {
        if (!DECK.equals(openView) || activeDoc != null) {
            showView(DECK);
        }
        closeDeck();
        deckView.startRenaming(deckId);
    }

    private void deckRenamed(String deckId, String name) {
        var deck = deck(deckId);
        if (deck == null) {
            return;
        }
        deck.setName(name);
        attempt(() -> deckStore.save(deck));
        sortDecks();
        showDeck();
        if (editor != null) {
            showLevel(false);
        }
    }

    private void sortDecks() {
        decks.sort(java.util.Comparator.comparing(io.github.luanfrombrazil.kvasir.deck.Deck::name,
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
            attempt(() -> deckStore.save(copy));
            decks.add(copy);
            pasted.add(copy.id());
        }
        sortDecks();
        showDeck();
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

    /**
     * Mostrar no grafo: the graph where the deck was put, with it in the middle. Ligar a card: a deck in
     * no graph goes to the graph of its track first, so a link can be dragged from it to a card.
     */
    void showDeckInGraph(String deckId) {
        var deck = deck(deckId);
        Track track = deck == null ? null : vault.tracks().stream().filter(t -> t.id().equals(deck.track()))
                .findFirst().orElse(null);
        if (track == null) {
            return;
        }
        attempt(() -> {
            if (editor == null || editor.track() != track) {
                openTrack(track);
            }
            var where = deck.placements().isEmpty() ? null : deck.placements().getFirst();
            Card parent = where == null || where.parent() == null ? null
                    : locate(where.parent()).map(Located::card).orElse(null);
            if (editor.parent() != parent) {
                editor.open(parent);
            }
            if (where == null) {
                deck.place(null, 0, 0);
                deckStore.save(deck);
            }
            showLevel(true);
        });
        showView("graph");
        graphView.focusCard(TrackGraphBridge.DECK_NODE + deckId);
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
        attempt(() -> deckStore.save(deck));
        showDeck();
        if (editor != null) {
            showLevel(false);
        }
    }

    /** Exportar: the deck in one .baralho file, its pictures inside. */
    void exportDeck(String deckId) {
        var deck = deck(deckId);
        if (deck == null) {
            return;
        }
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setInitialFileName(deck.name().replaceAll("[\\\\/:*?\"<>|]", "_")
                + io.github.luanfrombrazil.kvasir.deck.DeckExport.EXTENSION);
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Baralho",
                "*" + io.github.luanfrombrazil.kvasir.deck.DeckExport.EXTENSION));
        java.io.File file = chooser.showSaveDialog(window());
        if (file != null) {
            attempt(() -> io.github.luanfrombrazil.kvasir.deck.DeckExport.write(deck, file.toPath(), vault.root()));
        }
    }

    /** Importar: a .baralho file becomes a deck of the open track, or of the first one. */
    void importDeck() {
        Track track = editor != null ? editor.track() : vault.tracks().isEmpty() ? null : vault.tracks().getFirst();
        if (track == null) {
            return;
        }
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Baralho",
                "*" + io.github.luanfrombrazil.kvasir.deck.DeckExport.EXTENSION));
        java.io.File file = chooser.showOpenDialog(window());
        if (file != null) {
            importDeck(file.toPath(), track);
        }
    }

    void importDeck(java.nio.file.Path file, Track track) {
        attempt(() -> {
            var deck = io.github.luanfrombrazil.kvasir.deck.DeckExport.read(file, vault.root(), track.id());
            deckStore.save(deck);
            decks.add(deck);
        });
        sortDecks();
        showDeck();
    }

    /** Excluir: asks first, because the flashcards go with the deck. */
    void deleteDecks(List<String> deckIds) {
        List<io.github.luanfrombrazil.kvasir.deck.Deck> gone = deckIds.stream().map(this::deck)
                .filter(java.util.Objects::nonNull).toList();
        if (gone.isEmpty()) {
            return;
        }
        int flashcards = gone.stream().mapToInt(d -> d.flashcards().size()).sum();
        String what = gone.size() == 1 ? "“" + gone.getFirst().name() + "”" : gone.size() + " baralhos";
        String question = flashcards == 0 ? "Excluir " + what + "?"
                : "Excluir " + what + " e " + (flashcards == 1 ? "1 flashcard" : flashcards + " flashcards") + "?";
        if (!confirm(question, "Excluir")) {
            return;
        }
        for (var deck : gone) {
            attempt(() -> deckStore.delete(deck));
            decks.remove(deck);
        }
        showDeck();
        if (editor != null) {
            showLevel(false);
        }
    }

    String openDeckId() {
        var deck = deckPage.deck();
        return deck == null ? null : deck.id();
    }

    private List<io.github.luanfrombrazil.kvasir.deck.Flashcard> pageFlashcards(List<String> ids) {
        var deck = deckPage.deck();
        return deck == null ? List.of() : ids.stream().map(deck::flashcard).filter(java.util.Objects::nonNull).toList();
    }

    private void pageChanged() {
        var deck = deckPage.deck();
        if (deck != null) {
            attempt(() -> deckStore.save(deck));
        }
        showDeck();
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
        pageFlashcards(ids).forEach(io.github.luanfrombrazil.kvasir.deck.Flashcard::reset);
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
        attempt(() -> deckStore.save(to));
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
        List<io.github.luanfrombrazil.kvasir.deck.Flashcard> before = new ArrayList<>(deck.flashcards());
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
            attempt(() -> deckStore.save(deck));
            showDeck();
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
    private final io.github.luanfrombrazil.kvasir.deck.StudyView studyView =
            new io.github.luanfrombrazil.kvasir.deck.StudyView();
    private io.github.luanfrombrazil.kvasir.flashcard.StudySession study;
    private final Map<String, io.github.luanfrombrazil.kvasir.deck.Deck> studyDecks = new java.util.HashMap<>();
    private List<String> studyDeckIds = List.of();
    private java.time.Instant studyStart;
    private int studyAnswered;
    private int studyRight;

    /** Estudar: the line of today of these decks, in the place of the list or the page. */
    void startStudy(List<String> deckIds) {
        java.time.Instant now = java.time.Instant.now();
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        java.time.LocalDate today = now.atZone(zone).toLocalDate();
        java.util.Set<String> trackIds = new java.util.HashSet<>();
        vault.tracks().forEach(t -> trackIds.add(t.id()));
        studyDecks.clear();
        List<io.github.luanfrombrazil.kvasir.flashcard.Study.Source> sources = new ArrayList<>();
        List<String> chosen = new ArrayList<>();
        for (var deck : decks) {
            if (deckIds.contains(deck.id()) && trackIds.contains(deck.track())) {
                chosen.add(deck.id());
                deck.flashcards().forEach(f -> studyDecks.put(f.id(), deck));
                sources.addAll(deck.sources());
            }
        }
        var line = io.github.luanfrombrazil.kvasir.flashcard.Study.queue(sources, now, today,
                flashcardSettings.newPerDay(), flashcardSettings.reviewsPerDay());
        if (line.isEmpty()) {
            return;
        }
        studyDeckIds = List.copyOf(chosen);
        study = new io.github.luanfrombrazil.kvasir.flashcard.StudySession(line,
                flashcardSettings.schedulerInUse(), zone);
        studyStart = now;
        studyAnswered = 0;
        studyRight = 0;
        studyView.setActions(new io.github.luanfrombrazil.kvasir.deck.StudyView.Actions() {
            @Override
            public void answer(io.github.luanfrombrazil.kvasir.flashcard.Answer answer) {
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
        if (!DECK.equals(openView) || activeDoc != null) {
            showView(DECK);
        }
        showQuestion();
    }

    /** For tests: the review on screen. */
    io.github.luanfrombrazil.kvasir.deck.StudyView studyView() {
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
        studyView.show(io.github.luanfrombrazil.kvasir.deck.StudyPrompts.prompt(deck.name(),
                flashcardOf(entry), entry.item().key(), study.position() + " de " + study.total() + " hoje",
                study.waits(now), path -> {
                    java.nio.file.Path file = vault.root().resolve(path);
                    return java.nio.file.Files.exists(file) ? file.toUri().toString() : null;
                }));
        studyView.requestFocus();
    }

    private io.github.luanfrombrazil.kvasir.deck.Flashcard flashcardOf(
            io.github.luanfrombrazil.kvasir.flashcard.Study.Entry entry) {
        var deck = studyDecks.get(entry.flashcardId());
        return deck == null ? null : deck.flashcard(entry.flashcardId());
    }

    /** Each answer goes into the flashcard and the deck is saved at once. */
    private void studyAnswered(io.github.luanfrombrazil.kvasir.flashcard.Answer answer) {
        if (study == null || study.current() == null) {
            return;
        }
        java.time.Instant now = java.time.Instant.now();
        var entry = study.current();
        var deck = studyDecks.get(entry.flashcardId());
        var flashcard = flashcardOf(entry);
        var next = study.answer(answer, now);
        flashcard.answered(next.item(), answer, now);
        studyAnswered++;
        if (answer != io.github.luanfrombrazil.kvasir.flashcard.Answer.AGAIN) {
            studyRight++;
        }
        attempt(() -> deckStore.save(deck));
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
        attempt(() -> deckStore.save(deck));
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
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        java.time.LocalDate tomorrow = now.atZone(zone).toLocalDate().plusDays(1);
        java.time.Instant endOfTomorrow = tomorrow.plusDays(1).atStartOfDay(zone).toInstant().minusSeconds(1);
        List<io.github.luanfrombrazil.kvasir.deck.Deck> studied = decks.stream()
                .filter(d -> studyDeckIds.contains(d.id())).toList();
        int dueTomorrow = studied.stream().mapToInt(d -> d.today(endOfTomorrow, tomorrow,
                flashcardSettings.newPerDay(), flashcardSettings.reviewsPerDay()).total()).sum();
        String name = studied.size() == 1 ? studied.getFirst().name() : "Tudo";
        String nextId = nextDueDeck();
        var nextDeck = nextId == null ? null : deck(nextId);
        int nextDue = nextDeck == null ? 0 : nextDeck.today(now, now.atZone(zone).toLocalDate(),
                flashcardSettings.newPerDay(), flashcardSettings.reviewsPerDay()).total();
        long minutes = Math.max(1, java.time.Duration.between(studyStart, now).toMinutes());
        int right = studyAnswered == 0 ? 100 : Math.round(100f * studyRight / studyAnswered);
        studyView.showEnd(new io.github.luanfrombrazil.kvasir.deck.StudyView.End(name, studyAnswered, minutes,
                right, dueTomorrow == 0 ? null
                : "Próxima revisão amanhã · " + dueTomorrow + (dueTomorrow == 1 ? " carta" : " cartas"),
                nextDeck == null ? null : nextDeck.name(), nextDue));
        study = null;
    }

    /** The first deck, in the order of the list, with something due today. */
    private String nextDueDeck() {
        java.time.Instant now = java.time.Instant.now();
        java.time.LocalDate today = now.atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        java.util.Set<String> trackIds = new java.util.HashSet<>();
        vault.tracks().forEach(t -> trackIds.add(t.id()));
        return decks.stream().filter(d -> trackIds.contains(d.track()))
                .filter(d -> d.today(now, today, flashcardSettings.newPerDay(),
                        flashcardSettings.reviewsPerDay()).total() > 0)
                .map(io.github.luanfrombrazil.kvasir.deck.Deck::id).findFirst().orElse(null);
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
        showDeck();
    }

    /** The pictures of the flashcards go to the Biblioteca (D-96), in a folder of their own. */
    private io.github.luanfrombrazil.kvasir.deck.FlashcardEditor.Pictures flashcardPictures() {
        return new io.github.luanfrombrazil.kvasir.deck.FlashcardEditor.Pictures() {
            @Override
            public String store(javafx.scene.image.Image image) {
                try {
                    java.nio.file.Path folder = vault.libraryFolder().resolve("Flashcards");
                    java.nio.file.Files.createDirectories(folder);
                    java.nio.file.Path file = folder.resolve(java.util.UUID.randomUUID() + ".png");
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
                java.io.File chosen = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
                if (chosen == null) {
                    return null;
                }
                try {
                    java.nio.file.Path folder = vault.libraryFolder().resolve("Flashcards");
                    java.nio.file.Files.createDirectories(folder);
                    java.nio.file.Path file = folder.resolve(java.util.UUID.randomUUID() + "-" + chosen.getName());
                    java.nio.file.Files.copy(chosen.toPath(), file);
                    return inVault(file);
                } catch (IOException e) {
                    return null;
                }
            }

            @Override
            public javafx.scene.image.Image load(String path) {
                java.nio.file.Path file = vault.root().resolve(path);
                return java.nio.file.Files.exists(file) ? new javafx.scene.image.Image(file.toUri().toString()) : null;
            }
        };
    }

    /** A path of the vault, with / as on every system, or the absolute path when it is outside. */
    private String inVault(java.nio.file.Path file) {
        java.nio.file.Path absolute = file.toAbsolutePath().normalize();
        java.nio.file.Path root = vault.root().toAbsolutePath().normalize();
        return absolute.startsWith(root) ? root.relativize(absolute).toString().replace('\\', '/') : absolute.toString();
    }

    /** Novo baralho: in the open track, or the first one. */
    void createDeck(String name) {
        Track track = editor != null ? editor.track() : vault.tracks().isEmpty() ? null : vault.tracks().getFirst();
        if (track == null) {
            return;
        }
        var deck = new io.github.luanfrombrazil.kvasir.deck.Deck(track.id(), name);
        attempt(() -> deckStore.save(deck));
        decks.add(deck);
        decks.sort(java.util.Comparator.comparing(io.github.luanfrombrazil.kvasir.deck.Deck::name,
                String.CASE_INSENSITIVE_ORDER));
        showDeck();
    }

    private javafx.scene.Node flashcardsPage() {
        var settings = flashcardSettings;
        javafx.scene.control.Spinner<Integer> retention = new javafx.scene.control.Spinner<>(70, 99,
                (int) Math.round(settings.retention() * 100));
        retention.setEditable(true);
        retention.setPrefWidth(90);
        retention.setDisable(io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings.SM2.equals(settings.scheduler()));
        retention.valueProperty().addListener((o, was, value) -> {
            flashcardSettings = flashcardSettings.withRetention(value / 100.0);
            saveSettings();
        });
        HBox scheduler = SettingsPages.segmented(
                List.of(io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings.FSRS,
                        io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings.SM2),
                List.of("FSRS", "SM-2"), settings.scheduler(), List.of(), chosen -> {
                    flashcardSettings = flashcardSettings.withScheduler(chosen);
                    retention.setDisable(io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings.SM2.equals(chosen));
                    saveSettings();
                });
        scheduler.setMaxWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        javafx.scene.control.Spinner<Integer> fresh = new javafx.scene.control.Spinner<>(0, 9999, settings.newPerDay(), 5);
        fresh.setEditable(true);
        fresh.setPrefWidth(100);
        fresh.valueProperty().addListener((o, was, value) -> {
            flashcardSettings = flashcardSettings.withNewPerDay(value);
            saveSettings();
            showDeck();
        });
        javafx.scene.control.Spinner<Integer> reviews = new javafx.scene.control.Spinner<>(0, 9999, settings.reviewsPerDay(), 10);
        reviews.setEditable(true);
        reviews.setPrefWidth(100);
        reviews.valueProperty().addListener((o, was, value) -> {
            flashcardSettings = flashcardSettings.withReviewsPerDay(value);
            saveSettings();
            showDeck();
        });
        Label percent = new Label("%");
        HBox retentionRow = new HBox(6, retention, percent);
        retentionRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return new VBox(10, labeled("Agendador", scheduler), labeled("Retenção desejada", retentionRow),
                labeled("Novos por dia", fresh), labeled("Revisões por dia", reviews));
    }

    @SuppressWarnings("unchecked")
    private void showList() {
        if (editor == null) {
            return;
        }
        SavedViews.View view = views(LIST).current();
        List<String> columns = view.options().get("columns") instanceof List<?> chosen
                ? chosen.stream().map(String::valueOf).toList() : ListBridge.DEFAULT_COLUMNS;
        String sort = view.options().get("sort") instanceof String key ? key : null;
        boolean down = Boolean.TRUE.equals(view.options().get("descending"));
        listView.show(ListBridge.columns(editor.track()), columns, ListBridge.rows(editor.track(), filtered(LIST)),
                sort, down);
    }

    io.github.luanfrombrazil.kvasir.list.CardListView listView() {
        return listView;
    }

    private void listTools() {
        Button columns = iconButton("list", "Colunas");
        columns.setOnAction(e -> listView.chooseColumns(columns));
        listTools.getChildren().setAll(columns);
        listTools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        listTools.setVisible(false);
        listTools.setManaged(false);
    }

    /** Novo card on the list: at the root of the level, with its editor open to name it. */
    void createCardInList() {
        if (editor == null) {
            return;
        }
        attempt(() -> {
            Card card = editor.createCard("Novo card", null);
            afterEdit();
            listView.select(card.id());
            openCard(card.id());
        });
    }

    /**
     * The filter with the count of its rules. The saved views have no button on the bar (D-112):
     * they are saved, opened and deleted from the palette.
     */
    private void viewTools() {
        filterButton.setOnAction(e -> toggleFilter());
        filterButton.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
        viewTools.getChildren().setAll(filterButton);
        viewTools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        viewTools.setVisible(false);
        viewTools.setManaged(false);
    }

    private void refreshViewTools() {
        String module = filteredModule();
        if (module == null || editor == null) {
            return;
        }
        SavedViews.View view = views(module).current();
        int rules = Filter.ruleCount(view.filter());
        filterButton.setText(rules == 0 ? null : String.valueOf(rules));
        filterButton.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("active"), rules > 0);
    }

    /**
     * The saved views of the module shown, for the palette (D-112): Salvar visualização names the
     * one shown as a new one; Abrir and Excluir list the others. Nothing when no module with views is shown.
     */
    List<javafx.scene.control.MenuItem> viewItems() {
        String module = filteredModule();
        if (module == null || editor == null) {
            return List.of();
        }
        SavedViews saved = views(module);
        String current = saved.current().id();
        List<javafx.scene.control.MenuItem> open = new ArrayList<>();
        List<javafx.scene.control.MenuItem> delete = new ArrayList<>();
        for (SavedViews.View view : saved.all()) {
            open.add(Menus.disabled(Menus.item(view.name(), () -> openSavedView(module, view.id())), view.id().equals(current)));
            delete.add(Menus.disabled(Menus.item(view.name(), () -> deleteSavedView(module, view.id())), saved.all().size() <= 1));
        }
        return List.of(Menus.item("Salvar visualização", () -> nameView(module, null)),
                Menus.disabled(Menus.sub("Abrir visualização", open), saved.all().size() <= 1),
                Menus.disabled(Menus.sub("Excluir visualização", delete), saved.all().size() <= 1));
    }

    void openSavedView(String module, String id) {
        SavedViews saved = views(module);
        if ("graph".equals(module)) {
            keepGraphChoices(saved);
        }
        saved.select(id);
        viewChosen(module);
    }

    void deleteSavedView(String module, String id) {
        if (views(module).delete(id)) {
            viewChosen(module);
        }
    }

    /** The name of a new view, or of the one shown, typed on the bar, before the filter. */
    void nameView(String module, SavedViews.View renaming) {
        Runnable back = () -> {
            viewTools.getChildren().setAll(filterButton);
            refreshViewTools();
        };
        TextField field = renaming == null
                ? io.github.luanfrombrazil.kvasir.ui.InlineName.field("Nome da visualização", name -> {
                    SavedViews saved = views(module);
                    if ("graph".equals(module)) {
                        keepGraphChoices(saved);
                    }
                    saved.saveAs(name);
                    Track track = editor.track();
                    attempt(() -> vault.saveTrack(track));
                    applyView(module);
                }, back)
                : io.github.luanfrombrazil.kvasir.ui.InlineName.rename(renaming.name(), name -> {
                    views(module).rename(renaming.id(), name);
                    Track track = editor.track();
                    attempt(() -> vault.saveTrack(track));
                }, back);
        field.setPrefColumnCount(14);
        viewTools.getChildren().setAll(field, filterButton);
        field.requestFocus();
    }

    /** The filter of the view shown, under its button; each change applies at once. */
    void toggleFilter() {
        if (filterPopup != null && filterPopup.isShowing()) {
            filterPopup.hide();
            return;
        }
        String module = filteredModule();
        if (module == null || editor == null) {
            return;
        }
        io.github.luanfrombrazil.kvasir.filter.FilterPanel panel = new io.github.luanfrombrazil.kvasir.filter.FilterPanel(
                FilterBridge.fields(editor.track()), views(module).current().filter(),
                filter -> changeView(module, view -> view.withFilter(filter)), null);
        panel.getStylesheets().setAll(getScene() == null ? List.of() : getScene().getStylesheets());
        filterPopup = new javafx.stage.Popup();
        filterPopup.setAutoHide(true);
        filterPopup.setAnchorLocation(javafx.stage.PopupWindow.AnchorLocation.CONTENT_TOP_RIGHT);
        filterPopup.getContent().setAll(panel);
        // The lists of a rule keep Esc to themselves, even when they are closed.
        filterPopup.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && !(panel.getScene().getFocusOwner()
                    instanceof javafx.scene.control.ComboBoxBase<?> list && list.isShowing())) {
                filterPopup.hide();
                e.consume();
            }
        });
        javafx.geometry.Bounds box = filterButton.localToScreen(filterButton.getBoundsInLocal());
        filterPopup.show(filterButton, box.getMaxX(), box.getMaxY() + 6);
    }

    /** For tests: the filter panel when it is open. */
    io.github.luanfrombrazil.kvasir.filter.FilterPanel filterPanel() {
        return filterPopup != null && filterPopup.isShowing()
                ? (io.github.luanfrombrazil.kvasir.filter.FilterPanel) filterPopup.getContent().getFirst() : null;
    }

    /** A card dropped on a column takes its value, with undo; the state counts as the user's choice. */
    @Override
    public void moveCard(String cardId, String columnId) {
        Card card = cardIn(cardId);
        KanbanBridge.Grouping by = grouping.getValue();
        if (card == null || by == null) {
            return;
        }
        attempt(() -> {
            setValue(card, by, columnId);
            afterEdit();
        });
    }

    private void setValue(Card card, KanbanBridge.Grouping by, String value) throws IOException {
        switch (by.kind()) {
            case STATE -> editor.setState(card, value);
            case TYPE -> {
                if (value != null) {
                    editor.setShape(card, io.github.luanfrombrazil.kvasir.card.CardShape.fromKey(value));
                }
            }
            case SELECTION -> editor.setSelection(card, by.selectionId(), value);
        }
    }

    /** The + of a column, or Novo card: a card at the root of the level, already in that column. */
    @Override
    public void createCardIn(String columnId) {
        if (editor == null) {
            status.setText("Crie uma trilha antes de criar cards.");
            return;
        }
        KanbanBridge.Grouping by = grouping.getValue();
        attempt(() -> {
            Card card = editor.createCard("Novo card", null);
            if (columnId != null && by != null) {
                setValue(card, by, columnId);
            }
            afterEdit();
            showNewCard(card, NewCardPlace.KANBAN);
        });
    }

    /** From this far from the eye, in pixels, it starts to show; nearer than EYE_FULL it is whole. */
    static final double EYE_REACH = 320;
    static final double EYE_FULL = 70;

    /** The eye's opacity for the mouse at that distance: the nearer, the clearer (item 17). */
    static double eyeOpacity(double distance) {
        if (distance <= EYE_FULL) {
            return 1;
        }
        if (distance >= EYE_REACH) {
            return 0;
        }
        return 1 - (distance - EYE_FULL) / (EYE_REACH - EYE_FULL);
    }
    private final Button eye = new Button();
    private final javafx.animation.FadeTransition eyeFade = new javafx.animation.FadeTransition(javafx.util.Duration.millis(180), eye);
    private final javafx.animation.PauseTransition eyeLinger = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(1.2));

    /**
     * The eye floats in a corner of the infinite space, with the display, the layout and the
     * backdrop. It shows as the mouse comes near its corner, clearer the nearer it is, fades out
     * while cards are being handled, and fades away a moment after the mouse leaves the space.
     */
    private void floatingEye() {
        eye.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon("eye", 18));
        eye.getStyleClass().add("floating-eye");
        eye.setTooltip(new javafx.scene.control.Tooltip("Exibição"));
        eye.setAccessibleText("Exibição");
        eye.setFocusTraversable(false);
        eye.setOpacity(0);
        eye.setMouseTransparent(true);
        eye.setOnAction(e -> showMenu(eye, eyeMenu(), javafx.geometry.Side.TOP));
        StackPane.setAlignment(eye, javafx.geometry.Pos.BOTTOM_RIGHT);
        StackPane.setMargin(eye, new Insets(0, 18, 18, 0));
        graphArea.getChildren().add(eye);
        eyeLinger.setOnFinished(e -> fadeEye(false));
        graphArea.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_MOVED, e -> {
            double dx = graphArea.getWidth() - 18 - 20 - e.getX();
            double dy = graphArea.getHeight() - 18 - 20 - e.getY();
            // The opacity follows the distance at once; past the reach it is simply gone.
            double opacity = eyeOpacity(Math.hypot(dx, dy));
            eyeLinger.stop();
            eyeFade.stop();
            eye.setOpacity(opacity);
            eye.setMouseTransparent(opacity < 0.3);
        });
        // Handling cards (dragging them, connecting, moving the space) hides it at once.
        graphArea.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, e -> {
            eyeLinger.stop();
            fadeEye(false);
        });
        graphArea.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> eyeLinger.playFromStart());
    }

    private void fadeEye(boolean show) {
        double target = show ? 1 : 0;
        if (eye.getOpacity() == target && eyeFade.getStatus() != javafx.animation.Animation.Status.RUNNING) {
            return;
        }
        eyeFade.stop();
        eyeFade.setFromValue(eye.getOpacity());
        eyeFade.setToValue(target);
        eye.setMouseTransparent(!show);
        eyeFade.playFromStart();
    }

    /** Exibição, Disposição and Fundo, in one menu. */
    private List<javafx.scene.control.MenuItem> eyeMenu() {
        List<javafx.scene.control.MenuItem> items = new ArrayList<>(List.of(heading("Exibição")));
        javafx.scene.control.CheckMenuItem connections = new javafx.scene.control.CheckMenuItem("Conexões");
        connections.setSelected(showsConnections);
        connections.setOnAction(a -> {
            showsConnections = connections.isSelected();
            graphView.setShowConnections(showsConnections);
            keepDisplay(d -> d.withConnections(showsConnections));
        });
        javafx.scene.control.CheckMenuItem links = new javafx.scene.control.CheckMenuItem("Links");
        links.setSelected(showsLinks);
        links.setOnAction(a -> {
            showsLinks = links.isSelected();
            graphView.setShowLinks(showsLinks);
            keepDisplay(d -> d.withLinks(showsLinks));
        });
        items.add(connections);
        items.add(links);
        items.add(new javafx.scene.control.SeparatorMenuItem());
        items.add(heading("Disposição"));
        ToggleGroup layoutGroup = new ToggleGroup();
        for (Layout option : layouts) {
            javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(option.name());
            item.setToggleGroup(layoutGroup);
            item.setSelected(option == graphView.currentLayout());
            item.setOnAction(a -> chooseLayout(option));
            items.add(item);
        }
        items.add(new javafx.scene.control.SeparatorMenuItem());
        items.add(heading("Fundo"));
        ToggleGroup backdropGroup = new ToggleGroup();
        for (Backdrop option : Backdrops.ALL) {
            javafx.scene.control.RadioMenuItem item = new javafx.scene.control.RadioMenuItem(option.name());
            item.setToggleGroup(backdropGroup);
            item.setSelected(option == currentBackdrop);
            item.setOnAction(a -> chooseBackdrop(option));
            items.add(item);
        }
        items.add(new javafx.scene.control.SeparatorMenuItem());
        javafx.scene.control.MenuItem compose = new javafx.scene.control.MenuItem("Compor documento");
        compose.setDisable(editor == null);
        compose.setOnAction(a -> composeDocument());
        items.add(compose);
        return items;
    }

    private HBox topBar() {

        floatingEye();


        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        // The graph's options live in the floating eye on the space itself, not on this bar.
        graphTools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        kanbanTools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        path.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        kanbanTools();
        pathDivider.getStyleClass().add("bar-divider");
        HBox.setMargin(pathDivider, new Insets(0, 4, 0, 4));
        // Only open documents get tabs (D-84); the module in the center shows its track and tools.
        // No ··· here: the settings are on the module bar, and the track's parameters on its right click in the explorer.
        listTools();
        viewTools();
        HBox bar = new HBox(6, path, pathDivider, documentTabs, space, viewTools, graphTools, kanbanTools, listTools,
                windowButtons());
        bar.setFillHeight(false);
        documentTabs.setMinHeight(TITLE_BAR);
        documentTabs.setPrefHeight(TITLE_BAR);
        bar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        // The window buttons touch the right edge, as in Windows: no padding on that side.
        bar.setPadding(new Insets(0, 0, 0, 8));
        bar.setMinHeight(TITLE_BAR);
        bar.setPrefHeight(TITLE_BAR);
        bar.getStyleClass().add("track-bar");
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.makeDraggable(bar);
        return bar;
    }

    /** The height of the bar that is also the window's title bar, as in IntelliJ's New UI. */
    static final double TITLE_BAR = 40;

    /**
     * Minimize, maximize (restore while maximized) and close, in the Windows order and look:
     * 46 px wide, the whole height of the bar, 10 px glyphs; close turns red under the mouse.
     */
    static HBox windowButtons() {
        Button minimize = windowButton("minimize", "Minimizar");
        minimize.setOnAction(e -> {
            if (minimize.getScene().getWindow() instanceof Stage stage) {
                stage.setIconified(true);
            }
        });
        Button maximize = windowButton("maximize", "Maximizar");
        maximize.setOnAction(e -> {
            if (maximize.getScene().getWindow() instanceof Stage stage) {
                io.github.luanfrombrazil.kvasir.ui.WindowFrame.toggleMaximize(stage);
            }
        });
        // The same state whichever way the window was maximized: button, double click, drag to the top.
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.onMaximizedChanged(maximize, maximized -> {
            String tip = maximized ? "Restaurar" : "Maximizar";
            maximize.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.windowGlyph(maximized ? "restore" : "maximize"));
            maximize.getTooltip().setText(tip);
            maximize.setAccessibleText(tip);
        });
        Button close = windowButton("close", "Fechar");
        close.getStyleClass().add("window-close");
        // As Alt F4: the app may prefer to stay in the tray.
        close.setOnAction(e -> {
            javafx.stage.Window window = close.getScene().getWindow();
            javafx.stage.WindowEvent request = new javafx.stage.WindowEvent(window, javafx.stage.WindowEvent.WINDOW_CLOSE_REQUEST);
            window.fireEvent(request);
        });
        HBox buttons = new HBox(0, minimize, maximize, close);
        buttons.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        buttons.setMinHeight(TITLE_BAR);
        buttons.setPrefHeight(TITLE_BAR);
        HBox.setMargin(buttons, new Insets(0, 0, 0, 28));
        return buttons;
    }

    private static Button windowButton(String glyph, String tip) {
        Button button = new Button();
        button.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.windowGlyph(glyph));
        button.getStyleClass().add("window-button");
        button.setTooltip(new javafx.scene.control.Tooltip(tip));
        button.setAccessibleText(tip);
        button.setFocusTraversable(false);
        button.setMaxHeight(Double.MAX_VALUE);
        return button;
    }

    /** The types of card (D-117), in the order of the menus. */
    static final List<io.github.luanfrombrazil.kvasir.card.CardShape> TYPE_SHAPES = List.of(
            io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER, io.github.luanfrombrazil.kvasir.card.CardShape.TOPIC,
            io.github.luanfrombrazil.kvasir.card.CardShape.TASK, io.github.luanfrombrazil.kvasir.card.CardShape.NOTE,
            io.github.luanfrombrazil.kvasir.card.CardShape.VIDEO, io.github.luanfrombrazil.kvasir.card.CardShape.PROJECT);
    static final List<String> TYPE_SHAPE_NAMES = TYPE_SHAPES.stream()
            .map(io.github.luanfrombrazil.kvasir.card.CardShape::title).toList();

    /** A card that takes its inner graph with it asks first; the others go at once. */
    private boolean confirmInnerGraphs(List<Card> cards) {
        List<Card> holding = cards.stream().filter(c -> !c.innerCards().isEmpty()).toList();
        if (holding.isEmpty()) {
            return true;
        }
        String question = holding.size() == 1
                ? "Excluir “" + holding.getFirst().title() + "” e o grafo interno?"
                : "Excluir " + holding.size() + " cards e os grafos internos?";
        return confirm(question, "Excluir");
    }

    /**
     * Apagar trilha, as deleting a repository on GitHub: the button frees itself only when the
     * track's name is typed.
     */
    private boolean confirmByName(Track track) {
        return trackNameDialog(track).showAndWait().isPresent();
    }

    /** The question of Apagar trilha: Apagar frees itself only when the track's name is typed. */
    io.github.luanfrombrazil.kvasir.ui.AppDialog trackNameDialog(Track track) {
        var dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(window(), "Apagar a trilha “" + track.name() + "”?");
        TextField typed = new TextField();
        typed.setPromptText("Digite “" + track.name() + "”");
        dialog.content(typed);
        dialog.cancel();
        Button delete = dialog.button("delete", "Apagar", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.DANGER);
        delete.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> !typed.getText().strip().equals(track.name().strip()), typed.textProperty()));
        return dialog;
    }

    /** The window the dialogs stand over, or null before the view is shown. */
    private javafx.stage.Window window() {
        return getScene() == null ? null : getScene().getWindow();
    }

    /** Clique direito › Apagar: the track's folder goes to the system trash, and its records go. */
    void deleteTrack(Track track) {
        if (!confirmByName(track)) {
            return;
        }
        removeTrack(track);
    }

    /** Takes the track out, with no question: the last one too, leaving the vault empty. */
    void removeTrack(Track track) {
        attempt(() -> {
            for (Doc doc : List.copyOf(docs)) {
                if (doc.note() && locate(doc.card().id()).map(found -> found.track() == track).orElse(false)) {
                    closeDoc(doc);
                }
            }
            boolean showing = editor != null && editor.track() == track;
            if (showing) {
                closeNoteEditor();
                closeCardEditor();
            }
            editors.remove(track);
            kanbanChoices.remove(track.id());
            vault.deleteTrack(track);
            deckStore.forgetTrack(decks, track.id());
            if (showing) {
                editor = null;
                if (!vault.tracks().isEmpty()) {
                    openTrack(vault.tracks().getFirst());
                } else {
                    graphView.show(new io.github.luanfrombrazil.kvasir.graph.Graph(List.of(), List.of(), List.of()),
                            Map.of(), List.of());
                }
            }
            rebuildExplorer();
            // The open view stays, now with the empty state when no track is left.
            if (activeDoc == null && openView != null) {
                if (EXPLORER.equals(openView)) {
                    refreshExplorerView();
                }
                showCenter(viewArea());
            }
            saveSettings();
            status.setText("Trilha apagada. A pasta foi para a lixeira.");
        });
    }

    /** A simple yes or no before deleting something that cannot come back with Ctrl Z. */
    private boolean confirm(String question, String yes) {
        var dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(window(), question);
        dialog.cancel();
        dialog.button("yes", yes, io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.DANGER);
        return dialog.showAndWait().isPresent();
    }

    private void editPreamble() {
        if (editor != null) {
            editPreamble(editor.track());
        }
    }

    /** Parâmetros › Preâmbulo, from the right click on a track in the explorer: Configurações › Editor. */
    void editPreamble(Track track) {
        openSettings(SettingsWindow.EDITOR, track);
    }
    private javafx.scene.Node explorerPanel() {
        explorer.setShowRoot(false);
        explorer.setCellFactory(tree -> {
            TreeCell<Entry> cell = new TreeCell<>() {
                @Override
                protected void updateItem(Entry entry, boolean empty) {
                    super.updateItem(entry, empty);
                    setText(null);
                    if (empty || entry == null) {
                        setGraphic(null);
                        return;
                    }
                    if (entry.track() == null) {
                        // The row of a track being named, where it will be.
                        setGraphic(trackNameField);
                        if (trackNameField != null) {
                            javafx.application.Platform.runLater(trackNameField::requestFocus);
                        }
                        return;
                    }
                    // The row fits the panel, so a long name shortens instead of pushing the + away.
                    HBox row = (HBox) explorerRow(entry);
                    int depth = explorer.getTreeItemLevel(getTreeItem());
                    row.setMinWidth(0);
                    row.prefWidthProperty().bind(explorer.widthProperty().subtract(28 + 18 * depth));
                    row.maxWidthProperty().bind(row.prefWidthProperty());
                    setGraphic(row);
                }
            };
            dragBetweenTracks(cell);
            // Right click on a card or a track: its menu (menus de contexto, 2.1 and 2.2).
            cell.setOnContextMenuRequested(e -> {
                Entry entry = cell.getItem();
                if (entry == null || entry.track() == null) {
                    return;
                }
                if (entry.card() == null && entry.track() == vault.inbox()) {
                    e.consume();
                    return;
                }
                if (entry.card() != null) {
                    contextMenus.explorerCard(entry.card().id(), cell, e.getScreenX(), e.getScreenY());
                } else {
                    contextMenus.explorerTrack(entry.track(), cell, e.getScreenX(), e.getScreenY());
                }
                e.consume();
            });
            return cell;
        });
        // Right click below the rows: the menu of the explorer itself (2.4).
        explorer.setOnContextMenuRequested(e -> {
            contextMenus.explorerSpace(explorer, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        // Writing is the center of the app: a double click on a card opens the card and its note together.
        // Read from the selection, not from the cell, because the tree may be rebuilt between the clicks.
        explorer.setOnMouseClicked(e -> {
            TreeItem<Entry> item = explorer.getSelectionModel().getSelectedItem();
            if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY && e.getClickCount() == 2 && item != null
                    && item.getValue() != null && item.getValue().card() != null) {
                Entry entry = item.getValue();
                reveal(entry);
                closeNoteEditor();
                openCard(entry.card().id());
                openNoteEditor(entry.card());
            }
        });
        explorer.getSelectionModel().selectedItemProperty().addListener((o, a, item) -> {
            if (item != null && item.getValue() != null && !syncingSelection) {
                reveal(item.getValue());
            }
        });
        // Ctrl and a click pick several rows; the graph shows the same cards selected.
        explorer.getSelectionModel().setSelectionMode(javafx.scene.control.SelectionMode.MULTIPLE);
        explorer.getSelectionModel().getSelectedItems().addListener(
                (javafx.collections.ListChangeListener<TreeItem<Entry>>) change -> {
                    if (syncingSelection || editor == null) {
                        return;
                    }
                    List<String> ids = new ArrayList<>();
                    for (TreeItem<Entry> item : List.copyOf(explorer.getSelectionModel().getSelectedItems())) {
                        if (item != null && item.getValue() != null && item.getValue().card() != null
                                && cardIn(item.getValue().card().id()) != null) {
                            ids.add(item.getValue().card().id());
                        }
                    }
                    if (ids.size() > 1) {
                        // After the row's own reveal, which focuses only the last card.
                        javafx.application.Platform.runLater(() -> graphView.setSelection(ids));
                    }
                });
        VBox.setVgrow(explorer, Priority.ALWAYS);

        Button add = iconButton("plus", "Nova trilha");
        add.setOnAction(e -> {
            javafx.geometry.Bounds at = add.localToScreen(add.getBoundsInLocal());
            io.github.luanfrombrazil.kvasir.ui.Menus.menu(List.of(
                    io.github.luanfrombrazil.kvasir.ui.Menus.item("Nova trilha", Shortcuts.NEW_TRACK, this::createTrack),
                    io.github.luanfrombrazil.kvasir.ui.Menus.item("Importar trilha…", this::importTrack)))
                    .show(add, at.getMinX(), at.getMaxY());
        });
        Button collapse = iconButton("panel", "Recolher o painel lateral");
        collapse.setOnAction(e -> setExplorerCollapsed(true));
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(4, space, add, collapse);
        header.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        // The header lines up with the bar on top, so it moves the window too.
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.makeDraggable(header);

        searchField.setPromptText("Buscar");
        searchField.getStyleClass().add("search-field");
        searchField.textProperty().addListener((o, before, now) -> rebuildExplorer());
        Label shortcut = new Label("Ctrl F");
        shortcut.getStyleClass().add("shortcut-hint");
        javafx.scene.Node searchIcon = io.github.luanfrombrazil.kvasir.ui.Icons.icon("search", 14);
        StackPane search = new StackPane(searchField, searchIcon, shortcut);
        StackPane.setAlignment(searchIcon, javafx.geometry.Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 10));
        StackPane.setAlignment(shortcut, javafx.geometry.Pos.CENTER_RIGHT);
        StackPane.setMargin(shortcut, new Insets(0, 10, 0, 0));
        shortcut.setMouseTransparent(true);

        // The + of the header already creates tracks, so there is no big button at the bottom.
        VBox panel = new VBox(8, header, search, explorer);
        panel.setPadding(new Insets(8, 12, 12, 12));
        panel.setPrefWidth(280);
        panel.setMinWidth(280);
        panel.getStyleClass().add("explorer");

        expandedExplorer = panel;
        return panel;
    }

    private final TextField searchField = new TextField();
    private javafx.scene.Node expandedExplorer;
    private boolean showsConnections = true;
    private boolean showsLinks = true;

    private static final String MOVE_DRAG = "kvasir-move:";

    /** A card dragged in the explorer onto a row of another track moves to the root of that track. */
    private void dragBetweenTracks(TreeCell<Entry> cell) {
        cell.setOnDragDetected(e -> {
            Entry entry = cell.getItem();
            if (entry == null || entry.card() == null) {
                return;
            }
            javafx.scene.input.Dragboard board = cell.startDragAndDrop(javafx.scene.input.TransferMode.MOVE);
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(MOVE_DRAG + entry.card().id());
            board.setContent(content);
            e.consume();
        });
        cell.setOnDragOver(e -> {
            Track target = cell.getItem() == null ? null : cell.getItem().track();
            String id = draggedCard(e.getDragboard());
            if (target != null && id != null && locate(id).map(found -> found.track() != target).orElse(false)) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.MOVE);
            }
            e.consume();
        });
        cell.setOnDragEntered(e -> {
            if (cell.getItem() != null && draggedCard(e.getDragboard()) != null) {
                cell.getStyleClass().add("drop-target");
            }
        });
        cell.setOnDragExited(e -> cell.getStyleClass().remove("drop-target"));
        cell.setOnDragDropped(e -> {
            String id = draggedCard(e.getDragboard());
            boolean moved = id != null && cell.getItem() != null && moveCardToTrack(id, cell.getItem().track());
            e.setDropCompleted(moved);
            e.consume();
        });
    }

    private static String draggedCard(javafx.scene.input.Dragboard board) {
        return board.hasString() && board.getString().startsWith(MOVE_DRAG)
                ? board.getString().substring(MOVE_DRAG.length()) : null;
    }

    /** Moves the card to the root of the track; Ctrl Z in the card's old track puts it back. */
    boolean moveCardToTrack(String cardId, Track target) {
        java.util.Optional<Located> found = locate(cardId);
        if (found.isEmpty() || found.get().track() == target) {
            return false;
        }
        boolean[] moved = {false};
        attempt(() -> {
            Located from = found.get();
            if (cardEditor != null && cardEditor.card() == from.card()) {
                closeNoteEditor();
                closeCardEditor();
            }
            moved[0] = editorFor(from.track()).moveToTrack(from.parent(), from.card(), target);
            if (moved[0]) {
                afterEdit();
                status.setText("“" + from.card().title() + "” foi para " + target.name()
                        + ". Ctrl Z em " + from.track().name() + " desfaz.");
            } else {
                status.setText("Ainda não dá para mover um card com grafo interno.");
            }
        });
        return moved[0];
    }

    /** The expand button of a row: the graph shows that card expanded, up close. */
    void expandInGraph(Entry entry) {
        showKanban(false);
        reveal(entry);
        graphView.showExpanded(entry.card().id());
    }

    private static boolean isInside(javafx.scene.Node node, javafx.scene.Node container) {
        for (javafx.scene.Node n = node; n != null; n = n.getParent()) {
            if (n == container) {
                return true;
            }
        }
        return false;
    }

    /** A card just created: selected in the graph, with its title ready to be typed. */
    /** Where a new card was asked for: its title is edited right there. */
    enum NewCardPlace { GRAPH, EXPLORER, KANBAN }

    /**
     * A new card is born with its title being edited where it was made, as a new file in Windows:
     * "Novo card" all selected, Enter keeps what was typed, Esc keeps "Novo card".
     */
    void showNewCard(Card card, NewCardPlace place) {
        graphView.focusCard(card.id());
        javafx.application.Platform.runLater(() -> graphView.focusCard(card.id()));
        // A new Vídeo or Projeto is born asking for its link, in the field where a name would be typed (D-111).
        var bornShape = editor == null ? null : TrackGraphBridge.shape(editor.track(), card);
        boolean link = bornShape == io.github.luanfrombrazil.kvasir.card.CardShape.VIDEO && !ShapeRules.hasVideo(card)
                || bornShape == io.github.luanfrombrazil.kvasir.card.CardShape.PROJECT && !ShapeRules.hasRepository(card);
        awaitingLink = link ? card.id() : null;
        linkPrompt = bornShape == io.github.luanfrombrazil.kvasir.card.CardShape.PROJECT ? PROJECT_LINK_PROMPT
                : VIDEO_LINK_PROMPT;
        java.util.function.Consumer<String> typed = text -> attempt(() -> {
            editor.setTitle(card, text);
            afterEdit();
        });
        switch (place) {
            case EXPLORER -> {
                renamingInExplorer = card.id();
                String[] given = {""};
                explorerRename = io.github.luanfrombrazil.kvasir.ui.InlineName.rename(link ? "" : card.title(),
                        link ? text -> given[0] = text : typed,
                        () -> {
                            renamingInExplorer = null;
                            explorerRename = null;
                            if (link) {
                                videoLinkTyped(card, given[0]);
                            }
                            rebuildExplorer();
                        });
                if (link) {
                    explorerRename.setPromptText(linkPrompt);
                }
                rebuildExplorer();
            }
            case KANBAN -> {
                if (link) {
                    String[] given = {""};
                    kanbanView.startRename(card.id(), "", linkPrompt, text -> given[0] = text,
                            () -> videoLinkTyped(card, given[0]));
                } else {
                    kanbanView.startRename(card.id(), typed);
                }
            }
            default -> graphView.renameWhenStill(card.id());
        }
    }

    private static final String VIDEO_LINK_PROMPT = "Cole o link do vídeo";
    private static final String PROJECT_LINK_PROMPT = "Cole o link do repositório";
    /** What the field of the link of the new card asks for. */
    private String linkPrompt = VIDEO_LINK_PROMPT;
    /** The new Vídeo waiting for its link; null when none. */
    private String awaitingLink;
    /** The Vídeos whose title comes from the video once its data arrives. */
    private final java.util.Set<String> titleFromVideo = new java.util.HashSet<>();

    /**
     * The link typed for a new Vídeo. A link of YouTube becomes its video, and the title, channel,
     * picture, date and length are fetched; nothing, or anything else, takes the new card away,
     * so no empty Vídeo is left.
     */
    void videoLinkTyped(Card card, String text) {
        if (!card.id().equals(awaitingLink)) {
            return;
        }
        awaitingLink = null;
        String link = text == null ? "" : text.strip();
        boolean project = TrackGraphBridge.shape(editor.track(), card)
                == io.github.luanfrombrazil.kvasir.card.CardShape.PROJECT;
        attempt(() -> {
            if (!project && io.github.luanfrombrazil.kvasir.video.YouTube.isVideo(link)) {
                editor.addVideo(card, link);
                titleFromVideo.add(card.id());
                afterEdit();
                fetchVideos(card);
            } else if (project && io.github.luanfrombrazil.kvasir.project.GitHub.isRepository(link)) {
                // The Projeto takes the name of its repository at once, from the link (D-109).
                editor.setRepository(card, link);
                io.github.luanfrombrazil.kvasir.project.GitHub.repository(link)
                        .ifPresent(named -> attempt(() -> editor.setTitle(card, named[1])));
                afterEdit();
                fetchRepository(card);
            } else {
                // The card was the last edit: undoing it takes it away, with its note.
                editor.undo();
                afterEdit();
            }
        });
    }

    /** The card whose name is being typed in its row of the explorer, and the field; null when none. */
    private String renamingInExplorer;
    private TextField explorerRename;

    /**
     * A card picked in the explorer is shown where it lives: if the center holds a document or
     * the start page, the graph (or the board, when the graph is off the bar) comes back.
     */
    private void ensureTrackView() {
        if (shownModule() != null) {
            return;
        }
        showView(moduleBar.isShown("graph") || !moduleBar.isShown("kanban") ? "graph" : "kanban");
    }

    /** The + of a track in the explorer: the Novo menu, with Card and the types (D-117). */
    void createCardInTrack(Track track, Button under) {
        javafx.geometry.Bounds box = under.localToScreen(under.getBoundsInLocal());
        io.github.luanfrombrazil.kvasir.ui.NewMenu.show(under, box.getMinX(), box.getMaxY() + 4,
                NEW_HEADS, List.of(), typeId -> createCardInTrack(track, typeId));
    }

    /**
     * Every Novo, in this order, each with the icon of its type: Card, Atividade, Módulo, Nota,
     * Vídeo and Projeto.
     */
    static final List<io.github.luanfrombrazil.kvasir.ui.NewMenu.Item> NEW_HEADS = List.of(
            new io.github.luanfrombrazil.kvasir.ui.NewMenu.Item(null, "Card", "card"),
            newShape(io.github.luanfrombrazil.kvasir.card.CardShape.TASK, "Atividade"),
            newShape(io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER, "Módulo"),
            newShape(io.github.luanfrombrazil.kvasir.card.CardShape.NOTE, "Nota"),
            newShape(io.github.luanfrombrazil.kvasir.card.CardShape.VIDEO, "Vídeo"),
            newShape(io.github.luanfrombrazil.kvasir.card.CardShape.PROJECT, "Projeto"));

    private static io.github.luanfrombrazil.kvasir.ui.NewMenu.Item newShape(
            io.github.luanfrombrazil.kvasir.card.CardShape shape, String name) {
        return new io.github.luanfrombrazil.kvasir.ui.NewMenu.Item(LevelEditor.NEW_SHAPE + shape.key(), name,
                shape.icon());
    }

    /** The + of a track in the explorer: a card at the root of that track, opened in the editor. */
    void createCardInTrack(Track track) {
        createCardInTrack(track, (String) null);
    }

    /** A card at the root of that track, of that type when there is one, opened in the editor. */
    void createCardInTrack(Track track, String typeId) {
        ensureTrackView();
        attempt(() -> {
            if (editor == null || editor.track() != track) {
                openTrack(track);
            }
            if (editor.parent() != null) {
                editor.open(null);
                showLevel(true);
            }
            Card card = editor.createCard("Novo card", null, typeId);
            afterEdit();
            showNewCard(card, NewCardPlace.EXPLORER);
        });
    }

    /** Recolher tudo: every track and card of the explorer folds down to its own row. */
    void collapseExplorer() {
        collapse(explorer.getRoot());
    }

    private static void collapse(TreeItem<Entry> item) {
        if (item == null) {
            return;
        }
        for (TreeItem<Entry> child : item.getChildren()) {
            collapse(child);
            child.setExpanded(false);
        }
    }

    /** Collapsed, only the module bar is left on the side; only the room on screen changes. */
    /**
     * The side panel opens and closes only by its own button (D-113): on top of the bar while it
     * is closed, in the corner of the panel's header while it is open. Kept between sessions.
     */
    void setExplorerCollapsed(boolean collapsed) {
        boolean changed = sideCollapsed != collapsed;
        sideCollapsed = collapsed;
        arrangeSides();
        refreshBarMark();
        moduleBar.showPanelButton(collapsed);
        if (changed) {
            saveSettings();
        }
    }

    boolean sideCollapsed() {
        return sideCollapsed;
    }

    /** Ctrl F outside a note: the explorer opens, with its search field ready. */
    private void focusExplorerSearch() {
        sidePanel.getChildren().setAll(expandedExplorer);
        setExplorerCollapsed(false);
        searchField.requestFocus();
        searchField.selectAll();
    }

    /** One row of the explorer: the icon of what it is, the name and, for a track, how many cards it has. */
    private javafx.scene.Node explorerRow(Entry entry) {
        Label name = new Label(entry.label());
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        if (entry.card() != null && entry.card().id().equals(renamingInExplorer) && explorerRename != null) {
            // The new card's name, typed in its own row.
            HBox.setHgrow(explorerRename, Priority.ALWAYS);
            HBox row = new HBox(8, io.github.luanfrombrazil.kvasir.ui.Icons.icon("square", 14,
                    TrackGraphBridge.color(entry.track(), entry.card())), explorerRename);
            row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            TextField field = explorerRename;
            javafx.application.Platform.runLater(() -> {
                if (!field.isFocused()) {
                    field.requestFocus();
                }
            });
            return row;
        }
        HBox row = new HBox(8);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        if (entry.card() == null) {
            name.getStyleClass().add("explorer-track");
            Label count = new Label(String.valueOf(countCards(entry.track().cards())));
            count.getStyleClass().add("explorer-count");
            // The name gives way first: the count and the + always show whole.
            count.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            Button add = iconButton("plus", "Novo card em " + entry.track().name());
            add.getStyleClass().add("explorer-add");
            add.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            add.setOnAction(e -> createCardInTrack(entry.track(), add));
            row.getChildren().addAll(io.github.luanfrombrazil.kvasir.ui.Icons.icon(
                    entry.track() == vault.inbox() ? "vault" : "layers", 14), name, count, add);
        } else {
            // Shown under the mouse: opens this card expanded in the graph, up close.
            Button expand = iconButton("chevron-down", "Expandir no grafo");
            expand.getStyleClass().add("row-expand");
            expand.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            expand.setOnAction(e -> expandInGraph(entry));
            Button inner = iconButton("maximize", "Abrir o grafo interno");
            inner.getStyleClass().add("row-expand");
            inner.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            inner.setOnAction(e -> {
                showKanban(false);
                reveal(entry);
                openInnerGraph(entry.card().id());
            });
            row.getChildren().addAll(io.github.luanfrombrazil.kvasir.ui.Icons.icon("square", 14,
                    TrackGraphBridge.color(entry.track(), entry.card())), name, expand);
            // Only a card with an inner graph has one to open.
            if (!entry.card().innerCards().isEmpty()) {
                row.getChildren().add(inner);
            }
        }
        return row;
    }

    private static int countCards(List<Card> cards) {
        int count = 0;
        for (Card card : cards) {
            count += 1 + countCards(card.innerCards());
        }
        return count;
    }

    /** The name of a new track, typed in the explorer where the track will be; null when none is. */
    private javafx.scene.control.TextField trackNameField;

    /** Nova trilha: a field at the end of the explorer, as "New folder" in VS Code. */
    void createTrack() {
        sidePanel.getChildren().setAll(expandedExplorer);
        setExplorerCollapsed(false);
        if (trackNameField != null) {
            trackNameField.requestFocus();
            return;
        }
        trackNameField = io.github.luanfrombrazil.kvasir.ui.InlineName.field("Nome da trilha",
                name -> attempt(() -> {
                    trackNameField = null;
                    Track track = vault.createTrack(name);
                    // A new track starts with the display chosen in the settings.
                    track.setDisplay(defaultDisplay);
                    vault.saveTrack(track);
                    rebuildExplorer();
                    openTrack(track);
                }),
                () -> {
                    if (trackNameField != null) {
                        trackNameField = null;
                        rebuildExplorer();
                    }
                });
        rebuildExplorer();
        explorer.scrollTo(explorer.getExpandedItemCount() - 1);
    }

    /** Exportar trilha: the .zip of its folder, which Importar trilha reads back. */
    void exportTrack(Track track) {
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setInitialFileName(track.folder() + io.github.luanfrombrazil.kvasir.vault.TrackPackage.EXTENSION);
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Trilha", "*.zip"));
        java.io.File file = chooser.showSaveDialog(window());
        if (file != null) {
            attempt(() -> io.github.luanfrombrazil.kvasir.vault.TrackPackage.export(
                    vault.root().resolve(track.folder()), file.toPath()));
        }
    }

    /** Importar trilha: from a .zip made by Exportar trilha, or from a git repository. */
    void importTrack() {
        var dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(window(), "Importar trilha");
        TextField link = new TextField();
        link.setPromptText("Link do repositório git");
        dialog.content(link);
        dialog.cancel();
        dialog.button("zip", "Arquivo .zip…", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.SECONDARY);
        Button clone = dialog.button("git", "Clonar", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.PRIMARY);
        clone.disableProperty().bind(link.textProperty().isEmpty());
        String answer = dialog.showAndWait().orElse("");
        if (answer.equals("zip")) {
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Trilha", "*.zip"));
            java.io.File file = chooser.showOpenDialog(window());
            if (file != null) {
                importTrackFrom(() -> io.github.luanfrombrazil.kvasir.vault.TrackPackage.unzip(file.toPath(), temporaryFolder()));
            }
        } else if (answer.equals("git")) {
            String url = link.getText();
            status.setText("Clonando…");
            importTrackFrom(() -> io.github.luanfrombrazil.kvasir.vault.TrackPackage.cloneRepository(url, temporaryFolder()));
        }
    }

    interface TrackSource {
        java.nio.file.Path folder() throws Exception;
    }

    private static java.nio.file.Path temporaryFolder() {
        return java.nio.file.Path.of(System.getProperty("java.io.tmpdir"));
    }

    /** Takes the folder out (a .zip, a clone) away from the screen, and brings the track in. */
    void importTrackFrom(TrackSource source) {
        Thread.ofVirtual().start(() -> {
            java.nio.file.Path folder;
            try {
                folder = source.folder();
            } catch (Exception e) {
                javafx.application.Platform.runLater(() -> status.setText("Erro: " + e.getMessage()));
                return;
            }
            javafx.application.Platform.runLater(() -> {
                java.nio.file.Path temporary = folder.getParent();
                attempt(() -> {
                    Track track = vault.importTrack(folder);
                    decks.clear();
                    decks.addAll(deckStore.load());
                    sortDecks();
                    status.setText("");
                    rebuildExplorer();
                    openTrack(track);
                });
                io.github.luanfrombrazil.kvasir.vault.TrackPackage.deleteQuietly(temporary);
            });
        });
    }

    void openTrack(Track track) throws IOException {
        closeNoteEditor();
        closeCardEditor();
        applyDisplay(track);
        editor = editors.containsKey(track) ? editors.get(track) : new LevelEditor(vault, track);
        editors.put(track, editor);
        editor.open(null);
        showLevel(true);
        // The first track of an empty vault takes the place of the empty state.
        if (activeDoc == null && workspace.getCenter() != null
                && workspace.getCenter().getStyleClass().contains("empty-state")) {
            if (EXPLORER.equals(openView)) {
                refreshExplorerView();
            }
            showCenter(viewArea());
        }
    }

    private void reveal(Entry entry) {
        if (entry.track() == null) {
            return;
        }
        ensureTrackView();
        attempt(() -> {
            if (editor == null || editor.track() != entry.track()) {
                openTrack(entry.track());
            }
            if (entry.card() == null) {
                editor.open(null);
                showLevel(false);
                return;
            }
            if (editor.parent() != entry.parent()) {
                editor.open(entry.parent());
                showLevel(true);
            }
            graphView.focusCard(entry.card().id());
        });
    }

    /** @param fresh true when the level changed, so the camera frames it */
    void showLevel(boolean fresh) {
        TrackGraphBridge.View built = TrackGraphBridge.build(editor.track(), editor.level(), this::readNote, placedFiles(),
                placedDecks());
        Proposals.Overlay proposals = Proposals.overlay(built, editor.track(), editor.parent(), editor.level(),
                ai == null ? null : ai.draft());
        TrackGraphBridge.View data = proposals.view();
        graphView.setProposals(proposals.marks(), proposals.edges());
        if (fresh) {
            composer.stop();
            graphView.show(data.graph(), data.cards(), fileNotes());
        } else {
            graphView.refresh(data.graph(), data.cards(), fileNotes());
        }
        graphView.setGhosts(ghosts());
        fadeFiltered();
        fillKanbanTools();
        showBoard();
        showList();
        showDeck();
        if (viewTools.isVisible()) {
            refreshViewTools();
        }
        if ("calendar".equals(openView)) {
            calendarView.refresh();
        }
        rebuildPath();
        scheduleRelated();
        // Later, and only if needed: this may run while the explorer is changing its selection.
        javafx.application.Platform.runLater(this::rebuildExplorerIfLevelChanged);
    }

    /** The explorer only changes with the level when inner notes are hidden. */
    private void rebuildExplorerIfLevelChanged() {
        Card shown = editor == null ? null : editor.parent();
        if (shown != explorerLevel) {
            rebuildExplorer();
        }
    }

    private void rebuildPath() {
        path.getChildren().clear();
        path.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Button root = new Button(editor.track().name(), io.github.luanfrombrazil.kvasir.ui.Icons.icon("layers", 16));
        root.getStyleClass().add("track-name");
        root.setOnAction(e -> {
            editor.open(null);
            showLevel(true);
        });
        path.getChildren().add(root);
        if (editor.parent() != null) {
            Label inner = new Label("›  " + editor.parent().title());
            inner.getStyleClass().add("label-text");
            path.getChildren().add(inner);
        }
    }

    /**
     * A card's inner notes are listed only when the user asks for it in the settings, or while
     * that card's inner graph is open, so a card does not look like a mere folder.
     */
    /** The inbox comes first, while it has cards. */
    private List<Track> tracksAndInbox() {
        List<Track> all = new ArrayList<>(vault.tracks());
        if (!vault.inbox().cards().isEmpty()) {
            all.addFirst(vault.inbox());
        }
        return all;
    }

    void rebuildExplorer() {
        explorerLevel = editor == null ? null : editor.parent();
        openPath.clear();
        if (editor != null && editor.parent() != null) {
            collectPath(editor.track().cards(), editor.parent());
        }
        TreeItem<Entry> root = new TreeItem<>();
        String search = searchField.getText() == null ? "" : searchField.getText().strip().toLowerCase(java.util.Locale.ROOT);
        for (Track track : tracksAndInbox()) {
            TreeItem<Entry> item = new TreeItem<>(new Entry(track, null, null));
            item.setExpanded(true);
            addCards(item, track, null, track.cards(), search);
            if (search.isEmpty() || !item.getChildren().isEmpty()) {
                root.getChildren().add(item);
            }
        }
        if (trackNameField != null) {
            root.getChildren().add(new TreeItem<>(new Entry(null, null, null)));
        }
        explorer.setRoot(root);
        if (activeDoc == null && EXPLORER.equals(openView)) {
            refreshExplorerView();
        }
    }

    /** While searching, every card whose title matches shows, with the cards above it, at any depth. */
    private void addCards(TreeItem<Entry> into, Track track, Card parent, List<Card> cards, String search) {
        List<Card> shown = ExplorerOrder.ordered(track, cards, vault::modified);
        for (Card card : shown) {
            if (search.isEmpty() && !ExplorerOrder.shown(track, card)) {
                continue;
            }
            TreeItem<Entry> item = new TreeItem<>(new Entry(track, card, parent));
            item.setExpanded(true);
            if (!search.isEmpty() || showInnerCards || openPath.contains(card)) {
                addCards(item, track, card, card.innerCards(), search);
            }
            if (search.isEmpty() || !item.getChildren().isEmpty()
                    || card.title().toLowerCase(java.util.Locale.ROOT).contains(search)) {
                into.getChildren().add(item);
            }
        }
    }

    private boolean collectPath(List<Card> level, Card target) {
        for (Card card : level) {
            if (card == target || collectPath(card.innerCards(), target)) {
                openPath.add(card);
                return true;
            }
        }
        return false;
    }

    /** Two slow clicks on a card: the title is edited where it is; Enter or a click away keeps it, Esc does not. */
    @Override
    public void renameCard(String id, double x, double y, double width) {
        Card card = cardIn(id);
        if (card == null) {
            return;
        }
        boolean link = id.equals(awaitingLink);
        TextField title = new TextField(link ? "" : card.title());
        title.getStyleClass().add("rename-field");
        if (link) {
            title.setPromptText(linkPrompt);
        }
        title.setPrefWidth(Math.max(140, width));
        title.relocate(x - 6, y - 16);
        overlay.getChildren().setAll(title);
        boolean[] done = {false};
        Runnable keep = () -> {
            if (done[0]) {
                return;
            }
            done[0] = true;
            String text = title.getText() == null ? "" : title.getText().strip();
            overlay.getChildren().clear();
            if (link) {
                videoLinkTyped(card, text);
            } else if (!text.isEmpty() && !text.equals(card.title())) {
                attempt(() -> {
                    editor.setTitle(card, text);
                    afterEdit();
                });
            }
        };
        title.setOnAction(e -> keep.run());
        title.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                done[0] = true;
                overlay.getChildren().clear();
                if (link) {
                    videoLinkTyped(card, "");
                }
                e.consume();
            }
        });
        title.focusedProperty().addListener((o, was, focused) -> {
            if (!focused) {
                keep.run();
            }
        });
        title.requestFocus();
        title.selectAll();
    }

    @Override
    public void createCardAt(double worldX, double worldY, double screenX, double screenY) {
        createCardAt(worldX, worldY, screenX, screenY, null);
    }

    @Override
    public java.util.Map<String, String> cardKindIcons() {
        java.util.Map<String, String> icons = new java.util.HashMap<>();
        if (editor != null) {
            NEW_HEADS.stream().filter(head -> head.id() != null).forEach(head -> icons.put(head.id(), head.icon()));
        }
        return icons;
    }

    @Override
    public java.util.Map<String, String> cardKinds() {
        java.util.Map<String, String> kinds = new java.util.LinkedHashMap<>();
        if (editor != null) {
            NEW_HEADS.stream().filter(head -> head.id() != null).forEach(head -> kinds.put(head.id(), head.name()));
        }
        return kinds;
    }

    @Override
    public void createCardAt(double worldX, double worldY, double screenX, double screenY, String typeId) {
        if (editor == null) {
            status.setText("Crie uma trilha antes de criar cards.");
            return;
        }
        // The card is made at once, where the right click was, and its title opens there for typing.
        attempt(() -> {
            Card created = editor.createCard("Novo card", new double[]{worldX, worldY}, typeId);
            afterEdit();
            showNewCard(created, NewCardPlace.GRAPH);
        });
    }

    @Override
    /** Between two cards, a dependency; with a file on either side, only a link. */
    public void connect(String sourceId, String targetId) {
        if (sourceId.startsWith(io.github.luanfrombrazil.kvasir.mcp.Draft.REFERENCE)
                || targetId.startsWith(io.github.luanfrombrazil.kvasir.mcp.Draft.REFERENCE)) {
            return;
        }
        if (sourceId.startsWith(TrackGraphBridge.DECK_NODE) != targetId.startsWith(TrackGraphBridge.DECK_NODE)) {
            boolean fromDeck = sourceId.startsWith(TrackGraphBridge.DECK_NODE);
            linkDeck((fromDeck ? sourceId : targetId).substring(TrackGraphBridge.DECK_NODE.length()),
                    fromDeck ? targetId : sourceId);
            return;
        }
        if (sourceId.startsWith(TrackGraphBridge.DECK_NODE)) {
            return;
        }
        attempt(() -> {
            Card source = cardIn(sourceId);
            Card target = cardIn(targetId);
            if (source != null && target != null) {
                // The same drag again, either way, offers to undo the link.
                if (editor.linked(sourceId, targetId)) {
                    if (confirm("Desfazer o link entre “" + source.title() + "” e “" + target.title() + "”?", "Desfazer")
                            && editor.disconnect(sourceId, targetId)) {
                        afterEdit();
                    }
                } else if (editor.connect(sourceId, targetId)) {
                    afterEdit();
                }
            } else if (source != null || target != null) {
                editor.link(source != null ? source : target, source != null ? targetId : sourceId);
                afterEdit();
            }
        });
    }

    private Card cardIn(String id) {
        return editor.level().stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
    }

    /** The decks of a track, by name, for Adicionar › Baralho. */
    List<io.github.luanfrombrazil.kvasir.deck.Deck> decksOf(Track track) {
        return decks.stream().filter(d -> track.id().equals(d.track())).toList();
    }

    /** The decks put in the open graph, with their counts of today. */
    private List<TrackGraphBridge.PlacedDeck> placedDecks() {
        String parent = editor.parent() == null ? null : editor.parent().id();
        java.time.Instant now = java.time.Instant.now();
        java.time.LocalDate today = now.atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        List<TrackGraphBridge.PlacedDeck> placed = new ArrayList<>();
        for (var deck : decksOf(editor.track())) {
            var where = deck.placementIn(parent);
            if (where == null) {
                continue;
            }
            var counts = deck.today(now, today, flashcardSettings.newPerDay(), flashcardSettings.reviewsPerDay());
            javafx.scene.paint.Color color = javafx.scene.paint.Color.web(deck.color() == null ? "#3574f0" : deck.color());
            placed.add(new TrackGraphBridge.PlacedDeck(TrackGraphBridge.DECK_NODE + deck.id(), deck.name(), color,
                    counts.fresh(), counts.learning(), counts.review(), deck.flashcards().size(),
                    new double[]{where.x(), where.y()}, List.copyOf(deck.cards())));
        }
        return placed;
    }

    private io.github.luanfrombrazil.kvasir.deck.Deck deck(String deckId) {
        return decks.stream().filter(d -> d.id().equals(deckId)).findFirst().orElse(null);
    }

    /** Adicionar › Baralho: the deck goes where the right click was, in this graph only. */
    void placeDeck(String deckId, double worldX, double worldY) {
        var deck = deck(deckId);
        if (deck == null || editor == null) {
            return;
        }
        deck.place(editor.parent() == null ? null : editor.parent().id(), worldX, worldY);
        attempt(() -> deckStore.save(deck));
        showLevel(false);
    }

    /** Tirar do grafo: the node goes, the deck and its links stay. */
    void unplaceDeck(String deckId) {
        var deck = deck(deckId);
        if (deck == null || editor == null) {
            return;
        }
        deck.unplace(editor.parent() == null ? null : editor.parent().id());
        attempt(() -> deckStore.save(deck));
        showLevel(false);
    }

    /** A link dragged between a deck and a card links them; the same drag again undoes it. */
    void linkDeck(String deckId, String cardId) {
        var deck = deck(deckId);
        if (deck == null || cardIn(cardId) == null) {
            return;
        }
        if (!deck.cards().remove(cardId)) {
            deck.cards().add(cardId);
        }
        attempt(() -> deckStore.save(deck));
        showLevel(false);
        showDeck();
    }

    private List<TrackGraphBridge.PlacedFile> placedFiles() {
        return vault.placedFiles(editor.track(), editor.parent()).stream()
                .map(f -> {
                    java.nio.file.Path file = vault.location(f);
                    boolean exists = java.nio.file.Files.exists(file);
                    return new TrackGraphBridge.PlacedFile(f.id(), f.name(), f.point(), exists,
                            exists ? thumbnail(file) : null);
                })
                .toList();
    }

    /** Thumbnails of the files in the graph, made once in the background; the graph redraws when one is ready. */
    private final Map<java.nio.file.Path, javafx.scene.image.Image> thumbnails = new HashMap<>();
    private final java.util.Set<java.nio.file.Path> thumbnailsAsked = new java.util.HashSet<>();
    private final java.util.concurrent.ExecutorService thumbnailMaker = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "thumbnails");
        thread.setDaemon(true);
        return thread;
    });

    private javafx.scene.image.Image thumbnail(java.nio.file.Path file) {
        javafx.scene.image.Image ready = thumbnails.get(file);
        if (ready != null || !thumbnailsAsked.add(file)) {
            return ready;
        }
        java.nio.file.Path cache = vault.cacheFolder("covers");
        thumbnailMaker.submit(() -> {
            java.nio.file.Path picture = io.github.luanfrombrazil.kvasir.library.Covers.thumbnail(file, cache);
            if (picture != null) {
                javafx.scene.image.Image image = new javafx.scene.image.Image(picture.toUri().toString());
                javafx.application.Platform.runLater(() -> {
                    thumbnails.put(file, image);
                    if (editor != null && noteEditor == null) {
                        showLevel(false);
                    }
                });
            }
        });
        return null;
    }

    /** One click: the note peeks at the right of the graph, unless an editor is open there. */
    @Override
    public void cardSelected(String id) {
        if (noteEditor != null) {
            return;
        }
        if (cardEditor != null) {
            // With the editor open, a click on another card moves the editor to it; the one being
            // edited is saved first. A click on the empty space leaves the editor as it is.
            if (id != null && !id.equals(cardEditor.card().id()) && cardIn(id) != null) {
                openCard(id);
            }
            return;
        }
        Card card = id == null ? null
                : editor.level().stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
        if (card != null && io.github.luanfrombrazil.kvasir.note.NoteFormat.of(card.notePath())
                == io.github.luanfrombrazil.kvasir.note.NoteFormat.MD) {
            // A .md peeks with its HTML, made from the text; an empty one has nothing to show.
            String text = readNote(card);
            if (text == null || text.isBlank()) {
                workspace.setRight(null);
                return;
            }
            var html = new io.github.luanfrombrazil.kvasir.note.MarkdownPaper(vault.cacheFolder("katex"),
                    vault.notePath(card).toAbsolutePath().getParent());
            html.show(card.title(), text);
            html.setOnNote(this::openNoteNamed);
            html.setOnOpen(this::openLink);
            html.setOnLine(line -> {
                openNoteEditor(card);
                if (noteEditor != null) {
                    NoteEditorPane opened = noteEditor;
                    javafx.application.Platform.runLater(() -> opened.showLine(line + 1));
                }
            });
            workspace.setRight(NotePaper.markdown(html, () -> openNoteEditor(card)));
            return;
        }
        if (card == null || !Files.exists(vault.pdfPath(card))) {
            workspace.setRight(null);
            return;
        }
        NotePaper paper = new NotePaper(vault.pdfPath(card), () -> openNoteEditor(card));
        paper.setOnPoint((page, x, y) -> {
            openNoteEditor(card);
            if (noteEditor != null) {
                // Once the note has its place on screen, so the line can come to the middle.
                NoteEditorPane opened = noteEditor;
                javafx.application.Platform.runLater(() -> opened.showSource(page, x, y));
            }
        });
        workspace.setRight(paper);
    }

    /** A checkbox on the card: the same edit as in the card editor, so it can be undone and the state follows. */
    @Override
    public void taskToggled(String cardId, int index) {
        // A task of an inner card, ticked in the open Módulo (D-98), is found in its own level.
        java.util.Optional<Located> found = locate(cardId);
        found.ifPresent(where -> where.card().property(io.github.luanfrombrazil.kvasir.property.TasksProperty.class)
                .filter(tasks -> index < tasks.tasks().size())
                .ifPresent(tasks -> attempt(() -> {
                    editorFor(where.track()).setTaskDone(where.card(), index, !tasks.tasks().get(index).done());
                    afterEdit();
                })));
    }

    /** The check of a Vídeo card: done, or back to where it was; the cards that depend on it follow. */
    @Override
    public void doneToggled(String cardId) {
        locate(cardId).ifPresent(where -> attempt(() -> {
            editorFor(where.track()).setDone(where.card(), !TrackGraphBridge.isDone(where.track(), where.card()));
            afterEdit();
        }));
    }

    /** A dot at the foot of the expanded Nota (D-106): the note takes that color. */
    @Override
    public void noteColorChosen(String cardId, int index) {
        io.github.luanfrombrazil.kvasir.card.NoteColor[] colors = io.github.luanfrombrazil.kvasir.card.NoteColor.values();
        if (index < 0 || index >= colors.length) {
            return;
        }
        locate(cardId).ifPresent(where -> attempt(() -> {
            editorFor(where.track()).setNoteColor(where.card(), colors[index]);
            afterEdit();
        }));
    }

    @Override
    public boolean cardMenu(String id, java.util.Set<String> selection, double screenX, double screenY) {
        if (editor == null) {
            return false;
        }
        contextMenus.graphCard(id, selection, graphView, screenX, screenY);
        return true;
    }

    @Override
    public boolean edgeMenu(boolean connection, String sourceId, String targetId, double screenX, double screenY) {
        if (editor == null) {
            return false;
        }
        contextMenus.graphEdge(connection, sourceId, targetId, graphView, screenX, screenY);
        return true;
    }

    /** + Nova subtarefa on the open Atividade: the card editor, with the keyboard in Adicionar tarefa. */
    @Override
    public void addTaskAsked(String cardId) {
        addToCard(cardId, "tasks");
    }

    /** Adicionar › Data, Bibliografia or Vídeo: the card editor opens with that field ready. */
    void addToCard(String id, String section) {
        openCard(id);
        if (cardEditor != null && cardEditor.card().id().equals(id)) {
            cardEditor.focusSection(section);
        }
    }

    /** The note of the card, open with this line (from 1) in view. */
    void openNoteAt(Card card, int line) {
        openNoteEditor(card);
        if (noteEditor != null) {
            NoteEditorPane opened = noteEditor;
            javafx.application.Platform.runLater(() -> opened.showLine(line));
        }
    }

    @Override
    public boolean spaceMenu(double worldX, double worldY, double x, double y, double screenX, double screenY) {
        if (editor == null) {
            return false;
        }
        contextMenus.graphSpace(worldX, worldY, x, y, graphView, screenX, screenY);
        return true;
    }

    /** A right click on a card of the kanban. */
    @Override
    public void cardMenu(String cardId, double screenX, double screenY) {
        contextMenus.kanbanCard(cardId, kanbanView, screenX, screenY);
    }

    ContextMenus contextMenus() {
        return contextMenus;
    }

    /** A card dragged to another snap column in the dependency layout (D-83). */
    @Override
    public void columnChosen(String cardId, int column) {
        levelCard(cardId).ifPresent(card -> attempt(() -> {
            editor.setColumn(card, column);
            afterEdit();
        }));
    }

    /** The maximize button on the card. */
    @Override
    public void openInnerGraph(String cardId) {
        levelCard(cardId).ifPresent(card -> {
            // Creating the inner graph makes the card a Módulo (D-105), whatever its shape was.
            if (TrackGraphBridge.shape(editor.track(), card) != io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER) {
                attempt(() -> editor.setShape(card, io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER));
            }
            closeNoteEditor();
            closeCardEditor();
            editor.open(card);
            showLevel(true);
        });
    }

    private java.util.Optional<Card> levelCard(String id) {
        return editor.level().stream().filter(c -> c.id().equals(id)).findFirst();
    }

    // The calendar: the dates of every track, edited through the editor of the card's own track.

    /** Where a card of any track lives. */
    record Located(Track track, Card card, Card parent) {
    }

    java.util.Optional<Located> locate(String cardId) {
        for (Track track : tracksAndInbox()) {
            Located found = locate(track, null, track.cards(), cardId);
            if (found != null) {
                return java.util.Optional.of(found);
            }
        }
        return java.util.Optional.empty();
    }

    private static Located locate(Track track, Card parent, List<Card> cards, String cardId) {
        for (Card card : cards) {
            if (card.id().equals(cardId)) {
                return new Located(track, card, parent);
            }
            Located inner = locate(track, card, card.innerCards(), cardId);
            if (inner != null) {
                return inner;
            }
        }
        return null;
    }

    LevelEditor editorFor(Track track) throws IOException {
        LevelEditor found = editors.get(track);
        if (found == null) {
            found = new LevelEditor(vault, track);
            editors.put(track, found);
        }
        return found;
    }

    private java.util.Optional<io.github.luanfrombrazil.kvasir.property.DateProperty> dateOf(Card card, String uid) {
        return card.properties().stream()
                .filter(p -> p instanceof io.github.luanfrombrazil.kvasir.property.DateProperty d && d.uid().equals(uid))
                .map(p -> (io.github.luanfrombrazil.kvasir.property.DateProperty) p).findFirst();
    }

    @Override
    public List<CalendarEntry> entries(java.time.LocalDate from, java.time.LocalDate to) {
        List<CalendarEntry> entries = new ArrayList<>(
                CalendarBridge.entries(vault.tracks(), hiddenCalendars, calendarFilter(), from, to));
        entries.addAll(day.entries(from, to));
        return entries;
    }

    @Override
    public void createReminder(String text, java.time.LocalDate day, java.time.LocalTime time) {
        this.day.createReminder(text, day, time);
    }

    @Override
    public void openToday() {
        openTodayNote();
    }

    @Override
    public boolean canCreateCard() {
        return editor != null;
    }

    /** The filter of the calendar's view is of the open track, and holds for the cards of all of them. */
    private java.util.function.BiPredicate<Track, Card> calendarFilter() {
        if (editor == null) {
            return (track, card) -> true;
        }
        Filter.Group filter = views(CALENDAR).current().filter();
        Track home = editor.track();
        return (track, card) -> FilterBridge.accepts(filter, home, track, card);
    }

    @Override
    public List<CalendarSource.TrackCalendar> tracks() {
        return CalendarBridge.tracks(vault.tracks(), hiddenCalendars);
    }

    @Override
    public List<CalendarSource.Undated> undated() {
        return editor == null ? List.of() : CalendarBridge.undated(editor.track(), filtered(CALENDAR));
    }

    @Override
    public void trackShown(String trackId, boolean shown) {
        if (shown) {
            hiddenCalendars.remove(trackId);
        } else {
            hiddenCalendars.add(trackId);
        }
        saveSettings();
        calendarView.refresh();
    }

    /** Moves the whole date, or the whole series of a repeating one, by the days dragged. */
    @Override
    public void moveDate(String cardId, String dateUid, java.time.LocalDate from, java.time.LocalDate to) {
        if (cardId.startsWith(DayBridge.REMINDER)) {
            day.moveReminder(dateUid, to, null);
            return;
        }
        locate(cardId).ifPresent(found -> dateOf(found.card(), dateUid).ifPresent(date -> attempt(() -> {
            long days = java.time.temporal.ChronoUnit.DAYS.between(from, to);
            editorFor(found.track()).updateDate(found.card(), date.movedTo(date.day().plusDays(days)));
            afterEdit();
        })));
    }

    @Override
    public void setDateTime(String cardId, String dateUid, java.time.LocalTime time) {
        if (cardId.startsWith(DayBridge.REMINDER)) {
            day.moveReminder(dateUid, null, time);
            return;
        }
        locate(cardId).ifPresent(found -> dateOf(found.card(), dateUid)
                .filter(date -> !java.util.Objects.equals(date.time(), time))
                .ifPresent(date -> attempt(() -> {
                    editorFor(found.track()).updateDate(found.card(), date.withTime(time));
                    afterEdit();
                })));
    }

    @Override
    public boolean isCard(String cardId) {
        return !cardId.startsWith(DayBridge.REMINDER);
    }

    @Override
    public void openNote(String cardId) {
        openCardNote(cardId);
    }

    @Override
    public void showInGraph(String cardId) {
        showView("graph");
        openCardInGraph(cardId);
    }

    @Override
    public void editDate(String cardId, String dateUid) {
        addToCard(cardId, "dates:" + dateUid);
    }

    @Override
    public void removeDate(String cardId, String dateUid) {
        if (cardId.startsWith(DayBridge.REMINDER)) {
            day.removeReminder(dateUid);
            return;
        }
        locate(cardId).ifPresent(found -> attempt(() -> {
            editorFor(found.track()).removeDate(found.card(), dateUid);
            afterEdit();
        }));
    }

    @Override
    public void addDate(String cardId, java.time.LocalDate day, java.time.LocalTime time) {
        Card card = cardIn(cardId);
        if (card == null) {
            return;
        }
        attempt(() -> {
            editor.addDate(card, time == null
                    ? io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("Data", day)
                    : io.github.luanfrombrazil.kvasir.property.DateProperty.at("Data", day, time));
            afterEdit();
        });
    }

    /** A click and a drag on the week: the card goes to the open level, with a date from one time to the other. */
    @Override
    public void createCard(String title, java.time.LocalDate day, java.time.LocalTime start, java.time.LocalTime end) {
        if (end == null || start == null) {
            createCard(title, day, start);
            return;
        }
        if (editor == null) {
            status.setText("Crie uma trilha antes de criar cards.");
            return;
        }
        attempt(() -> {
            Card card = editor.createCard(title, null);
            editor.addDate(card, io.github.luanfrombrazil.kvasir.property.DateProperty.between("", day, start, end));
            afterEdit();
        });
    }

    @Override
    public void setDateEnd(String cardId, String dateUid, java.time.LocalTime end) {
        if (cardId.startsWith(DayBridge.REMINDER)) {
            calendarView.refresh();
            return;
        }
        locate(cardId).ifPresent(found -> dateOf(found.card(), dateUid)
                .filter(date -> !java.util.Objects.equals(date.endTime(), end))
                .ifPresent(date -> attempt(() -> {
                    editorFor(found.track()).updateDate(found.card(), date.withEnd(end));
                    afterEdit();
                })));
    }

    /** A double click on the calendar: the card goes to the open level, with a date on that day. */
    @Override
    public void createCard(String title, java.time.LocalDate day, java.time.LocalTime time) {
        if (editor == null) {
            status.setText("Crie uma trilha antes de criar cards.");
            return;
        }
        attempt(() -> {
            Card card = editor.createCard(title, null);
            editor.addDate(card, time == null
                    ? io.github.luanfrombrazil.kvasir.property.DateProperty.onDay("", day)
                    : io.github.luanfrombrazil.kvasir.property.DateProperty.at("", day, time));
            afterEdit();
        });
    }

    @Override
    public void deleteCard(String id) {
        deleteSelected(List.of(id));
    }

    /**
     * Double click or Enter on a card, a file or a deck: what Configurações › Ações chose for it
     * (D-118). Opening the note, the default, opens the card's editor and its note together.
     */
    @Override
    public void editCard(String id) {
        if (id.startsWith(io.github.luanfrombrazil.kvasir.mcp.Draft.REFERENCE)) {
            ai.edit(id.substring(io.github.luanfrombrazil.kvasir.mcp.Draft.REFERENCE.length()));
            return;
        }
        if (id.startsWith(TrackGraphBridge.DECK_NODE)) {
            String deckId = id.substring(TrackGraphBridge.DECK_NODE.length());
            if (CardActions.of(CardActions.Target.DECK) == CardActions.Action.STUDY) {
                startStudy(List.of(deckId));
            } else {
                openDeck(deckId);
            }
            return;
        }
        if (vault.elements().containsKey(id)) {
            java.nio.file.Path file = vault.location(vault.elements().get(id));
            if (CardActions.of(CardActions.Target.FILE) == CardActions.Action.OPEN_OUTSIDE
                    && java.nio.file.Files.exists(file)) {
                openOutside(file);
            } else {
                elementClicked(id);
            }
            return;
        }
        java.util.Optional<Located> where = locate(id);
        if (where.isPresent() && cardAction(where.get())) {
            return;
        }
        openCard(id);
        if (cardEditor != null && cardEditor.card().id().equals(id)) {
            openNoteEditor(cardEditor.card());
        }
    }

    /** The action chosen for the card's type, when it is not Abrir nota and can be done here; false otherwise. */
    private boolean cardAction(Located where) {
        Card card = where.card();
        var action = CardActions.of(CardActions.Target.of(TrackGraphBridge.shape(where.track(), card)));
        switch (action) {
            case OPEN_INNER -> {
                if (editor != null && levelCard(card.id()).isPresent()) {
                    openInnerGraph(card.id());
                    return true;
                }
            }
            case EXPAND -> {
                // Only the graph expands a card; from the kanban or the list the note opens.
                if ("graph".equals(openView) && activeDoc == null && levelCard(card.id()).isPresent()) {
                    graphView.setExpanded(card.id(), !graphView.isExpanded(card.id()));
                    return true;
                }
            }
            case MARK_DONE -> {
                doneToggled(card.id());
                return true;
            }
            case PLAY_VIDEO -> {
                var video = card.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class)
                        .flatMap(p -> p.videos().stream().findFirst());
                if (video.isPresent()) {
                    openLink(video.get().url());
                    return true;
                }
            }
            case OPEN_REPOSITORY -> {
                var repository = card.property(io.github.luanfrombrazil.kvasir.property.RepositoryProperty.class)
                        .map(io.github.luanfrombrazil.kvasir.property.RepositoryProperty::repository);
                if (repository.isPresent() && repository.get().url() != null) {
                    openLink(repository.get().url());
                    return true;
                }
            }
            default -> {
            }
        }
        return false;
    }

    /** Opens the card's editor; a card of another level or track is opened where it lives. */
    @Override
    public void openCard(String id) {
        if (id.startsWith(DayBridge.REMINDER)) {
            day.openReminder(id.substring(DayBridge.REMINDER.length()));
            return;
        }
        if (vault.elements().containsKey(id)) {
            elementClicked(id);
            return;
        }
        if (cardEditor != null && !cardEditor.card().id().equals(id)) {
            // What was being typed in the card that was open is kept before the editor changes card.
            cardEditor.saveNow();
        }
        if (cardIn(id) == null) {
            java.util.Optional<Located> found = locate(id);
            if (found.isEmpty()) {
                return;
            }
            attempt(() -> {
                if (editor == null || editor.track() != found.get().track()) {
                    openTrack(found.get().track());
                }
                if (editor.parent() != found.get().parent()) {
                    editor.open(found.get().parent());
                    showLevel(true);
                }
            });
        }
        editor.level().stream().filter(c -> c.id().equals(id)).findFirst().ifPresent(card -> {
            cardEditor = new CardEditorPane(editor, card, new CardEditorPane.Host() {
                @Override
                public List<Track> moveTargets() {
                    return vault.inbox().cards().contains(card) ? vault.tracks() : List.of();
                }

                @Override
                public void moveTo(Track track) {
                    moveCardToTrack(card.id(), track);
                }

                @Override
                public void edited() {
                    afterEdit();
                }

                @Override
                public void showError(IOException error) {
                    status.setText("Erro: " + error.getMessage());
                }

                @Override
                public void close() {
                    closeCardEditor();
                }

                @Override
                public void openNote(Card card) {
                    openNoteEditor(card);
                }

                @Override
                public void openInnerGraph(Card card) {
                    MainView.this.openInnerGraph(card.id());
                }

                @Override
                public void openLink(String url) {
                    MainView.this.openLink(url);
                }

                @Override
                public java.nio.file.Path videoThumbnail(String file) {
                    return videoFetcher.thumbnails().resolve(file);
                }

                @Override
                public void fetchVideos(Card card) {
                    MainView.this.fetchVideos(card);
                }

                @Override
                public void fetchRepository(Card card) {
                    MainView.this.fetchRepository(card);
                }

                @Override
                public List<io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work> libraryWorks() {
                    return MainView.this.libraryWorks();
                }

                @Override
                public boolean workFound(String key) {
                    return MainView.this.workFound(key);
                }

                @Override
                public void searchLibrary(Card card, String text) {
                    MainView.this.searchLibrary(card, text);
                }

                @Override
                public void openWork(String key) {
                    MainView.this.openWork(key);
                }

                @Override
                public void delete(Card card) {
                    if (!confirmInnerGraphs(List.of(card))) {
                        return;
                    }
                    attempt(() -> {
                        editor.deleteCard(card.id());
                        closeNoteEditor();
                        closeCardEditor();
                        afterEdit();
                        status.setText("Card excluído. Ctrl Z desfaz.");
                    });
                }
            });
            // The card editor sits beside the graph or the board, never beside the start page or a book.
            if (workspace.getCenter() != noteArea) {
                ensureTrackView();
            }
            workspace.setRight(cardEditor);
        });
    }

    /** A note opens as a document, in a tab of its own (D-84). */
    private void openNoteEditor(Card card) {
        String key = "note:" + card.id();
        if (docs.stream().noneMatch(d -> d.key().equals(key))) {
            // Next to the tab that is open, as in VS Code.
            int at = activeDoc == null ? docs.size() : docs.indexOf(activeDoc) + 1;
            docs.add(at, new Doc(key, card, null));
        }
        openNoteOf(card);
    }

    private void openNoteOf(Card card) {
        attempt(() -> {
            disposeNoteEditor();
            if (cardEditor == null || cardEditor.card() != card) {
                openCard(card.id());
            }
            vault.fillIfEmpty(editor.track(), card);
            noteEditor = new NoteEditorPane(() -> vault.notePath(card), vault.cacheFolder(card),
                    editor.track()::preamble, card::title, () -> linkTargets(card), this::closeNoteEditor);
            noteEditor.setCitations(() -> citations(card));
            noteEditor.setOnSaved(this::scheduleRelated);
            noteEditor.setOnNoteLink(this::openNoteNamed);
            noteEditor.setOnOpenLink(this::openLink);
            Track track = editor.track();
            noteEditor.setOnCited(citation -> attempt(() -> bibliography.write(track, java.util.Set.of(citation.key()))));
            noteEditor.setBibliography((source, folder) -> attempt(() -> bibliography.prepare(track, source, folder)));
            // As in the screens: while writing, the graph gives way to the editor and the preview.
            // The note gives way first: the explorer and the card editor keep their width.
            noteEditor.setMinWidth(0);
            noteArea.setCenter(noteEditor);
            noteArea.setLeft(cardEditor);
            workspace.setRight(null);
            activeDoc = docs.stream().filter(d -> card.equals(d.card())).findFirst().orElse(null);
            showCenter(noteArea);
        });
    }

    /** Up to four headings per note that are not cards yet and were not refused (D-57). */
    private Map<String, List<String>> ghosts() {
        Map<String, List<String>> ghosts = new HashMap<>();
        if (GhostPause.hidden(System.currentTimeMillis())) {
            return ghosts;
        }
        for (Card card : editor.level()) {
            String text = readNote(card);
            if (text == null) {
                continue;
            }
            java.util.Set<String> taken = new java.util.HashSet<>(card.refusedSections());
            card.innerCards().forEach(inner -> taken.add(inner.title()));
            // A suggestion taken is a card of the level linked to this one.
            editor.level().stream().filter(other -> card.links().contains(other.id()))
                    .forEach(other -> taken.add(other.title()));
            List<String> titles = io.github.luanfrombrazil.kvasir.note.NoteFormat.of(card.notePath()).headings(text).stream()
                    .filter(title -> !taken.contains(title))
                    .distinct()
                    .limit(MAX_GHOSTS)
                    .toList();
            if (!titles.isEmpty()) {
                ghosts.put(card.id(), titles);
            }
        }
        return ghosts;
    }

    /** The files linked to each card of the level, shown up close; a missing one is marked. */
    private List<io.github.luanfrombrazil.kvasir.graph.view.data.PointNote> fileNotes() {
        List<io.github.luanfrombrazil.kvasir.graph.view.data.PointNote> notes = new ArrayList<>();
        for (Card card : editor.level()) {
            for (String link : card.links()) {
                var element = vault.elements().get(link);
                if (element != null && !element.placed()) {
                    String name = java.nio.file.Files.exists(vault.location(element)) ? element.name() : "\u26a0 " + element.name();
                    notes.add(new io.github.luanfrombrazil.kvasir.graph.view.data.PointNote(
                            name, List.of(card.id()), element.id()));
                }
            }
        }
        return notes;
    }

    @Override
    public void elementClicked(String elementId) {
        var element = vault.elements().get(elementId);
        if (element == null) {
            return;
        }
        java.nio.file.Path file = vault.location(element);
        if (!java.nio.file.Files.exists(file)) {
            status.setText("Arquivo não encontrado: " + file);
            return;
        }
        if (file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")
                && cardEditor == null && noteEditor == null) {
            // A PDF opens in the same paper as a note, beside the graph.
            workspace.setRight(NotePaper.file(file, () -> openOutside(file), () -> {
                workspace.setRight(null);
                openInReader(file);
            }, () -> workspace.setRight(null)));
            return;
        }
        openOutside(file);
    }

    // Vídeos: what a pasted link lacks is fetched away from the window and kept in the card.
    private static io.github.luanfrombrazil.kvasir.video.VideoSource videoSource =
            new io.github.luanfrombrazil.kvasir.video.YouTubeSource();
    private io.github.luanfrombrazil.kvasir.video.VideoFetcher videoFetcher;
    private final javafx.animation.Timeline videoRetry = new javafx.animation.Timeline(
            new javafx.animation.KeyFrame(javafx.util.Duration.minutes(5), e -> fetchAllVideos()));

    /** For tests: where the data of the videos comes from, instead of the network. */
    static void useVideoSource(io.github.luanfrombrazil.kvasir.video.VideoSource source) {
        videoSource = source;
    }

    // Projetos: the repository's data is fetched away from the window and kept in the card, once a day.
    private static io.github.luanfrombrazil.kvasir.project.RepositorySource repositorySource =
            new io.github.luanfrombrazil.kvasir.project.GitHubSource();
    private final io.github.luanfrombrazil.kvasir.project.RepositoryFetcher repositoryFetcher =
            new io.github.luanfrombrazil.kvasir.project.RepositoryFetcher(repositorySource);

    /** For tests: where the data of the repositories comes from, instead of the network. */
    static void useRepositorySource(io.github.luanfrombrazil.kvasir.project.RepositorySource source) {
        repositorySource = source;
    }

    private void fetchAllRepositories(List<Card> cards) {
        for (Card card : cards) {
            fetchRepository(card);
            fetchAllRepositories(card.innerCards());
        }
    }

    /** Fetches the data of the card's repository when it has none, or none from today. */
    void fetchRepository(Card card) {
        var repository = card.property(io.github.luanfrombrazil.kvasir.property.RepositoryProperty.class)
                .map(io.github.luanfrombrazil.kvasir.property.RepositoryProperty::repository).orElse(null);
        if (repository == null || java.time.LocalDate.now().toString().equals(repository.fetched())) {
            return;
        }
        repositoryFetcher.complete(repository.url()).thenAccept(found -> found.ifPresent(learned ->
                javafx.application.Platform.runLater(() -> learnRepository(card, learned))));
    }

    private void learnRepository(Card card, io.github.luanfrombrazil.kvasir.property.RepositoryProperty.Repository learned) {
        java.util.Optional<Located> found = locate(card.id());
        if (found.isEmpty()) {
            return;
        }
        attempt(() -> {
            LevelEditor owner = editor != null && editor.track() == found.get().track() ? editor
                    : new LevelEditor(vault, found.get().track());
            if (owner.learnRepository(found.get().card(), learned) && editor != null) {
                afterEdit();
            }
        });
    }

    /** The automatic Relacionados of every card, counted in the background. */
    private final RelatedIndex related = new RelatedIndex();

    /** A card or a note changed: the Relacionados are counted again, and the graph follows if they moved. */
    private void scheduleRelated() {
        related.schedule(tracksAndInbox(), vault::notePath, () -> {
            if (editor != null) {
                showLevel(false);
            }
        });
    }

    private void startVideos() {
        java.nio.file.Path thumbnails = vault.cacheFolder("videos");
        videoFetcher = new io.github.luanfrombrazil.kvasir.video.VideoFetcher(videoSource, thumbnails);
        TrackGraphBridge.setThumbnails(thumbnails);
        TrackGraphBridge.setPictureReady(() -> graphView.markDirty());
        TrackGraphBridge.setWorkFound(this::workFound);
        TrackGraphBridge.setRelated(id -> related.current().getOrDefault(id, List.of()),
                id -> locate(id).map(found -> found.card().title()).orElse(null));
        videoRetry.setCycleCount(javafx.animation.Animation.INDEFINITE);
        videoRetry.play();
        fetchAllVideos();
    }

    /** Every video still without its data, in every track: offline links are tried again here. */
    private void fetchAllVideos() {
        for (Track track : vault.tracks()) {
            fetchVideosIn(track.cards());
            fetchAllRepositories(track.cards());
        }
    }

    private void fetchVideosIn(List<Card> cards) {
        for (Card card : cards) {
            fetchVideos(card);
            fetchVideosIn(card.innerCards());
        }
    }

    /** Fetches what the card's videos lack; each one found is written in the card and shown. */
    void fetchVideos(Card card) {
        var videos = card.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class).orElse(null);
        if (videos == null || videoFetcher == null) {
            return;
        }
        for (var video : List.copyOf(videos.videos())) {
            boolean pictureMissing = video.thumbnail() == null
                    || !java.nio.file.Files.exists(videoFetcher.thumbnails().resolve(video.thumbnail()));
            if (video.known() && !pictureMissing) {
                continue;
            }
            videoFetcher.complete(video).thenAccept(found -> found.ifPresent(learned ->
                    javafx.application.Platform.runLater(() -> learnVideo(card, learned))));
        }
    }

    private void learnVideo(Card card, io.github.luanfrombrazil.kvasir.property.VideosProperty.Video learned) {
        java.util.Optional<Located> found = locate(card.id());
        if (found.isEmpty()) {
            return;
        }
        attempt(() -> {
            LevelEditor owner = editor != null && editor.track() == found.get().track() ? editor
                    : new LevelEditor(vault, found.get().track());
            boolean changed = owner.learnVideo(found.get().card(), learned);
            // A Vídeo made from a link takes the title of its video (D-111).
            if (learned.known() && titleFromVideo.remove(card.id())) {
                owner.setTitle(found.get().card(), learned.title());
                changed = true;
            }
            if (changed && editor != null) {
                afterEdit();
            }
        });
    }

    private static java.util.function.Consumer<String> browser;

    /** For tests: what gets the links instead of the browser of the system. */
    static void useBrowser(java.util.function.Consumer<String> opened) {
        browser = opened;
    }

    @Override
    public void openLink(String url) {
        if (url.startsWith(TrackGraphBridge.CARD_LINK)) {
            openCardInGraph(url.substring(TrackGraphBridge.CARD_LINK.length()));
            return;
        }
        if (browser != null) {
            browser.accept(url);
            return;
        }
        if (url.startsWith(TrackGraphBridge.WORK_LINK)) {
            openWork(url.substring(TrackGraphBridge.WORK_LINK.length()));
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                io.github.luanfrombrazil.kvasir.system.OperatingSystem.current().browse(url);
            } catch (IOException | RuntimeException e) {
                javafx.application.Platform.runLater(() -> status.setText("Não foi possível abrir: " + e.getMessage()));
            }
        });
    }

    void openOutside(java.nio.file.Path file) {
        Thread.ofVirtual().start(() -> {
            try {
                io.github.luanfrombrazil.kvasir.system.OperatingSystem.current().open(file);
            } catch (IOException | RuntimeException e) {
                javafx.application.Platform.runLater(() -> status.setText("Não foi possível abrir: " + e.getMessage()));
            }
        });
    }

    @Override
    public void filesDropped(String cardId, List<java.nio.file.Path> files, double worldX, double worldY) {
        Card card = cardId == null ? null
                : editor.level().stream().filter(c -> c.id().equals(cardId)).findFirst().orElse(null);
        FileDrop choice = fileDrop == FileDrop.ASK ? askFileDrop() : fileDrop;
        if (choice == null) {
            return;
        }
        attempt(() -> {
            List<java.nio.file.Path> contents = filesInside(files);
            if (contents.isEmpty()) {
                status.setText("Nenhum arquivo para adicionar.");
                return;
            }
            if (card == null) {
                editor.placeFiles(contents, choice == FileDrop.MOVE, worldX, worldY);
            } else {
                editor.addFiles(card, contents, choice == FileDrop.MOVE);
            }
            afterEdit();
        });
    }

    /** A dropped folder adds the files inside it, at any depth, and not the folder itself. */
    private static List<java.nio.file.Path> filesInside(List<java.nio.file.Path> dropped) throws IOException {
        List<java.nio.file.Path> files = new ArrayList<>();
        for (java.nio.file.Path path : dropped) {
            if (java.nio.file.Files.isDirectory(path)) {
                try (var walk = java.nio.file.Files.walk(path)) {
                    walk.filter(java.nio.file.Files::isRegularFile).sorted().forEach(files::add);
                }
            } else if (java.nio.file.Files.isRegularFile(path)) {
                files.add(path);
            }
        }
        return files;
    }

    /** Asks once; with "do not ask again", the answer becomes the setting. */
    private FileDrop askFileDrop() {
        CheckBox remember = new CheckBox("Não perguntar mais");
        FileDrop[] picked = {FileDrop.MOVE};
        var dialog = fileDropDialog(picked, remember);
        FileDrop choice = dialog.showAndWait().isPresent() ? picked[0] : null;
        if (choice != null && remember.isSelected()) {
            fileDrop = choice;
            saveSettings();
        }
        return choice;
    }

    /** Adicionar arquivo (Figma, Diálogo — Adicionar arquivo): two choices as rows, and Adicionar. */
    io.github.luanfrombrazil.kvasir.ui.AppDialog fileDropDialog(FileDrop[] picked, CheckBox remember) {
        var dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(window(), "Adicionar arquivo ao card");
        javafx.scene.control.ToggleGroup group = new javafx.scene.control.ToggleGroup();
        VBox options = new VBox(8);
        for (FileDrop mode : List.of(FileDrop.MOVE, FileDrop.PATH_ONLY)) {
            javafx.scene.layout.Region radio = new javafx.scene.layout.Region();
            radio.getStyleClass().add("radio");
            javafx.scene.control.ToggleButton option = new javafx.scene.control.ToggleButton(
                    mode == FileDrop.MOVE ? "Mover para a Biblioteca" : "Deixar onde está e guardar só o caminho",
                    new HBox(8, radio, io.github.luanfrombrazil.kvasir.ui.Icons.icon(
                            mode == FileDrop.MOVE ? "folder" : "external", 16)));
            ((HBox) option.getGraphic()).setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            option.getStyleClass().setAll("app-dialog-option");
            option.setGraphicTextGap(8);
            option.setMaxWidth(Double.MAX_VALUE);
            option.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            option.setToggleGroup(group);
            option.setSelected(mode == picked[0]);
            option.setOnAction(e -> {
                option.setSelected(true);
                picked[0] = mode;
            });
            options.getChildren().add(option);
        }
        dialog.content(options);
        dialog.content(remember);
        dialog.cancel();
        dialog.button("add", "Adicionar", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.PRIMARY);
        return dialog;
    }

    @Override
    public void ghostClicked(String cardId, String title, double screenX, double screenY) {
        Card card = editor.level().stream().filter(c -> c.id().equals(cardId)).findFirst().orElse(null);
        if (card == null) {
            return;
        }
        javafx.scene.control.MenuItem create = new javafx.scene.control.MenuItem("Criar card \u201c" + title + "\u201d");
        create.setOnAction(e -> attempt(() -> {
            editor.createFromSuggestion(card, title);
            afterEdit();
        }));
        javafx.scene.control.MenuItem refuse = new javafx.scene.control.MenuItem("Recusar sugestão");
        refuse.setOnAction(e -> attempt(() -> {
            editor.refuseSection(card, title);
            afterEdit();
        }));
        new javafx.scene.control.ContextMenu(create, refuse).show(graphView, screenX, screenY);
    }

    @Override
    public void ghostDismissed(String cardId, String title) {
        Card card = editor.level().stream().filter(c -> c.id().equals(cardId)).findFirst().orElse(null);
        if (card != null) {
            attempt(() -> {
                editor.refuseSection(card, title);
                afterEdit();
            });
            if (GhostPause.dismissed(System.currentTimeMillis())) {
                showGhostOffer();
            }
        }
    }

    private javafx.scene.Node ghostOffer;
    private final javafx.animation.PauseTransition ghostOfferTime = new javafx.animation.PauseTransition(
            javafx.util.Duration.seconds(12));

    /** After a few X in a row: hide every suggestion for a while. */
    private void showGhostOffer() {
        hideGhostOffer();
        HBox toast = new HBox(8, new Label("Ocultar sugestões?"));
        record Choice(String name, java.time.Duration time) {
        }
        for (Choice choice : List.of(new Choice("1 dia", java.time.Duration.ofDays(1)),
                new Choice("1 semana", java.time.Duration.ofDays(7)), new Choice("Até reativar", null))) {
            Button button = new Button(choice.name());
            button.getStyleClass().add("deck-new");
            button.setOnAction(e -> {
                GhostPause.hide(System.currentTimeMillis(), choice.time());
                saveSettings();
                hideGhostOffer();
                graphView.setGhosts(ghosts());
            });
            toast.getChildren().add(button);
        }
        Button close = new Button();
        close.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon("close", 12));
        close.getStyleClass().add("icon-button");
        close.setAccessibleText("Fechar");
        close.setOnAction(e -> hideGhostOffer());
        toast.getChildren().add(close);
        toast.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        toast.getStyleClass().add("deck-toast");
        toast.setMaxSize(javafx.scene.layout.Region.USE_PREF_SIZE, javafx.scene.layout.Region.USE_PREF_SIZE);
        StackPane.setAlignment(toast, javafx.geometry.Pos.BOTTOM_CENTER);
        StackPane.setMargin(toast, new Insets(0, 0, 24, 0));
        ghostOffer = toast;
        graphArea.getChildren().add(toast);
        ghostOfferTime.setOnFinished(e -> hideGhostOffer());
        ghostOfferTime.playFromStart();
    }

    private void hideGhostOffer() {
        ghostOfferTime.stop();
        if (ghostOffer != null) {
            graphArea.getChildren().remove(ghostOffer);
            ghostOffer = null;
        }
    }

    /** For tests. */
    boolean ghostOfferShown() {
        return ghostOffer != null;
    }

    private String readNote(Card card) {
        try {
            return java.nio.file.Files.readString(vault.notePath(card));
        } catch (java.nio.file.NoSuchFileException e) {
            return null;
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * What Inserir citação lists, by the key the Estante gives each work: the card's bibliography
     * first, then the rest of the Biblioteca.
     */
    List<io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation> citations(Card card) {
        java.util.Set<String> ofCard = card.property(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class)
                .map(b -> b.works().stream().map(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work::key)
                        .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new)))
                .orElse(new java.util.LinkedHashSet<>());
        List<io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation> linked = new ArrayList<>();
        List<io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation> others = new ArrayList<>();
        Map<String, io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation> byKey = new HashMap<>();
        Map<String, io.github.luanfrombrazil.kvasir.bibliography.Reference> works = new java.util.LinkedHashMap<>();
        attempt(() -> works.putAll(bibliography.keys(editor.track())));
        works.forEach((key, work) -> {
            String detail = java.util.stream.Stream.of(work.author(), work.year()).filter(java.util.Objects::nonNull)
                    .collect(java.util.stream.Collectors.joining(", "));
            boolean mine = ofCard.contains(work.id());
            var citation = new io.github.luanfrombrazil.kvasir.note.NoteEditorPane.Citation(
                    key, work.title(), detail.isEmpty() ? null : detail, mine);
            if (mine) {
                byKey.put(work.id(), citation);
            } else {
                others.add(citation);
            }
        });
        // The card's works in the order of its bibliography.
        for (String key : ofCard) {
            if (byKey.containsKey(key)) {
                linked.add(byKey.get(key));
            }
        }
        linked.addAll(others);
        return linked;
    }

    /** The works of the Biblioteca, as a card's bibliography keeps them. */
    List<io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work> libraryWorks() {
        if (libraryFolder == null) {
            return List.of();
        }
        return bibliography.works().stream()
                .map(work -> new io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work(
                        work.id(), work.title(), work.author(), false))
                .sorted(java.util.Comparator.comparing(
                        io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work::title,
                        String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** A work of a card's bibliography, in the reader; one not read by the scan yet opens by its file. */
    void openWork(String key) {
        var online = bibliography.added(key);
        if (online != null) {
            if (online.url() != null) {
                openLink(online.url());
            }
        } else if (libraryItem(key).isPresent()) {
            openBook(key);
        } else if (workFound(key)) {
            openInReader(libraryFolder.resolve(key));
        }
    }

    /** Whether a work's file is still in the Biblioteca (D-85: a missing one is a ghost). */
    boolean workFound(String key) {
        return bibliography.added(key) != null || libraryFolder != null && Files.exists(libraryFolder.resolve(key));
    }

    /** The other cards of the open level, named by file name, or by path when the name repeats. */
    private List<NoteLinks.Target> linkTargets(Card current) {
        Map<String, Long> repeated = new HashMap<>();
        editor.level().forEach(c -> repeated.merge(fileName(c), 1L, Long::sum));
        return editor.level().stream()
                .filter(c -> c != current)
                .map(c -> new NoteLinks.Target(
                        repeated.get(fileName(c)) > 1 ? io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(c.notePath()) : fileName(c),
                        c.title()))
                .toList();
    }

    /** A click on [[name]] on the paper of a .md: the note of that card opens, if it is on this level. */
    private void openNoteNamed(String name) {
        if (editor == null) {
            return;
        }
        String wanted = name.strip();
        editor.level().stream()
                .filter(c -> io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(c.notePath()).equals(wanted)
                        || fileName(c).equals(wanted))
                .findFirst()
                .ifPresentOrElse(this::openNoteEditor, () -> status.setText("Nota não encontrada: " + wanted));
    }

    private static String fileName(Card card) {
        String path = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** Files changed outside the app, in a burst: redraw the graph and check the open note. */
    private void applyExternalChanges() {
        boolean openNoteChanged = noteEditor != null
                && externalChanges.contains(noteEditor.texFile().toAbsolutePath());
        externalChanges.clear();
        if (editor != null && noteEditor == null) {
            showLevel(false);
        }
        if (openNoteChanged) {
            noteEditor.externalChange();
        }
    }

    /** Stops watching the folder. */
    void close() throws IOException {
        ai.stop();
        watcher.close();
        day.close();
        closeNoteEditor();
        composer.close();
        readers.values().forEach(io.github.luanfrombrazil.kvasir.reader.ReaderView::close);
        if (readingPause.getStatus() == javafx.animation.Animation.Status.RUNNING) {
            readingPause.stop();
            saveReading();
        }
    }

    /** The note is closed: its tab goes away and the module that was open, or the start page, comes back. */
    void closeNoteEditor() {
        if (noteEditor == null) {
            return;
        }
        Card card = cardEditor == null ? null : cardEditor.card();
        boolean wasShowing = activeDoc != null && activeDoc.note();
        leaveNote();
        docs.removeIf(d -> d.note() && (d.card() == card || d == activeDoc));
        activeDoc = null;
        if (!wasShowing) {
            showCenter(workspace.getCenter());
        } else if (openView == null) {
            openHome();
        } else {
            showCenter(viewArea());
        }
    }

    /** Another tab or a module takes the center: the note is saved and its editor let go; its tab stays. */
    private void leaveNote() {
        if (noteEditor == null) {
            return;
        }
        disposeNoteEditor();
        showLevel(false);
        workspace.setRight(cardEditor);
    }

    private void disposeNoteEditor() {
        if (noteEditor != null) {
            noteEditor.saveNow();
            noteEditor = null;
            noteArea.setCenter(null);
            noteArea.setLeft(null);
        }
    }

    void closeCardEditor() {
        cardEditor = null;
        noteArea.setLeft(null);
        workspace.setRight(null);
    }

    void afterEdit() {
        status.setText("");
        showLevel(false);
        rebuildExplorer();
        if (cardEditor != null) {
            if (editor.level().contains(cardEditor.card())) {
                cardEditor.refresh();
            } else {
                closeCardEditor();
            }
        }
    }

    private void onKey(KeyEvent event) {
        if (Shortcuts.matches(Shortcuts.FIND, event)) {
            // Ctrl F: in the note, find in its text; anywhere else, search the cards in the explorer.
            if (noteEditor != null && workspace.getCenter() == noteArea) {
                noteEditor.showFind();
            } else {
                focusExplorerSearch();
            }
            event.consume();
            return;
        }
        if (DECK.equals(openView) && activeDoc == null
                && !(event.getTarget() instanceof javafx.scene.control.TextInputControl) && deckKey(event)) {
            event.consume();
            return;
        }
        if (moduleBar.handleKey(event) || appShortcut(event)) {
            return;
        }
        if (event.getCode() == KeyCode.ESCAPE && composer.active()) {
            composer.stop();
            event.consume();
            return;
        }
        // Keys typed in a text, the note in LaTeX included, belong to the text: Delete erases a letter there,
        // never the card, and Ctrl Z undoes the typing, not the graph.
        if (event.getTarget() instanceof javafx.scene.control.TextInputControl
                || event.getTarget() instanceof org.fxmisc.richtext.GenericStyledArea<?, ?, ?>
                || editor == null) {
            return;
        }
        if (Shortcuts.matches(Shortcuts.UNDO, event)) {
            attempt(() -> {
                if (editor.undo()) {
                    afterEdit();
                }
            });
            event.consume();
        } else if (Shortcuts.matches(Shortcuts.REDO, event)) {
            attempt(() -> {
                if (editor.redo()) {
                    afterEdit();
                }
            });
            event.consume();
        } else if (Shortcuts.matches(Shortcuts.DELETE, event) && !selectedCards().isEmpty()) {
            deleteSelected(selectedCards());
            event.consume();
        } else if (cardKey(event)) {
            event.consume();
        }
    }

    /** The keys of the menus' items (menus de contexto): they act on the selected cards of the view. */
    private boolean cardKey(KeyEvent event) {
        boolean inGraph = activeDoc == null && "graph".equals(openView);
        List<String> chosen = selectedCards();
        String one = chosen.isEmpty() ? null : chosen.getFirst();
        Card card = one == null ? null : cardIn(one);
        if (inGraph && (Shortcuts.matches(Shortcuts.CONTEXT_MENU, event) || event.getCode() == KeyCode.CONTEXT_MENU)) {
            return graphView.showSelectedMenu();
        } else if (inGraph && Shortcuts.matches(Shortcuts.SELECT_ALL, event)) {
            graphView.selectAll();
        } else if (inGraph && Shortcuts.matches(Shortcuts.FIT, event)) {
            graphView.fit();
        } else if (inGraph && Shortcuts.matches(Shortcuts.LEVEL_UP, event)) {
            levelUp();
        } else if (inGraph && Shortcuts.matches(Shortcuts.PASTE, event) && contextMenus.hasCut()) {
            contextMenus.paste();
        } else if (card == null) {
            return false;
        } else if (Shortcuts.matches(Shortcuts.OPEN_NOTE, event)) {
            openCardNote(one);
        } else if (Shortcuts.matches(Shortcuts.RENAME, event)) {
            if ("kanban".equals(openView)) {
                showNewCard(card, NewCardPlace.KANBAN);
            } else if (inGraph) {
                graphView.rename(one);
            } else {
                openCard(one);
            }
        } else if (Shortcuts.matches(Shortcuts.DUPLICATE, event)) {
            contextMenus.duplicate(chosen);
        } else if (inGraph && Shortcuts.matches(Shortcuts.CUT, event)) {
            contextMenus.cut(chosen);
        } else if (Shortcuts.matches(Shortcuts.SHOW_IN_FOLDER, event)) {
            showInFolder(vault.notePath(card));
        } else if (Shortcuts.matches(Shortcuts.COPY_PATH, event)) {
            copyText(vault.notePath(card).toString());
        } else {
            return false;
        }
        return true;
    }

    /** The keys of the start page's shortcuts, which work anywhere in the app. */
    private boolean appShortcut(KeyEvent event) {
        Runnable action = null;
        if (Shortcuts.matches(Shortcuts.NEW_TRACK, event)) {
            action = this::createTrack;
        } else if (Shortcuts.matches(Shortcuts.NEW_NOTE, event)) {
            action = this::newNote;
        } else if (Shortcuts.matches(Shortcuts.GO_TO_FILE, event)) {
            action = this::goToFileSearch;
        } else if (Shortcuts.matches(Shortcuts.COMMANDS, event)) {
            action = () -> showCommands(workspace);
        } else if (Shortcuts.matches(Shortcuts.CLOSE_TAB, event) && activeDoc != null) {
            Doc open = activeDoc;
            action = () -> closeDoc(open);
        } else if (Shortcuts.matches(Shortcuts.REOPEN_TAB, event) && !closedDocs.isEmpty()) {
            action = this::reopenDoc;
        }
        if (action == null) {
            return false;
        }
        event.consume();
        action.run();
        return true;
    }

    /** Deletes every selected card and file; each one can be undone with Ctrl Z. */
    void deleteSelected(List<String> chosen) {
        // A deck in the graph only leaves it: the deck and its flashcards stay.
        chosen.stream().filter(id -> id.startsWith(TrackGraphBridge.DECK_NODE))
                .forEach(id -> unplaceDeck(id.substring(TrackGraphBridge.DECK_NODE.length())));
        List<String> ids = chosen.stream().filter(id -> !id.startsWith(TrackGraphBridge.DECK_NODE)).toList();
        if (ids.isEmpty()) {
            return;
        }
        List<Card> cards = ids.stream().map(this::cardIn).filter(java.util.Objects::nonNull).toList();
        if (!confirmInnerGraphs(cards)) {
            return;
        }
        attempt(() -> {
            for (String id : ids) {
                if (cardIn(id) == null && !vault.elements().containsKey(id)) {
                    continue;
                }
                if (vault.elements().containsKey(id)) {
                    editor.forgetFile(id);
                } else {
                    editor.deleteCard(id);
                }
            }
            closeCardEditorIfGone();
            afterEdit();
            graphView.setSelection(List.of());
            if (ids.size() > 1) {
                status.setText(ids.size() + " itens excluídos. Ctrl Z desfaz um por vez.");
            }
        });
    }

    private void closeCardEditorIfGone() {
        if (cardEditor != null && !editor.level().contains(cardEditor.card())) {
            closeNoteEditor();
            closeCardEditor();
        }
    }

    /** The cards selected in the view that is showing: several in the graph with Ctrl. */
    List<String> selectedCards() {
        if ("kanban".equals(openView) && activeDoc == null) {
            return kanbanView.selectedCard() == null ? List.of() : List.of(kanbanView.selectedCard());
        }
        if (LIST.equals(openView) && activeDoc == null) {
            return listView.selectedCard() == null ? List.of() : List.of(listView.selectedCard());
        }
        return List.copyOf(graphView.selection());
    }

    /** Ctrl and a click in the graph: the explorer selects the same cards. */
    @Override
    public void selectionChanged(java.util.Set<String> ids) {
        syncingSelection = true;
        try {
            explorer.getSelectionModel().clearSelection();
            selectRows(explorer.getRoot(), ids);
        } finally {
            syncingSelection = false;
        }
    }

    private void selectRows(TreeItem<Entry> item, java.util.Set<String> ids) {
        if (item == null) {
            return;
        }
        if (item.getValue() != null && item.getValue().card() != null && ids.contains(item.getValue().card().id())) {
            explorer.getSelectionModel().select(item);
        }
        item.getChildren().forEach(child -> selectRows(child, ids));
    }

    private boolean syncingSelection;

    /** The card selected in the view that is showing. */
    private String selectedCard() {
        return "kanban".equals(openView) ? kanbanView.selectedCard()
                : LIST.equals(openView) ? listView.selectedCard() : graphView.selectedCard();
    }

    private void onLayoutSetting(Layout layout) {
        if (graphView.currentLayout() == layout) {
            graphView.recomputeFollowingCenter();
        }
        saveSettings();
    }

    private void onViewSetting() {
        graphView.markDirty();
        saveSettings();
    }

    private void saveSettings() {
        attempt(() -> {
            Map<String, Object> settings = GraphSettingsWindow.collect(layouts, parameters);
            settings.put(SHOW_INNER_CARDS, showInnerCards);
            settings.put(FLASHCARD_SETTINGS, flashcardSettings.toData());
            settings.put(FILE_DROP, fileDrop.name());
            settings.put(KANBAN, new HashMap<>(kanbanChoices));
            settings.put(CALENDAR_HIDDEN, new ArrayList<>(hiddenCalendars));
            settings.put(CALENDAR_MODE, calendarView.mode().name());
            settings.put(HIDDEN_MODULES, new ArrayList<>(moduleBar.hidden()));
            settings.put(BAR_ON_RIGHT, barOnRight);
            settings.put(PANEL_ON_RIGHT, panelOnRight);
            settings.put(SIDE_COLLAPSED, sideCollapsed);
            Map<String, Object> shown = new HashMap<>();
            if (defaultDisplay.layout() != null) {
                shown.put("layout", defaultDisplay.layout());
            }
            if (defaultDisplay.backdrop() != null) {
                shown.put("backdrop", defaultDisplay.backdrop());
            }
            if (defaultDisplay.connections() != null) {
                shown.put("connections", defaultDisplay.connections());
            }
            if (defaultDisplay.links() != null) {
                shown.put("links", defaultDisplay.links());
            }
            settings.put(DEFAULT_DISPLAY, shown);
            settings.put(READER_SETTINGS, readerSettings.toData());
            settings.put(ARTICLE_STYLE, articleStyle.name());
            settings.put(SHORTCUTS, Shortcuts.toData());
            settings.put(WHEEL_KEYS, io.github.luanfrombrazil.kvasir.graph.view.WheelKeys.toData());
            settings.put(GHOSTS_HIDDEN_UNTIL, GhostPause.toData());
            settings.put(CARD_ACTIONS, CardActions.toData());
            settings.put(MENU_SHORTCUTS, io.github.luanfrombrazil.kvasir.ui.Menus.shortcutsShown());
            settings.put(NOTE_AUTHOR, io.github.luanfrombrazil.kvasir.note.NoteDocument.author());
            settings.put(NOTE_FORMAT, io.github.luanfrombrazil.kvasir.note.NoteFormat.preferred().id());
            settings.put(LATEX_ENGINE, io.github.luanfrombrazil.kvasir.note.TectonicCompiler.engine().name());
            settings.put(VIM, io.github.luanfrombrazil.kvasir.note.NoteEditorPane.vimOn());
            if (externalLibrary != null) {
                settings.put(Vault.EXTERNAL_LIBRARY, externalLibrary.toString());
            }
            vault.saveSettings(settings);
        });
    }

    interface Action {
        void run() throws IOException;
    }

    /** Disk problems are shown in the status bar; the app keeps running. */
    private void attempt(Action action) {
        try {
            action.run();
        } catch (IOException e) {
            status.setText("Erro: " + e.getMessage());
        }
    }

    private static <T> StringConverter<T> named(Function<T, String> name) {
        return new StringConverter<>() {
            @Override
            public String toString(T item) {
                return item == null ? "" : name.apply(item);
            }

            @Override
            public T fromString(String text) {
                return null;
            }
        };
    }
}
