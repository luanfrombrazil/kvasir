package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.animation.FadeTransition;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * The reader of the Estante (D-86): only the text, in one column, with the
 * controls hidden until a click in the middle of the page, as on a Kindle. Opens EPUBs set in
 * the chosen page style and PDFs as sheets of paper. It knows nothing of the shelf or the
 * cards; the app hands it a file and keeps where the reading stopped.
 */
public final class ReaderView extends StackPane {

    /** What the reader tells the app. */
    public interface Host {
        /** The ← of the top bar: back to the shelf. */
        void back();

        /**
         * The reading moved; the app keeps it to open the document there next time.
         *
         * @param chapter  for an EPUB, the chapter; for a PDF, 0
         * @param fraction for an EPUB, how far into the chapter; for a PDF, the page from 0
         * @param page     the page shown from 1, or 0 for an EPUB
         * @param pages    the number of pages, or 0 for an EPUB
         * @param progress from 0 to 1, over the whole document
         */
        void moved(int chapter, double fraction, int page, int pages, double progress);

        /**
         * A choice in the Aa panel, from the settings the book had to the ones it has: the host keeps
         * only what changed, as another open book has its own copy of the settings of every book.
         */
        void settingsChanged(ReaderSettings before, ReaderSettings after);

        /** The marks of the document changed: one was made, given a note or taken away. */
        default void marksChanged(List<Pages.Mark> marks) {
        }

        /** A bookmark was put on a page or taken away. */
        default void bookmarksChanged(List<Pages.Mark> bookmarks) {
        }

        /** The pages were fitted or turned. */
        default void viewChanged(Pages.View view) {
        }

        /** The corners of the top bar: the book alone on the whole screen, or back from it. */
        default void fullScreen() {
        }

        /** The trilhas a new note can go into, each with its Módulos. */
        default List<NoteTrack> noteTracks() {
            return List.of();
        }

        /**
         * A note was made with a trilha chosen: it becomes a Nota in that trilha.
         *
         * @param module the Módulo it goes into, or null for the root of the trilha
         */
        default void noteInTrack(Pages.Mark mark, String track, String module) {
        }
    }

    /** A trilha offered in the Nota dialog. */
    public record NoteTrack(String id, String name, List<NoteModule> modules) {
    }

    /** A Módulo of a trilha, named by its path inside it. */
    public record NoteModule(String id, String name) {
    }

    /** What the Nota dialog gave: the text, and where in a trilha it goes, if anywhere. */
    private record NoteAnswer(String text, String track, String module) {
    }

    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");

    private final Pages pages;
    private final Host host;
    private final String title;
    private ReaderSettings settings;
    private final Region paper = new Region();
    private final BorderPane controls = new BorderPane();
    private final Label chapterLabel = new Label();
    private final Label whereLabel = new Label();
    private final Label leftLabel = new Label();
    private final Label bubble = new Label();
    private final Slider progress = new Slider(0, 1, 0);
    private final Pane ticks = new Pane();
    private final VBox aaPanel = new VBox(14);
    private final ToggleButton aaButton = new ToggleButton("Aa");
    private final Button contentsButton = iconButton("list", "Sumário");
    private final Button findButton = iconButton("search", "Buscar no livro");
    private final Button marksButton = iconButton("tag", "Marcações");
    private final Button bookmarkButton = iconButton("star", "Marcador");
    private final Button fitButton = iconButton("fit-height", "Ajustar à altura");
    private final List<Pages.Mark> bookmarks = new java.util.ArrayList<>();
    private ReaderDrawer drawer;
    private FindPanel findPanel;
    private final Button previousButton = new Button();
    private final Button nextButton = new Button();
    private double wheel;
    private boolean seeking;

