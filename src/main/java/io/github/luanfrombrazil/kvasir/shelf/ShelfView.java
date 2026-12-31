package io.github.luanfrombrazil.kvasir.shelf;

import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.text.Fold;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * The Estante module (D-85, D-93): the Biblioteca as covers, in a grid or in one row per track,
 * with a panel of the chosen document on the right. It shows only what it is given: the files,
 * the cards and the reading positions stay with the app.
 */
public final class ShelfView extends BorderPane {

    public enum Kind {
        BOOK("Livros", "livro", "livros"),
        SLIDES("Slides", "apresentação", "apresentações"),
        ARTICLE("Artigos", "artigo", "artigos");

        private final String label;
        private final String one;
        private final String many;

        Kind(String label, String one, String many) {
            this.label = label;
            this.one = one;
            this.many = many;
        }

        public String label() {
            return label;
        }
    }

    /**
     * A mark made while reading, shown as a little tab on the edge of the cover.
     *
     * @param at    where in the document, from 0 (start) to 1 (end)
     * @param color the color of the note (D-82)
     */
    public record Mark(double at, Color color) {
    }

    /**
     * One document on the shelf.
     *
     * @param trackName   the track of the cards linked to it, or null for none
     * @param coverImage  the real cover (a picture's URL), or null to draw one from the title
     * @param progress    from 0 to 1
     * @param page        the page the reading stopped at, or 0
     * @param where       "Biblioteca / Cálculo": the folder of the file
     * @param linkedCards the titles of the cards linked to the file
     * @param published   "Cengage, 2013" or "NeurIPS 2017"; null when unknown
     * @param citation    the BibTeX of an article, or null
     * @param language    "Português", "Inglês"; null when the file does not say
     * @param added       the day the file came into the Biblioteca, or null
     * @param ghost       a book of a bibliography that is not in the Biblioteca (M-33): drawn teal, to get and add
     */
    public record Book(String id, Kind kind, String title, String author, String format, String published, String year,
                       int pages, String trackName, Color trackColor, Color cover, String coverImage, double progress, int page,
                       boolean done, List<Mark> marks, String fileName, String where, List<String> linkedCards,
                       String summary, String doi, String citation, String language, java.time.LocalDate added,
                       boolean ghost) {

        public Book(String id, Kind kind, String title, String author, String format, String published, String year,
                    int pages, String trackName, Color trackColor, Color cover, String coverImage, double progress, int page,
                    boolean done, List<Mark> marks, String fileName, String where, List<String> linkedCards,
                    String summary, String doi, String citation, String language, java.time.LocalDate added) {
            this(id, kind, title, author, format, published, year, pages, trackName, trackColor, cover, coverImage,
                    progress, page, done, marks, fileName, where, linkedCards, summary, doi, citation, language, added, false);
        }

        /** A book of the bibliographies with no file in the Biblioteca. */
        public static Book missing(String id, String title, String author, String trackName, Color trackColor,
                                   List<String> linkedCards) {
            return new Book(id, Kind.BOOK, title, author, "", null, null, 0, trackName, trackColor, Palette.PROPOSAL,
                    null, 0, 0, false, List.of(), "", "", linkedCards, null, null, null, null, null, true);
        }
    }

    /** What the shelf asks the app to do. */
    public interface Host {
        /** Continuar leitura, or a double click on a cover. */
        void open(String id);

        /** Opens the folder of the Biblioteca, inside .kvasir/ (D-96), to put files there. */
        void openFolder();

        /** Copiar citação: puts the text in the clipboard. */
        void copy(String text);

        /** The key that cites a work in the bibliography of the track, as the .bib knows it; null when none does. */
        default String citeKey(String id) {
            return null;
        }

        /** Livro, Slides or Artigo, chosen on the shelf; it wins over the folder the file is in. */
        default void classify(String id, Kind kind) {
        }

        /** The file of a book, to drag it out of the shelf; null when there is none. */
        default java.nio.file.Path file(String id) {
            return null;
        }

        /** Shows the file in the system's file manager. */
        default void reveal(String id) {
        }

        /** Abrir com o programa padrão: the file in the program the system opens it with. */
        default void openOutside(String id) {
        }

        /** Files dropped on the shelf: they go into the Biblioteca, as that kind (null for the folder they land in). */
        default void filesDropped(java.util.List<java.nio.file.Path> files, Kind kind) {
        }
    }

    private enum Status {
        ALL("Todos"), READING("Lendo"), NOT_STARTED("Não iniciados"), DONE("Lidos");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        boolean accepts(Book book) {
            return switch (this) {
                case ALL -> true;
                case READING -> !finished(book) && book.progress() > 0;
                case NOT_STARTED -> !finished(book) && book.progress() <= 0;
                case DONE -> finished(book);
            };
        }
    }

    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");

    /** Read: marked as read, or at 100%. */
    static boolean finished(Book book) {
        return book.done() || book.progress() >= 0.9995;
    }
    private static final PseudoClass DROP = PseudoClass.getPseudoClass("drop");
    private static final double COVER_WIDTH = 120;
    private static final double COVER_HEIGHT = 172;

    private final Host host;
    private final List<Book> books = new ArrayList<>();
    private final TextField search = new TextField();
    private final Label count = new Label();
    private final HBox filters = new HBox(8);
    private final VBox content = new VBox(18);
    private final ScrollPane scroll = new ScrollPane(content);
    private final VBox panel = new VBox();
    private final StackPane body = new StackPane();
    private Kind kind;
    private Status status = Status.ALL;
    private String track;
    private boolean carousel;
    private String selected;
    private boolean hasFolder = true;

