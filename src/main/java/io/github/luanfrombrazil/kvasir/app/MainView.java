package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.calendar.CalendarView;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.layout.Layouts;
import io.github.luanfrombrazil.kvasir.graph.view.GraphEditor;
import io.github.luanfrombrazil.kvasir.graph.view.GraphView;
import io.github.luanfrombrazil.kvasir.graph.view.Proposal;
import io.github.luanfrombrazil.kvasir.graph.view.ViewParameters;
import io.github.luanfrombrazil.kvasir.kanban.KanbanEditor;
import io.github.luanfrombrazil.kvasir.kanban.KanbanView;
import io.github.luanfrombrazil.kvasir.log.Log;
import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.note.NoteEditorPane;
import io.github.luanfrombrazil.kvasir.note.NotePaper;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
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
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** The main screen: explorer on the left, the graph of the open level in the middle. */
final class MainView extends BorderPane implements GraphEditor, KanbanEditor {

    /** A row of the explorer. */
    record Entry(Track track, Card card, Card parent) {
        String label() {
            return card == null ? (track == null ? "" : track.name()) : card.title();
        }
    }

    final Vault vault;
    /** The Flashcards module (5.11). */
    final DeckController deckController;
    /** Configurações (D-117). */
    private final SettingsController settingsPages;
    final List<Layout> layouts = Layouts.createAll();
    final ViewParameters parameters = new ViewParameters();
    final GraphView graphView = new GraphView(parameters, layouts.getFirst());
    final ContextMenus contextMenus = new ContextMenus(this);
    final Map<Track, LevelEditor> editors = new HashMap<>();
    final TreeView<Entry> explorer = new TreeView<>();
    private final HBox path = new HBox(4);
    private final Pane overlay = new Pane();
    final StackPane graphArea = new StackPane(graphView, overlay);
    final BorderPane noteArea = new BorderPane();
    final Label status = new Label();
    /** The item that shows a file in the system's file manager, on any system. */
    static final String SHOW_IN_FOLDER = "Mostrar na pasta";
    private static final String SHOW_INNER_CARDS = "explorerShowsInnerCards";
    private static final String FLASHCARD_SETTINGS = "flashcards";
    static final int MAX_GHOSTS = 4;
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

    FileDrop fileDrop = FileDrop.ASK;

    final java.util.Set<Card> openPath = new java.util.HashSet<>();
    boolean showInnerCards;
    io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings flashcardSettings =
            io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings.DEFAULT;
    Card explorerLevel;
    LevelEditor editor;
    final OutsideChanges outside;
    CardEditorPane cardEditor;
    NoteEditorPane noteEditor;

    // The board: another view of the same level, with its grouping and order saved per track.
    static final String KANBAN = "kanban";
    final KanbanView kanbanView = new KanbanView();
    final Map<String, Map<String, Object>> kanbanChoices = new HashMap<>();
    final ComboBox<KanbanBridge.Grouping> grouping = new ComboBox<>();
    final ComboBox<KanbanBridge.Sort> sorting = new ComboBox<>();
    final ToggleButton descending = new ToggleButton("↓");
    /** The module shown in the center (graph, kanban, calendar...), or null for the start page. */
    String openView;
    /** Open documents, in the order of their tabs; the start page of a new tab is one too. */
    final List<Doc> docs = new ArrayList<>();
    /** The document showing in the center, or null while a module shows. */
    Doc activeDoc;
    /** The book read last, until the user goes back to the shelf: the Estante opens it again. */
    Doc lastReading;
    final BorderPane workspace = new BorderPane();

    javafx.scene.Node workspaceCenter() {
        return workspace.getCenter();
    }
    final StackPane sidePanel = new StackPane();
    boolean sideCollapsed;
    boolean barOnRight;
    boolean panelOnRight;
    /** Aparência › Botões da janela: minimize, maximize and close on the right of the top bar. */
    boolean windowButtonsShown = true;
    private final HBox windowButtons = windowButtons();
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
    io.github.luanfrombrazil.kvasir.home.HomeView homeView;
    io.github.luanfrombrazil.kvasir.search.SearchPanel searchPanel;
    io.github.luanfrombrazil.kvasir.shell.ModuleBar moduleBar;
    private final javafx.scene.layout.Region pathDivider = new javafx.scene.layout.Region();
    private final HBox moduleTools = new HBox(8);

    /**
     * An open document: the start page of a new tab (card null) or the note of a card.
     */
    record Doc(String key, Card card, String book) {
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
    private static final String WINDOW_BUTTONS = "windowButtons";
    private static final String SIDE_COLLAPSED = "sidePanelCollapsed";
    /** What a track without its own display uses, and what a new track starts with (item 19). */
    private static final String DEFAULT_DISPLAY = "defaultDisplay";
    Track.Display defaultDisplay = Track.Display.NONE;
    private static final String CALENDAR_MODE = "calendarMode";
    final CalendarView calendarView = new CalendarView();
    final java.util.Set<String> hiddenCalendars = new java.util.HashSet<>();
    private final HBox graphTools = new HBox(8);
    final HBox kanbanTools = new HBox(8);
    // The Lista module (5.6) and, on the graph, the board and the list, the saved views and their filter (2.3.1).
    static final String LIST = "list";
    final io.github.luanfrombrazil.kvasir.list.CardListView listView =
            new io.github.luanfrombrazil.kvasir.list.CardListView();
    final HBox listTools = new HBox(8);
    final HBox viewTools = new HBox(6);
    final Button filterButton = ViewsController.iconButton("filter", "Filtro");
    javafx.stage.Popup filterPopup;
    /** Set while the board's controls are filled in by code, so they do not count as the user's choice. */
    boolean fillingKanbanTools;

    MainView(Vault vault) throws IOException {
        io.github.luanfrombrazil.kvasir.ui.Fonts.load();
        getStyleClass().add("app-frame");
        // Maximized or in full screen the window has no border: the buttons reach the corner of the screen.
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.onMaximizedChanged(this, edgeToEdge ->
                pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("maximized"), edgeToEdge));
        this.vault = vault;
        this.deckController = new DeckController(vault, deckHost());
        this.settingsPages = new SettingsController(this, vault);
        media.openVideos();
        Map<String, Object> saved = vault.readSettings();
        GraphSettingsWindow.apply(saved, layouts, parameters);
        showInnerCards = Boolean.TRUE.equals(saved.get(SHOW_INNER_CARDS));
        flashcardSettings = io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings.fromData(saved.get(FLASHCARD_SETTINGS));
        if (saved.get(FILE_DROP) instanceof String mode) {
            try {
                fileDrop = FileDrop.valueOf(mode);
            } catch (IllegalArgumentException unknown) {
                // a choice of another version: the default stays
            }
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
        library.externalLibrary = vault.externalLibrary();
        library.libraryFolder = vault.libraryFolder();
        // Files left inside the tracks, from before D-96 or put there by hand, go to the Biblioteca.
        int brought = vault.moveFilesToLibrary();
        if (brought > 0) {
            Log.info(brought + " arquivo(s) das trilhas foram para a Biblioteca.");
        }
        bibliography = new BibliographyBridge(vault, () -> library.libraryFolder == null ? List.of()
                : library.libraryItems.stream().map(item -> BibliographyBridge.reference(item, library.libraryFolder)).toList());
        composer = new Composer(vault, graphView, graphArea, bibliography, new Composer.Host() {
            @Override
            public void show(Path pdf, io.github.luanfrombrazil.kvasir.note.PdfView.PointHandler point) {
                NotePaper paper = NotePaper.document(pdf, () -> media.openOutside(pdf), () -> workspace.setRight(null));
                paper.setOnPoint(point);
                workspace.setRight(paper);
            }

            @Override
            public void openNote(Card card, int line) {
                notes.openNoteEditor(card);
                if (noteEditor != null) {
                    NoteEditorPane opened = noteEditor;
                    javafx.application.Platform.runLater(() -> opened.showLine(line));
                }
            }

            @Override
            public void ended() {
                views.fadeFiltered();
            }
        });
        library.reading.putAll(vault.readData(library.READING));
        library.kinds.putAll(vault.readData(library.KINDS));
        library.readerSettings = io.github.luanfrombrazil.kvasir.reader.ReaderSettings.of(saved.get(library.READER_SETTINGS));
        library.articleStyle = io.github.luanfrombrazil.kvasir.reader.ReaderSettings.style(saved.get(library.ARTICLE_STYLE),
                io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style.LATEX);
        GlobalSettings.load(saved);
        barOnRight = Boolean.TRUE.equals(saved.get(BAR_ON_RIGHT));
        panelOnRight = Boolean.TRUE.equals(saved.get(PANEL_ON_RIGHT));
        windowButtonsShown = !Boolean.FALSE.equals(saved.get(WINDOW_BUTTONS));
        sideCollapsed = Boolean.TRUE.equals(saved.get(SIDE_COLLAPSED));
        if (saved.get(DEFAULT_DISPLAY) instanceof Map<?, ?> shown) {
            defaultDisplay = Track.Display.fromData(shown);
        }
        if (saved.get(CALENDAR_HIDDEN) instanceof List<?> hidden) {
            hidden.forEach(id -> hiddenCalendars.add(String.valueOf(id)));
        }
        if ("WEEK".equals(saved.get(CALENDAR_MODE)) || "DAY".equals(saved.get(CALENDAR_MODE))) {
            calendarView.setMode(CalendarView.Mode.valueOf(String.valueOf(saved.get(CALENDAR_MODE))));
        }
        graphView.setEditor(this);
        // What Java draws takes the colors of a new theme at once.
        io.github.luanfrombrazil.kvasir.ui.Themes.onChange(() -> {
            graphView.drawNow();
            refreshExplorerView();
            refreshHome();
            // The other views put some colors of the theme in by hand: they are made again with the new ones.
            if (editor != null) {
                showLevel(false);
            }
            if (cardEditor != null && cardEditor.card() != null) {
                cardEditor.refresh();
            }
            calendarView.refresh();
            library.readers.values().forEach(io.github.luanfrombrazil.kvasir.reader.ReaderView::appThemeChanged);
            library.followAppTheme();
        });
        kanbanView.setEditor(this);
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
                views.createCardInList();
            }

