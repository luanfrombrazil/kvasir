package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.pdf.PdfPictures;
import io.github.luanfrombrazil.kvasir.text.Fold;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * A PDF in the reader: its pages as sheets of paper, one, two side by side, or all in a
 * column. Pages are drawn in the background and only the ones near the reading are kept.
 */
final class PdfPages implements Pages {

    private static final int KEPT = 12;
    private static final float DPI = 144;
    /** For pages shown bigger than they are drawn at {@link #DPI}. */
    private static final float SHARP_DPI = 216;
    private static final double GAP = 24;
    /** How long closing waits for the page being drawn, in seconds. */
    private static final int CLOSING = 5;

    /** Read only by the painter: PDFBox is not made to be read by two threads at once. */
    private final PDDocument document;
    private final PDFRenderer renderer;
    /** What the screen needs of each page, read when the file opens, so it never reads the document. */
    private final List<Shape> shapes;
    private final int count;
    private final List<Place> outline = new ArrayList<>();
    private final StackPane root = new StackPane();
    private final HBox spread = new HBox(GAP);
    /** Holds the pages when they are bigger than the reader, to scroll over them. */
    private final StackPane desk = new StackPane();
    private final ScrollPane deskScroll = new ScrollPane(desk);
    private final VBox column = new VBox(GAP);
    private final ScrollPane scroll = new ScrollPane(column);
    private final List<StackPane> sheets = new ArrayList<>();
    private final Map<Integer, Drawn> images = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Drawn> eldest) {
            return size() > KEPT;
        }
    };

    private record Drawn(Image image, float dpi) {
    }

    private float dpi = DPI;
    private View view = View.PLAIN;
    private double zoom = 1;
    /** The column is being built again: where it scrolls meanwhile is not the reading moving. */
    private boolean placing;
    private final javafx.animation.PauseTransition resized = new javafx.animation.PauseTransition(
            javafx.util.Duration.millis(100));
    private final java.util.Set<Integer> drawing = new java.util.HashSet<>();
    private final Map<Integer, List<Consumer<Image>>> waiting = new java.util.HashMap<>();
    private final ExecutorService painter = PdfPictures.painter("reader-pdf");
    private final List<Runnable> listeners = new ArrayList<>();
    private ReaderSettings settings = ReaderSettings.DEFAULT;
    /** The page shown, from 0. */
    private int page;
    /** Wider than tall: slides, never two side by side, and with the presenter mode. */
    private final boolean slides;
    private boolean presenting;

    /** The layers over the pages on screen, where the text is selected and the marks are drawn. */
    private final List<PdfTextLayer> layers = new ArrayList<>();
    private final Map<Integer, PdfText.Page> texts = new java.util.HashMap<>();
    private final Map<Integer, List<Consumer<PdfText.Page>>> textWaiting = new java.util.HashMap<>();
    private List<Mark> marks = List.of();
    private Consumer<SelectionLayer.Selected> onSelect = s -> {
    };

    private final PdfTextLayer.Source textSource = new PdfTextLayer.Source() {
        @Override
        public void text(int index, Consumer<PdfText.Page> then) {
            PdfText.Page ready = texts.get(index);
            if (ready != null) {
                then.accept(ready);
                return;
            }
            List<Consumer<PdfText.Page>> callers = textWaiting.get(index);
            if (callers != null) {
                callers.add(then);
                return;
            }
            textWaiting.put(index, new ArrayList<>(List.of(then)));
            // The text is read on the thread that draws the pages: PDFBox reads one thing at a time.
            painter.submit(() -> {
                PdfText.Page read;
                try {
                    read = PdfText.read(document, index);
                } catch (IOException | RuntimeException e) {
                    read = PdfText.Page.EMPTY;
                }
                PdfText.Page page = read;
                Platform.runLater(() -> {
                    texts.put(index, page);
                    List<Consumer<PdfText.Page>> waiting = textWaiting.remove(index);
                    if (waiting != null) {
                        waiting.forEach(caller -> caller.accept(page));
                    }
                });
            });
        }

        @Override
        public List<Mark> marks() {
            return marks;
        }

        @Override
        public void selecting(PdfTextLayer layer) {
            layers.stream().filter(other -> other != layer).forEach(PdfTextLayer::clearSelection);
        }

        @Override
        public void selected(PdfTextLayer layer, SelectionLayer.Selected selection) {
            onSelect.accept(selection);
        }
    };

    @Override
    public void setMarks(List<Mark> value) {
        marks = List.copyOf(value);
        layers.forEach(PdfTextLayer::drawMarks);
    }

    @Override
    public void onSelect(Consumer<SelectionLayer.Selected> listener) {
        onSelect = listener;
    }

    /**
     * A page as the screen lays it out.
     *
     * @param ratio   its height over its width, turned by its rotation
     * @param longest the longest side of its crop box, in points
     */
    record Shape(double ratio, double longest) {
    }

    /** The shape of each page, read once: the document is read by the painter afterwards. */
    static List<Shape> shapes(PDDocument document) {
        List<Shape> shapes = new ArrayList<>();
        // By index, as the painter draws them, and not by walking the tree, which a broken file counts otherwise.
        for (int i = 0; i < document.getNumberOfPages(); i++) {
            PDPage each = document.getPage(i);
            var box = each.getCropBox();
            shapes.add(new Shape(ratio(each), Math.max(1, Math.max(box.getWidth(), box.getHeight()))));
        }
        return List.copyOf(shapes);
    }

    PdfPages(Path file) throws IOException {
        // All the document is read here, before the painter starts: then only by it.
        document = Loader.loadPDF(file.toFile());
        renderer = new PDFRenderer(document);
        shapes = shapes(document);
        count = Math.max(1, shapes.size());
        if (document.getDocumentCatalog().getDocumentOutline() != null) {
            readOutline(document.getDocumentCatalog().getDocumentOutline(), 0);
        }
        slides = !shapes.isEmpty() && shapes.getFirst().ratio() < 1 / 1.15;
        spread.setAlignment(Pos.CENTER);
        spread.setMinWidth(0);
        root.setMinWidth(0);
        column.setAlignment(Pos.TOP_CENTER);
        column.setPadding(new Insets(32, 0, 120, 0));
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("reader-scroll");
        deskScroll.setFitToWidth(true);
        deskScroll.setFitToHeight(true);
        deskScroll.getStyleClass().add("reader-scroll");
        // The keys stay with the reader after a press on the page, so the arrows still turn it.
        desk.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, javafx.event.Event::consume);
        scroll.vvalueProperty().addListener((o, a, b) -> {
            if (scrolling() && !placing) {
                page = pageAtScroll();
                drawAround(page);
                fire();
            }
        });
        resized.setOnFinished(e -> {
            if (scrolling() && page < sheets.size()
                    && Math.abs(size(page, false)[0] - sheets.get(page).getMinWidth()) > 1) {
                rebuildColumn(true);
            }
        });
        javafx.beans.value.ChangeListener<Number> resize = (o, a, b) -> {
            if (scrolling()) {
                resized.playFromStart();
            } else {
                show();
            }
        };
        root.heightProperty().addListener(resize);
        root.widthProperty().addListener(resize);
    }

    @Override
    public boolean canTurn() {
        return true;
    }

    @Override
    public View view() {
        return view;
    }

    @Override
    public void setView(View value) {
        view = value;
        zoom = 1;
        deskScroll.setVvalue(0);
        resize(false);
    }

    @Override
    public Fit nextFit() {
        return view.fit() == Fit.HEIGHT && zoom == 1 ? Fit.WIDTH : Fit.HEIGHT;
    }

    @Override
    public void zoom(double times) {
        zoom = Math.max(0.4, Math.min(4, zoom * times));
        // Back at the size of the fit, which the steps of the zoom only come close to.
        if (Math.abs(zoom - 1) < 0.02) {
            zoom = 1;
        }
        resize(true);
    }

    private void resize(boolean samePlace) {
        if (scrolling()) {
            rebuildColumn(samePlace);
        } else {
            show();
        }
        fire();
    }

    private double shape(int index) {
        double ratio = index < shapes.size() ? shapes.get(index).ratio() : Math.sqrt(2);
        return view.turns() % 2 == 0 ? ratio : 1 / ratio;
    }

    /** The width and the height of the sheet of a page: turned, fitted and zoomed. */
    private double[] size(int index, boolean two) {
        double room = root.getWidth() > 0 ? root.getWidth() : 1100;
        double width;
        double height = Double.MAX_VALUE;
        if (view.fit() != null) {
            width = Math.max(200, two ? (room - 3 * GAP) / 2 : room - 2 * GAP);
            if (view.fit() == Fit.HEIGHT) {
                height = Math.max(200, root.getHeight() - 2 * GAP);
            }
        } else if (scrolling()) {
            width = Math.max(320, settings.margins().columnFor(room - 64));
        } else {
            // The margins narrow the page; a page taller than the window is limited by its height instead.
            width = Math.max(200, settings.margins().columnFor((root.getWidth() - 160) / (two ? 2 : 1)));
            height = Math.max(200, root.getHeight() - 64);
        }
        double ratio = shape(index);
        double h = Math.min(height, width * ratio) * zoom;
        return new double[]{h / ratio, h};
    }

    /** Pages shown much bigger than they were drawn are drawn again, with more dots. */
    private void chooseDpi(int index, double[] size) {
        double points = index < shapes.size() ? shapes.get(index).longest() : 842;
        double longest = Math.max(size[0], size[1]) * javafx.stage.Screen.getPrimary().getOutputScaleX();
        dpi = longest / points * 72 > DPI * 1.05 ? SHARP_DPI : DPI;
    }

    /**
     * Height over width of the page as PDFBox draws it: its crop box, turned by the page's
     * rotation. A page turned on its side would otherwise be squeezed into the wrong shape.
     */
    static double ratio(PDPage page) {
        var box = page.getCropBox();
        double width = Math.max(1, box.getWidth());
        double height = Math.max(1, box.getHeight());
        int rotation = ((page.getRotation() % 360) + 360) % 360;
        return rotation == 90 || rotation == 270 ? width / height : height / width;
    }

    private void readOutline(PDOutlineNode node, int depth) {
        for (PDOutlineItem item : node.children()) {
            try {
                PDPage target = item.findDestinationPage(document);
                int index = target == null ? -1 : document.getPages().indexOf(target);
                if (index < 0 && item.getDestination() instanceof PDPageDestination destination) {
                    index = destination.retrievePageNumber();
                }
                if (index >= 0) {
                    outline.add(new Place(String.valueOf(item.getTitle()).strip(), depth, String.valueOf(index + 1),
                            Mark.at(index, 0, 0)));
                }
            } catch (IOException ignored) {
                // an outline entry without a page is left out
            }
            if (depth < 2) {
                readOutline(item, depth + 1);
            }
        }
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void apply(ReaderSettings value) {
        if (value.margins() != settings.margins()) {
            // Choosing the margins is choosing the size of the page.
            view = new View(null, view.turns());
            zoom = 1;
        }
        settings = value;
        if (scrolling()) {
            int at = page;
            buildColumn();
            root.getChildren().setAll(scroll);
            Platform.runLater(() -> scrollToPage(at));
        } else {
            show();
        }
        fire();
    }

    private void buildColumn() {
        sheets.clear();
        layers.clear();
        column.getChildren().clear();
        chooseDpi(page, size(page, false));
        for (int i = 0; i < count; i++) {
            double[] size = size(i, false);
            StackPane sheet = sheet(size[0], size[1], i);
            sheets.add(sheet);
            column.getChildren().add(sheet);
        }
        drawAround(page);
    }

    /** The column with its pages in another size, at the same page, and at the same place in it or at its top. */
    private void rebuildColumn(boolean samePlace) {
        int at = page;
        double into = 0;
        if (samePlace && at < sheets.size()) {
            double y = scroll.getVvalue() * Math.max(0, column.getHeight() - scroll.getViewportBounds().getHeight());
            into = (y + GAP - sheets.get(at).getLayoutY()) / sheets.get(at).getMinHeight();
        }
        placing = true;
        buildColumn();
        scrollToPage(at, into);
        placing = false;
    }

    /** The paper, the picture and the text of the page, which turn together inside the sheet. */
    private static StackPane face(StackPane sheet) {
        return (StackPane) sheet.getChildren().getFirst();
    }

    private static Image picture(StackPane sheet) {
        return face(sheet).getChildren().stream().filter(ImageView.class::isInstance)
                .map(v -> ((ImageView) v).getImage()).findFirst().orElse(null);
    }

    /** The picture of the page goes over the paper, under the text layer. */
    private static void setPicture(StackPane sheet, Image image) {
        StackPane face = face(sheet);
        face.getChildren().removeIf(ImageView.class::isInstance);
        ImageView view = new ImageView(image);
        view.setFitWidth(face.getMinWidth());
        view.setFitHeight(face.getMinHeight());
        view.setSmooth(true);
        face.getChildren().add(1, view);
    }

    /** A sheet of paper; with a page index, the layer to select and mark its text goes on top. */
    private StackPane sheet(double width, double height, int index) {
        boolean side = view.turns() % 2 == 1;
        double faceWidth = side ? height : width;
        double faceHeight = side ? width : height;
        StackPane face = new StackPane(new Rectangle(faceWidth, faceHeight, Palette.READER_PAPER));
        if (index >= 0) {
            PdfTextLayer layer = new PdfTextLayer(index, textSource);
            layers.add(layer);
            face.getChildren().add(layer);
        }
        face.setMinSize(faceWidth, faceHeight);
        face.setMaxSize(faceWidth, faceHeight);
        face.setRotate(-90 * view.turns());
        StackPane sheet = new StackPane(face);
        sheet.setEffect(new DropShadow(18, 0, 6, Palette.SHADOW));
        sheet.setMinSize(width, height);
        sheet.setMaxSize(width, height);
        return sheet;
    }

    /** One or two pages, as big as the window allows. */
    private void show() {
        if (scrolling()) {
            return;
        }
        if (presenting) {
            showPresenter();
            return;
        }
        boolean wasShowing = (root.getChildren().contains(spread) || root.getChildren().contains(deskScroll))
                && !spread.getChildren().isEmpty()
                && spread.getChildren().stream().allMatch(sheet -> picture((StackPane) sheet) != null);
        boolean two = !slides && settings.mode() == ReaderSettings.Mode.DOUBLE;
        chooseDpi(page, size(page, two));
        long request = ++shown;
        layers.clear();
        List<StackPane> next = new ArrayList<>();
        int[] missing = {0};
        for (int i = page; i < Math.min(count, page + (two ? 2 : 1)); i++) {
            double[] size = size(i, two);
            StackPane sheet = sheet(size[0], size[1], i);
            int index = i;
            Drawn drawn = images.get(index);
            if (drawn != null) {
                setPicture(sheet, drawn.image());
                if (drawn.dpi() < dpi) {
                    draw(index, done -> setPicture(sheet, done));
                }
            } else {
                missing[0]++;
                draw(index, done -> {
                    if (request != shown || picture(sheet) != null) {
                        return;
                    }
                    setPicture(sheet, done);
                    if (--missing[0] == 0 && !spread.getChildren().equals(next)) {
                        put(next);
                    }
                    spread.requestLayout();
                });
            }
            next.add(sheet);
        }
        // After the pictures, so the painter draws the pages before reading their text.
        layers.forEach(PdfTextLayer::readText);
        // The pages on screen stay until the new ones are drawn, so moving through the book does
        // not flash empty paper; the first opening, or a page that takes long, shows the sheets at once.
        if (missing[0] == 0 || !wasShowing) {
            put(next);
        } else {
            javafx.animation.PauseTransition late = new javafx.animation.PauseTransition(javafx.util.Duration.millis(350));
            late.setOnFinished(e -> {
                if (request == shown && !spread.getChildren().equals(next)) {
                    put(next);
                }
            });
            late.play();
        }
        drawAround(page);
    }

    /** Puts the sheets on screen: in the middle of the reader, or to be scrolled when they do not fit. */
    private void put(List<StackPane> next) {
        spread.getChildren().setAll(next);
        double width = next.stream().mapToDouble(StackPane::getMinWidth).sum() + GAP * (next.size() - 1);
        double height = next.stream().mapToDouble(StackPane::getMinHeight).max().orElse(0);
        boolean fits = width <= root.getWidth() && height <= root.getHeight();
        if (!fits) {
            desk.setMinSize(width > root.getWidth() ? width + 2 * GAP : 0, height > root.getHeight() ? height + 2 * GAP : 0);
            if (!desk.getChildren().contains(spread)) {
                desk.getChildren().setAll(spread);
            }
        }
        Node shownIn = fits ? spread : deskScroll;
        if (root.getChildren().size() != 1 || root.getChildren().getFirst() != shownIn) {
            root.getChildren().setAll(shownIn);
        }
    }

    /** Counts the pages asked for; a page drawn for an older request is not put on screen. */
    private long shown;

    private boolean scrolling() {
        return !presenting && settings.mode() == ReaderSettings.Mode.SCROLL;
    }

    @Override
    public boolean canPresent() {
        return slides;
    }

    @Override
    public boolean presenting() {
        return presenting;
    }

    @Override
    public void setPresenting(boolean on) {
        presenting = on;
        apply(settings);
    }

    /** The slide big at the left; at the right the next one, small, and the notes of the slide under it. */
    private void showPresenter() {
        double gap = 24;
        double rightWidth = Math.max(180, root.getWidth() * 0.26);
        double height = Math.max(200, root.getHeight() - 64);
        double leftWidth = Math.max(240, root.getWidth() - rightWidth - gap - 96);
        StackPane current = slideSheet(page, leftWidth, height);
        VBox side = new VBox(16);
        side.setPrefWidth(rightWidth);
        side.setMaxWidth(rightWidth);
        if (page + 1 < count) {
            side.getChildren().add(slideSheet(page + 1, rightWidth, height / 3));
        }
        VBox notes = new VBox(10);
        notes.getStyleClass().add("presenter-notes");
        int shownPage = page;
        painter.submit(() -> {
            List<String> read = notes(shownPage);
            Platform.runLater(() -> {
                for (String note : read) {
                    javafx.scene.control.Label label = new javafx.scene.control.Label(note);
                    label.setWrapText(true);
                    label.getStyleClass().add("presenter-note");
                    notes.getChildren().add(label);
                }
            });
        });
        ScrollPane notesScroll = new ScrollPane(notes);
        notesScroll.setFitToWidth(true);
        notesScroll.getStyleClass().add("reader-scroll");
        VBox.setVgrow(notesScroll, javafx.scene.layout.Priority.ALWAYS);
        side.getChildren().add(notesScroll);
        HBox stage = new HBox(gap, current, side);
        stage.setAlignment(Pos.CENTER);
        stage.setPadding(new Insets(32, 48, 32, 48));
        root.getChildren().setAll(stage);
        drawAround(page);
    }

    /** One page fitted into the box, drawn as soon as it is ready. */
    private StackPane slideSheet(int index, double maxWidth, double maxHeight) {
        double ratio = shape(index);
        double h = Math.min(maxHeight, maxWidth * ratio);
        StackPane sheet = sheet(h / ratio, h, -1);
        draw(index, done -> setPicture(sheet, done));
        return sheet;
    }

    /** The comments left on the page: the text of its annotations. Only on the painter. */
    private List<String> notes(int index) {
        List<String> notes = new ArrayList<>();
        try {
            for (var annotation : document.getPage(index).getAnnotations()) {
                String text = annotation.getContents();
                if (text != null && !text.isBlank()) {
                    notes.add(text.strip());
                }
            }
        } catch (IOException ignored) {
            // a page whose annotations cannot be read has no notes
        }
        return notes;
    }

    private void drawAround(int center) {
        if (scrolling()) {
            // The pages left far behind let go of their pictures.
            for (int i = 0; i < sheets.size(); i++) {
                if (Math.abs(i - center) > KEPT / 2 && picture(sheets.get(i)) != null) {
                    face(sheets.get(i)).getChildren().removeIf(ImageView.class::isInstance);
                }
            }
        }
        for (int i = Math.max(0, center - 1); i < Math.min(count, center + 3); i++) {
            int index = i;
            if (scrolling() && index < sheets.size()) {
                StackPane sheet = sheets.get(index);
                Drawn drawn = images.get(index);
                if (drawn != null && picture(sheet) == null) {
                    setPicture(sheet, drawn.image());
                }
                if (drawn == null ? picture(sheet) == null : drawn.dpi() < dpi) {
                    draw(index, done -> setPicture(sheet, done));
                }
                layers.get(index).readText();
            } else if (!images.containsKey(index)) {
                draw(index, done -> {
                });
            }
        }
    }

    private void draw(int index, Consumer<Image> then) {
        Drawn ready = images.get(index);
        if (ready != null && ready.dpi() >= dpi) {
            then.accept(ready.image());
            return;
        }
        // A page already being drawn keeps every caller, so none is left without its picture.
        waiting.computeIfAbsent(index, i -> new ArrayList<>()).add(then);
        if (!drawing.add(index)) {
            return;
        }
        float drawnAt = dpi;
        painter.submit(() -> {
            try {
                Image image = PdfPictures.page(renderer, index, drawnAt);
                Platform.runLater(() -> {
                    drawing.remove(index);
                    images.put(index, new Drawn(image, drawnAt));
                    List<Consumer<Image>> callers = waiting.remove(index);
                    if (callers != null) {
                        callers.forEach(caller -> caller.accept(image));
                        if (drawnAt < dpi) {
                            // The pages grew while this one was being drawn.
                            drawAround(page);
                            if (!scrolling()) {
                                show();
                            }
                        }
                    }
                });
            } catch (IOException | RuntimeException e) {
                Platform.runLater(() -> {
                    drawing.remove(index);
                    waiting.remove(index);
                });
            }
        });
    }

    @Override
    public void next() {
        if (scrolling()) {
            scrollToPage(Math.min(count - 1, page + 1));
            return;
        }
        int step = !slides && !presenting && settings.mode() == ReaderSettings.Mode.DOUBLE ? 2 : 1;
        if (page + step < count) {
            page += step;
            deskScroll.setVvalue(0);
            show();
            fire();
        }
    }

    @Override
    public void previous() {
        if (scrolling()) {
            scrollToPage(Math.max(0, page - 1));
            return;
        }
        int step = !slides && !presenting && settings.mode() == ReaderSettings.Mode.DOUBLE ? 2 : 1;
        if (page > 0) {
            page = Math.max(0, page - step);
            // Going back, a page that does not fit comes up at its end, where the reading came from.
            deskScroll.setVvalue(1);
            show();
            fire();
        }
    }

    private void scrollToPage(int index) {
        scrollToPage(index, 0);
    }

    private void scrollToPage(int index, double into) {
        if (sheets.isEmpty()) {
            return;
        }
        scroll.applyCss();
        scroll.layout();
        double content = column.getHeight();
        double view = scroll.getViewportBounds().getHeight();
        StackPane sheet = sheets.get(Math.max(0, Math.min(index, sheets.size() - 1)));
        double y = sheet.getLayoutY() - GAP + into * sheet.getMinHeight();
        page = index;
        scroll.setVvalue(content > view ? Math.max(0, Math.min(1, y / (content - view))) : 0);
        fire();
    }

    private int pageAtScroll() {
        double content = column.getHeight();
        double view = scroll.getViewportBounds().getHeight();
        double y = scroll.getVvalue() * Math.max(0, content - view) + view / 3;
        int found = 0;
        for (int i = 0; i < sheets.size(); i++) {
            if (sheets.get(i).getBoundsInParent().getMinY() <= y) {
                found = i;
            }
        }
        return found;
    }

    @Override
    public void go(Position position) {
        page = (int) Math.max(0, Math.min(count - 1, Math.round(position.fraction())));
        if (!slides && !presenting && settings.mode() == ReaderSettings.Mode.DOUBLE) {
            page -= page % 2;
        }
        if (scrolling()) {
            int at = page;
            Platform.runLater(() -> scrollToPage(at));
        } else {
            deskScroll.setVvalue(0);
            show();
        }
        fire();
    }

    @Override
    public Position position() {
        return new Position(outlineIndex(), page);
    }

    private int outlineIndex() {
        return outlineIndex(page);
    }

    private int outlineIndex(int page) {
        int found = -1;
        for (int i = 0; i < outline.size(); i++) {
            if (outline.get(i).at().chapter() <= page) {
                found = i;
            }
        }
        return Math.max(0, found);
    }

    @Override
    public double progress() {
        return count <= 1 ? 1 : (double) page / (count - 1);
    }

    @Override
    public void seek(double progress) {
        go(new Position(0, Math.round(Math.max(0, Math.min(1, progress)) * (count - 1))));
    }

    @Override
    public String where() {
        boolean two = !slides && !presenting && settings.mode() == ReaderSettings.Mode.DOUBLE && page + 1 < count;
        return (page + 1) + (two ? "–" + (page + 2) : "") + " de " + count;
    }

    @Override
    public String left() {
        int index = outlineIndex();
        if (outline.isEmpty()) {
            return Math.round(progress() * 100) + "%";
        }
        int end = count;
        for (int i = index + 1; i < outline.size(); i++) {
            int start = outline.get(i).at().chapter();
            if (start > page) {
                end = start;
                break;
            }
        }
        int rest = Math.max(0, end - page - 1);
        return rest == 0 ? "Última página do capítulo" : rest + (rest == 1 ? " página" : " páginas") + " até o fim do capítulo";
    }

    @Override
    public String chapterTitle() {
        return outline.isEmpty() ? "" : outline.get(outlineIndex()).title().strip();
    }

    @Override
    public Mark here() {
        return Mark.at(page, 0, 0);
    }

    @Override
    public boolean shows(Mark mark) {
        boolean two = !slides && !presenting && settings.mode() == ReaderSettings.Mode.DOUBLE;
        return mark.chapter() == page || two && mark.chapter() == page + 1;
    }

    /** The marks of a PDF keep the page, from 0, as their chapter. */
    @Override
    public Position positionOf(Mark mark) {
        return new Position(outlineIndex(mark.chapter()), mark.chapter());
    }

    @Override
    public String pageOf(Mark mark) {
        return "p. " + (mark.chapter() + 1);
    }

    @Override
    public String chapterOf(Mark mark) {
        return outline.isEmpty() ? "" : outline.get(outlineIndex(mark.chapter())).title().strip();
    }

    @Override
    public List<Double> chapterMarks() {
        return outline.stream().filter(p -> p.depth() == 0)
                .map(p -> (double) p.at().chapter() / Math.max(1, count - 1)).toList();
    }

    @Override
    public List<Place> contents() {
        return outline;
    }

    @Override
    public void find(String text, Consumer<List<Place>> found) {
        String wanted = Fold.plain(text);
        if (wanted.isBlank()) {
            found.accept(List.of());
            return;
        }
        // PDFBox reads one thing at a time: the search waits in line with the pages being drawn.
        painter.submit(() -> {
            List<Place> places = new ArrayList<>();
            {
                try {
                    PDFTextStripper stripper = new PDFTextStripper();
                    for (int i = 0; i < count && places.size() < 100 && !Thread.currentThread().isInterrupted(); i++) {
                        stripper.setStartPage(i + 1);
                        stripper.setEndPage(i + 1);
                        String body = stripper.getText(document).replaceAll("\\s+", " ");
                        int at = Fold.plain(body).indexOf(wanted);
                        if (at >= 0) {
                            int from = Math.max(0, at - 40);
                            int to = Math.min(body.length(), at + wanted.length() + 60);
                            places.add(new Place((from > 0 ? "…" : "") + body.substring(from, to) + "…", 0, "", Mark.at(i, 0, 0)));
                        }
                    }
                } catch (IOException | RuntimeException ignored) {
                    // what was found so far is shown
                }
            }
            Platform.runLater(() -> found.accept(places));
        });
    }

    @Override
    public int pageCount() {
        return count;
    }

    @Override
    public int chapterCount() {
        return 0;
    }

    @Override
    public int page() {
        return page + 1;
    }

    @Override
    public void onMove(Runnable listener) {
        listeners.add(listener);
    }

    private void fire() {
        listeners.forEach(Runnable::run);
    }

    @Override
    public void close() {
        // What waits in line is dropped and a search stops; the page being drawn ends before the file
        // closes, so that the file is free when the tab is. One that takes longer is closed under it.
        painter.shutdownNow();
        try {
            painter.awaitTermination(CLOSING, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        try {
            document.close();
        } catch (IOException ignored) {
            // the file is only read
        }
    }
}