    public ShelfView(Host host) {
        this.host = host;
        getStyleClass().add("shelf");
        setOnContextMenuRequested(e -> {
            if (!(e.getTarget() instanceof TextField)) {
                shelfMenu().show(this, e.getScreenX(), e.getScreenY());
                e.consume();
            }
        });
        Label title = new Label("Estante");
        title.getStyleClass().add("shelf-title");
        count.getStyleClass().add("home-meta");
        search.setPromptText("Título, autor, trecho…");
        search.getStyleClass().add("shelf-search");
        search.textProperty().addListener((o, a, b) -> refresh());
        Node searchIcon = Icons.icon("search", 16);
        StackPane searchBox = new StackPane(search, searchIcon);
        StackPane.setAlignment(searchIcon, Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 10));
        searchBox.setPrefWidth(240);
        searchBox.setMaxWidth(240);
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(12, title, count, space, searchBox);
        header.setAlignment(Pos.CENTER_LEFT);
        // The count sits on the title's baseline, as in the screens.
        HBox.setMargin(count, new Insets(6, 0, 0, 0));
        filters.setAlignment(Pos.CENTER_LEFT);

        content.setPadding(new Insets(0, 32, 32, 32));
        content.getStyleClass().add("shelf-content");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("shelf-scroll");
        VBox top = new VBox(20, header, filters);
        top.setPadding(new Insets(24, 32, 20, 32));
        VBox main = new VBox(top, scroll);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        body.getChildren().setAll(main);
        setCenter(body);