            @Override
            public void columnsChanged(List<String> columns) {
                views.changeView(LIST, view -> view.withOption("columns", List.copyOf(columns)));
            }

            @Override
            public void sortChanged(String column, boolean descending) {
                views.changeView(LIST, view -> view.withOption("sort", column).withOption("descending", column == null ? null : descending));
            }

            @Override
            public void cardMenu(String cardId, double screenX, double screenY) {
                contextMenus.listCard(cardId, listView, screenX, screenY);
            }
        });
        calendarView.setSource(calendar);
        calendarView.setOnRefused(text -> status.setText(text));
        calendarView.setOnModeChange(() -> {
            saveSettings();
            views.changeView(CALENDAR, view -> view.withOption("mode", calendarView.mode().name()));
        });
        overlay.setPickOnBounds(false);
        // The name field of a new card closes, and nothing is created, at any click outside it:
        // the canvas never takes the focus, so losing it is not enough.
        addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            if (!overlay.getChildren().isEmpty() && !(e.getTarget() instanceof javafx.scene.Node node && explorerPane.isInside(node, overlay))) {
                overlay.getChildren().clear();
            }
        });

        moduleBar = new io.github.luanfrombrazil.kvasir.shell.ModuleBar(appModules().stream().map(AppModule::bar).toList(), hiddenModules,
                new io.github.luanfrombrazil.kvasir.shell.ModuleBar.Host() {
                    @Override
                    public void open(io.github.luanfrombrazil.kvasir.shell.BarModule module) {
                        openModule(module);
                    }

                    @Override
                    public void expandPanel() {
                        explorerPane.setExplorerCollapsed(false);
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
        ai.onRunningChanged(() -> moduleBar.setPulse(AI, ai.running() ? io.github.luanfrombrazil.kvasir.ui.Palette.AI_LIVE : null));
        day = new DayBridge(vault, dayHost(), CalendarSettings.now());
        getChildren().add(day.board());
        homeView = new io.github.luanfrombrazil.kvasir.home.HomeView(home.homeActions());
        searchPanel = new io.github.luanfrombrazil.kvasir.search.SearchPanel(
                query -> SearchBridge.find(vault.tracks(), query, notes::readNote, aiCards), id -> {
                    home.runner.hide();
                    home.openCardInGraph(id);
                });
        searchPanel.getStyleClass().add("runner");
        searchPanel.setPrefSize(560, 420);
        home.runner.getContent().setAll(searchPanel);
        home.runner.setAutoHide(true);
        library.topBarNode = topBar();
        workspace.setTop(library.topBarNode);
        explorerPane.expandedExplorer = explorerPane.explorerPanel();
        sidePanel.getChildren().setAll(explorerPane.expandedExplorer);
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
        // is simply not offered. Real errors still go to the log (see fail).

        addEventFilter(KeyEvent.KEY_PRESSED, keys::onKey);
        explorerPane.rebuildExplorer();
        if (!vault.tracks().isEmpty()) {
            openTrack(vault.tracks().getFirst());
        } else {
            status.setText("Crie uma trilha para começar.");
        }
        // The app opens on the start page (Início B), in a tab of its own.
        openHome();
        library.scanLibrary();
        // What keeps running goes last, once every reading of the opening went well; if starting
        // it fails, what had started stops: a failed opening leaves nothing running behind.
        try {
            media.startVideos();
            ai.startIfOn();
            outside = new OutsideChanges(this, vault);
        } catch (IOException | RuntimeException e) {
            media.stopVideos();
            ai.stop();
            throw e;
        }
    }

    /** The Foco, the reminders and the inbox. */
    final DayBridge day;

    DayBridge day() {
        return day;
    }

    /** The update of the app, in Configurações › Geral; null where the app cannot update itself. */
    UpdateNotice updates;

    void useUpdates(UpdateNotice updates) {
        this.updates = updates;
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
                home.openCardNote(id);
            }

            @Override
            public void moveCard(String id, Track to) {
                explorerPane.moveCardToTrack(id, to);
            }

            @Override
            public void changed() {
                explorerPane.rebuildExplorer();
                if (editor != null && editor.track() == vault.inbox()) {
                    showLevel(false);
                }
                calendarView.refresh();
            }

            @Override
            public void failed(IOException error) {
                fail("Erro: " + error.getMessage(), error);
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
    void openTodayNote() {
        attempt(() -> {
            Card note = vault.diaryNote(CalendarSettings.today());
            explorerPane.rebuildExplorer();
            home.openCardNote(note.id());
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
        return home.openLevelOf(id).map(found -> editor != null && editor.level().contains(found.card())).orElse(false);
    }

    /** Back to the level above the inner graph that is open (Alt ←). */
    void levelUp() {
        if (editor == null || editor.parent() == null) {
            return;
        }
        Card above = locate(editor.parent().id()).map(Located::parent).orElse(null);
        notes.closeNoteEditor();
        closeCardEditor();
        editor.open(above);
        showLevel(true);
    }

    /** Mostrar no explorador: the explorer opens with the card's row selected. */
    void revealInExplorer(String id) {
        explorerPane.setExplorerCollapsed(false);
        TreeItem<Entry> row = findRow(explorer.getRoot(), id);
        if (row == null && editor != null) {
            boolean before = showInnerCards;
            showInnerCards = true;
            explorerPane.rebuildExplorer();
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
            explorerPane.rebuildExplorer();
        });
    }

    void showInFolder(Path file) {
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
        return explorerPane.showsConnections;
    }

    boolean showsLinks() {
        return explorerPane.showsLinks;
    }

    void setShowsConnections(boolean shown) {
        explorerPane.showsConnections = shown;
        graphView.setShowConnections(shown);
        views.keepDisplay(d -> d.withConnections(shown));
    }

    void setShowsLinks(boolean shown) {
        explorerPane.showsLinks = shown;
        graphView.setShowLinks(shown);
        views.keepDisplay(d -> d.withLinks(shown));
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
    static final String EXPLORER = "explorer";
    static final String SETTINGS = "settings";
    private static final String VAULT = "vault";
    static final String FOCUS = "focus";
    static final String AI = "ai";
    static final String SHELF = "shelf";
    static final String DECK = "deck";
    private static final String VERSIONS = "versions";
    static final String CALENDAR = "calendar";

    /** The modules of the bar, in their order on it; made once, when the bar is made. */
    private List<AppModule> appModules;

    private List<AppModule> appModules() {
        if (appModules == null) {
            var view = io.github.luanfrombrazil.kvasir.shell.BarModule.Kind.VIEW;
            var action = io.github.luanfrombrazil.kvasir.shell.BarModule.Kind.ACTION;
            appModules = List.of(
                    AppModule.view(bar(EXPLORER, "Explorador", "folder", shift(KeyCode.E), view), () -> explorerView, false,
                            this::refreshExplorerView),
                    AppModule.view(bar("graph", "Grafo", "graph", shift(KeyCode.G), view), () -> graphArea, true, () -> {
                    }),
                    AppModule.view(bar(KANBAN, "Kanban", "kanban", shift(KeyCode.K), view), () -> kanbanView, true, () -> {
                    }),
                    AppModule.view(bar(LIST, "Lista", "list", shift(KeyCode.I), view), () -> listView, true, () -> {
                    }),
                    AppModule.view(bar(CALENDAR, "Calendário", "calendar", shift(KeyCode.C), view), () -> calendarView, false,
                            views::refreshCalendar),
                    AppModule.view(bar(SHELF, "Estante", "shelf", shift(KeyCode.L), view), () -> library.shelfView, false,
                            library::scanLibrary),
                    AppModule.view(bar(DECK, "Flashcards", "deck", shift(KeyCode.B), view), deckController::area, true, () -> {
                    }),
                    AppModule.view(bar(VERSIONS, "Versões", "sync", null, view), this::versionsView, false,
                            () -> versionsView().refresh(true)),
                    AppModule.action(new io.github.luanfrombrazil.kvasir.shell.BarModule(FOCUS, "Foco", "tomato", null, action, true),
                            () -> moduleBar.withButton(FOCUS, button -> day.focus().open(button, barOnRight))),
                    AppModule.action(new io.github.luanfrombrazil.kvasir.shell.BarModule(AI, "IA", "bot", null, action, true),
                            () -> moduleBar.withButton(AI, button -> aiMenu().open(button, barOnRight))),
                    AppModule.action(new io.github.luanfrombrazil.kvasir.shell.BarModule(VAULT, "Acervo", "vault", null, action, true),
                            this::vaultMenu),
                    AppModule.action(new io.github.luanfrombrazil.kvasir.shell.BarModule(SETTINGS, "Configurações", "sliders", null, action, true),
                            this::openSettings));
        }
        return appModules;
    }

    private static io.github.luanfrombrazil.kvasir.shell.BarModule bar(String id, String name, String icon, KeyCombination shortcut,
                                                                       io.github.luanfrombrazil.kvasir.shell.BarModule.Kind kind) {
        return new io.github.luanfrombrazil.kvasir.shell.BarModule(id, name, icon, shortcut, kind, false);
    }

    /** Whether the module of this id is a view shown in the center. */
    private boolean isView(String id) {
        return AppModule.find(appModules(), id).filter(AppModule::isView).isPresent();
    }

    /** Whether the module of this id is a view of a track, where the card editor and the filter belong. */
    boolean isTrackView(String id) {
        return id != null && AppModule.find(appModules(), id).filter(AppModule::ofTrack).isPresent();
    }

    private static KeyCombination shift(KeyCode key) {
        return new KeyCodeCombination(key, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN);
    }

    void openModule(io.github.luanfrombrazil.kvasir.shell.BarModule module) {
        switch (module.kind()) {
            case VIEW -> {
                // The Estante, left for another module while a book was open, comes back to that book.
                if (SHELF.equals(module.id()) && lastReading != null && docs.contains(lastReading)
                        && activeDoc != lastReading) {
                    // Closing that book then shows the Estante, not the module before it.
                    openView = SHELF;
                    AppModule.find(appModules(), SHELF).ifPresent(shelf -> shelf.opened().run());
                    showDoc(lastReading);
                } else {
                    if (SHELF.equals(module.id())) {
                        lastReading = null;
                    }
                    showView(module.id());
                }
            }
            case PANEL -> togglePanel(module.id());
            case ACTION -> AppModule.find(appModules(), module.id()).ifPresent(found -> found.opened().run());
        }
    }

    /** Explorer and search swap the side panel; clicking the one already open collapses it (5.1). */
    private void togglePanel(String id) {
        javafx.scene.Node wanted = explorerPane.expandedExplorer;
        boolean showing = !sideCollapsed && sidePanel.getChildren().contains(wanted);
        if (showing) {
            explorerPane.setExplorerCollapsed(true);
            return;
        }
        sidePanel.getChildren().setAll(wanted);
        explorerPane.setExplorerCollapsed(false);
    }

    /** Shows a module in the center, in place of what was there. Modules do not open tabs. */
    void showView(String id) {
        if (filterPopup != null) {
            filterPopup.hide();
        }
        AppModule module = AppModule.find(appModules(), id).filter(AppModule::isView).orElse(null);
        if (module == null) {
            return;
        }
        notes.leaveNote();
        openView = id;
        activeDoc = null;
        module.opened().run();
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
                        home.openCardNote(card.id());
                    } else if (ref instanceof Track track) {
                        attempt(() -> openTrack(track));
                        showView("graph");
                    } else if (ref instanceof Path file) {
                        media.openOutside(file);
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
                    } else if (ref instanceof Path file) {
                        Menus.menu(List.of(Menus.main("Abrir com o programa padrão", null, () -> media.openOutside(file)),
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

    void refreshExplorerView() {
        Path library;
        try {
            library = vault.libraryFolder();
        } catch (IOException e) {
            library = null;
        }
        ExplorerBridge.Rows rows = ExplorerBridge.build(vault.root(), explorerPane.tracksAndInbox().stream()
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
                            tracks.importTrack();
                        }

                        @Override
                        public String openTrackId() {
                            return editor == null || editor.track() == vault.inbox() ? null : editor.track().id();
                        }

                        @Override
                        public void exportTrack(String trackId) {
                            vault.tracks().stream().filter(t -> t.id().equals(trackId)).findFirst()
                                    .ifPresent(tracks::exportTrack);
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
                        public void gitStarted() {
                            outside.hold();
                        }

                        @Override
                        public void gitDone() {
                            outside.release();
                        }

                        @Override
                        public void suggested(String trackId,
                                              List<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Suggestion> suggestions) {
                            attempt(() -> authorSuggestions().add(trackId, suggestions));
                            afterDownload(trackId);
                        }

                        @Override
                        public List<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Suggestion> suggestions(String trackId) {
                            return authorSuggestions().of(trackId);
                        }

                        @Override
                        public void answerSuggestion(String trackId, String key, boolean accept) {
                            MainView.this.answerSuggestion(trackId, key, accept);
                        }

                        @Override
                        public void showSides(String name, List<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Sides> sides,
                                              java.util.function.Consumer<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Side> chosen) {
                            new SideBySideDialog(window(), name, sides).showAndWait().ifPresent(chosen);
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

    AiBridge ai;
    /** Aceitar tudo and Recusar tudo over a graph with proposals (M-24). */
    final ProposalsToast proposalsToast = new ProposalsToast(graphArea, new ProposalsToast.Actions() {
        @Override
        public void accept(List<String> changeIds) {
            ai.accept(changeIds);
        }

        @Override
        public void refuse(List<String> changeIds) {
            ai.refuse(changeIds);
        }
    });

    private AiMenu aiMenu;

    /** The menu of the robot on the bar: the server, Conectar, the tracks and the proposals. */
    AiMenu aiMenu() {
        if (aiMenu == null) {
            Path home = Path.of(System.getProperty("user.home"));
            aiMenu = new AiMenu(new AiMenu.Host() {
                @Override
                public boolean running() {
                    return ai.running();
                }

                @Override
                public String state() {
                    return ai.state();
                }

                @Override
                public void turn(boolean on) {
                    ai.turn(on);
                }

                @Override
                public String connected() {
                    return ai.connected(home);
                }

                @Override
                public String connect() {
                    return ai.connect(home, true, true);
                }

                @Override
                public List<Track> tracks() {
                    return vault.tracks();
                }

                @Override
                public void setAiVisible(Track track, boolean visible) {
                    MainView.this.setAiVisible(track, visible);
                }

                @Override
                public List<io.github.luanfrombrazil.kvasir.mcp.Draft.Change> proposals() {
                    return ai.draft().changes();
                }
            });
        }
        return aiMenu;
    }

    /** Disponível para agentes, in the menu of a track (M-3). */
    void setAiVisible(Track track, boolean visible) {
        track.setAiVisible(visible);
        attempt(() -> vault.saveTrack(track));
    }

    /** For tests and the menus: the Flashcards module. */
    DeckController deckController() {
        return deckController;
    }

    private DeckController.Host deckHost() {
        return new DeckController.Host() {
            @Override
            public Vault vault() {
                return vault;
            }

            @Override
            public io.github.luanfrombrazil.kvasir.flashcard.FlashcardSettings settings() {
                return flashcardSettings;
            }

            @Override
            public void attempt(Action action) {
                MainView.this.attempt(action);
            }

            @Override
            public boolean confirm(String question, String yes) {
                return MainView.this.confirm(question, yes);
            }

            @Override
            public javafx.stage.Window window() {
                return MainView.this.window();
            }

            @Override
            public java.util.Optional<String> cardTitle(String cardId) {
                return locate(cardId).map(found -> found.card().title());
            }

            @Override
            public Track currentTrack() {
                return editor != null ? editor.track() : vault.tracks().isEmpty() ? null : vault.tracks().getFirst();
            }

            @Override
            public void showModule() {
                if (!DECK.equals(openView) || activeDoc != null) {
                    showView(DECK);
                }
            }

            @Override
            public void levelChanged() {
                if (editor != null) {
                    showLevel(false);
                }
            }

            @Override
            public List<io.github.luanfrombrazil.kvasir.deck.DeckPageView.Proposed> proposed(
                    io.github.luanfrombrazil.kvasir.deck.Deck deck) {
                return proposedFlashcards(deck);
            }

            @Override
            public void proposalAnswered(io.github.luanfrombrazil.kvasir.deck.DeckPageView.Proposed proposed,
                                         boolean accept) {
                if (accept) {
                    ai.acceptFlashcard(proposed.changeId(), proposed.index());
                } else {
                    ai.refuseFlashcard(proposed.changeId(), proposed.index());
                }
            }

            @Override
            public void deckMenu(List<String> deckIds, javafx.scene.Node owner, double screenX, double screenY) {
                contextMenus.deckMenu(deckIds, owner, screenX, screenY);
            }

            @Override
            public void flashcardMenu(List<String> flashcardIds, javafx.scene.Node owner, double screenX,
                                      double screenY) {
                contextMenus.flashcardMenu(flashcardIds, owner, screenX, screenY);
            }
        };
    }

    private AiBridge.Host aiHost() {
        return new AiBridge.Host() {
            @Override
            public List<io.github.luanfrombrazil.kvasir.deck.Deck> all() {
                return deckController.all();
            }

            @Override
            public void add(io.github.luanfrombrazil.kvasir.deck.Deck deck) throws IOException {
                deckController.add(deck);
            }

            @Override
            public void delete(io.github.luanfrombrazil.kvasir.deck.Deck deck) throws IOException {
                deckController.delete(deck);
            }

            @Override
            public void save(io.github.luanfrombrazil.kvasir.deck.Deck deck) throws IOException {
                deckController.save(deck);
            }

            @Override
            public Path libraryFolder() {
                return library.libraryFolder;
            }

            @Override
            public List<io.github.luanfrombrazil.kvasir.library.LibraryItem> libraryItems() {
                return library.libraryItems;
            }

            @Override
            public Map<String, Object> reading() {
                return library.reading;
            }

            @Override
            public LevelEditor editorFor(Track track) throws IOException {
                return MainView.this.editorFor(track);
            }

            @Override
            public boolean mayDelete(List<String> cardIds) {
                return notes.closeNoteOf(cardIds);
            }

            @Override
            public void tracksChanged(java.util.Set<String> trackIds, boolean changedDecks) {
                // The edits went through the editors, as the user's own: the screens only draw them again.
                if (editor != null && trackIds.contains(editor.track().id())) {
                    afterEdit();
                } else if (!trackIds.isEmpty() || changedDecks) {
                    explorerPane.rebuildExplorer();
                }
                if (DECK.equals(openView)) {
                    deckController.show();
                }
            }

            @Override
            public void mediaAdded(java.util.Set<String> cardIds, java.util.Set<String> videoTitles) {
                for (String id : cardIds) {
                    locate(id).ifPresent(found -> {
                        if (videoTitles.contains(id)) {
                            titleFromVideo.add(id);
                        }
                        if (found.card().property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class).isPresent()) {
                            media.fetchVideos(found.card());
                        }
                        if (found.card().property(io.github.luanfrombrazil.kvasir.property.RepositoryProperty.class).isPresent()) {
                            media.fetchRepository(found.card());
                        }
                    });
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
    java.util.Set<String> aiCards = java.util.Set.of();

    /** The AI proposed, or the user answered a proposal: the graph and the deck page draw them again. */
    private void proposalsChanged() {
        aiCards = io.github.luanfrombrazil.kvasir.mcp.AiOrigin.of(vault, io.github.luanfrombrazil.kvasir.mcp.AiOrigin.CARDS);
        if (explorerPane != null) {
            explorerPane.rebuildExplorer();
        }
        if (editor != null) {
            showLevel(false);
        } else {
            deckController.show();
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

    private AuthorSuggestions authorSuggestions;

    /** The suggestions of the authors of the tracks of other people (G-4), in .kvasir/author. */
    AuthorSuggestions authorSuggestions() {
        if (authorSuggestions == null) {
            authorSuggestions = new AuthorSuggestions(vault.root().resolve(".kvasir").resolve("author"));
        }
        return authorSuggestions;
    }

    /** The note of a card as a path inside its track's folder, or null. */
    private String notePathInTrack(Card card) {
        if (editor == null) {
            return null;
        }
        Path folder = vault.root().resolve(editor.track().folder());
        Path note = vault.notePath(card);
        return note != null && note.startsWith(folder) ? folder.relativize(note).toString().replace('\\', '/') : null;
    }

    /** ✓ or ✕ of a suggestion of the author: ✓ puts the author's files in the track and reads it again. */
    void answerSuggestion(String trackId, String key, boolean accept) {
        Track track = vault.tracks().stream().filter(t -> t.id().equals(trackId)).findFirst().orElse(null);
        if (track == null) {
            return;
        }
        attempt(() -> {
            if (accept) {
                authorSuggestions().accept(trackId, key, vault.root().resolve(track.folder()));
                afterDownload(trackId);
            } else {
                authorSuggestions().remove(trackId, key);
                if (editor != null && editor.track() == track) {
                    showLevel(false);
                }
            }
        });
    }

    /** The check or the X of proposals in the graph (M-16 to M-20). */
    @Override
    public void proposalsAnswered(List<String> changeIds, boolean accept) {
        List<String> authors = changeIds.stream().filter(id -> id.startsWith(io.github.luanfrombrazil.kvasir.graph.view.Proposal.AUTHOR)).toList();
        if (!authors.isEmpty() && editor != null) {
            String trackId = editor.track().id();
            authors.forEach(id -> answerSuggestion(trackId, id.substring(io.github.luanfrombrazil.kvasir.graph.view.Proposal.AUTHOR.length()), accept));
            changeIds = changeIds.stream().filter(id -> !authors.contains(id)).toList();
            if (changeIds.isEmpty()) {
                return;
            }
        }
        if (accept) {
            ai.accept(changeIds);
        } else {
            ai.refuse(changeIds);
        }
    }

    /** The tracks as the versions see them, with the note of each card inside the track's folder. */
    /**
     * Ao abrir o app (Configurações › Git): looks, away from the window, whether the authors of the
     * tracks of other people have news, and says so in a notice; nothing is downloaded.
     */
    void checkAuthorNews() {
        if (!io.github.luanfrombrazil.kvasir.versions.GitSettings.current().checkOnOpen()
                || !java.nio.file.Files.exists(vault.root().resolve(".git"))) {
            return;
        }
        List<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Line> lines = versionLines();
        var versions = new io.github.luanfrombrazil.kvasir.versions.VaultVersions(vault.root(),
                io.github.luanfrombrazil.kvasir.config.UserConfig::githubTokenOrEnvironment,
                io.github.luanfrombrazil.kvasir.note.NoteDocument::author);
        Thread.ofVirtual().start(() -> {
            if (!io.github.luanfrombrazil.kvasir.versions.Git.available()) {
                return;
            }
            Map<String, Integer> news = versions.authorNews(lines);
            if (news.isEmpty()) {
                return;
            }
            javafx.application.Platform.runLater(() -> day.appNotice("author-news", "Versões",
                    news.size() == 1 ? "Novidades do autor" : "Novidades dos autores",
                    String.join(", ", news.keySet()), "Ver", () -> showView(VERSIONS)));
        });
    }

    List<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Line> versionLines() {
        List<io.github.luanfrombrazil.kvasir.versions.VaultVersions.Line> lines = new ArrayList<>();
        for (Track track : vault.tracks()) {
            Path folder = vault.root().resolve(track.folder());
            Map<String, String> notes = new HashMap<>();
            java.util.ArrayDeque<Card> pending = new java.util.ArrayDeque<>(track.cards());
            while (!pending.isEmpty()) {
                Card card = pending.pop();
                pending.addAll(card.innerCards());
                Path note = vault.notePath(card);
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

    /** A track whose data another program changed (a git pull, a sync): read again, as after Baixar. */
    void reloadTrackFromDisk(String trackId) {
        Log.info("Trilha relida depois de mudar fora do app: " + trackId);
        afterDownload(trackId);
    }

    /** A track the vault did not have appeared on disk, or one left out can be read now: brought in. */
    void readNewTracksFromDisk() {
        Log.info("Trilhas novas lidas depois de mudar fora do app");
        afterDownload(null);
    }

    /** Notes or folders changed outside: the open level is drawn again, unless a note covers it. */
    void redrawAfterOutsideChange() {
        if (editor != null && noteEditor == null) {
            showLevel(false);
        }
    }

    /**
     * After Baixar, the files on disk are newer than the app's: the track is read again, and so are
     * the decks; a Baixar of the vault may bring whole tracks.
     */
    private void afterDownload(String trackId) {
        attempt(() -> {
            Track track = trackId == null ? null
                    : vault.tracks().stream().filter(t -> t.id().equals(trackId)).findFirst().orElse(null);
            Set<String> changed = Set.of();
            if (trackId == null) {
                vault.readNewTracks();
                warnUnreadable(vault.unreadable());
            } else if (track != null) {
                changed = vault.reloadTrack(track);
                LevelEditor kept = editors.get(track);
                if (kept != null) {
                    kept.readAgain(changed);
                }
                warnUnreadable(vault.unreadable(track));
            }
            // The decks first, so the level drawn again places them as they came.
            deckController.reload();
            // The track keeps its objects: only the note and the editor of a card that changed
            // close, and the level open and Ctrl Z stay.
            Card noteCard = activeDoc != null && activeDoc.note() ? activeDoc.card()
                    : cardEditor == null ? null : cardEditor.card();
            if (noteEditor != null && noteCard != null && changed.contains(noteCard.id())) {
                notes.closeNoteEditor();
            }
            if (cardEditor != null && changed.contains(cardEditor.card().id())) {
                closeCardEditor();
            } else if (cardEditor != null) {
                // Its card is as it was, but the states, the choices and the color of the track may not be.
                cardEditor.refresh();
            }
            if (editor != null && editor.track() == track) {
                if (editor.parent() != null && locate(editor.parent().id()).isEmpty()) {
                    editor.open(null);
                }
                showLevel(false);
            }
            renewDocs();
            explorerPane.rebuildExplorer();
            refreshHomeIfShown();
        });
    }

    /** The vault with no track: Nova trilha and Importar trilha, in the middle of the space. */
    javafx.scene.Node emptyState() {
        Button add = new Button("Nova trilha", io.github.luanfrombrazil.kvasir.ui.Icons.icon("plus", 16));
        add.getStyleClass().add("empty-state-button");
        add.setOnAction(e -> tracks.createTrack());
        Button bring = new Button("Importar trilha", io.github.luanfrombrazil.kvasir.ui.Icons.icon("git-branch", 16));
        bring.getStyleClass().add("empty-state-button");
        bring.setOnAction(e -> tracks.importTrack());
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

    javafx.scene.Node viewArea() {
        if (openView == null) {
            return homeView;
        }
        // With no track, the views of a track and an empty Explorador show only the way to make one.
        if (editor == null && isTrackView(openView)
                || EXPLORER.equals(openView) && vault.tracks().isEmpty()) {
            return emptyState();
        }
        return AppModule.find(appModules(), openView).filter(AppModule::isView).map(m -> m.view().get()).orElse(graphArea);
    }

    /** Puts a view or a document in the center and brings the bar on top in line with it. */
    void showCenter(javafx.scene.Node node) {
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
        if (library.readerFullScreen && node != library.fullScreenReader) {
            library.exitReaderFullScreen();
        }
        workspace.setCenter(node);
        // The window takes the theme of the page of the reader shown.
        library.showPage(node instanceof io.github.luanfrombrazil.kvasir.reader.ReaderView reader ? reader : null, true);
        // The card editor belongs to the views of the track; the start page and the calendar stand alone.
        if (node == graphArea || node == kanbanView || node == listView) {
            if (workspace.getRight() == null) {
                workspace.setRight(cardEditor);
            }
        } else if (node != noteArea) {
            workspace.setRight(null);
        }
        boolean onTrack = views.shownModule() != null && editor != null;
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
        boolean withViews = views.filteredModule() != null && editor != null;
        viewTools.setVisible(withViews);
        viewTools.setManaged(withViews);
        if (withViews) {
            views.refreshViewTools();
        }
        if (!withViews && filterPopup != null) {
            filterPopup.hide();
        }
        refreshBarMark();
        documentTabs.setTabs(docs.stream().map(this::tab).toList(), activeDoc == null ? null : activeDoc.key());
    }

    /** The blue mark: the module in the center; none on the start page and documents (D-113). */
    void refreshBarMark() {
        moduleBar.setActive(activeDoc == null ? openView : null);
    }

    private io.github.luanfrombrazil.kvasir.shell.DocumentTabs.Tab tab(Doc doc) {
        if (doc.reading()) {
            return new io.github.luanfrombrazil.kvasir.shell.DocumentTabs.Tab(doc.key(),
                    library.libraryItem(doc.book()).map(i -> i.title()).orElse(doc.book()), "book");
        }
        return doc.home() ? new io.github.luanfrombrazil.kvasir.shell.DocumentTabs.Tab(doc.key(), "Nova aba", null)
                : new io.github.luanfrombrazil.kvasir.shell.DocumentTabs.Tab(doc.key(), doc.card().title(), "document");
    }

    /** The start page whose tab goes away once one of its options opens something. */
    private Doc replacingHome;

    /** Runs an option of the start page: what it opens replaces the tab "Nova aba". */
    void fromHome(Runnable action) {
        replacingHome = activeDoc != null && activeDoc.home() ? activeDoc : null;
        action.run();
    }

    /** The + of the tabs: the start page in a tab; there is never more than one of those. */
    void openHome() {
        replacingHome = null;
        Doc home = docs.stream().filter(Doc::home).findFirst().orElseGet(() -> {
            Doc doc = new Doc(Doc.HOME, null, null);
            docs.add(doc);
            return doc;
        });
        showDoc(home);
    }

    void showDoc(Doc doc) {
        if (doc.home()) {
            notes.leaveNote();
            activeDoc = doc;
            showCenter(homeView);
            return;
        }
        if (doc.reading()) {
            lastReading = doc;
            library.showReader(doc);
            return;
        }
        if (noteEditor == null || cardEditor == null || cardEditor.card() != doc.card()) {
            notes.openNoteOf(doc.card());
        } else {
            activeDoc = doc;
            showCenter(noteArea);
        }
    }

    /** The tabs closed, the last on top, for Reabrir aba fechada. */
    final java.util.Deque<Doc> closedDocs = new java.util.ArrayDeque<>();

    /** Ctrl Shift T: the last tab closed opens again, if its card or book is still there. */
    void reopenDoc() {
        while (!closedDocs.isEmpty()) {
            Doc doc = closedDocs.pop();
            if (doc.reading() && library.libraryItem(doc.book()).isPresent()) {
                library.openBook(doc.book());
                return;
            }
            if (doc.note() && locate(doc.card().id()).isPresent()) {
                locate(doc.card().id()).ifPresent(where -> run(() -> {
                    if (editor == null || editor.track() != where.track()) {
                        openTrack(where.track());
                    }
                }));
                notes.openNoteEditor(doc.card());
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

    List<javafx.scene.control.MenuItem> tabItems(String key) {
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
        Path file = null;
        if (doc.note()) {
            String id = doc.card().id();
            file = vault.notePath(doc.card());
            items.add(Menus.line());
            items.add(Menus.item("Mostrar no grafo", () -> {
                showView("graph");
                home.openCardInGraph(id);
            }));
            items.add(Menus.item("Mostrar no explorador", () -> revealInExplorer(id)));
        } else if (doc.reading()) {
            file = library.libraryItem(doc.book()).map(io.github.luanfrombrazil.kvasir.library.LibraryItem::file).orElse(null);
            items.add(Menus.line());
            items.add(Menus.item("Mostrar na estante", () -> {
                // The Estante itself, and the next click on it stays there.
                lastReading = null;
                showView(SHELF);
            }));
        }
        if (file != null) {
            Path path = file;
            items.add(Menus.item("Copiar caminho", Shortcuts.COPY_PATH, () -> copyText(path.toString())));
            items.add(Menus.item(MainView.SHOW_IN_FOLDER, Shortcuts.SHOW_IN_FOLDER, () -> showInFolder(path)));
        }
        return items;
    }

    /** The × of a tab: the document closes; the next tab, or the module that was open, takes its place. */
    void closeDoc(Doc doc) {
        int index = docs.indexOf(doc);
        docs.remove(doc);
        if (!doc.home()) {
            closedDocs.push(doc);
        }
        if (doc.reading()) {
            var reader = library.readers.remove(doc.book());
            if (reader != null) {
                reader.close();
            }
        }
        if (doc != activeDoc) {
            showCenter(workspace.getCenter());
            return;
        }
        if (doc.note()) {
            notes.leaveNote();
            closeCardEditor();
        }
        activeDoc = null;
        if (!docs.isEmpty() && openView == null) {
            showDoc(docs.get(Math.max(0, index - 1)));
        } else {
            showCenter(viewArea());
        }
    }

    /** The Início on screen shows the cards as they are now: a card renamed there shows its new name. */
    void refreshHomeIfShown() {
        if (workspace.getCenter() == homeView) {
            refreshHome();
        }
    }

    void refreshHome() {
        java.util.function.Function<Card, java.time.Instant> changed = vault::lastChanged;
        homeView.show(HomeBridge.recent(vault.tracks(), changed, java.time.Instant.now()),
                HomeBridge.upcoming(vault.tracks(), CalendarSettings.now()),
                ShelfBridge.continueReading(library.shelfBooks(), library.reading, 3));
    }

    /** A Estante e o leitor (D-85, D-96): a Biblioteca, as capas, a leitura e as abas do leitor. */
    final LibraryController library = new LibraryController(this);

    /** A página inicial, Ir para arquivo, Buscar livro e Comandos: o que se abre de qualquer lugar para achar um card, um livro ou uma ação. */
    final HomeController home = new HomeController(this);

    final BibliographyBridge bibliography;
    final Composer composer;

    void openSettings() {
        openSettings(SettingsWindow.GENERAL, null);
    }

    /** Configurações in its own window, at that category, for that track when it has one. */
    void openSettings(String category, Track track) {
        settingsPages.open(category, track);
    }

    /** For tests: the settings window, once it was opened. */
    SettingsWindow settingsWindow() {
        return settingsPages.window();
    }

    /** The vault icon: where the vault is, and a way to open its folder. */
    private void vaultMenu() {
        javafx.scene.control.MenuItem open = new javafx.scene.control.MenuItem("Abrir a pasta do acervo");
        open.setOnAction(e -> media.openOutside(vault.root()));
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu(
                ViewsController.heading(vault.root().getFileName() + "  ·  " + vault.tracks().size() + " trilhas"), open);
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
    void arrangeSides() {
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
        return moduleBar.shownIds().stream().filter(this::isView).toList();
    }

    /** Hides a module from the bar or shows it again, as its box in the right click menu does. */
    void setViewHidden(String view, boolean hidden) {
        moduleBar.setHidden(view, hidden);
    }

    @Override
    public void moveCard(String cardId, String columnId) {
        views.moveCard(cardId, columnId);
    }

    @Override
    public void createCardIn(String columnId) {
        views.createCardIn(columnId);
    }

    /** As ferramentas das visões dos módulos: disposição e fundo do grafo, agrupamento do kanban, colunas da lista, visões salvas, filtro e o olho. */
    final ViewsController views = new ViewsController(this);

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
                deckController.save(deck);
            }
            showLevel(true);
        });
        showView("graph");
        graphView.focusCard(TrackGraphBridge.DECK_NODE + deckId);
    }

    private HBox topBar() {

        views.floatingEye();

        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        // The graph's options live in the floating eye on the space itself, not on this bar.
        graphTools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        kanbanTools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        path.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        views.kanbanTools();
        pathDivider.getStyleClass().add("bar-divider");
        HBox.setMargin(pathDivider, new Insets(0, 4, 0, 4));
        // Only open documents get tabs (D-84); the module in the center shows its track and tools.
        // No ··· here: the settings are on the module bar, and the track's parameters on its right click in the explorer.
        views.listTools();
        views.viewTools();
        HBox bar = new HBox(6, path, pathDivider, documentTabs, space, viewTools, graphTools, kanbanTools, listTools,
                windowButtons);
        bar.setFillHeight(false);
        documentTabs.setMinHeight(TITLE_BAR);
        documentTabs.setPrefHeight(TITLE_BAR);
        bar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        showWindowButtons();
        bar.setMinHeight(TITLE_BAR);
        bar.setPrefHeight(TITLE_BAR);
        bar.getStyleClass().add("track-bar");
        io.github.luanfrombrazil.kvasir.ui.WindowFrame.makeDraggable(bar);
        return bar;
    }

    /** Shows or hides the window buttons of the top bar, as Aparência › Botões da janela asks. */
    void showWindowButtons() {
        windowButtons.setVisible(windowButtonsShown);
        windowButtons.setManaged(windowButtonsShown);
        // The window buttons touch the right edge, as in Windows: no padding on that side while they show.
        if (windowButtons.getParent() instanceof HBox bar) {
            bar.setPadding(new Insets(0, windowButtonsShown ? 0 : 8, 0, 8));
        }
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

    /** As trilhas: Nova trilha, Apagar trilha com o nome digitado, Exportar trilha e Importar trilha de um .zip ou de um repositório. */
    final TrackController tracks = new TrackController(this);

    /** The window the dialogs stand over, or null before the view is shown. */
    javafx.stage.Window window() {
        return getScene() == null ? null : getScene().getWindow();
    }

    /** A simple yes or no before deleting something that cannot come back with Ctrl Z. */
    private boolean confirm(String question, String yes) {
        var dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(window(), question);
        dialog.cancel();
        dialog.button("yes", yes, io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.DANGER);
        return dialog.showAndWait().isPresent();
    }

    void editPreamble() {
        if (editor != null) {
            editPreamble(editor.track());
        }
    }

    /** Parâmetros › Preâmbulo, from the right click on a track in the explorer: Configurações › Trilha. */
    void editPreamble(Track track) {
        openSettings(SettingsWindow.NOTE, track);
    }
    /** O explorador (D-113): a árvore das trilhas e dos cards, a busca, arrastar entre trilhas e recolher. */
    final ExplorerController explorerPane = new ExplorerController(this);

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
                            explorerPane.rebuildExplorer();
                        });
                if (link) {
                    explorerRename.setPromptText(linkPrompt);
                }
                explorerPane.rebuildExplorer();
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
    final java.util.Set<String> titleFromVideo = new java.util.HashSet<>();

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
                editor.add(card, PropertyKind.VIDEOS, p -> p.add(link));
                titleFromVideo.add(card.id());
                afterEdit();
                media.fetchVideos(card);
            } else if (project && io.github.luanfrombrazil.kvasir.project.GitHub.isRepository(link)) {
                // The Projeto takes the name of its repository at once, from the link (D-109).
                editor.put(card, PropertyKind.REPOSITORY, new io.github.luanfrombrazil.kvasir.property.RepositoryProperty(new io.github.luanfrombrazil.kvasir.property.RepositoryProperty.Repository(io.github.luanfrombrazil.kvasir.project.GitHub.canonical(link.strip()))));
                io.github.luanfrombrazil.kvasir.project.GitHub.repository(link)
                        .ifPresent(named -> attempt(() -> editor.setTitle(card, named[1])));
                afterEdit();
                media.fetchRepository(card);
            } else {
                // The card was the last edit: undoing it takes it away, with its note.
                editor.undo();
                afterEdit();
            }
        });
    }

    /** The card whose name is being typed in its row of the explorer, and the field; null when none. */
    String renamingInExplorer;
    TextField explorerRename;

    /**
     * A card picked in the explorer is shown where it lives: if the center holds a document or
     * the start page, the graph (or the board, when the graph is off the bar) comes back.
     */
    private void ensureTrackView() {
        if (views.shownModule() != null) {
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

    void openTrack(Track track) throws IOException {
        notes.closeNoteEditor();
        closeCardEditor();
        views.applyDisplay(track);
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

    void reveal(Entry entry) {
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
            if (ExplorerController.proposed(entry)) {
                // A proposed card is a ghost in the graph of its parent: shown there, if that is a real card.
                var change = ai.draft().find(entry.card().id().substring(io.github.luanfrombrazil.kvasir.mcp.Draft.REFERENCE.length()));
                String parentId = change == null ? null : change.text("parent");
                if (parentId != null && parentId.startsWith(io.github.luanfrombrazil.kvasir.mcp.Draft.REFERENCE)) {
                    return;
                }
                Card parent = parentId == null ? null : locate(parentId).map(Located::card).orElse(null);
                if (editor.parent() != parent) {
                    editor.open(parent);
                    showLevel(true);
                }
                graphView.focusCard(entry.card().id());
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
        TrackGraphBridge.View built = TrackGraphBridge.build(editor.track(), editor.level(), notes::readNote, placedFiles(),
                placedDecks(), media.graphContext);
        Proposals.Overlay proposals = Proposals.overlay(built, editor.track(), editor.parent(), editor.level(),
                ai == null ? null : ai.draft(), media.graphContext);
        proposals = AuthorSuggestions.overlay(proposals, editor.track(), editor.level(),
                authorSuggestions().of(editor.track().id()), this::notePathInTrack, media.graphContext);
        TrackGraphBridge.View data = proposals.view();
        graphView.setProposals(proposals.marks(), proposals.edges(), proposals.beside());
        if (ai != null) {
            java.util.Set<String> here = new java.util.LinkedHashSet<>(proposals.edges().values());
            proposals.marks().values().stream().filter(mark -> !mark.author()).forEach(mark -> here.add(mark.changeId()));
            proposalsToast.show(here, editor.track(), ai.draft());
        }
        if (fresh) {
            composer.stop();
            graphView.show(data.graph(), data.cards(), fileNotes());
        } else {
            graphView.refresh(data.graph(), data.cards(), fileNotes());
        }
        graphView.setGhosts(suggestions.ghosts());
        graphView.setNoteGhosts(suggestions.noteGhosts());
        views.fadeFiltered();
        views.fillKanbanTools();
        views.showBoard();
        views.showList();
        deckController.show();
        if (viewTools.isVisible()) {
            views.refreshViewTools();
        }
        if ("calendar".equals(openView)) {
            calendarView.refresh();
        }
        rebuildPath();
        media.scheduleRelated();
        // Later, and only if needed: this may run while the explorer is changing its selection.
        javafx.application.Platform.runLater(this::rebuildExplorerIfLevelChanged);
    }

    /** The explorer only changes with the level when inner notes are hidden. */
    private void rebuildExplorerIfLevelChanged() {
        Card shown = editor == null ? null : editor.parent();
        if (shown != explorerLevel) {
            explorerPane.rebuildExplorer();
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
        // A ghost, of the AI or of the author of the track, is not a card yet: nothing links to it.
        if (ghost(sourceId) || ghost(targetId)) {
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

    /** Files left out by the last reading: said once, the log has why. */
    void warnUnreadable(List<String> files) {
        if (!files.isEmpty()) {
            fail("Arquivos com erro ficaram de fora (veja o log): " + String.join(", ", files), null);
        }
    }

    private static boolean ghost(String id) {
        return id.startsWith(Draft.REFERENCE) || id.startsWith(Proposal.AUTHOR);
    }

    Card cardIn(String id) {
        return editor.level().stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
    }

    /** The decks of a track, by name, for Adicionar › Baralho. */
    List<io.github.luanfrombrazil.kvasir.deck.Deck> decksOf(Track track) {
        return deckController.all().stream().filter(d -> track.id().equals(d.track())).toList();
    }

    /** The decks put in the open graph, with their counts of today. */
    private List<TrackGraphBridge.PlacedDeck> placedDecks() {
        String parent = editor.parent() == null ? null : editor.parent().id();
        java.time.Instant now = java.time.Instant.now();
        LocalDate today = now.atZone(CalendarSettings.appZone()).toLocalDate();
        List<TrackGraphBridge.PlacedDeck> placed = new ArrayList<>();
        for (var deck : decksOf(editor.track())) {
            var where = deck.placementIn(parent);
            if (where == null) {
                continue;
            }
            var counts = deck.today(now, today, flashcardSettings.newPerDay(), flashcardSettings.reviewsPerDay());
            javafx.scene.paint.Color color = deck.color() == null ? Palette.ACCENT : javafx.scene.paint.Color.web(deck.color());
            placed.add(new TrackGraphBridge.PlacedDeck(TrackGraphBridge.DECK_NODE + deck.id(), deck.name(), color,
                    counts.fresh(), counts.learning(), counts.review(), deck.flashcards().size(),
                    new double[]{where.x(), where.y()}, List.copyOf(deck.cards())));
        }
        return placed;
    }

    private io.github.luanfrombrazil.kvasir.deck.Deck deck(String deckId) {
        return deckController.deck(deckId);
    }

    /** Adicionar › Baralho: the deck goes where the right click was, in this graph only. */
    void placeDeck(String deckId, double worldX, double worldY) {
        var deck = deck(deckId);
        if (deck == null || editor == null) {
            return;
        }
        deck.place(editor.parent() == null ? null : editor.parent().id(), worldX, worldY);
        attempt(() -> deckController.save(deck));
        showLevel(false);
    }

    /** Tirar do grafo: the node goes, the deck and its links stay. */
    void unplaceDeck(String deckId) {
        var deck = deck(deckId);
        if (deck == null || editor == null) {
            return;
        }
        deck.unplace(editor.parent() == null ? null : editor.parent().id());
        attempt(() -> deckController.save(deck));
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
        attempt(() -> deckController.save(deck));
        showLevel(false);
        deckController.show();
    }

    private List<TrackGraphBridge.PlacedFile> placedFiles() {
        return vault.placedFiles(editor.track(), editor.parent()).stream()
                .map(f -> {
                    Path file = vault.location(f);
                    boolean exists = java.nio.file.Files.exists(file);
                    return new TrackGraphBridge.PlacedFile(f.id(), f.name(), f.point(), exists,
                            exists ? thumbnail(file) : null);
                })
                .toList();
    }

    /** Thumbnails of the files in the graph, made once in the background; the graph redraws when one is ready. */
    private final Map<Path, javafx.scene.image.Image> thumbnails = new HashMap<>();
    private final java.util.Set<Path> thumbnailsAsked = new java.util.HashSet<>();
    private final java.util.concurrent.ExecutorService thumbnailMaker = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "thumbnails");
        thread.setDaemon(true);
        return thread;
    });

    private javafx.scene.image.Image thumbnail(Path file) {
        javafx.scene.image.Image ready = thumbnails.get(file);
        if (ready != null || !thumbnailsAsked.add(file)) {
            return ready;
        }
        Path cache = vault.cacheFolder("covers");
        thumbnailMaker.submit(() -> {
            Path picture = io.github.luanfrombrazil.kvasir.library.Covers.thumbnail(file, cache);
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
            String text = notes.readNote(card);
            if (text == null || text.isBlank()) {
                workspace.setRight(null);
                return;
            }
            var html = new io.github.luanfrombrazil.kvasir.note.MarkdownPaper(vault.cacheFolder("katex"),
                    vault.notePath(card).toAbsolutePath().getParent());
            html.show(card.title(), text);
            html.setOnNote(notes::openNoteNamed);
            html.setOnOpen(this::openLink);
            html.setOnLine(line -> {
                notes.openNoteEditor(card);
                if (noteEditor != null) {
                    NoteEditorPane opened = noteEditor;
                    javafx.application.Platform.runLater(() -> opened.showLine(line + 1));
                }
            });
            workspace.setRight(NotePaper.markdown(html, () -> notes.openNoteEditor(card), () -> workspace.setRight(null)));
            return;
        }
        if (card == null || !Files.exists(vault.pdfPath(card))) {
            workspace.setRight(null);
            return;
        }
        NotePaper paper = new NotePaper(vault.pdfPath(card), () -> notes.openNoteEditor(card), () -> workspace.setRight(null));
        paper.setOnPoint((page, x, y) -> {
            notes.openNoteEditor(card);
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
                    editorFor(where.track()).change(where.card(), PropertyKind.TASKS, p -> p.setDone(index, !tasks.tasks().get(index).done()));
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

    /** A video or a book of the card was opened from the graph: a card without tasks is started. */
    @Override
    public void cardUsed(String cardId) {
        locate(cardId).ifPresent(where -> cardUsed(where.track(), where.card()));
    }

    /** Its video, its book or its note was used: a card without tasks follows them (StateRules.sourcesChanged). */
    void cardUsed(Track track, Card card) {
        attempt(() -> {
            if (editorFor(track).followSources(card, true, this::bookRead)) {
                afterEdit();
            }
        });
    }

    /** A book of the Biblioteca was read to the end: the cards without tasks that have it may be done. */
    void bookFinished(String key) {
        attempt(() -> {
            boolean changed = false;
            for (Track track : explorerPane.tracksAndInbox()) {
                for (Card card : CardTree.all(track.cards())) {
                    boolean cites = card.property(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class)
                            .map(b -> b.works().stream().anyMatch(w -> w.key().equals(key))).orElse(false);
                    if (cites) {
                        changed |= editorFor(track).followSources(card, false, this::bookRead);
                    }
                }
            }
            if (changed) {
                afterEdit();
            }
        });
    }

    /** For a key of the bibliography: whether the book is read to the end, or null when it is not in the Biblioteca. */
    Boolean bookRead(String key) {
        return library.libraryItem(key).isPresent() ? library.isRead(key) : null;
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
        notes.openNoteEditor(card);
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
            notes.closeNoteEditor();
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

    /** The card with this id as the vault has it now: after a track is read again, the objects are new. */
    Card current(Card card) {
        return card == null ? null : locate(card.id()).map(Located::card).orElse(card);
    }

    /** The tabs, the last book and the closed tabs point to the cards of the tracks as they are now. */
    private void renewDocs() {
        for (int i = 0; i < docs.size(); i++) {
            Doc doc = docs.get(i);
            Card now = current(doc.card());
            if (now != doc.card()) {
                Doc renewed = new Doc(doc.key(), now, doc.book());
                docs.set(i, renewed);
                if (activeDoc == doc) {
                    activeDoc = renewed;
                }
                if (lastReading == doc) {
                    lastReading = renewed;
                }
            }
        }
        List<Doc> closed = new ArrayList<>(closedDocs);
        closedDocs.clear();
        for (Doc doc : closed) {
            closedDocs.addLast(new Doc(doc.key(), current(doc.card()), doc.book()));
        }
    }

    java.util.Optional<Located> locate(String cardId) {
        for (Track track : explorerPane.tracksAndInbox()) {
            java.util.Optional<CardTree.Found> found = CardTree.find(track.cards(), cardId);
            if (found.isPresent()) {
                return java.util.Optional.of(new Located(track, found.get().card(), found.get().parent()));
            }
        }
        return java.util.Optional.empty();
    }

    LevelEditor editorFor(Track track) throws IOException {
        LevelEditor found = editors.get(track);
        if (found == null) {
            found = new LevelEditor(vault, track);
            editors.put(track, found);
        }
        return found;
    }

    /** O Calendário (5.10): as datas dos cards e os lembretes no mês e na semana, e o que se faz arrastando e clicando neles. */
    final CalendarController calendar = new CalendarController(this);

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
                deckController.startStudy(List.of(deckId));
            } else {
                deckController.openDeck(deckId);
            }
            return;
        }
        if (vault.elements().containsKey(id)) {
            Path file = vault.location(vault.elements().get(id));
            if (CardActions.of(CardActions.Target.FILE) == CardActions.Action.OPEN_OUTSIDE
                    && java.nio.file.Files.exists(file)) {
                media.openOutside(file);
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
            notes.openNoteEditor(cardEditor.card());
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
        if (cardIn(id) == null && home.openLevelOf(id).isEmpty()) {
            return;
        }
        editor.level().stream().filter(c -> c.id().equals(id)).findFirst().ifPresent(card -> {
            cardEditor = new CardEditorPane(editor, card, new CardEditorPane.Host() {
                @Override
                public List<Track> moveTargets() {
                    return vault.inbox().cards().contains(card) ? vault.tracks() : List.of();
                }

                @Override
                public void moveTo(Track track) {
                    explorerPane.moveCardToTrack(card.id(), track);
                }

                @Override
                public void edited() {
                    afterEdit();
                }

                @Override
                public void showError(IOException error) {
                    fail("Erro: " + error.getMessage(), error);
                }

                @Override
                public void close() {
                    closeCardEditor();
                }

                @Override
                public void openNote(Card card) {
                    notes.openNoteEditor(card);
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
                public Path videoThumbnail(String file) {
                    return media.videoFetcher.thumbnails().resolve(file);
                }

                @Override
                public void fetchVideos(Card card) {
                    media.fetchVideos(card);
                }

                @Override
                public void fetchRepository(Card card) {
                    media.fetchRepository(card);
                }

                @Override
                public List<io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work> libraryWorks() {
                    return notes.libraryWorks();
                }

                @Override
                public boolean workFound(String key) {
                    return notes.workFound(key);
                }

                @Override
                public void searchLibrary(Card card, String text) {
                    home.searchLibrary(card, text);
                }

                @Override
                public void openWork(String key) {
                    notes.openWork(key);
                }

                @Override
                public void cardUsed(Card card) {
                    locate(card.id()).ifPresent(where -> MainView.this.cardUsed(where.track(), where.card()));
                }

                @Override
                public java.util.function.Function<String, Boolean> bookRead() {
                    return MainView.this::bookRead;
                }

                @Override
                public void delete(Card card) {
                    if (!confirmInnerGraphs(List.of(card))) {
                        return;
                    }
                    attempt(() -> {
                        if (!notes.closeNoteOf(List.of(card.id()))) {
                            return;
                        }
                        editor.deleteCard(card.id());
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

    /** Stops watching the folder. */
    void close() throws IOException {
        ai.stop();
        media.stopVideos();
        outside.close();
        day.close();
        notes.closeNoteEditor();
        composer.close();
        library.readers.values().forEach(io.github.luanfrombrazil.kvasir.reader.ReaderView::close);
        if (library.readingPause.getStatus() == javafx.animation.Animation.Status.RUNNING) {
            library.readingPause.stop();
            library.saveReading();
        }
    }

    /** O editor de notas (D-84): a nota em sua aba, as citações, os links entre notas e o que muda no disco por fora. */
    final NoteController notes = new NoteController(this);

    /** Os fantasmas das notas (D-57): os títulos que ainda não são cards, aceitos com um clique ou recusados com o X, e a pausa depois de vários X. */
    final SuggestionController suggestions = new SuggestionController(this);

    @Override
    public void ghostClicked(String cardId, String title, double screenX, double screenY) {
        suggestions.ghostClicked(cardId, title, screenX, screenY);
    }

    @Override
    public void ghostDismissed(String cardId, String title) {
        suggestions.ghostDismissed(cardId, title);
    }

    @Override
    public void noteGhostClicked(String cardId, String noteId, String title, double screenX, double screenY) {
        suggestions.noteGhostClicked(cardId, noteId, title, screenX, screenY);
    }

    @Override
    public void noteGhostDismissed(String cardId, String noteId) {
        suggestions.noteGhostDismissed(cardId, noteId);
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
        Path file = vault.location(element);
        if (!java.nio.file.Files.exists(file)) {
            status.setText("Arquivo não encontrado: " + file);
            return;
        }
        if (file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")
                && cardEditor == null && noteEditor == null) {
            // A PDF opens in the same paper as a note, beside the graph.
            workspace.setRight(NotePaper.file(file, () -> media.openOutside(file), () -> {
                workspace.setRight(null);
                library.openInReader(file);
            }, () -> workspace.setRight(null)));
            return;
        }
        media.openOutside(file);
    }
    @Override
    public void openLink(String url) {
        media.openLink(url);
    }

    /** Os vídeos e os repositórios (5.3, 5.4): o que falta num link colado é buscado longe da janela e guardado no card; e os links que abrem fora. */
    final MediaController media = new MediaController(this);

    @Override
    public void filesDropped(String cardId, List<Path> files, double worldX, double worldY) {
        Card card = cardId == null ? null
                : editor.level().stream().filter(c -> c.id().equals(cardId)).findFirst().orElse(null);
        FileDrop choice = fileDrop == FileDrop.ASK ? askFileDrop() : fileDrop;
        if (choice == null) {
            return;
        }
        attempt(() -> {
            List<Path> contents = filesInside(files);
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
    private static List<Path> filesInside(List<Path> dropped) throws IOException {
        List<Path> files = new ArrayList<>();
        for (Path path : dropped) {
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

    void closeCardEditor() {
        cardEditor = null;
        noteArea.setLeft(null);
        workspace.setRight(null);
    }

    /** A note of the reader became a Nota of that trilha: the explorer and, if it is open, the graph show it. */
    void bookNoteAdded(io.github.luanfrombrazil.kvasir.track.Track track) {
        explorerPane.rebuildExplorer();
        if (editor != null && editor.track() == track) {
            showLevel(false);
        }
    }

    void afterEdit() {
        status.setText("");
        notes.closeIfCardGone();
        showLevel(false);
        explorerPane.rebuildExplorer();
        refreshHomeIfShown();
        if (cardEditor != null) {
            if (editor.level().contains(cardEditor.card())) {
                cardEditor.refresh();
            } else {
                closeCardEditor();
            }
        }
    }

    /** As teclas do app: os atalhos que valem em qualquer lugar, os dos menus sobre os cards selecionados e o Esc, Delete e Ctrl Z. */
    final KeyController keys = new KeyController(this);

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
            if (!notes.closeNoteOf(ids)) {
                return;
            }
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
            notes.closeNoteEditor();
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

    boolean syncingSelection;

    /** The card selected in the view that is showing. */
    private String selectedCard() {
        return "kanban".equals(openView) ? kanbanView.selectedCard()
                : LIST.equals(openView) ? listView.selectedCard() : graphView.selectedCard();
    }

    void onLayoutSetting(Layout layout) {
        if (graphView.currentLayout() == layout) {
            graphView.recomputeFollowingCenter();
        }
        saveSettings();
    }

    void onViewSetting() {
        graphView.markDirty();
        saveSettings();
    }

    void saveSettings() {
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
            settings.put(WINDOW_BUTTONS, windowButtonsShown);
            settings.put(SIDE_COLLAPSED, sideCollapsed);
            settings.put(DEFAULT_DISPLAY, defaultDisplay.toData());
            settings.put(library.READER_SETTINGS, library.readerSettings.toData());
            settings.put(library.ARTICLE_STYLE, library.articleStyle.name());
            GlobalSettings.save(settings);
            if (library.externalLibrary != null) {
                settings.put(Vault.EXTERNAL_LIBRARY, library.externalLibrary.toString());
            }
            vault.saveSettings(settings);
        });
    }

    interface Action {
        void run() throws IOException;
    }

    /** Disk problems are shown in the status bar; the app keeps running. */
    void attempt(Action action) {
        try {
            action.run();
        } catch (IOException e) {
            fail("Erro: " + e.getMessage(), e);
        }
    }

    /** An error of the app: in the status, and in the log with where it came from. */
    void fail(String text, Throwable error) {
        status.setText(text);
        Log.error(text, error);
    }

    static <T> StringConverter<T> named(Function<T, String> name) {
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
