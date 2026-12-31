package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.text.Fold;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * An EPUB set in the reader's own page style. In single and double page the chapter is cut
 * into pages at line boundaries, so no line is ever split between two pages; in scroll mode
 * the chapters follow one another as one continuous text.
 */
final class EpubPages implements Pages {

    private final List<EpubBook.Chapter> chapters;
    private final StackPane root = new StackPane();
    private final HBox spread = new HBox(64);
    private final PageWindow left = new PageWindow();
    private final PageWindow right = new PageWindow();
    private final ScrollPane scroll = new ScrollPane();
    private final List<Runnable> listeners = new ArrayList<>();
    private ReaderSettings settings = ReaderSettings.DEFAULT;
    private int chapter;
    /** The first page shown, from 0, inside the chapter. */
    private int page;
    /** Where to land once the chapter has been cut into pages, as a fraction of it. */
    private double pending = -1;
    /**
     * The exact place the reader was sent to, kept while the page stays the one it landed on: going
     * from one page to two and back, or to the scroll, does not round the place to a page start.
     */
    private Position anchor;
    private int anchorPage = -1;
    private final List<Region> chapterStarts = new ArrayList<>();
    /** The chapter set in the page windows, and with which settings; -1 when they must be set again. */
    private int builtChapter = -1;
    private ReaderSettings builtSettings;

    EpubPages(List<EpubBook.Chapter> chapters) {
        this.chapters = chapters.isEmpty() ? List.of(new EpubBook.Chapter("Vazio",
                List.of(new EpubBook.Block(0, "Sem texto.")))) : chapters;
        spread.setAlignment(Pos.CENTER);
        spread.setMinWidth(0);
        root.setMinWidth(0);
        spread.getChildren().setAll(left);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("reader-scroll");
        scroll.vvalueProperty().addListener((o, a, b) -> {
            if (settings.mode() == ReaderSettings.Mode.SCROLL && !adjusting && scrollWanted == null) {
                chapter = chapterAtScroll();
                fire();
                queueExtend();
            }
        });
        left.onCut(this::afterCut);
        root.getChildren().setAll(spread);
        root.setPadding(new Insets(12, 0, 8, 0));
        // The margins are a share of the room: the column follows the width of the reader.
        resized.setOnFinished(e -> apply(settings));
        root.widthProperty().addListener((o, a, b) -> {
            if (settings != null && Math.abs(b.doubleValue() - a.doubleValue()) > 1) {
                resized.playFromStart();
            }
        });
    }

    private final javafx.animation.PauseTransition resized = new javafx.animation.PauseTransition(javafx.util.Duration.millis(180));

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void apply(ReaderSettings value) {
        Position before = position();
        settings = value;
        // New settings or a new width: the chapter is set and cut again.
        builtChapter = -1;
        if (value.mode() == ReaderSettings.Mode.SCROLL) {
            // Only the chapter being read is set now; its neighbors come in as the scroll nears them.
            if (scroll.getContent() == null) {
                scrollBox.setAlignment(Pos.TOP_CENTER);
                scrollBox.setPadding(new Insets(20, 0, 120, 0));
                StackPane center = new StackPane(scrollBox, scrollLayer);
                StackPane.setAlignment(scrollBox, Pos.TOP_CENTER);
                StackPane.setAlignment(scrollLayer, Pos.TOP_LEFT);
                scroll.setContent(center);
                // On the content, before the scroll pane: its skin takes the drags of its viewport.
                scrollLayer.attach(center);
            }
            loadScroll(Math.max(0, Math.min(chapters.size() - 1, before.chapter())));
            root.getChildren().setAll(scroll);
            root.setPadding(Insets.EMPTY);
        } else {
            root.getChildren().setAll(spread);
            root.setPadding(new Insets(12, 0, 8, 0));
            spread.getChildren().setAll(value.mode() == ReaderSettings.Mode.DOUBLE ? List.of(left, right) : List.of(left));
            double width = columnWidth();
            left.setPageWidth(width);
            right.setPageWidth(width);
        }
        go(before);
    }

    /**
     * The width of the column of text. Without margins it is all the room of the reader, less a
     * little gutter, and half of it for each page side by side.
     */
    private double columnWidth() {
        boolean twoPages = settings.mode() == ReaderSettings.Mode.DOUBLE;
        double room = root.getWidth() > 0 ? root.getWidth() : 1000;
        double page = twoPages ? (room - 120) / 2 : room - 64;
        // Never wider than the room, so the pages side by side always fit in the reader.
        return Math.max(1, Math.min(page, Math.max(280, settings.margins().columnFor(page))));
    }

