package io.github.luanfrombrazil.kvasir.note;

import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shows the pages of a PDF, with zoom and export. Every page gets its sheet, of its own size, at
 * once; only the sheets on screen are drawn, in the background, so a long document opens as fast
 * as a short one. A new version of the same file keeps the old pictures until the new ones are ready.
 */
public final class PdfView extends BorderPane {

    private static final float DPI = 130;
    /** How many pages keep their picture; the others are drawn again when they come back on screen. */
    private static final int KEPT = 16;

    /**
     * PDFBox warns, once and harmlessly, when it cannot free file memory early. The warning
     * depends on how the program is started (Maven, an IDE, the installer), so it is muted here.
     * The logger is kept in a field because Java forgets loggers nobody holds.
     */
    private static final java.util.logging.Logger PDFBOX_MEMORY_WARNING =
            java.util.logging.Logger.getLogger("org.apache.pdfbox.io.IOUtils");

    static {
        PDFBOX_MEMORY_WARNING.setLevel(java.util.logging.Level.OFF);
    }

    /** PDFBox reads one thing at a time: every view draws its pages on this one thread, in order. */
    private static final ExecutorService PAINTER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "note-pdf");
        thread.setDaemon(true);
        return thread;
    });

    private static final double MIN_ZOOM = 0.25;
    private static final double MAX_ZOOM = 3;
    private static final double ZOOM_STEP = 1.15;
    private static final double INITIAL_ZOOM = 0.7;

    private final VBox pages = new VBox(10);
    private final ScrollPane scroll = new ScrollPane(pages);
    private final HBox toolbar;
    private final Label zoomLabel = new Label();
    private double zoom = INITIAL_ZOOM;
    private final ToggleButton fitButton = new ToggleButton("Ajustar à largura");
    private final Button maximize;
    private boolean fitWidth = true;
    private Path current;

    /** Read and closed only on the painter thread. */
    private PDDocument document;
    /** Changes with each file shown; work for an older one is dropped. */
    private volatile long generation;
    /** The size of each page's picture, in pixels at {@link #DPI}: {width, height}. */
    private List<double[]> sizes = List.of();
    /** The generation each sheet's picture belongs to; -1 for none. */
    private final List<Long> drawnFor = new ArrayList<>();
    private final Set<Integer> queued = new HashSet<>();
    /** Pages with a picture, the most recently seen last. */
    private final LinkedHashSet<Integer> kept = new LinkedHashSet<>();
    /** The view left the window and let its document go. */
    private boolean released;
    private PointHandler onPoint;
    private List<SyncTex.Area> marked = List.of();

    public PdfView() {
        pages.setAlignment(Pos.TOP_CENTER);
        scroll.setFitToWidth(true);
        scroll.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> {
            if (e.isControlDown()) {
                setManualZoom(zoom * (e.getDeltaY() > 0 ? ZOOM_STEP : 1 / ZOOM_STEP));
                e.consume();
            }
        });
        scroll.vvalueProperty().addListener((o, a, b) -> drawVisible());
        pages.setOnMouseClicked(this::pointed);

        Button out = smallButton(io.github.luanfrombrazil.kvasir.ui.Icons.icon("minus", 14), "Diminuir");
        out.setOnAction(e -> setManualZoom(zoom / ZOOM_STEP));
        Button in = smallButton(io.github.luanfrombrazil.kvasir.ui.Icons.icon("plus", 14), "Aumentar");
        in.setOnAction(e -> setManualZoom(zoom * ZOOM_STEP));
        fitButton.setSelected(true);
        fitButton.setGraphic(io.github.luanfrombrazil.kvasir.ui.Icons.icon("maximize", 13));
        fitButton.setText(null);
        fitButton.setTooltip(new javafx.scene.control.Tooltip("Ajustar à largura"));
        fitButton.getStyleClass().add("icon-button");
        fitButton.setOnAction(e -> {
            fitWidth = fitButton.isSelected();
            fitToWidth();
        });
        maximize = smallButton(io.github.luanfrombrazil.kvasir.ui.Icons.icon("maximize", 13), "Abrir no leitor");
        maximize.setVisible(false);
        maximize.setManaged(false);
        scroll.viewportBoundsProperty().addListener((o, a, bounds) -> {
            fitToWidth();
            drawVisible();
        });
        Button save = new Button("Salvar PDF");
        save.getStyleClass().add("flat-button");
        save.setOnAction(e -> savePdf());
        zoomLabel.getStyleClass().add("zoom-label");
        javafx.scene.layout.Region divider = new javafx.scene.layout.Region();
        divider.getStyleClass().add("bar-divider");
        // As in the screens, the zoom floats over the paper at its top right.
        toolbar = new HBox(2, out, zoomLabel, in, fitButton, maximize, divider, save);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(2, 4, 2, 4));
        toolbar.getStyleClass().add("floating-bar");
        toolbar.setMaxSize(javafx.scene.layout.Region.USE_PREF_SIZE, javafx.scene.layout.Region.USE_PREF_SIZE);
        pages.setPadding(new Insets(56, 24, 24, 24));
        pages.setSpacing(16);
        scroll.getStyleClass().add("pdf-scroll");
        StackPane layers = new StackPane(scroll, toolbar);
        StackPane.setAlignment(toolbar, Pos.TOP_RIGHT);
        StackPane.setMargin(toolbar, new Insets(12, 24, 0, 0));
        setCenter(layers);
        getStyleClass().add("pdf-view");
        updateZoomLabel();
        // Out of the window, the document is let go; back in, it is read again.
        sceneProperty().addListener((o, was, scene) -> {
            if (scene == null) {
                release();
            } else if (released && current != null) {
                released = false;
                show(current);
            }
        });
    }

    private static Button smallButton(javafx.scene.Node graphic, String tip) {
        Button button = new Button();
        button.setGraphic(graphic);
        button.getStyleClass().add("icon-button");
        button.setTooltip(new javafx.scene.control.Tooltip(tip));
        button.setAccessibleText(tip);
        return button;
    }

    /** A point of a page, in PDF points from its top left; pages start at 0. */
    public interface PointHandler {
        void at(int page, double x, double y);
    }

    /** A double click on the paper. */
    public void setOnPoint(PointHandler handler) {
        onPoint = handler;
    }

    /** Marks these lines of the paper and brings them to the middle; none takes the mark away. */
    public void mark(List<SyncTex.Area> areas) {
        marked = List.copyOf(areas);
        drawMarks();
        if (!marked.isEmpty() && marked.getFirst().page() < pages.getChildren().size()) {
            SyncTex.Area first = marked.getFirst();
            double unit = DPI / 72 * zoom;
            double top = pages.getChildren().get(first.page()).getBoundsInParent().getMinY() + first.y() * unit;
            double view = scroll.getViewportBounds().getHeight();
            double from = scroll.getVvalue() * Math.max(0, pages.getHeight() - view);
            // What is already on screen does not move.
            if (top < from + 20 || top + first.height() * unit > from + view - 20) {
                scroll.setVvalue(Math.clamp((top - view / 2) / Math.max(1, pages.getHeight() - view), 0, 1));
            }
        }
    }


    private void drawMarks() {
        double unit = DPI / 72 * zoom;
        for (int i = 0; i < pages.getChildren().size(); i++) {
            StackPane sheet = (StackPane) pages.getChildren().get(i);
            sheet.getChildren().removeIf(n -> n.getStyleClass().contains("pdf-marks"));
            javafx.scene.layout.Pane layer = new javafx.scene.layout.Pane();
            layer.getStyleClass().add("pdf-marks");
            layer.setMouseTransparent(true);
            for (SyncTex.Area area : marked) {
                if (area.page() == i) {
                    javafx.scene.shape.Rectangle mark = new javafx.scene.shape.Rectangle((area.x() - 3) * unit,
                            (area.y() - 2) * unit, (area.width() + 6) * unit, (area.height() + 4) * unit);
                    mark.getStyleClass().add("pdf-mark");
                    layer.getChildren().add(mark);
                }
            }
            if (!layer.getChildren().isEmpty()) {
                sheet.getChildren().add(layer);
            }
        }
    }

    private void pointed(javafx.scene.input.MouseEvent e) {
        if (onPoint == null || e.getButton() != javafx.scene.input.MouseButton.PRIMARY || e.getClickCount() != 2) {
            return;
        }
        for (int i = 0; i < pages.getChildren().size(); i++) {
            javafx.scene.Node sheet = pages.getChildren().get(i);
            javafx.geometry.Point2D at = sheet.sceneToLocal(e.getSceneX(), e.getSceneY());
            if (at.getX() >= 0 && at.getY() >= 0 && at.getX() <= sheet.getLayoutBounds().getWidth()
                    && at.getY() <= sheet.getLayoutBounds().getHeight()) {
                double unit = DPI / 72 * zoom;
                onPoint.at(i, at.getX() / unit, at.getY() / unit);
                e.consume();
                return;
            }
        }
    }

    public void setToolbarVisible(boolean visible) {
        toolbar.setVisible(visible);
        toolbar.setManaged(visible);
    }

    /**
     * The maximize button opens the document somewhere bigger, such as a tab of the reader; the
     * page already fits the width, so the fit button gives way to it.
     */
    public void setOnMaximize(Runnable action) {
        boolean on = action != null;
        maximize.setOnAction(on ? e -> action.run() : null);
        maximize.setVisible(on);
        maximize.setManaged(on);
        fitButton.setVisible(!on);
        fitButton.setManaged(!on);
    }

    /**
     * Shows the PDF: every page gets its sheet at once, and the ones on screen are drawn, the
     * first one first. A page already shown keeps its old picture until the new one is ready,
     * so a new compilation does not make the paper jump.
     */
    public void show(Path pdf) {
        current = pdf;
        marked = List.of();
        drawMarks();
        long request = ++generation;
        PAINTER.submit(() -> {
            if (request != generation) {
                return;
            }
            closeDocument();
            List<double[]> found = new ArrayList<>();
            try {
                // Read into memory, so the file stays free to be written by the next compilation.
                document = Loader.loadPDF(Files.readAllBytes(pdf));
                for (PDPage page : document.getPages()) {
                    found.add(pictureSize(page));
                }
            } catch (IOException | RuntimeException e) {
                // keeps showing the last good pages
                return;
            }
            Platform.runLater(() -> {
                if (request == generation) {
                    layOut(found);
                }
            });
        });
    }

    /** The size of the picture PDFBox draws for the page: its crop box, turned as the page says. */
    static double[] pictureSize(PDPage page) {
        PDRectangle box = page.getCropBox();
        double width = box.getWidth() * DPI / 72;
        double height = box.getHeight() * DPI / 72;
        int rotation = ((page.getRotation() % 360) + 360) % 360;
        return rotation == 90 || rotation == 270 ? new double[]{height, width} : new double[]{width, height};
    }

    /** One sheet per page, of the page's own size; the pictures already there stay until redrawn. */
    private void layOut(List<double[]> found) {
        sizes = found;
        while (pages.getChildren().size() > found.size()) {
            int last = pages.getChildren().size() - 1;
            pages.getChildren().remove(last);
            drawnFor.remove(last);
            kept.remove(last);
        }
        while (pages.getChildren().size() < found.size()) {
            StackPane sheet = new StackPane();
            sheet.getStyleClass().add("pdf-sheet");
            sheet.setStyle("-fx-background-color: " + Palette.hex(Palette.SHEET) + ";");
            sheet.setEffect(new javafx.scene.effect.DropShadow(18, Palette.SHADOW));
            pages.getChildren().add(sheet);
            drawnFor.add(-1L);
        }
        queued.clear();
        if (fitWidth) {
            fitToWidth();
        } else {
            setZoom(zoom);
        }
        // The sheets have their places only after the next layout.
        Platform.runLater(this::drawVisible);
    }

    /** Draws the pages on screen and the next one, which are not drawn for this file yet. */
    private void drawVisible() {
        if (sizes.isEmpty() || pages.getChildren().isEmpty()) {
            return;
        }
        Bounds viewport = scroll.getViewportBounds();
        double content = pages.getHeight();
        double top = scroll.getVvalue() * Math.max(0, content - viewport.getHeight());
        double bottom = top + Math.max(viewport.getHeight(), 1);
        int first = -1;
        int last = -1;
        for (int i = 0; i < pages.getChildren().size(); i++) {
            Bounds sheet = pages.getChildren().get(i).getBoundsInParent();
            if (sheet.getMaxY() >= top && sheet.getMinY() <= bottom) {
                first = first < 0 ? i : first;
                last = i;
            }
        }
        if (first < 0) {
            // Before the first layout, nothing has a place yet: the first page comes first.
            first = 0;
            last = 0;
        }
        for (int i = first; i <= Math.min(sizes.size() - 1, last + 1); i++) {
            draw(i);
        }
    }

    private void draw(int index) {
        long request = generation;
        if (drawnFor.get(index) == request || !queued.add(index)) {
            return;
        }
        PAINTER.submit(() -> {
            if (request != generation || document == null) {
                return;
            }
            try {
                WritableImage image = toImage(new PDFRenderer(document).renderImageWithDPI(index, DPI, ImageType.RGB));
                Platform.runLater(() -> {
                    queued.remove(index);
                    if (request == generation && index < pages.getChildren().size()) {
                        put(index, image, request);
                    }
                });
            } catch (IOException | RuntimeException e) {
                Platform.runLater(() -> queued.remove(index));
            }
        });
    }

    private void put(int index, Image image, long request) {
        StackPane sheet = (StackPane) pages.getChildren().get(index);
        ImageView view = new ImageView(image);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        view.setFitWidth(sizes.get(index)[0] * zoom);
        sheet.getChildren().setAll(view);
        drawMarks();
        drawnFor.set(index, request);
        kept.remove(index);
        kept.add(index);
        // Far from the reading, the oldest pictures are let go; their sheets stay, white.
        while (kept.size() > KEPT) {
            int oldest = kept.iterator().next();
            kept.remove(oldest);
            ((StackPane) pages.getChildren().get(oldest)).getChildren().clear();
            drawnFor.set(oldest, -1L);
        }
    }

    /** Lets the document go: the view left the window. */
    private void release() {
        released = true;
        generation++;
        sizes = List.of();
        queued.clear();
        PAINTER.submit(this::closeDocument);
    }

    private void closeDocument() {
        if (document != null) {
            try {
                document.close();
            } catch (IOException ignored) {
                // it was read from memory
            }
            document = null;
        }
    }

    /** The − and + buttons and Ctrl with the wheel leave the fit-to-width mode. */
    private void setManualZoom(double value) {
        fitWidth = false;
        fitButton.setSelected(false);
        setZoom(value);
    }

    /** In fit-to-width mode, the page fills the panel and follows it when the window is resized. */
    private void fitToWidth() {
        if (!fitWidth || sizes.isEmpty()) {
            return;
        }
        double available = scroll.getViewportBounds().getWidth() - pages.getPadding().getLeft()
                - pages.getPadding().getRight();
        double pageWidth = sizes.getFirst()[0];
        if (available > 0 && pageWidth > 0) {
            setZoom(available / pageWidth);
        }
    }

    private void setZoom(double value) {
        zoom = Math.clamp(value, MIN_ZOOM, MAX_ZOOM);
        for (int i = 0; i < pages.getChildren().size() && i < sizes.size(); i++) {
            StackPane sheet = (StackPane) pages.getChildren().get(i);
            double width = sizes.get(i)[0] * zoom;
            double height = sizes.get(i)[1] * zoom;
            sheet.setMinSize(width, height);
            sheet.setPrefSize(width, height);
            sheet.setMaxSize(width, height);
            if (!sheet.getChildren().isEmpty() && sheet.getChildren().getFirst() instanceof ImageView view) {
                view.setFitWidth(width);
            }
        }
        drawMarks();
        updateZoomLabel();
        Platform.runLater(this::drawVisible);
    }

    private void updateZoomLabel() {
        zoomLabel.setText(String.format(Locale.ROOT, "%.0f%%", zoom * 100));
    }

    /** The compiled PDF only leaves the cache here (D-53). */
    private void savePdf() {
        if (current == null || !Files.exists(current)) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Salvar PDF");
        chooser.setInitialFileName(current.getFileName().toString());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
        File target = chooser.showSaveDialog(getScene().getWindow());
        if (target != null) {
            try {
                Files.copy(current, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                zoomLabel.setText("Erro ao salvar");
            }
        }
    }

    private static WritableImage toImage(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = source.getRGB(0, 0, width, height, null, 0, width);
        WritableImage image = new WritableImage(width, height);
        image.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
        return image;
    }
}