        // Dropping files on the shelf moves them into the Biblioteca.
        setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.MOVE);
                pseudoClassStateChanged(DROP, true);
            }
            e.consume();
        });
        setOnDragExited(e -> pseudoClassStateChanged(DROP, false));
        setOnDragDropped(e -> {
            pseudoClassStateChanged(DROP, false);
            boolean taken = e.getDragboard().hasFiles();
            if (taken) {
                host.filesDropped(e.getDragboard().getFiles().stream().map(java.io.File::toPath).toList(), kind);
            }
            e.setDropCompleted(taken);
            e.consume();
        });
        panel.getStyleClass().add("shelf-panel");
        panel.setPrefWidth(340);
        panel.setMinWidth(340);
        panel.setMaxWidth(340);
    }

    /** Shows the documents; without a Biblioteca folder, the shelf asks for one. */
    public void show(List<Book> documents, boolean folderChosen) {
        // The app shows the shelf again after each step of reading the Biblioteca: when nothing
        // changed, the covers on screen stay as they are, with no blink.
        if (folderChosen == hasFolder && books.equals(documents) && !content.getChildren().isEmpty()) {
            return;
        }
        books.clear();
        books.addAll(documents);
        hasFolder = folderChosen;
        if (selected != null && books.stream().noneMatch(b -> b.id().equals(selected))) {
            selected = null;
        }
        if (selected == null && !books.isEmpty()) {
            selected = books.getFirst().id();
        }
        // Drawn again with new data, the shelf stays where it was scrolled to.
        double scrolled = scroll.getVvalue();
        refresh();
        javafx.application.Platform.runLater(() -> scroll.setVvalue(scrolled));
    }

    /** For tests: the documents passing the filters, in order. */
    public List<String> shownIds() {
        return filtered().stream().map(Book::id).toList();
    }

    /**
     * Chooses a document: only the outline of the covers and the panel change, so clicking from
     * cover to cover never redraws the shelf.
     */
    public void select(String id) {
        if (id != null && id.equals(selected)) {
            return;
        }
        selected = id;
        frames.forEach((key, frame) -> frame.pseudoClassStateChanged(ON, key.equals(id)));
        Book chosen = books.stream().filter(b -> b.id().equals(id)).findFirst().orElse(null);
        if (chosen == null) {
            setRight(null);
        } else {
            fillPanel(chosen);
            setRight(panel);
        }
    }

    /** The frame of each cover on screen, to move the outline without redrawing. */
    private final java.util.Map<String, StackPane> frames = new java.util.HashMap<>();
    /** The covers already read, so the same picture is never loaded twice. */
    private static final java.util.Map<String, javafx.scene.image.Image> COVERS = new java.util.LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, javafx.scene.image.Image> eldest) {
            return size() > 400;
        }
    };

    public String selected() {
        return selected;
    }

    public void setKind(Kind wanted) {
        kind = wanted;
        refresh();
    }

    public void setCarousel(boolean rows) {
        carousel = rows;
        refresh();
    }

    private void refresh() {
        if (!hasFolder || books.isEmpty()) {
            showEmpty("Nenhum livro ainda.", "Abrir a Biblioteca");
            return;
        }
        body.getChildren().getFirst().setVisible(true);
        if (body.getChildren().size() > 1) {
            body.getChildren().remove(1, body.getChildren().size());
        }
        fillFilters();
        List<Book> shown = filtered();
        count.setText(kind == null ? shown.size() + (shown.size() == 1 ? " item" : " itens")
                : shown.size() + " " + (shown.size() == 1 ? kind.one : kind.many));
        frames.clear();
        content.getChildren().clear();
        if (shown.isEmpty()) {
            Label none = new Label("Nada encontrado.");
            none.getStyleClass().add("home-empty");
            content.getChildren().add(none);
        } else if (carousel) {
            rowsBy(shown, b -> b.trackName() == null ? "Sem trilha" : b.trackName(), true);
        } else if (kind == null) {
            rowsBy(shown, b -> b.kind().label(), false);
        } else {
            content.getChildren().add(grid(shown));
        }
        Book chosen = books.stream().filter(b -> b.id().equals(selected)).findFirst().orElse(null);
        if (chosen == null) {
            setRight(null);
        } else {
            fillPanel(chosen);
            setRight(panel);
        }
    }

    private void showEmpty(String text, String action) {
        Label message = new Label(text);
        message.getStyleClass().add("home-empty");
        message.setWrapText(true);
        message.setTextAlignment(TextAlignment.CENTER);
        message.setMaxWidth(380);
        Button choose = new Button(action);
        choose.getStyleClass().add("primary-button");
        choose.setOnAction(e -> host.openFolder());
        Label title = new Label("Estante");
        title.getStyleClass().add("shelf-title");
        VBox box = new VBox(14, Icons.icon("shelf", 40), title, message, choose);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("shelf-empty");
        body.getChildren().getFirst().setVisible(false);
        if (body.getChildren().size() > 1) {
            body.getChildren().set(1, box);
        } else {
            body.getChildren().add(box);
        }
        setRight(null);
    }

    private List<Book> filtered() {
        String query = Fold.plain(search.getText() == null ? "" : search.getText().strip());
        Predicate<Book> matches = b -> query.isEmpty() || Fold.plain(b.title()).contains(query)
                || (b.author() != null && Fold.plain(b.author()).contains(query))
                || (b.summary() != null && Fold.plain(b.summary()).contains(query));
        return books.stream()
                .filter(b -> kind == null || b.kind() == kind)
                .filter(b -> track == null || track.equals(b.trackName()))
                .filter(status::accepts)
                .filter(matches)
                .toList();
    }

    /** Tudo, Livros, Slides, Artigos; then the track and the reading state. */
    private void fillFilters() {
        filters.getChildren().clear();
        filters.getChildren().add(chip("Tudo", kind == null, () -> setKind(null)));
        for (Kind option : Kind.values()) {
            long n = books.stream().filter(b -> b.kind() == option).count();
            if (n > 0) {
                filters.getChildren().add(chip(option.label() + " " + n, kind == option, () -> setKind(option)));
            }
        }
        Region divider = new Region();
        divider.getStyleClass().add("bar-divider");
        HBox.setMargin(divider, new Insets(0, 4, 0, 4));
        filters.getChildren().add(divider);
        filters.getChildren().add(dropdown(track == null ? "Todas as trilhas" : track, menu -> {
            ToggleGroup group = new ToggleGroup();
            List<String> names = new ArrayList<>(books.stream().map(Book::trackName).filter(Objects::nonNull)
                    .distinct().sorted().toList());
            names.addFirst(null);
            for (String name : names) {
                RadioMenuItem item = new RadioMenuItem(name == null ? "Todas as trilhas" : name);
                item.setToggleGroup(group);
                item.setSelected(Objects.equals(name, track));
                item.setOnAction(e -> {
                    track = name;
                    refresh();
                });
                menu.getItems().add(item);
            }
        }));
        filters.getChildren().add(dropdown(status == Status.ALL ? "Todos os estados" : status.label, menu -> {
            ToggleGroup group = new ToggleGroup();
            for (Status option : Status.values()) {
                long n = books.stream().filter(b -> kind == null || b.kind() == kind).filter(option::accepts).count();
                RadioMenuItem item = new RadioMenuItem(option == Status.ALL ? "Todos os estados" : option.label + "  " + n);
                item.setToggleGroup(group);
                item.setSelected(option == status);
                item.setOnAction(e -> {
                    status = option;
                    refresh();
                });
                menu.getItems().add(item);
            }
        }));
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        Button grid = toggle("list", "Grade", !carousel, () -> setCarousel(false));
        Button rows = toggle("layers", "Carrossel por trilha", carousel, () -> setCarousel(true));
        HBox switcher = new HBox(0, grid, rows);
        switcher.getStyleClass().add("shelf-switch");
        filters.getChildren().addAll(space, switcher);
    }

    private Node chip(String text, boolean on, Runnable action) {
        Button chip = new Button(text);
        chip.getStyleClass().add("shelf-chip");
        chip.pseudoClassStateChanged(ON, on);
        chip.setOnAction(e -> action.run());
        return chip;
    }

    private Node dropdown(String text, java.util.function.Consumer<ContextMenu> fill) {
        Button button = new Button(text, Icons.icon("chevron-down", 14));
        button.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        button.setGraphicTextGap(6);
        button.getStyleClass().add("shelf-chip");
        button.setOnAction(e -> {
            ContextMenu menu = new ContextMenu();
            fill.accept(menu);
            menu.show(button, javafx.geometry.Side.BOTTOM, 0, 4);
        });
        return button;
    }

    private Button toggle(String icon, String tip, boolean on, Runnable action) {
        Button button = new Button();
        button.setGraphic(Icons.icon(icon, 16, on ? Palette.TEXT : Icons.DEFAULT));
        button.getStyleClass().add("shelf-toggle");
        button.pseudoClassStateChanged(ON, on);
        button.setTooltip(new Tooltip(tip));
        button.setOnAction(e -> action.run());
        return button;
    }

    /** Sections with a title and a count: one per kind (Tudo) or one per track (carousel). */
    private void rowsBy(List<Book> shown, java.util.function.Function<Book, String> key, boolean byTrack) {
        Map<String, List<Book>> groups = new LinkedHashMap<>();
        if (!byTrack) {
            for (Kind option : Kind.values()) {
                List<Book> of = shown.stream().filter(b -> b.kind() == option).toList();
                if (!of.isEmpty()) {
                    groups.put(option.label(), of);
                }
            }
        } else {
            shown.stream().map(key).distinct()
                    .sorted((a, b) -> "Sem trilha".equals(a) ? 1 : "Sem trilha".equals(b) ? -1 : a.compareTo(b))
                    .forEach(name -> groups.put(name, shown.stream().filter(b -> key.apply(b).equals(name)).toList()));
        }
        for (var group : groups.entrySet()) {
            Label name = new Label(group.getKey());
            name.getStyleClass().add("shelf-section");
            if (byTrack) {
                Color color = group.getValue().getFirst().trackColor();
                name.setGraphic(new javafx.scene.shape.Circle(4, color == null ? Palette.TEXT_3 : color));
                name.setGraphicTextGap(10);
            }
            Label n = new Label(String.valueOf(group.getValue().size()));
            n.getStyleClass().add("home-meta");
            Pane space = new Pane();
            HBox.setHgrow(space, Priority.ALWAYS);
            Button all = new Button("Ver tudo");
            all.getStyleClass().add("link-button");
            Kind of = group.getValue().getFirst().kind();
            String trackName = group.getValue().getFirst().trackName();
            all.setOnAction(e -> {
                if (byTrack) {
                    track = trackName;
                    carousel = false;
                    refresh();
                } else {
                    setKind(of);
                }
            });
            HBox heading = new HBox(8, name, n, space, all);
            heading.setAlignment(Pos.CENTER_LEFT);
            HBox row = new HBox(34);
            group.getValue().forEach(book -> row.getChildren().add(item(book)));
            ScrollPane line = new ScrollPane(row);
            line.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            // No scroll bar: round arrows over the ends of the row, as in the Figma.
            line.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            // Not fitted to the height: the row keeps its own height, so the room under it cannot
            // feed back into it and grow at every layout.
            line.setFitToHeight(false);
            line.getStyleClass().add("shelf-row");
            line.setPadding(new Insets(4, 0, 8, 4));
            line.minHeightProperty().bind(row.heightProperty().add(12));
            content.getChildren().add(new VBox(10, heading, withArrows(line, row)));
        }
    }

    /** The row with a round arrow at each end that has more to show; a click turns a screen of it. */
    private static Node withArrows(ScrollPane line, Region row) {
        Button back = arrow("chevron-left");
        Button next = arrow("chevron-right");
        StackPane.setAlignment(back, Pos.CENTER_LEFT);
        StackPane.setAlignment(next, Pos.CENTER_RIGHT);
        StackPane.setMargin(back, new Insets(0, 0, 40, 8));
        StackPane.setMargin(next, new Insets(0, 8, 40, 0));
        Runnable show = () -> {
            double more = row.getWidth() - line.getViewportBounds().getWidth();
            back.setVisible(more > 1 && line.getHvalue() > 0.001);
            next.setVisible(more > 1 && line.getHvalue() < 0.999);
        };
        line.hvalueProperty().addListener(o -> show.run());
        line.viewportBoundsProperty().addListener(o -> show.run());
        row.widthProperty().addListener(o -> show.run());
        back.setOnAction(e -> turn(line, row, -1));
        next.setOnAction(e -> turn(line, row, 1));
        show.run();
        return new StackPane(line, back, next);
    }

    private static Button arrow(String icon) {
        Button arrow = new Button(null, io.github.luanfrombrazil.kvasir.ui.Icons.icon(icon, 16));
        arrow.getStyleClass().add("shelf-arrow");
        arrow.setFocusTraversable(false);
        arrow.setVisible(false);
        return arrow;
    }

    private static void turn(ScrollPane line, Region row, int way) {
        double more = row.getWidth() - line.getViewportBounds().getWidth();
        if (more <= 0) {
            return;
        }
        double target = Math.clamp(line.getHvalue() + way * line.getViewportBounds().getWidth() * 0.8 / more, 0, 1);
        new javafx.animation.Timeline(new javafx.animation.KeyFrame(javafx.util.Duration.millis(220),
                new javafx.animation.KeyValue(line.hvalueProperty(), target, javafx.animation.Interpolator.EASE_BOTH)))
                .play();
    }

    private Node grid(List<Book> shown) {
        FlowPane grid = new FlowPane(34, 26);
        grid.setPadding(new Insets(4, 0, 0, 4));
        shown.forEach(book -> grid.getChildren().add(item(book)));
        return grid;
    }

    /** One cover with its title, author, format, progress and, when finished, ✓ Lido. */
    private Node item(Book book) {
        Node cover = cover(book, 1);
        StackPane frame = new StackPane(cover);
        frame.getStyleClass().add("shelf-cover");
        if (book.ghost()) {
            cover.setOpacity(0.45);
            frame.getStyleClass().add("shelf-cover-ghost");
        }
        frame.pseudoClassStateChanged(ON, book.id().equals(selected));
        frames.put(book.id(), frame);
        frame.setAlignment(Pos.TOP_LEFT);
        double width = book.kind() == Kind.SLIDES ? 212 : COVER_WIDTH;
        Label title = new Label(book.title());
        title.getStyleClass().add("shelf-item-title");
        title.setMaxWidth(width);
        Label author = new Label(book.author() == null ? "" : book.author());
        author.getStyleClass().add("home-meta");
        author.setMaxWidth(width - 36);
        Label format = new Label(book.format());
        format.getStyleClass().add("shelf-format");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox byline = new HBox(4, author, space, format);
        byline.setAlignment(Pos.CENTER_LEFT);
        byline.setMaxWidth(width);
        VBox box = new VBox(4, frame, title, byline);
        VBox.setMargin(title, new Insets(8, 0, 0, 0));
        if (finished(book)) {
            Label done = new Label("Lido", Icons.icon("check", 12, Palette.DONE));
            done.getStyleClass().add("shelf-done");
            box.getChildren().add(done);
        } else if (book.progress() > 0) {
            box.getChildren().add(progress(book.progress(), width));
        }
        box.setPrefWidth(width + 10);
        box.setMaxWidth(width + 10);
        box.getStyleClass().add("shelf-item");
        if (book.ghost()) {
            box.getStyleClass().add("shelf-item-ghost");
            box.setOnMouseClicked(e -> select(book.id()));
            return box;
        }
        box.setOnContextMenuRequested(e -> {
            select(book.id());
            coverMenu(book).show(box, e.getScreenX(), e.getScreenY());
            e.consume();
        });
        // A book dragged out of the shelf carries its file, as one from the file manager would.
        box.setOnDragDetected(e -> {
            java.nio.file.Path file = host.file(book.id());
            if (file != null) {
                javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
                content.putFiles(List.of(file.toFile()));
                box.startDragAndDrop(javafx.scene.input.TransferMode.COPY).setContent(content);
                e.consume();
            }
        });
        box.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                host.open(book.id());
            } else {
                select(book.id());
            }
        });
        return box;
    }

    private static Node progress(double value, double width) {
        Region track = new Region();
        track.getStyleClass().add("progress-track");
        Region fill = new Region();
        fill.getStyleClass().add("progress-fill");
        fill.setMaxWidth(value <= 0 ? 0 : width * Math.max(0.02, Math.min(1, value)));
        StackPane bar = new StackPane(track, fill);
        StackPane.setAlignment(fill, Pos.CENTER_LEFT);
        bar.setMinSize(width, 3);
        bar.setPrefSize(width, 3);
        bar.setMaxSize(width, 3);
        VBox.setMargin(bar, new Insets(6, 0, 0, 0));
        return bar;
    }

    /**
     * The cover drawn as in the screens: a colored book with a spine, the title, a short rule
     * and the author; slides as a 16:9 card with the number of slides; an article as a page.
     */
    static Node cover(Book book, double scale) {
        return switch (book.kind()) {
            case SLIDES -> slidesCover(book, scale);
            case ARTICLE -> articleCover(book, scale);
            case BOOK -> bookCover(book, scale);
        };
    }

    private static Node bookCover(Book book, double scale) {
        Node real = realCover(book, COVER_WIDTH * scale, COVER_HEIGHT * scale);
        if (real != null) {
            return real;
        }
        double w = COVER_WIDTH * scale;
        double h = COVER_HEIGHT * scale;
        Rectangle paper = new Rectangle(w, h, book.cover());
        paper.setArcWidth(4);
        paper.setArcHeight(4);
        Rectangle spine = new Rectangle(7 * scale, h, book.cover().deriveColor(0, 1, 0.8, 1));
        Label title = new Label(book.title());
        title.getStyleClass().add("cover-title");
        title.setStyle("-fx-font-size: " + Math.round(12 * scale) + "px;");
        title.setWrapText(true);
        title.setMaxWidth(w - 22 * scale);
        title.setMaxHeight(h * 0.55);
        Rectangle rule = new Rectangle(24 * scale, 2 * scale, Palette.alpha(Palette.ON_COLOR, 0.75));
        Label author = new Label(book.author() == null ? "" : book.author());
        author.getStyleClass().add("cover-author");
        author.setStyle("-fx-font-size: " + Math.round(9 * scale) + "px;");
        author.setMaxWidth(w - 26 * scale);
        Pane page = new Pane(paper, spine, title, rule, author);
        title.relocate(14 * scale, 16 * scale);
        rule.relocate(16 * scale, 128 * scale);
        author.relocate(16 * scale, 136 * scale);
        page.setPrefSize(w + 7, h);
        page.setMinSize(w + 7, h);
        page.setMaxSize(w + 7, h);
        // The little tabs of the marks, sticking out of the right edge where they are in the book.
        for (Mark mark : book.marks()) {
            Rectangle tab = new Rectangle(7, 5, mark.color());
            tab.setArcWidth(2);
            tab.setArcHeight(2);
            tab.relocate(w - 1, 12 * scale + mark.at() * (h - 24 * scale));
            page.getChildren().add(tab);
        }
        Rectangle clip = new Rectangle(w + 7, h);
        page.setClip(clip);
        return page;
    }

    private static Node slidesCover(Book book, double scale) {
        Node real = realCover(book, 212 * scale, 119 * scale);
        if (real != null) {
            return real;
        }
        double w = 212 * scale;
        double h = 119 * scale;
        Rectangle card = new Rectangle(w, h, book.cover());
        card.setArcWidth(6);
        card.setArcHeight(6);
        Label title = new Label(book.title());
        title.getStyleClass().add("cover-title");
        title.setStyle("-fx-font-size: " + Math.round(14 * scale) + "px;");
        title.setWrapText(true);
        title.setMaxWidth(w - 28 * scale);
        Rectangle rule = new Rectangle(40 * scale, 2 * scale, Palette.alpha(Palette.ON_COLOR, 0.7));
        Pane page = new Pane(card, title, rule);
        title.relocate(14 * scale, 30 * scale);
        rule.relocate(14 * scale, 76 * scale);
        if (book.author() != null) {
            Label sub = new Label(book.author());
            sub.getStyleClass().add("cover-author");
            sub.setStyle("-fx-font-size: " + Math.round(8 * scale) + "px;");
            sub.setMaxWidth(w - 28 * scale);
            page.getChildren().add(sub);
            sub.relocate(14 * scale, 88 * scale);
        }
        if (book.pages() > 0) {
            Label pages = new Label(String.valueOf(book.pages()));
            pages.getStyleClass().add("slides-count");
            page.getChildren().add(pages);
            pages.relocate(w - 48 * scale, 8 * scale);
        }
        page.setPrefSize(w, h);
        page.setMinSize(w, h);
        page.setMaxSize(w, h);
        return page;
    }

    private static Node articleCover(Book book, double scale) {
        Node real = realCover(book, COVER_WIDTH * scale, 160 * scale);
        if (real != null) {
            return real;
        }
        double w = COVER_WIDTH * scale;
        double h = 160 * scale;
        Rectangle paper = new Rectangle(w, h, Palette.ARTICLE_PAPER);
        Label title = new Label(book.title());
        title.getStyleClass().add("article-title");
        title.setStyle("-fx-font-size: " + Math.round(7 * scale) + "px;");
        title.setWrapText(true);
        title.setTextAlignment(TextAlignment.CENTER);
        title.setAlignment(Pos.CENTER);
        title.setPrefWidth(w - 20 * scale);
        Pane page = new Pane(paper, title);
        title.relocate(10 * scale, 9 * scale);
        Color ink = Palette.ARTICLE_TEXT;
        page.getChildren().add(line(28 * scale, 33 * scale, w - 56 * scale, 1, Palette.ARTICLE_RULE));
        page.getChildren().add(line(22 * scale, 40 * scale, w - 44 * scale, 10 * scale, Palette.ARTICLE_ABSTRACT));
        // Two columns of text, as on the first page of a paper.
        double column = (w - 30 * scale) / 2;
        for (int i = 0; i < 13; i++) {
            double y = (58 + i * 7) * scale;
            page.getChildren().add(line(10 * scale, y, column, 2 * scale, ink));
            page.getChildren().add(line(20 * scale + column, y, i == 12 ? column * 0.6 : column, 2 * scale, ink));
        }
        for (Mark mark : book.marks()) {
            Rectangle tab = new Rectangle(7, 5, mark.color());
            tab.relocate(w - 1, 12 * scale + mark.at() * (h - 24 * scale));
            page.getChildren().add(tab);
        }
        page.setPrefSize(w + 7, h);
        page.setMinSize(w + 7, h);
        page.setMaxSize(w + 7, h);
        return page;
    }

    /**
     * The document's own cover filling the space of the drawn one, cut to fit, with the tabs of
     * the marks on its edge; null when the document has no cover of its own.
     */
    private static Node realCover(Book book, double w, double h) {
        if (book.coverImage() == null) {
            return null;
        }
        javafx.scene.image.Image image = COVERS.computeIfAbsent(book.coverImage(),
                url -> new javafx.scene.image.Image(url, 0, 0, true, true, false));
        javafx.scene.image.ImageView view = new javafx.scene.image.ImageView(image);
        view.setFitWidth(w);
        view.setFitHeight(h);
        view.setSmooth(true);
        Runnable crop = () -> {
            double iw = image.getWidth();
            double ih = image.getHeight();
            if (iw <= 0 || ih <= 0) {
                return;
            }
            double scale = Math.max(w / iw, h / ih);
            double cw = w / scale;
            double ch = h / scale;
            view.setViewport(new javafx.geometry.Rectangle2D((iw - cw) / 2, 0, cw, ch));
        };
        if (image.getProgress() >= 1) {
            crop.run();
        } else {
            image.progressProperty().addListener((o, a, b) -> {
                if (b.doubleValue() >= 1) {
                    crop.run();
                }
            });
        }
        Rectangle clip = new Rectangle(w, h);
        clip.setArcWidth(4);
        clip.setArcHeight(4);
        view.setClip(clip);
        Pane page = new Pane(view);
        for (Mark mark : book.marks()) {
            Rectangle tab = new Rectangle(7, 5, mark.color());
            tab.setArcWidth(2);
            tab.setArcHeight(2);
            tab.relocate(w - 1, 12 + mark.at() * (h - 24));
            page.getChildren().add(tab);
        }
        double extra = book.kind() == Kind.SLIDES ? 0 : 7;
        page.setPrefSize(w + extra, h);
        page.setMinSize(w + extra, h);
        page.setMaxSize(w + extra, h);
        return page;
    }

    /** Right click on a cover (menus de contexto, 8.1). */
    ContextMenu coverMenu(Book book) {
        String id = book.id();
        java.nio.file.Path file = host.file(id);
        List<MenuItem> kinds = new ArrayList<>();
        for (Kind option : Kind.values()) {
            kinds.add(Menus.choice(singular(option), option == book.kind(), () -> host.classify(id, option)));
        }
        List<MenuItem> items = new ArrayList<>();
        items.add(Menus.main("Continuar leitura", Shortcuts.OPEN_CARD, () -> host.open(id)));
        items.add(Menus.disabled(Menus.item("Abrir com o programa padrão", () -> host.openOutside(id)), file == null));
        items.add(Menus.line());
        items.add(Menus.sub("Tipo", kinds));
        items.add(Menus.line());
        if (book.citation() != null) {
            items.add(Menus.item("Copiar citação BibTeX", () -> host.copy(book.citation())));
        }
        String key = host.citeKey(id);
        items.add(Menus.disabled(Menus.item("Copiar chave \\cite", () -> host.copy("\\cite{" + key + "}")), key == null));
        items.add(Menus.line());
        items.add(Menus.disabled(Menus.item("Mostrar na pasta", Shortcuts.SHOW_IN_FOLDER, () -> host.reveal(id)),
                file == null));
        items.add(Menus.disabled(Menus.item("Copiar caminho", Shortcuts.COPY_PATH,
                () -> host.copy(file == null ? "" : file.toString())), file == null));
        return Menus.menu(items);
    }

    /** Right click on the shelf, off the covers (8.2). */
    private ContextMenu shelfMenu() {
        return Menus.menu(List.of(Menus.item("Abrir a pasta da biblioteca", host::openFolder)));
    }

    private static String singular(Kind kind) {
        return switch (kind) {
            case BOOK -> "Livro";
            case SLIDES -> "Slides";
            case ARTICLE -> "Artigo";
        };
    }

    private static Rectangle line(double x, double y, double w, double h, Color color) {
        Rectangle rect = new Rectangle(w, h, color);
        rect.relocate(x, y);
        return rect;
    }

    /** The panel of the chosen document: only its data, the progress and Continuar leitura (D-85). */
    private void fillPanel(Book book) {
        panel.getChildren().clear();
        Node cover = cover(book, 1);
        StackPane coverBox = new StackPane(cover);
        coverBox.setPadding(new Insets(0, 0, 8, 0));
        Label title = new Label(book.title());
        title.getStyleClass().add("shelf-panel-title");
        title.setWrapText(true);
        title.setTextAlignment(TextAlignment.CENTER);
        title.setMaxWidth(292);
        title.setAlignment(Pos.CENTER);
        Label author = new Label(book.author() == null ? "" : book.author());
        author.getStyleClass().add("label-text");
        author.setWrapText(true);
        author.setTextAlignment(TextAlignment.CENTER);
        VBox heading = new VBox(4, title, author);
        heading.setAlignment(Pos.CENTER);
        heading.setPadding(new Insets(10, 0, 16, 0));

        VBox data = new VBox(6);
        data.getChildren().add(row("Tipo", singular(book.kind())));
        if (!book.ghost()) {
            data.getChildren().add(row("Formato", book.format()));
        }
        if (book.pages() > 0) {
            // An EPUB has no pages of its own: the number is an estimate.
            data.getChildren().add(row(book.kind() == Kind.SLIDES ? "Slides" : "Páginas",
                    ("EPUB".equals(book.format()) ? "≈ " : "") + book.pages()));
        }
        if (book.language() != null) {
            data.getChildren().add(row("Idioma", book.language()));
        }
        // Only what the file says: the publisher when there is one, and the year on its own line.
        if (book.published() != null && !book.published().isBlank()) {
            data.getChildren().add(row(book.kind() == Kind.ARTICLE ? "Publicado em" : "Editora", book.published()));
        }
        if (book.year() != null && !book.year().isBlank()) {
            data.getChildren().add(row("Ano", book.year()));
        }
        // A file in no track has no Trilha line at all.
        if (book.trackName() != null) {
            data.getChildren().add(row("Trilha", book.trackName()));
        }
        if (book.added() != null) {
            data.getChildren().add(row("Adicionado em", book.added().format(ADDED)));
        }
        // Room between the data and the line of the reading below it.
        data.setPadding(new Insets(0, 0, 14, 0));
        if (book.ghost()) {
            Button add = new Button("Adicionar à Biblioteca");
            add.getStyleClass().add("primary-button");
            add.setMaxWidth(Double.MAX_VALUE);
            add.setOnAction(e -> host.openFolder());
            VBox ghost = new VBox(10, add);
            ghost.setPadding(new Insets(18, 0, 18, 0));
            ghost.getStyleClass().add("shelf-panel-section");
            if (!book.linkedCards().isEmpty()) {
                int n = book.linkedCards().size();
                ghost.getChildren().add(fact("link", "Na bibliografia de " + n + (n == 1 ? " card" : " cards"),
                        String.join(" · ", book.linkedCards()), null));
            }
            VBox inner = new VBox(coverBox, heading, data, ghost);
            inner.setPadding(new Insets(0, 24, 24, 24));
            ScrollPane panelScroll = new ScrollPane(inner);
            panelScroll.setFitToWidth(true);
            panelScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            panelScroll.getStyleClass().add("shelf-scroll");
            VBox.setVgrow(panelScroll, Priority.ALWAYS);
            panel.getChildren().setAll(panelScroll);
            return;
        }

        Region bar = new Region();
        Node progress = progress(book.progress(), 292);
        VBox.setMargin(progress, new Insets(0));
        // The state comes from the progress: 0% not started, up to 100% reading, 100% or marked read.
        String where = finished(book) ? "Lido" : book.page() > 0
                ? (book.kind() == Kind.SLIDES ? "slide " : "p. ") + book.page() + (book.pages() > 0 ? " de " + book.pages() : "")
                : book.progress() > 0 ? "Lendo" : "Não iniciado";
        Label place = new Label(where);
        place.getStyleClass().add("home-mono");
        Label percent = new Label(Math.round(book.progress() * 100) + "%");
        percent.getStyleClass().add("home-mono");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox placeRow = new HBox(place, space, percent);
        Button open = new Button(book.progress() > 0 && !book.done()
                ? (book.kind() == Kind.SLIDES && book.page() > 0 ? "Continuar do slide " + book.page() : "Continuar leitura")
                : "Começar a ler");
        open.getStyleClass().add("primary-button");
        open.setMaxWidth(Double.MAX_VALUE);
        open.setOnAction(e -> host.open(book.id()));
        VBox reading = new VBox(8, progress, placeRow, open);
        reading.setPadding(new Insets(18, 0, 20, 0));
        reading.getStyleClass().add("shelf-panel-section");

        Label inLibrary = new Label("Na biblioteca");
        inLibrary.getStyleClass().add("label-text");
        VBox library = new VBox(10, inLibrary, fact("file", book.fileName(), book.where(), () -> host.reveal(book.id())));
        if (!book.linkedCards().isEmpty()) {
            int n = book.linkedCards().size();
            library.getChildren().add(fact("link", "Ligado em " + n + (n == 1 ? " card" : " cards"),
                    String.join(" · ", book.linkedCards()), null));
        }
        library.setPadding(new Insets(18, 0, 18, 0));
        library.getStyleClass().add("shelf-panel-section");
        VBox inner = new VBox(coverBox, heading, data, bar, reading, library);
        if (book.kind() == Kind.ARTICLE && (book.summary() != null || book.citation() != null || book.doi() != null)) {
            VBox article = new VBox(10);
            article.getStyleClass().add("shelf-panel-section");
            article.setPadding(new Insets(18, 0, 18, 0));
            if (book.summary() != null) {
                Label label = new Label("Resumo");
                label.getStyleClass().add("label-text");
                Label summary = new Label(book.summary());
                summary.getStyleClass().add("label-text");
                summary.setWrapText(true);
                article.getChildren().addAll(label, summary);
            }
            if (book.citation() != null) {
                Button copy = new Button("Copiar citação (BibTeX)");
                copy.setOnAction(e -> host.copy(book.citation()));
                article.getChildren().add(copy);
            }
            if (book.doi() != null) {
                Label doi = new Label("DOI " + book.doi());
                doi.getStyleClass().add("home-meta");
                article.getChildren().add(doi);
            }
            inner.getChildren().add(article);
        }
        inner.setPadding(new Insets(0, 24, 24, 24));
        ScrollPane panelScroll = new ScrollPane(inner);
        panelScroll.setFitToWidth(true);
        panelScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        panelScroll.getStyleClass().add("shelf-scroll");
        VBox.setVgrow(panelScroll, Priority.ALWAYS);
        panel.getChildren().setAll(panelTop(book), panelScroll);
    }

    private static final java.time.format.DateTimeFormatter ADDED = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** The top of the panel: the ⋯ menu, with the kind of the document (Livro, Slides or Artigo). */
    private Node panelTop(Book book) {
        Button more = new Button();
        more.setGraphic(Icons.icon("more", 16));
        more.getStyleClass().add("icon-button");
        more.setTooltip(new Tooltip("Mais"));
        more.setOnAction(e -> {
            List<MenuItem> items = new ArrayList<>();
            for (Kind option : Kind.values()) {
                items.add(Menus.choice(singular(option), option == book.kind(), () -> {
                    if (option != book.kind()) {
                        host.classify(book.id(), option);
                    }
                }));
            }
            Menus.menu(items).show(more, javafx.geometry.Side.BOTTOM, 0, 4);
        });
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox top = new HBox(space, more);
        top.setPadding(new Insets(12, 12, 0, 12));
        return top;
    }

    private static Node row(String name, String value) {
        Label right = new Label(value);
        right.setWrapText(true);
        right.setTextAlignment(TextAlignment.RIGHT);
        return row(name, (Node) right);
    }

    private static Node row(String name, Node right) {
        Label left = new Label(name);
        left.getStyleClass().add("label-text");
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox row = new HBox(12, left, space, right);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Node fact(String icon, String title, String detail, Runnable action) {
        Label name = new Label(title);
        name.setWrapText(true);
        Label sub = new Label(detail == null ? "" : detail);
        sub.getStyleClass().add("home-meta");
        sub.setWrapText(true);
        VBox texts = new VBox(2, name, sub);
        HBox row = new HBox(10, Icons.icon(icon, 16), texts);
        row.setAlignment(Pos.TOP_LEFT);
        if (action != null) {
            row.getStyleClass().add("shelf-fact");
            row.setOnMouseClicked(e -> action.run());
            Tooltip.install(row, new Tooltip("Mostrar na pasta"));
        }
        return row;
    }
}