    private VBox column(int index) {
        return EpubColumn.of(chapters, index, settings, columnWidth());
    }

    /** In a LaTeX book every chapter opens on the page of the right. */
    private boolean opensOnRight() {
        return settings.mode() == ReaderSettings.Mode.DOUBLE && settings.style() == ReaderSettings.Style.LATEX_BOOK;
    }

    @Override
    public void next() {
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            scrollBy(0.85);
            return;
        }
        int step = settings.mode() == ReaderSettings.Mode.DOUBLE ? 2 : 1;
        if (page + step < left.pageCount()) {
            page += step;
            show();
        } else if (chapter + 1 < chapters.size()) {
            chapter++;
            page = 0;
            build(0);
        }
    }

    @Override
    public void previous() {
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            scrollBy(-0.85);
            return;
        }
        int step = settings.mode() == ReaderSettings.Mode.DOUBLE ? 2 : 1;
        if (page > 0) {
            page = Math.max(0, page - step);
            show();
        } else if (chapter > 0) {
            chapter--;
            build(1);
        }
    }

    private void scrollBy(double screens) {
        double content = scroll.getContent().getLayoutBounds().getHeight();
        double view = scroll.getViewportBounds().getHeight();
        if (content > view) {
            scroll.setVvalue(Math.max(0, Math.min(1, scroll.getVvalue() + screens * view / (content - view))));
        }
    }

    @Override
    public void go(Position position) {
        int target = Math.max(0, Math.min(chapters.size() - 1, position.chapter()));
        double fraction = Math.max(0, Math.min(1, position.fraction()));
        if (settings.mode() != ReaderSettings.Mode.SCROLL && target == builtChapter && settings == builtSettings
                && pending < 0) {
            // The chapter is already set and cut: only the page changes, nothing is set again.
            int count = left.pageCount();
            page = fraction >= 1 ? count - 1 : Math.min(count - 1, (int) Math.floor(fraction * count));
            if (settings.mode() == ReaderSettings.Mode.DOUBLE) {
                page -= page % 2;
            }
            anchor = new Position(target, fraction);
            anchorPage = page;
            show();
            return;
        }
        chapter = target;
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            if (target < loadedFrom || target >= loadedFrom + chapterStarts.size()) {
                loadScroll(target);
            }
            scrollWanted = new Position(target, fraction);
            settleScroll();
            if (scrollWanted != null) {
                // Not on screen yet: the scroll lands once it has its size.
                javafx.application.Platform.runLater(this::settleScroll);
            }
            fire();
            return;
        }
        build(fraction);
    }

    /** The chapters in the scroll: from {@link #loadedFrom}, one start mark and one column each. */
    private final VBox scrollBox = new VBox();
    private int loadedFrom;
    /** Where the scroll must land once it is laid out; null when it already shows it. */
    private Position scrollWanted;
    private boolean adjusting;
    private boolean extendQueued;
    /** How many chapters the scroll keeps set at most; the farthest leave as the reading moves on. */
    private static final int SCROLL_KEEP = 4;

    /** Sets only that chapter in the scroll; the ones around it come in as the scroll gets near. */
    private void loadScroll(int index) {
        adjusting = true;
        scrollBox.getChildren().clear();
        chapterStarts.clear();
        loadedFrom = index;
        scrollBox.getChildren().addAll(scrollChapter(index));
        scrollFlowsChanged();
        adjusting = false;
    }

    private List<Node> scrollChapter(int index) {
        Region start = new Region();
        chapterStarts.add(index - loadedFrom, start);
        VBox column = column(index);
        column.setPadding(new Insets(0, 0, 80, 0));
        return List.of(start, column);
    }

    private void scrollFlowsChanged() {
        List<TextFlow> flows = new ArrayList<>();
        scrollBox.getChildren().forEach(node -> {
            if (node instanceof VBox column) {
                flows.addAll(paragraphs(column));
            }
        });
        scrollLayer.setFlows(flows);
        javafx.application.Platform.runLater(this::drawMarks);
    }

    private void layOutScroll() {
        scroll.applyCss();
        scroll.layout();
    }

    private double scrollY() {
        double content = scroll.getContent() == null ? 0 : scroll.getContent().getLayoutBounds().getHeight();
        return scroll.getVvalue() * Math.max(0, content - scroll.getViewportBounds().getHeight());
    }

    private void setScrollY(double y) {
        double content = scroll.getContent().getLayoutBounds().getHeight();
        double view = scroll.getViewportBounds().getHeight();
        scroll.setVvalue(content > view ? Math.max(0, Math.min(1, y / (content - view))) : 0);
    }

    /** Lands on the place asked for, once the scroll has a size, and brings the neighbors in. */
    private void settleScroll() {
        if (scrollWanted == null || settings.mode() != ReaderSettings.Mode.SCROLL) {
            return;
        }
        layOutScroll();
        if (scroll.getViewportBounds().getHeight() <= 0) {
            return;
        }
        Position wanted = scrollWanted;
        scrollWanted = null;
        adjusting = true;
        setScrollY(yOf(wanted.chapter(), wanted.fraction()));
        adjusting = false;
        queueExtend();
    }

    private double yOf(int index, double fraction) {
        int at = Math.max(0, Math.min(chapterStarts.size() - 1, index - loadedFrom));
        double start = chapterStarts.get(at).getBoundsInParent().getMinY();
        return start + (chapterEnd(at) - start) * fraction;
    }

    /** Where the loaded chapter at that place in the list ends, in the scroll's content. */
    private double chapterEnd(int at) {
        return at + 1 < chapterStarts.size() ? chapterStarts.get(at + 1).getBoundsInParent().getMinY()
                : scrollBox.getHeight() - scrollBox.getPadding().getBottom();
    }

    private void queueExtend() {
        if (!extendQueued) {
            extendQueued = true;
            javafx.application.Platform.runLater(() -> {
                extendQueued = false;
                extendScroll();
            });
        }
    }

    /**
     * Near the end of what is set, the next chapter comes in; near the top, the one before, with
     * the scroll moved by its height so the text on screen stays still. One chapter per pass, so
     * the window never stops for long.
     */
    private void extendScroll() {
        if (settings.mode() != ReaderSettings.Mode.SCROLL || chapterStarts.isEmpty() || scrollWanted != null) {
            return;
        }
        double view = scroll.getViewportBounds().getHeight();
        if (view <= 0) {
            return;
        }
        double y = scrollY();
        double content = scroll.getContent().getLayoutBounds().getHeight();
        int loadedTo = loadedFrom + chapterStarts.size() - 1;
        adjusting = true;
        try {
            if (content - (y + view) < margin(view) && loadedTo + 1 < chapters.size()) {
                scrollBox.getChildren().addAll(scrollChapter(loadedTo + 1));
                scrollFlowsChanged();
                layOutScroll();
                setScrollY(y);
                trimScroll(true);
                queueExtend();
            } else if (y < margin(view) && loadedFrom > 0) {
                double before = chapterStarts.getFirst().getBoundsInParent().getMinY();
                loadedFrom--;
                scrollBox.getChildren().addAll(0, scrollChapter(loadedFrom));
                scrollFlowsChanged();
                layOutScroll();
                double added = chapterStarts.get(1).getBoundsInParent().getMinY() - before;
                setScrollY(y + added);
                trimScroll(false);
                queueExtend();
            }
        } finally {
            adjusting = false;
        }
    }

    /** How much text the scroll keeps set beyond the screen on each side: nearer than that, a chapter comes in. */
    private static double margin(double view) {
        return view * 2;
    }

    /**
     * Drops the chapter farthest from the one read when more than {@link #SCROLL_KEEP} are set, unless
     * what stays on that side would be less than the margin: it would come in again at once, and short
     * chapters would go in and out without end.
     */
    private void trimScroll(boolean grewBelow) {
        if (chapterStarts.size() <= SCROLL_KEEP) {
            return;
        }
        double y = scrollY();
        double view = scroll.getViewportBounds().getHeight();
        if (grewBelow) {
            double height = chapterStarts.get(1).getBoundsInParent().getMinY()
                    - chapterStarts.getFirst().getBoundsInParent().getMinY();
            if (y - height < margin(view)) {
                return;
            }
            scrollBox.getChildren().remove(0, 2);
            chapterStarts.removeFirst();
            loadedFrom++;
            scrollFlowsChanged();
            layOutScroll();
            setScrollY(y - height);
        } else {
            double content = scroll.getContent().getLayoutBounds().getHeight();
            double last = chapterEnd(chapterStarts.size() - 1) - chapterStarts.getLast().getBoundsInParent().getMinY();
            if (content - last - (y + view) < margin(view)) {
                return;
            }
            int size = scrollBox.getChildren().size();
            scrollBox.getChildren().remove(size - 2, size);
            chapterStarts.removeLast();
            scrollFlowsChanged();
            layOutScroll();
        }
    }

    private int chapterAtScroll() {
        double y = scrollY() + 1;
        int found = 0;
        for (int i = 0; i < chapterStarts.size(); i++) {
            if (chapterStarts.get(i).getBoundsInParent().getMinY() <= y) {
                found = i;
            }
        }
        return loadedFrom + found;
    }

    /** Sets the chapter in the page windows; the page is chosen once the chapter is cut. */
    private void build(double fraction) {
        pending = fraction;
        builtChapter = chapter;
        builtSettings = settings;
        EpubBook.Chapter set = chapters.get(chapter);
        ReaderSettings with = settings;
        boolean opensOnRight = opensOnRight();
        for (PageWindow window : List.of(left, right)) {
            window.setOpensOnRight(opensOnRight);
            // Side by side, the pages with an even place are on the left; alone, the first one is on the right, as in a book.
            boolean two = settings.mode() == ReaderSettings.Mode.DOUBLE;
            window.setRunning((place, number, section) -> EpubColumn.running(set, with, number, (place % 2 == 1) == two, section));
        }
        left.setColumn(column(chapter));
        right.clear();
        if (settings.mode() == ReaderSettings.Mode.DOUBLE) {
            // The page on the right comes a moment later: the left one, where the reading goes on, first.
            int built = ++builds;
            javafx.application.Platform.runLater(() -> {
                if (built == builds) {
                    setRightNow();
                }
            });
        }
        left.requestLayout();
    }

    private int builds;

    /** Sets the page on the right, when it is still to come. */
    void setRightNow() {
        if (settings.mode() == ReaderSettings.Mode.DOUBLE && right.isEmpty()) {
            right.setColumn(column(chapter));
            right.cutLike(left);
            right.showPage(page + 1);
            drawMarks();
        }
    }

    private void afterCut() {
        if (pending >= 0) {
            int count = left.pageCount();
            page = Math.min(count - 1, (int) Math.floor(pending * count));
            if (pending >= 1) {
                page = count - 1;
            }
            if (settings.mode() == ReaderSettings.Mode.DOUBLE) {
                page -= page % 2;
            }
            anchor = new Position(chapter, pending);
            anchorPage = page;
            pending = -1;
        }
        page = Math.max(0, Math.min(page, left.pageCount() - 1));
        show();
    }

    private void show() {
        left.showPage(page);
        if (settings.mode() == ReaderSettings.Mode.DOUBLE) {
            right.cutLike(left);
            right.showPage(page + 1);
        }
        fire();
    }

    @Override
    public Position position() {
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            if (scrollWanted != null) {
                return scrollWanted;
            }
            return new Position(chapter, scrollFraction());
        }
        int count = Math.max(1, left.pageCount());
        if (anchor != null && anchor.chapter() == chapter && anchorPage == page) {
            return anchor;
        }
        return new Position(chapter, (double) page / count);
    }

    private double scrollFraction() {
        int at = chapter - loadedFrom;
        if (at < 0 || at >= chapterStarts.size() || scroll.getContent() == null) {
            return 0;
        }
        double y = scrollY();
        double start = chapterStarts.get(at).getBoundsInParent().getMinY();
        double end = chapterEnd(at);
        return end <= start ? 0 : Math.max(0, Math.min(1, (y - start) / (end - start)));
    }

    @Override
    public double progress() {
        Position at = position();
        double done = at.chapter() + at.fraction();
        if (settings.mode() != ReaderSettings.Mode.SCROLL && page >= left.pageCount() - 1 && chapter == chapters.size() - 1) {
            return 1;
        }
        return Math.max(0, Math.min(1, done / chapters.size()));
    }

    @Override
    public void seek(double progress) {
        double at = Math.max(0, Math.min(0.9999, progress)) * chapters.size();
        go(new Position((int) Math.floor(at), at - Math.floor(at)));
    }

    @Override
    public String where() {
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            return "Cap. " + (chapter + 1) + " de " + chapters.size();
        }
        return "Cap. " + (chapter + 1) + " de " + chapters.size() + " · p. " + (page + 1) + " de " + Math.max(1, left.pageCount());
    }

    @Override
    public String left() {
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            return Math.round(progress() * 100) + "% do livro";
        }
        int rest = Math.max(0, left.pageCount() - 1 - page - (settings.mode() == ReaderSettings.Mode.DOUBLE ? 1 : 0));
        return rest == 0 ? "Última página do capítulo" : rest + (rest == 1 ? " página" : " páginas") + " até o fim do capítulo";
    }

    @Override
    public String chapterTitle() {
        return chapters.get(chapter).title();
    }

    @Override
    public List<Double> chapterMarks() {
        List<Double> marks = new ArrayList<>();
        for (int i = 1; i < chapters.size(); i++) {
            marks.add((double) i / chapters.size());
        }
        return marks;
    }

    @Override
    public List<Place> contents() {
        List<Place> places = new ArrayList<>();
        for (int i = 0; i < chapters.size(); i++) {
            EpubBook.Chapter chapter = chapters.get(i);
            places.add(new Place(chapter.title(), 0, share(i, 0), Mark.at(i, 0, 0)));
            List<EpubBook.Block> blocks = chapter.blocks();
            for (int b = 1; b < blocks.size(); b++) {
                EpubBook.Block block = blocks.get(b);
                if (block.role() == EpubBook.Role.SECTION) {
                    places.add(new Place(block.label().isEmpty() ? block.title() : block.label() + "  " + block.title(), 1,
                            share(i, (double) b / blocks.size()), Mark.at(i, b, 0)));
                }
            }
        }
        return places;
    }

    /** How far into the book, as its pages change with the settings. */
    private String share(int chapter, double fraction) {
        return Math.round((chapter + fraction) / chapters.size() * 100) + "%";
    }

    @Override
    public void find(String text, Consumer<List<Place>> found) {
        String wanted = Fold.plain(text);
        List<Place> places = new ArrayList<>();
        if (wanted.isBlank()) {
            found.accept(places);
            return;
        }
        for (int i = 0; i < chapters.size() && places.size() < 100; i++) {
            List<EpubBook.Block> blocks = chapters.get(i).blocks();
            for (int b = 0; b < blocks.size() && places.size() < 100; b++) {
                String body = blocks.get(b).text();
                int at = Fold.plain(body).indexOf(wanted);
                if (at >= 0) {
                    int from = Math.max(0, at - 40);
                    int to = Math.min(body.length(), at + wanted.length() + 60);
                    String passage = (from > 0 ? "…" : "") + body.substring(from, to) + (to < body.length() ? "…" : "");
                    places.add(new Place(passage, 0, "", Mark.at(i, b, at)));
                }
            }
        }
        found.accept(places);
    }

    @Override
    public int pageCount() {
        return 0;
    }

    @Override
    public int chapterCount() {
        return chapters.size();
    }

    @Override
    public int page() {
        return 0;
    }

    @Override
    public void onMove(Runnable listener) {
        listeners.add(listener);
    }

    private void fire() {
        listeners.forEach(Runnable::run);
        javafx.application.Platform.runLater(this::drawMarks);
    }

    private final SelectionLayer scrollLayer = new SelectionLayer();
    private List<Mark> marks = List.of();

    @Override
    public void setMarks(List<Mark> value) {
        marks = List.copyOf(value);
        drawMarks();
    }

    @Override
    public void onSelect(Consumer<SelectionLayer.Selected> listener) {
        left.layer.onSelect(listener);
        right.layer.onSelect(listener);
        scrollLayer.onSelect(listener);
    }

    private record Placed(Position position, String page) {
    }

    /** Where the marks are with the settings and the size the pages have now. */
    private final java.util.Map<Mark, Placed> placed = new java.util.HashMap<>();
    private List<Object> placedWith = List.of();
    /** The last chapter set only to find places in it. */
    private PageWindow measured;
    private int measuredChapter = -1;

    @Override
    public Mark here() {
        Mark found = null;
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            // The first line may be cut by the top: the one after it.
            found = scrollLayer.placeAt(scrollY() + settings.size() * 1.5);
        } else if (!left.isEmpty() && pending < 0) {
            found = left.layer.placeAt(left.top(left.isBlank(page) ? page + 1 : page));
        }
        return found == null ? Mark.at(chapter, 0, 0) : found;
    }

    @Override
    public boolean shows(Mark mark) {
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            double top = scrollLayer.topOf(mark);
            return top >= scrollY() && top <= scrollY() + scroll.getViewportBounds().getHeight();
        }
        if (mark.chapter() != chapter || left.isEmpty() || pending >= 0) {
            return false;
        }
        int at = left.pageAt(Math.max(0, left.layer.topOf(mark)));
        return at == page || settings.mode() == ReaderSettings.Mode.DOUBLE && at == page + 1;
    }

    @Override
    public Position positionOf(Mark mark) {
        if (mark.block() == 0 && mark.start() == 0) {
            return new Position(mark.chapter(), 0);
        }
        return place(mark).position();
    }

    @Override
    public String pageOf(Mark mark) {
        return place(mark).page();
    }

    @Override
    public String chapterOf(Mark mark) {
        return mark.chapter() < chapters.size() ? chapters.get(mark.chapter()).title() : "";
    }

    private Placed place(Mark mark) {
        List<Object> with = List.of(settings, columnWidth(), root.getHeight());
        if (!with.equals(placedWith)) {
            placed.clear();
            placedWith = with;
            measured = null;
        }
        if (!placed.containsKey(mark)) {
            boolean open = settings.mode() != ReaderSettings.Mode.SCROLL && mark.chapter() == builtChapter
                    && settings == builtSettings && pending < 0 && !left.isEmpty();
            PageWindow window = open ? left : measured(Math.min(chapters.size() - 1, mark.chapter()));
            // The chapter is set once for all its marks.
            java.util.stream.Stream.concat(java.util.stream.Stream.of(mark), marks.stream())
                    .filter(m -> m.chapter() == mark.chapter()).forEach(m -> placed.put(m, place(m, window)));
        }
        return placed.get(mark);
    }

    private Placed place(Mark mark, PageWindow window) {
        double top = Math.max(0, window.layer.topOf(mark));
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            double fraction = Math.max(0, top - settings.size() * 2) / Math.max(1, window.column.getHeight());
            return new Placed(new Position(mark.chapter(), fraction),
                    share(mark.chapter(), fraction));
        }
        int at = window.pageAt(top);
        return new Placed(new Position(mark.chapter(), (at + 0.5) / window.pageCount()), "p. " + window.number(at));
    }

    /** A chapter set and cut as the pages are, without being shown. */
    private PageWindow measured(int index) {
        if (measured != null && measuredChapter == index) {
            return measured;
        }
        PageWindow window = new PageWindow();
        window.setManaged(false);
        window.setOpensOnRight(opensOnRight());
        window.setColumn(column(index));
        root.getChildren().add(window);
        window.applyCss();
        window.resize(columnWidth(), left.getHeight() > 0 ? left.getHeight() : Math.max(200, root.getHeight()));
        window.layout();
        root.getChildren().remove(window);
        measured = window;
        measuredChapter = index;
        return window;
    }

    /** The underlines of the marks: of the open chapter in pages, of every chapter in the scroll. */
    private void drawMarks() {
        if (settings.mode() == ReaderSettings.Mode.SCROLL) {
            scrollLayer.drawMarks(marks);
        } else {
            List<Mark> here = marks.stream().filter(m -> m.chapter() == chapter).toList();
            left.layer.drawMarks(here);
            right.layer.drawMarks(here);
        }
    }

    /** For tests: whether a block of the open chapter is on the pages shown. */
    boolean showsBlock(int block) {
        return left.shows(block) || settings.mode() == ReaderSettings.Mode.DOUBLE && right.shows(block);
    }

    /** The paragraphs of a column that can be selected, in order. */
    private static List<TextFlow> paragraphs(Pane column) {
        List<TextFlow> flows = new ArrayList<>();
        for (Node node : column.getChildren()) {
            if (node instanceof TextFlow flow) {
                if (flow.getProperties().containsKey(SelectionLayer.BLOCK)) {
                    flows.add(flow);
                }
            } else if (node instanceof Pane pane) {
                flows.addAll(paragraphs(pane));
            }
        }
        return flows;
    }

    /**
     * A window on a chapter: the column of text moves up behind a clip, one page at a time.
     * The pages end on line boundaries, worked out from the lines of every paragraph.
     */
    private static final class PageWindow extends Pane {

        private VBox column;
        private final List<Double> breaks = new ArrayList<>();
        /** The header of a table that goes on in a page, by the page's place. */
        private final java.util.Map<Integer, EpubTableRows.Repeat> repeats = new java.util.HashMap<>();
        private int shown;
        private double laidOutWidth = -1;
        private double laidOutHeight = -1;
        private Runnable onCut = () -> {
        };
        private final Rectangle clip = new Rectangle();
        final SelectionLayer layer = new SelectionLayer();
        /** The text, behind the clip; the head and the foot of the page stay outside it. */
        private final Pane body = new Pane();
        private final Pane running = new Pane();
        private static final double HEAD = 34;
        private static final double FOOT = 26;
        private boolean opensOnRight;
        private RunningTexts texts;

        /** The head and the foot of a page: its place in the chapter, its number and the section it is in. */
        interface RunningTexts {
            EpubColumn.Running[] of(int place, int number, String section);
        }

        PageWindow() {
            body.setClip(clip);
            body.setLayoutY(HEAD);
            running.setMouseTransparent(true);
            setMinHeight(200);
            layer.attach(this);
        }

        void onCut(Runnable listener) {
            onCut = listener;
        }

        void setOpensOnRight(boolean value) {
            opensOnRight = value;
        }

        void setRunning(RunningTexts value) {
            texts = value;
        }

        void setPageWidth(double width) {
            setMinWidth(width);
            setPrefWidth(width);
            setMaxWidth(width);
        }

        boolean shows(int block) {
            if (column == null || !column.isVisible()) {
                return false;
            }
            var page = body.localToScene(clip.getBoundsInParent());
            return paragraphs(column).stream().filter(f -> Integer.valueOf(block).equals(f.getProperties().get(SelectionLayer.BLOCK)))
                    .anyMatch(f -> f.localToScene(f.getLayoutBounds()).intersects(page));
        }

        boolean isEmpty() {
            return column == null;
        }

        void clear() {
            column = null;
            breaks.clear();
            getChildren().clear();
        }

        void setColumn(VBox value) {
            column = value;
            body.getChildren().setAll(column, layer);
            getChildren().setAll(body, running);
            layer.setFlows(paragraphs(column));
            laidOutWidth = -1;
            requestLayout();
        }

        int pageCount() {
            return Math.max(1, breaks.size() - 1);
        }

        /** Where a page starts, down the column. */
        double top(int place) {
            return breaks.isEmpty() ? 0 : breaks.get(Math.max(0, Math.min(place, breaks.size() - 1)));
        }

        boolean isBlank(int place) {
            return place + 1 < breaks.size() && breaks.get(place + 1) <= breaks.get(place);
        }

        /** The place of the page with that point of the column. */
        int pageAt(double y) {
            int at = 0;
            while (at + 2 < breaks.size() && breaks.get(at + 1) <= y) {
                at++;
            }
            return at;
        }

        /** The number written on a page: the ones left blank do not count. */
        int number(int place) {
            int number = 1;
            for (int i = 0; i < place; i++) {
                number += breaks.get(i + 1) > breaks.get(i) ? 1 : 0;
            }
            return number;
        }

        void cutLike(PageWindow other) {
            breaks.clear();
            breaks.addAll(other.breaks);
            repeats.clear();
            repeats.putAll(other.repeats);
        }

        void showPage(int index) {
            shown = index;
            if (column == null) {
                return;
            }
            boolean exists = index >= 0 && index + 1 < breaks.size();
            column.setVisible(exists);
            layer.setVisible(exists);
            if (exists) {
                double top = breaks.get(index);
                EpubTableRows.Repeat repeat = repeats.get(index);
                double above = repeat == null ? 0 : repeat.height();
                column.setTranslateY(above - top);
                layer.setTranslateY(above - top);
                clip.setY(above);
                layer.clearSelection();
                clip.setHeight(breaks.get(index + 1) - top);
            }
            showRunning(exists && breaks.get(index + 1) > breaks.get(index));
        }

        private void showRunning(boolean shown) {
            running.getChildren().clear();
            if (!shown || texts == null) {
                return;
            }
            int number = number(this.shown);
            if (repeats.get(this.shown) instanceof EpubTableRows.Repeat repeat) {
                Region header = repeat.header().get();
                header.resizeRelocate(0, HEAD, getWidth(), repeat.height());
                running.getChildren().add(header);
            }
            EpubColumn.Running[] around = texts.of(this.shown, number, sectionAt(breaks.get(this.shown + 1)));
            for (int i = 0; i < 2; i++) {
                double y = i == 0 ? 14 : getHeight() - 6;
                for (Text text : around[i].texts()) {
                    double others = around[i].texts().stream().filter(t -> t != text)
                            .mapToDouble(t -> t.getLayoutBounds().getWidth() + 16).sum();
                    String words = text.getText();
                    for (int end = words.length() - 1; end > 0 && text.getLayoutBounds().getWidth() > getWidth() - others; end--) {
                        text.setText(words.substring(0, end).stripTrailing() + "…");
                    }
                    double room = getWidth() - text.getLayoutBounds().getWidth();
                    text.setX(Math.round(text == around[i].left() ? 0 : text == around[i].right() ? room : room / 2));
                    text.setY(y);
                    running.getChildren().add(text);
                }
            }
        }

        /** The last section that starts before the end of the page, or null. */
        private String sectionAt(double end) {
            String section = null;
            for (Node child : column.getChildren()) {
                if (child.getBoundsInParent().getMinY() >= end) {
                    break;
                }
                section = child.getProperties().get(EpubColumn.SECTION) instanceof String s ? s : section;
            }
            return section;
        }

        /** The window takes the room it is given; the column's height must not push the page. */
        @Override
        protected double computePrefHeight(double width) {
            return 200;
        }

        @Override
        protected void layoutChildren() {
            if (column == null) {
                return;
            }
            double width = getWidth();
            double height = getHeight() - HEAD - FOOT;
            column.resizeRelocate(0, 0, width, column.prefHeight(width));
            column.layout();
            clip.setWidth(width);
            if (width != laidOutWidth || height != laidOutHeight) {
                laidOutWidth = width;
                laidOutHeight = height;
                cut(height);
                showPage(shown);
                onCut.run();
            }
        }

        /** Each page ends at the last line that fits whole. */
        private void cut(double height) {
            breaks.clear();
            repeats.clear();
            java.util.NavigableMap<Double, EpubTableRows.Repeat> rows = new java.util.TreeMap<>();
            List<Double> lines = new ArrayList<>();
            List<Double> forced = new ArrayList<>();
            List<Double> starts = new ArrayList<>();
            for (Node child : column.getChildren()) {
                double top = child instanceof TextFlow ? child.getBoundsInParent().getMinY() : child.getLayoutY();
                if (child.getProperties().get(EpubTableRows.REPEAT) instanceof EpubTableRows.Repeat repeat) {
                    rows.put(top, repeat);
                }
                // The room over an opening belongs to its page.
                double above = VBox.getMargin(child) == null ? 0 : VBox.getMargin(child).getTop();
                if (child.getStyleClass().contains(EpubColumn.PAGE_START) && top - above > 1) {
                    forced.add(top - above);
                    starts.add(top - above);
                }
                if (child.getStyleClass().contains(EpubColumn.PAGE_END)) {
                    forced.add(child.getBoundsInParent().getMaxY());
                }
                // A heading keeps with what comes next: no heading alone at the foot of a page.
                if (child.getStyleClass().contains(EpubColumn.KEEP)) {
                    continue;
                }
                if (child instanceof TextFlow flow) {
                    double lineHeight = lineHeight(flow);
                    double inner = flow.getHeight() - flow.getPadding().getTop() - flow.getPadding().getBottom();
                    int count = Math.max(1, (int) Math.round(inner / lineHeight));
                    double step = inner / count;
                    for (int i = 1; i <= count; i++) {
                        lines.add(top + flow.getPadding().getTop() + step * i);
                    }
                } else {
                    // Its own height: a cell over many rows goes past its row.
                    lines.add(child.getLayoutY() + child.getLayoutBounds().getMaxY());
                }
            }
            double end = column.getHeight();
            breaks.add(0.0);
            if (opensOnRight) {
                breaks.add(0.0);
            }
            double page = Math.max(120, height);
            double top = 0;
            // The lines come in order down the column: each page only looks past the last one.
            int next = 0;
            while (top < end - 1) {
                double from = top;
                double stop = forced.stream().filter(f -> f > from + 1).findFirst().orElse(end);
                var row = rows.ceilingEntry(top - 1);
                // In the middle of a table, its header comes again on top.
                EpubTableRows.Repeat repeat = row != null && row.getKey() < top + 1 ? row.getValue() : null;
                if (repeat != null && repeat.height() < page / 2) {
                    repeats.put(breaks.size() - 1, repeat);
                } else {
                    repeat = null;
                }
                double limit = Math.min(top + page - (repeat == null ? 0 : repeat.height()), stop);
                double best = -1;
                while (next < lines.size() && lines.get(next) <= top + 1) {
                    next++;
                }
                for (int k = next; k < lines.size() && lines.get(k) <= limit + 0.5; k++) {
                    best = lines.get(k);
                }
                if (best < 0) {
                    best = Math.min(end, limit);
                }
                if (limit >= stop) {
                    best = stop;
                }
                breaks.add(best);
                if (opensOnRight && starts.contains(best) && breaks.size() % 2 == 1) {
                    breaks.add(best);
                }
                top = best;
            }
            if (breaks.size() == 1) {
                breaks.add(Math.max(1, end));
            }
        }

        private static double lineHeight(TextFlow flow) {
            for (Node node : flow.getChildren()) {
                if (node instanceof Text text) {
                    Text probe = new Text("Ag");
                    probe.setFont(text.getFont());
                    return probe.getLayoutBounds().getHeight() + flow.getLineSpacing();
                }
            }
            return 20;
        }
    }
}