    private ReaderView(Pages pages, String title, ReaderSettings settings, Host host) {
        this.pages = pages;
        this.title = title;
        this.settings = settings;
        this.host = host;
        getStyleClass().add("reader");
        // The reader takes only the room it is given: nothing it holds may widen it past the panel
        // beside it, and nothing is drawn outside it.
        setMinWidth(0);
        Rectangle bounds = new Rectangle();
        bounds.widthProperty().bind(widthProperty());
        bounds.heightProperty().bind(heightProperty());
        setClip(bounds);
        if (pages.node() instanceof Region region) {
            region.setMinWidth(0);
        }
        setFocusTraversable(true);
        paper.setMouseTransparent(true);

        previousButton.setGraphic(Icons.icon("chevron-left", 22));
        previousButton.getStyleClass().add("reader-arrow");
        previousButton.setOnAction(e -> pages.previous());
        nextButton.setGraphic(Icons.icon("chevron-right", 22));
        nextButton.getStyleClass().add("reader-arrow");
        nextButton.setOnAction(e -> pages.next());

        topBar = topBar();
        controls.setTop(topBar);
        bottomBar = bottomBar();
        controls.setBottom(bottomBar);
        leftArrow = arrowHolder(previousButton);
        controls.setLeft(leftArrow);
        controls.setRight(arrowHolder(nextButton));
        controls.setPickOnBounds(false);
        controls.setVisible(false);

        drawer = new ReaderDrawer(pages, drawerHost(), this::openDrawer);
        drawer.setVisible(false);
        StackPane.setAlignment(drawer, Pos.TOP_LEFT);
        findPanel = new FindPanel(pages, this::open);
        findPanel.setVisible(false);
        StackPane.setAlignment(findPanel, Pos.TOP_RIGHT);
        StackPane.setMargin(findPanel, new Insets(56, 20, 0, 0));

        aaPanel.getStyleClass().add("reader-aa");
        aaPanel.setMaxSize(300, Region.USE_PREF_SIZE);
        aaPanel.setVisible(false);
        StackPane.setAlignment(aaPanel, Pos.TOP_RIGHT);
        StackPane.setMargin(aaPanel, new Insets(56, 20, 0, 0));

        getChildren().setAll(paper, pages.node(), controls, drawer, findPanel, aaPanel);
        pages.onMove(this::moved);
        pages.onSelect(this::selected);
        // Right click on the page, away from a selection: the menu of the page (menus de contexto, 9).
        pages.node().setOnContextMenuRequested(e -> {
            if (selectionMenu == null || !selectionMenu.isShowing()) {
                pageMenu().show(this, e.getScreenX(), e.getScreenY());
            }
            e.consume();
        });
        // A click in the middle of the page shows or hides the controls, as on a Kindle.
        pages.node().addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.isStillSincePress() && e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                if (panelOpen()) {
                    closePanels();
                } else {
                    setControlsShown(!controls.isVisible());
                }
                requestFocus();
            }
        });
        if (pages.canTurn()) {
            pages.node().addEventFilter(ScrollEvent.SCROLL, e -> {
                if (e.isControlDown() && !pages.presenting()) {
                    if (e.getDeltaY() != 0) {
                        pages.zoom(e.getDeltaY() > 0 ? 1.1 : 1 / 1.1);
                        showFit();
                    }
                    e.consume();
                }
            });
        }
        addEventHandler(ScrollEvent.SCROLL, e -> {
            if (settings.mode() == ReaderSettings.Mode.SCROLL || isInside(e.getTarget(), drawer)
                    || isInside(e.getTarget(), findPanel) || isInside(e.getTarget(), aaPanel)) {
                return;
            }
            // In page mode the wheel turns the pages.
            wheel += e.getDeltaY();
            if (wheel <= -60) {
                pages.next();
                wheel = 0;
            } else if (wheel >= 60) {
                pages.previous();
                wheel = 0;
            }
            e.consume();
        });
        setOnKeyPressed(e -> {
            if (e.getTarget() instanceof TextField && e.getCode() != javafx.scene.input.KeyCode.ESCAPE) {
                return;
            }
            switch (e.getCode()) {
                case RIGHT, PAGE_DOWN, SPACE -> pages.next();
                case LEFT, PAGE_UP -> pages.previous();
                case ESCAPE -> {
                    if (panelOpen()) {
                        closePanels();
                    } else {
                        setControlsShown(false);
                    }
                }
                default -> {
                    return;
                }
            }
            e.consume();
        });
        applySettings();
    }

    /**
     * Opens a PDF or an EPUB where the reading stopped.
     *
     * @param chapter  see {@link Host#moved}
     * @param fraction see {@link Host#moved}
     */
    public static ReaderView open(Path file, String title, ReaderSettings settings, int chapter, double fraction,
                                  Host host) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        Pages pages = name.endsWith(".epub") ? new EpubPages(EpubBook.read(file)) : new PdfPages(file);
        ReaderView view = new ReaderView(pages, title, settings, host);
        pages.go(new Pages.Position(chapter, fraction));
        return view;
    }

    public void setControlsShown(boolean shown) {
        if (shown == controls.isVisible()) {
            return;
        }
        controls.setVisible(true);
        FadeTransition fade = new FadeTransition(Duration.millis(140), controls);
        fade.setFromValue(shown ? 0 : 1);
        fade.setToValue(shown ? 1 : 0);
        fade.setOnFinished(e -> controls.setVisible(shown));
        fade.play();
        if (!shown) {
            closePanels();
        }
    }

    private Node topBar;
    private Node bottomBar;
    private Node leftArrow;

    /** The theme of the page, which the window takes while it is shown: dark, light or sepia. */
    public String pageTheme() {
        return settings.theme().name().toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    protected void layoutChildren() {
        // As the stack does, but the pages are placed once, between the bands: sized to the whole
        // reader first, they would change size twice every pass and be built again and again.
        for (Node child : getManagedChildren()) {
            if (child != pages.node() && child != drawer) {
                Pos at = StackPane.getAlignment(child) == null ? getAlignment() : StackPane.getAlignment(child);
                layoutInArea(child, 0, 0, getWidth(), getHeight(), 0, StackPane.getMargin(child),
                        at.getHpos(), at.getVpos());
            }
        }
        // The bars have their own bands, always: shown or hidden, they never cover the first or the
        // last line, and the text does not move when the controls come up.
        double band = Math.ceil(topBar.prefHeight(getWidth()));
        double foot = Math.ceil(bottomBar.prefHeight(getWidth()));
        // The arrows have their own strips on the sides too: the column never runs under them, and
        // it narrows to fit between them when the reader is narrow.
        drawer.resizeRelocate(0, band, ReaderDrawer.WIDTH, Math.max(0, getHeight() - band - foot));
        double side = Math.min(Math.ceil(leftArrow.prefWidth(-1)), getWidth() / 6);
        // Pages fitted to the width take the room beside the drawer, and have none to move in.
        boolean wide = pages.view().fit() == Pages.Fit.WIDTH;
        double left = wide && drawer.isVisible() ? ReaderDrawer.WIDTH + side : side;
        pages.node().resizeRelocate(left, band, Math.max(0, getWidth() - left - side), Math.max(0, getHeight() - band - foot));
        if (wide) {
            pages.node().setTranslateX(0);
            return;
        }
        double shift = 0;
        if (drawer.isVisible()) {
            // The text comes out from under the drawer and its arrow, as far as there is room on the right.
            double free = (getWidth() - contentWidth()) / 2;
            double covered = ReaderDrawer.WIDTH + side - (free + shift);
            shift += Math.max(0, Math.min(covered, free - side - shift));
        }
        pages.node().setTranslateX(shift);
    }

    /** The width the pages themselves take, side by side, without the room around them. */
    private double contentWidth() {
        if (pages.node() instanceof javafx.scene.Parent parent && !parent.getChildrenUnmodifiable().isEmpty()
                && parent.getChildrenUnmodifiable().getFirst() instanceof Region content
                && !(content instanceof javafx.scene.control.ScrollPane)) {
            return Math.min(getWidth(), content.prefWidth(-1));
        }
        return getWidth();
    }

    /** The colors of the notes (D-82), for the underline of a mark. */
    static final List<String[]> MARK_COLORS = List.of(new String[]{"Amarelo", NoteColor.YELLOW.hex()},
            new String[]{"Rosa", NoteColor.PINK.hex()}, new String[]{"Verde", NoteColor.GREEN.hex()},
            new String[]{"Azul", NoteColor.BLUE.hex()}, new String[]{"Lilás", NoteColor.LILAC.hex()});
    private final List<Pages.Mark> marks = new java.util.ArrayList<>();

    /** The marks kept for this document, drawn as soon as they are given. */
    public void setMarks(List<Pages.Mark> value) {
        marks.clear();
        marks.addAll(value);
        pages.setMarks(marks);
    }

    /** For tests. */
    Pages pagesForTest() {
        return pages;
    }

    /** How many chapters the document has, at least one. */
    public int chapterCount() {
        // A mark of a PDF is on a page: the tab on the cover is placed by the pages.
        if (pages.pageCount() > 0) {
            return pages.pageCount();
        }
        return Math.max(1, pages.chapterMarks().size());
    }

    public List<Pages.Mark> marks() {
        return List.copyOf(marks);
    }

    private javafx.scene.control.ContextMenu selectionMenu;

    /** The page without a selection: the bookmark, the contents and the full screen. */
    javafx.scene.control.ContextMenu pageMenu() {
        boolean marked = bookmarks.stream().anyMatch(pages::shows);
        return io.github.luanfrombrazil.kvasir.ui.Menus.menu(List.of(
                io.github.luanfrombrazil.kvasir.ui.Menus.item(marked ? "Tirar marcador da página" : "Marcar página",
                        this::toggleBookmark),
                io.github.luanfrombrazil.kvasir.ui.Menus.item("Sumário", () -> toggleDrawer(ReaderDrawer.Tab.CONTENTS)),
                io.github.luanfrombrazil.kvasir.ui.Menus.item("Buscar no livro", this::toggleFind),
                io.github.luanfrombrazil.kvasir.ui.Menus.line(),
                io.github.luanfrombrazil.kvasir.ui.Menus.item("Tela cheia", () -> host.fullScreen())));
    }

    /** Copiar com citação: the words between quotes, then the work and the chapter they came from. */
    static String quoted(String text, String work, String chapter) {
        String from = chapter == null || chapter.isBlank() ? work : work + ", " + chapter;
        return "“" + text.strip() + "” (" + from + ")";
    }

    /** Text selected: copy it, mark it in a note's color, mark it with a note, or take a mark away. */
    private void selected(SelectionLayer.Selected selection) {
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
        javafx.scene.control.MenuItem copy = new javafx.scene.control.MenuItem("Copiar");
        copy.setOnAction(e -> {
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(selection.text());
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        });
        menu.getItems().add(copy);
        javafx.scene.control.MenuItem quoted = new javafx.scene.control.MenuItem("Copiar com citação");
        quoted.setOnAction(e -> {
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(quoted(selection.text(), title, pages.chapterTitle()));
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        });
        menu.getItems().add(quoted);
        String words = selection.text().strip().replaceAll("\\s+", " ");
        javafx.scene.control.MenuItem find = new javafx.scene.control.MenuItem(
                "Buscar no livro “" + (words.length() > 24 ? words.substring(0, 24) + "…" : words) + "”");
        find.setOnAction(e -> {
            closePanels();
            findButton.pseudoClassStateChanged(ON, true);
            findPanel.setVisible(true);
            findPanel.searchFor(words);
        });
        menu.getItems().add(find);
        menu.getItems().add(new javafx.scene.control.SeparatorMenuItem());
        javafx.scene.control.Menu mark = new javafx.scene.control.Menu("Marcar");
        for (String[] color : MARK_COLORS) {
            javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(color[0],
                    new javafx.scene.shape.Circle(5, Color.web(color[1])));
            item.setOnAction(e -> addMarks(selection, color[1], null));
            mark.getItems().add(item);
        }
        menu.getItems().add(mark);
        javafx.scene.control.MenuItem note = new javafx.scene.control.MenuItem("Nota…");
        note.setOnAction(e -> askNewNote().filter(answer -> !answer.text().isEmpty()).ifPresent(answer -> {
            Pages.Mark made = addMarks(selection, MARK_COLORS.getFirst()[1], answer.text());
            if (answer.track() != null && made != null) {
                host.noteInTrack(made, answer.track(), answer.module());
            }
        }));
        menu.getItems().add(note);
        List<Pages.Mark> touched = marks.stream().filter(m -> selection.ranges().stream().anyMatch(r ->
                r.chapter() == m.chapter() && r.block() == m.block() && r.start() < m.end() && m.start() < r.end())).toList();
        if (!touched.isEmpty()) {
            javafx.scene.control.MenuItem remove = new javafx.scene.control.MenuItem("Remover marcação");
            remove.setOnAction(e -> {
                marks.removeAll(touched);
                marksChanged();
            });
            menu.getItems().add(remove);
        }
        selectionMenu = menu;
        menu.show(this, selection.screenX(), selection.screenY() + 6);
    }

    private java.util.Optional<String> askNote(String now) {
        return askText("Nota", now);
    }

    /** The Nota dialog of a new note: the text, a trilha (Nenhuma by default) and, with one, its Módulo. */
    private java.util.Optional<NoteAnswer> askNewNote() {
        var dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(getScene() == null ? null : getScene().getWindow(), "Nota");
        TextField field = new TextField();
        ComboBox<NoteTrack> track = new ComboBox<>();
        NoteTrack none = new NoteTrack(null, "Nenhuma", List.of());
        track.getItems().add(none);
        track.getItems().addAll(host.noteTracks());
        track.setValue(none);
        ComboBox<NoteModule> module = new ComboBox<>();
        NoteModule root = new NoteModule(null, "Sem módulo");
        javafx.util.StringConverter<NoteTrack> trackNames = new javafx.util.StringConverter<>() {
            @Override
            public String toString(NoteTrack value) {
                return value == null ? "" : value.name();
            }

            @Override
            public NoteTrack fromString(String text) {
                return null;
            }
        };
        javafx.util.StringConverter<NoteModule> moduleNames = new javafx.util.StringConverter<>() {
            @Override
            public String toString(NoteModule value) {
                return value == null ? "" : value.name();
            }

            @Override
            public NoteModule fromString(String text) {
                return null;
            }
        };
        track.setConverter(trackNames);
        module.setConverter(moduleNames);
        track.setMaxWidth(Double.MAX_VALUE);
        module.setMaxWidth(Double.MAX_VALUE);
        Label trackLabel = new Label("Trilha");
        Label moduleLabel = new Label("Módulo");
        VBox trackBox = new VBox(4, trackLabel, track);
        VBox moduleBox = new VBox(4, moduleLabel, module);
        HBox.setHgrow(trackBox, Priority.ALWAYS);
        HBox.setHgrow(moduleBox, Priority.ALWAYS);
        moduleBox.managedProperty().bind(moduleBox.visibleProperty());
        moduleBox.setVisible(false);
        track.valueProperty().addListener((o, was, chosen) -> {
            module.getItems().setAll(root);
            if (chosen != null) {
                module.getItems().addAll(chosen.modules());
            }
            module.setValue(root);
            moduleBox.setVisible(chosen != null && chosen.id() != null);
            if (dialog.stage() != null) {
                dialog.stage().sizeToScene();
            }
        });
        HBox where = new HBox(10, trackBox, moduleBox);
        dialog.content(new VBox(10, field, where));
        dialog.cancel();
        dialog.button("ok", "Salvar", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.PRIMARY);
        return dialog.showAndWait().map(answer -> {
            NoteTrack chosen = track.getValue();
            NoteModule in = module.getValue();
            return new NoteAnswer(field.getText().strip(), chosen == null ? null : chosen.id(),
                    chosen == null || chosen.id() == null || in == null ? null : in.id());
        });
    }

    /** A new name for a mark with a note, which \nota{…} links to. */
    static String newNoteId() {
        return "nota-" + Long.toString(java.util.concurrent.ThreadLocalRandom.current().nextLong(36L * 36 * 36 * 36 * 36 * 36,
                36L * 36 * 36 * 36 * 36 * 36 * 36), 36);
    }

    /** A name or a note typed in the app's dialog; empty when given up. */
    private java.util.Optional<String> askText(String title, String now) {
        var dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(getScene() == null ? null : getScene().getWindow(), title);
        javafx.scene.control.TextField field = new javafx.scene.control.TextField(now == null ? "" : now);
        dialog.content(field);
        dialog.cancel();
        dialog.button("ok", "Salvar", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.PRIMARY);
        return dialog.showAndWait().map(answer -> field.getText().strip());
    }

    /** @return the first part of the mark made, or null when the selection held none */
    private Pages.Mark addMarks(SelectionLayer.Selected selection, String color, String note) {
        String id = note == null ? null : newNoteId();
        Pages.Mark first = null;
        for (SelectionLayer.Range range : selection.ranges()) {
            Pages.Mark mark = new Pages.Mark(range.chapter(), range.block(), range.start(), range.end(), color, note,
                    selection.text(), id);
            marks.add(mark);
            if (first == null) {
                first = mark;
            }
        }
        marksChanged();
        return first;
    }

    private void marksChanged() {
        pages.setMarks(marks);
        refreshDrawer();
        host.marksChanged(List.copyOf(marks));
    }

    /**
     * The page comes in slowly, as the window goes to its theme: a cover in the color the window
     * had, over the whole reader, goes away in the same time.
     */
    public void veil(javafx.scene.paint.Color from) {
        if (veil != null) {
            ((javafx.animation.Animation) veil.getProperties().get("fade")).stop();
            getChildren().remove(veil);
        }
        Region cover = new Region();
        cover.setMouseTransparent(true);
        cover.setStyle("-fx-background-color: " + Palette.rgba(from) + ";");
        // Over the pages only: the bar and the open panels (the Aa being clicked) stay in sight,
        // and take the new colors with the window.
        getChildren().add(Math.max(0, getChildren().indexOf(controls)), cover);
        javafx.animation.FadeTransition fade = new javafx.animation.FadeTransition(
                io.github.luanfrombrazil.kvasir.ui.Themes.fade(), cover);
        fade.setFromValue(1);
        fade.setToValue(0);
        fade.setInterpolator(javafx.animation.Interpolator.EASE_BOTH);
        fade.setOnFinished(e -> {
            getChildren().remove(cover);
            if (veil == cover) {
                veil = null;
            }
        });
        cover.getProperties().put("fade", fade);
        veil = cover;
        fade.play();
    }

    private Region veil;

    /** The choices of the Aa panel in use. */
    public ReaderSettings settings() {
        return settings;
    }

    /** Covers the whole reader in a color, until {@link #uncover}: nothing of the page shows. */
    public Node cover(javafx.scene.paint.Color color) {
        Region cover = new Region();
        cover.setStyle("-fx-background-color: " + Palette.rgba(color) + ";");
        getChildren().add(cover);
        return cover;
    }

    public void uncover(Node cover) {
        getChildren().remove(cover);
    }

    /** The look of the page styles changed in Configurações: the pages are set again. */
    public void restyle() {
        applyPages();
    }

    /** The app changed theme: the App and Escuro pages take its colors, as the Aa panel's pictures do. */
    public void appThemeChanged() {
        if (settings.theme() == ReaderSettings.Theme.APP || settings.theme() == ReaderSettings.Theme.DARK) {
            paintPaper();
            applyPages();
        }
        if (aaPanel.isVisible()) {
            showAa();
        }
    }

    /** Applies the choices of the Aa panel from outside, as the panel itself does (for tests). */
    public void use(ReaderSettings value) {
        change(value);
        applyNow();
    }

    /** Set from outside, not by clicks: the pages follow at once. */
    private void applyNow() {
        if (settingsWait.getStatus() == javafx.animation.Animation.Status.RUNNING) {
            settingsWait.stop();
            applyPages();
        }
    }

    /**
     * A page theme for this book alone (the answer to the Flashbang!): shown here, while the
     * settings of every book keep theirs, even when other things are changed in the Aa panel
     * afterwards. A theme chosen in the Aa panel is for every book again.
     */
    public void useThemeHere(ReaderSettings.Theme theme) {
        if (ownTheme == null) {
            everyBookTheme = settings.theme();
        }
        ownTheme = theme;
        show(settings.with(theme));
        applyNow();
    }

    /** The theme of this book alone, or null when it has the one of every book. */
    private ReaderSettings.Theme ownTheme;
    /** The theme of every book, while this one shows its own. */
    private ReaderSettings.Theme everyBookTheme;

    public void next() {
        pages.next();
    }

    public void previous() {
        pages.previous();
    }

    /** For tests: "Cap. 1 de 3 · p. 2 de 5" or "182 de 540". */
    public String where() {
        return pages.where();
    }

    /** Lets go of the file: called when the tab closes. */
    public void close() {
        pages.close();
    }

    public void showAa() {
        setControlsShown(true);
        closePanels();
        aaButton.setSelected(true);
        fillAa();
        aaPanel.setVisible(true);
    }

    private Node topBar() {
        Button back = iconButton("chevron-left", "Voltar à Estante");
        back.setOnAction(e -> host.back());
        Label name = new Label(title);
        name.getStyleClass().add("reader-title");
        chapterLabel.getStyleClass().add("reader-chapter");
        VBox names = new VBox(1, name, chapterLabel);
        names.setAlignment(Pos.CENTER_LEFT);
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        contentsButton.setOnAction(e -> toggleDrawer(ReaderDrawer.Tab.CONTENTS));
        findButton.setOnAction(e -> toggleFind());
        marksButton.setOnAction(e -> toggleDrawer(ReaderDrawer.Tab.MARKS));
        bookmarkButton.setOnAction(e -> toggleBookmark());
        aaButton.getStyleClass().add("reader-aa-button");
        aaButton.setTooltip(new Tooltip("Aparência"));
        aaButton.setOnAction(e -> {
            if (aaButton.isSelected()) {
                showAa();
            } else {
                closePanels();
            }
        });
        Button fullButton = iconButton("maximize", "Tela cheia");
        fullButton.setOnAction(e -> host.fullScreen());
        HBox bar = new HBox(6, back, names, space, contentsButton, findButton, marksButton, bookmarkButton, aaButton, fullButton);
        if (pages.canTurn()) {
            fitButton.setOnAction(e -> changeView(new Pages.View(pages.nextFit(), pages.view().turns())));
            Button turn = iconButton("rotate-left", "Girar");
            turn.setOnAction(e -> changeView(pages.view().turned()));
            bar.getChildren().addAll(bar.getChildren().indexOf(aaButton), List.of(fitButton, turn));
        }
        if (pages.canPresent()) {
            // Slides: the slide big, the next one small in the corner and its notes under it.
            Button presenter = iconButton("panel", "Modo apresentador");
            presenter.setOnAction(e -> {
                boolean on = !pages.presenting();
                pages.setPresenting(on);
                presenter.pseudoClassStateChanged(ON, on);
            });
            bar.getChildren().add(bar.getChildren().indexOf(fullButton), presenter);
        }
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("reader-top");
        bar.setPadding(new Insets(10, 20, 10, 16));
        return bar;
    }

    private Node bottomBar() {
        progress.getStyleClass().add("reader-progress");
        progress.valueChangingProperty().addListener((o, was, now) -> {
            if (!now && was) {
                pages.seek(progress.getValue());
            }
        });
        progress.setOnMouseReleased(e -> {
            if (!progress.isValueChanging()) {
                pages.seek(progress.getValue());
            }
        });
        progress.valueProperty().addListener((o, a, b) -> {
            if (!seeking) {
                placeBubble();
            }
        });
        ticks.setMouseTransparent(true);
        ticks.setMinHeight(16);
        ticks.widthProperty().addListener((o, a, b) -> drawTicks());
        StackPane track = new StackPane(ticks, progress);
        bubble.getStyleClass().add("reader-bubble");
        bubble.setManaged(false);
        bubble.setMouseTransparent(true);
        whereLabel.getStyleClass().add("reader-meta");
        leftLabel.getStyleClass().add("reader-meta");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox labels = new HBox(whereLabel, space, leftLabel);
        VBox bottom = new VBox(6, new Pane(bubble), track, labels);
        bottom.setPadding(new Insets(0, 180, 18, 180));
        bottom.getStyleClass().add("reader-bottom");
        return bottom;
    }

    private void drawTicks() {
        ticks.getChildren().clear();
        double width = ticks.getWidth() - 14;
        for (double at : pages.chapterMarks()) {
            Rectangle tick = new Rectangle(1, 6, Palette.TEXT_3);
            tick.relocate(7 + at * width, 5);
            ticks.getChildren().add(tick);
        }
    }

    private void placeBubble() {
        bubble.setText(pages.where() + (pages.chapterTitle().isBlank() ? "" : " · " + pages.chapterTitle()));
        bubble.autosize();
        Node thumb = progress.lookup(".thumb");
        double x = thumb == null ? 0 : thumb.localToScene(thumb.getLayoutBounds()).getCenterX();
        double origin = bubble.getParent() == null ? 0 : bubble.getParent().localToScene(0, 0).getX();
        bubble.relocate(Math.max(0, x - origin - bubble.getWidth() / 2), -6);
    }

    private static Node arrowHolder(Button arrow) {
        StackPane holder = new StackPane(arrow);
        holder.setPadding(new Insets(0, 16, 0, 16));
        holder.setPickOnBounds(false);
        return holder;
    }

    private Button iconButton(String icon, String tip) {
        Button button = new Button();
        button.setGraphic(Icons.icon(icon, 18));
        button.getStyleClass().add("reader-icon");
        button.setTooltip(new Tooltip(tip));
        button.setAccessibleText(tip);
        return button;
    }

    private void moved() {
        chapterLabel.setText(pages.chapterTitle());
        whereLabel.setText(pages.where());
        leftLabel.setText(pages.left());
        seeking = true;
        if (!progress.isValueChanging()) {
            progress.setValue(pages.progress());
        }
        seeking = false;
        placeBubble();
        drawTicks();
        Pages.Position at = pages.position();
        host.moved(at.chapter(), at.fraction(), pages.page(), pages.pageCount(), pages.progress());
        showBookmark();
        if (drawer.isVisible()) {
            drawer.moved();
        }
    }

    private boolean panelOpen() {
        return drawer.isVisible() || findPanel.isVisible() || aaPanel.isVisible();
    }

    /** The button of the tab that is open closes the drawer; any other one changes to its own. */
    private void toggleDrawer(ReaderDrawer.Tab tab) {
        if (drawer.isVisible() && drawer.tab() == tab) {
            closePanels();
        } else {
            openDrawer(tab);
        }
    }

    private void openDrawer(ReaderDrawer.Tab tab) {
        closePanels();
        contentsButton.pseudoClassStateChanged(ON, tab == ReaderDrawer.Tab.CONTENTS);
        marksButton.pseudoClassStateChanged(ON, tab == ReaderDrawer.Tab.MARKS);
        drawer.setVisible(true);
        drawer.refresh(marks, bookmarks);
        drawer.show(tab);
        // The arrow comes out from under the drawer.
        leftArrow.setTranslateX(ReaderDrawer.WIDTH);
        requestLayout();
    }

    private void toggleFind() {
        boolean open = findPanel.isVisible();
        closePanels();
        if (!open) {
            findButton.pseudoClassStateChanged(ON, true);
            findPanel.setVisible(true);
            findPanel.focusField();
        }
    }

    private void closePanels() {
        contentsButton.pseudoClassStateChanged(ON, false);
        findButton.pseudoClassStateChanged(ON, false);
        marksButton.pseudoClassStateChanged(ON, false);
        drawer.setVisible(false);
        findPanel.setVisible(false);
        leftArrow.setTranslateX(0);
        requestLayout();
        aaPanel.setVisible(false);
        aaButton.setSelected(false);
    }

    private void refreshDrawer() {
        if (drawer.isVisible()) {
            drawer.refresh(marks, bookmarks);
        }
    }

    private void open(Pages.Mark place) {
        pages.go(pages.positionOf(place));
        requestFocus();
    }

    private ReaderDrawer.Host drawerHost() {
        return new ReaderDrawer.Host() {
            @Override
            public void open(Pages.Mark mark) {
                ReaderView.this.open(mark);
            }

            @Override
            public void change(List<Pages.Mark> changed, java.util.function.UnaryOperator<Pages.Mark> change) {
                marks.replaceAll(m -> changed.contains(m) ? change.apply(m) : m);
                marks.removeIf(java.util.Objects::isNull);
                marksChanged();
            }

            @Override
            public void renameBookmark(Pages.Mark bookmark, String name) {
                bookmarks.replaceAll(b -> b.equals(bookmark) ? new Pages.Mark(b.chapter(), b.block(), b.start(), b.end(),
                        b.color(), name.isBlank() ? null : name.strip(), b.text()) : b);
                bookmarksChanged();
                drawer.refresh(marks, bookmarks);
            }

            @Override
            public String askName(String now) {
                return askText("Nome do marcador", now).orElse(null);
            }

            @Override
            public String askNote(String now) {
                return ReaderView.this.askNote(now).orElse(null);
            }

            @Override
            public void removeBookmark(Pages.Mark bookmark) {
                bookmarks.remove(bookmark);
                bookmarksChanged();
            }
        };
    }

    /** How the pages of this document were left: fitted and turned. */
    public void setView(Pages.View view) {
        pages.setView(view);
        showFit();
        requestLayout();
    }

    private void changeView(Pages.View view) {
        setView(view);
        host.viewChanged(view);
    }

    /** The button shows what the next click fits the pages to. */
    private void showFit() {
        boolean width = pages.nextFit() == Pages.Fit.WIDTH;
        String tip = width ? "Ajustar à largura" : "Ajustar à altura";
        fitButton.setGraphic(Icons.icon(width ? "fit-width" : "fit-height", 18));
        fitButton.getTooltip().setText(tip);
        fitButton.setAccessibleText(tip);
    }

    /** The bookmarks kept for this document. */
    public void setBookmarks(List<Pages.Mark> value) {
        bookmarks.clear();
        bookmarks.addAll(value);
        showBookmark();
    }

    public List<Pages.Mark> bookmarks() {
        return List.copyOf(bookmarks);
    }

    /** Puts a bookmark on the page shown, or takes away the ones it has. */
    private void toggleBookmark() {
        if (!bookmarks.removeIf(pages::shows)) {
            bookmarks.add(pages.here());
            bookmarks.sort(java.util.Comparator.comparing(Pages.Mark::chapter).thenComparing(Pages.Mark::block)
                    .thenComparing(Pages.Mark::start));
        }
        bookmarksChanged();
    }

    private void bookmarksChanged() {
        showBookmark();
        refreshDrawer();
        host.bookmarksChanged(List.copyOf(bookmarks));
    }

    private void showBookmark() {
        bookmarkButton.pseudoClassStateChanged(ON, bookmarks.stream().anyMatch(pages::shows));
    }

    /** The Aa panel: theme, page style, size, spacing, margins, alignment and reading mode. */
    private void fillAa() {
        aaPanel.getChildren().clear();
        HBox themes = new HBox(8);
        for (ReaderSettings.Theme theme : ReaderSettings.Theme.values()) {
            Label sample = new Label("Aa");
            sample.setStyle("-fx-font-family: \"" + ReaderSettings.Style.LATEX.body() + "\"; -fx-font-size: 15px;"
                    + "-fx-text-fill: " + Palette.rgba(theme.ink()) + ";");
            Label name = new Label(theme.label);
            name.setStyle("-fx-font-size: 11px; -fx-text-fill: " + Palette.rgba(theme.ink().deriveColor(0, 1, 1, 0.7)) + ";");
            VBox swatch = new VBox(0, sample, name);
            swatch.setPadding(new Insets(6, 10, 6, 10));
            swatch.setPrefWidth(84);
            swatch.setStyle("-fx-background-color: " + Palette.rgba(theme.paper()) + "; -fx-background-radius: 4;");
            swatch.getStyleClass().add("reader-theme");
            swatch.pseudoClassStateChanged(ON, theme == settings.theme());
            swatch.setOnMouseClicked(e -> change(settings.with(theme)));
            themes.getChildren().add(swatch);
        }
        ComboBox<ReaderSettings.Style> style = new ComboBox<>();
        style.getItems().setAll(ReaderSettings.Style.values());
        style.setValue(settings.style());
        style.setMaxWidth(Double.MAX_VALUE);
        style.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(ReaderSettings.Style value) {
                return value == null ? "" : value.label;
            }

            @Override
            public ReaderSettings.Style fromString(String text) {
                return null;
            }
        });
        style.setOnAction(e -> change(settings.with(style.getValue())));
        Slider size = new Slider(14, 26, settings.size());
        // Whole sizes only: the knob jumps from one to the next, with a tick for each.
        size.setMajorTickUnit(2);
        size.setMinorTickCount(1);
        size.setBlockIncrement(1);
        size.setSnapToTicks(true);
        size.setShowTickMarks(true);
        size.valueChangingProperty().addListener((o, was, now) -> {
            if (!now) {
                change(settings.withSize(Math.round(size.getValue())));
            }
        });
        size.setOnMouseReleased(e -> change(settings.withSize(Math.round(size.getValue()))));
        Label small = new Label("A");
        small.setStyle("-fx-font-size: 11px;");
        Label big = new Label("A");
        big.setStyle("-fx-font-size: 18px;");
        HBox.setHgrow(size, Priority.ALWAYS);
        HBox sizeRow = new HBox(10, small, size, big);
        sizeRow.setAlignment(Pos.CENTER);
        aaPanel.getChildren().add(section("Tema", themes));
        // A PDF is already set by whoever made it: only the theme, the margins and the reading mode apply.
        boolean text = !(pages instanceof PdfPages);
        if (text) {
            aaPanel.getChildren().addAll(
                    section("Estilo da página", style),
                    section("Tamanho", sizeRow),
                    section("Espaçamento entre linhas", segmented(ReaderSettings.Spacing.values(), settings.spacing(),
                            s -> s.label, s -> change(settings.with(s)))));
        }
        aaPanel.getChildren().add(section("Margens", segmented(ReaderSettings.Margins.values(), settings.margins(),
                m -> m.label, m -> change(settings.with(m)))));
        if (text) {
            aaPanel.getChildren().add(section("Alinhamento", segmented(new Boolean[]{false, true}, settings.justified(),
                    j -> j ? "Justificado" : "Esquerda", j -> change(settings.justified(j)))));
        }
        // Slides are never side by side.
        ReaderSettings.Mode[] modes = pages.canPresent()
                ? new ReaderSettings.Mode[]{ReaderSettings.Mode.SINGLE, ReaderSettings.Mode.SCROLL}
                : ReaderSettings.Mode.values();
        aaPanel.getChildren().add(section("Leitura", segmented(modes, settings.mode(),
                m -> m.label, m -> change(settings.with(m)))));
    }

    private static Node section(String name, Node control) {
        Label label = new Label(name);
        label.getStyleClass().add("reader-meta");
        return new VBox(6, label, control);
    }

    private <T> Node segmented(T[] options, T current, java.util.function.Function<T, String> name,
                               java.util.function.Consumer<T> choose) {
        HBox row = new HBox(0);
        row.getStyleClass().add("reader-segmented");
        ToggleGroup group = new ToggleGroup();
        // One option is always chosen: clicking the chosen one again keeps it.
        group.selectedToggleProperty().addListener((o, before, now) -> {
            if (now == null && before != null) {
                before.setSelected(true);
            }
        });
        for (T option : options) {
            ToggleButton button = new ToggleButton(name.apply(option));
            button.setToggleGroup(group);
            button.setSelected(option.equals(current));
            button.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(button, Priority.ALWAYS);
            button.setOnAction(e -> choose.accept(option));
            row.getChildren().add(button);
        }
        return row;
    }

    /** A choice in the Aa panel: the settings of every book, saved by the app. */
    private void change(ReaderSettings value) {
        if (ownTheme != null && value.theme() != ownTheme) {
            ownTheme = null;
        }
        ReaderSettings before = settings;
        if (show(value)) {
            // The theme of this book alone never goes to every book.
            host.settingsChanged(ownTheme == null ? before : before.with(everyBookTheme),
                    ownTheme == null ? value : value.with(everyBookTheme));
        }
    }

    /** Shows the book with these settings; false when it already had them. */
    private boolean show(ReaderSettings value) {
        if (value.equals(settings)) {
            return false;
        }
        settings = value;
        // The paper changes color at once; the pages are set again only once the clicks stop, so
        // quick clicks in the Aa panel do not pile up: each one replaces the one still waiting.
        paintPaper();
        settingsWait.playFromStart();
        fillAa();
        return true;
    }

    /** How long the pages wait for the next click of the Aa panel before being set again. */
    private final javafx.animation.PauseTransition settingsWait = new javafx.animation.PauseTransition(
            javafx.util.Duration.millis(120));

    {
        settingsWait.setOnFinished(e -> applyPages());
    }

    private void applySettings() {
        settingsWait.stop();
        paintPaper();
        pages.apply(settings);
    }

    private void applyPages() {
        Pages.View before = pages.view();
        pages.apply(settings);
        if (!before.equals(pages.view())) {
            host.viewChanged(pages.view());
            requestLayout();
        }
        showFit();
    }

    private void paintPaper() {
        paper.setStyle("-fx-background-color: " + Palette.rgba(settings.theme().paper()) + ";");
        pseudoClassStateChanged(PseudoClass.getPseudoClass("light"), !settings.theme().isDark());
    }

    private static boolean isInside(Object target, Node container) {
        for (Node node = target instanceof Node n ? n : null; node != null; node = node.getParent()) {
            if (node == container) {
                return true;
            }
        }
        return false;
    }
}
