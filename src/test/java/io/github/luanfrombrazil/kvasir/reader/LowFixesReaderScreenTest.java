package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.util.Matrix;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

/**
 * On screen, the fixes of the reader: a drag over the text of a turned PDF page selects the line it
 * runs over (N-31), and the page number under an EPUB reads in the light themes. Only runs with:
 * mvn test -Dcapture=true -Dtest=LowFixesReaderScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class LowFixesReaderScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path folder;

    @Test
    void onATurnedPdfTheDragSelectsTheLineItRunsOver() throws Exception {
        // A page turned right with its text as written, which runs down the screen; and a landscape page,
        // whose text is turned back and reads across.
        select(turned(folder.resolve("girado.pdf"), 0), false, "pdf-girado-selecao.png");
        select(turned(folder.resolve("paisagem.pdf"), 90), true, "pdf-paisagem-selecao.png");
    }

    @Test
    void thePageNumberUnderAnEpubReadsInTheLightThemes() throws Exception {
        String body = "<p>" + "Uma frase que enche a página do livro para que ele tenha mais de uma. ".repeat(60) + "</p>";
        Path book = TestBooks.chapters(folder.resolve("livro.epub"), body, body);
        Themes.Theme was = Themes.theme();
        boolean contrast = Themes.contrast();
        try {
            for (Themes.Theme theme : new Themes.Theme[]{Themes.Theme.LIGHT, Themes.Theme.SOLARIZED_DARK}) {
                Hands.play(() -> ReaderView.open(book, "Livro", ReaderSettings.DEFAULT, 0, 0, host()), 1100, 800, CSS, hands -> {
                    // The reader takes the colors of the theme it opens in.
                    hands.then(() -> Themes.use(theme, false));
                    hands.pause(5);
                    hands.then(() -> {
                        try {
                            hands.scene().setRoot(ReaderView.open(book, "Livro", ReaderSettings.DEFAULT, 0, 0, host()));
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    });
                    hands.pause(60);
                    hands.capture("epub-numero-da-pagina-" + theme.id + ".png");
                });
            }
        } finally {
            Themes.use(was, contrast);
        }
    }

    /** One page turned right, its text turned by this much on it: 90 turns it back upright, as a landscape page. */
    private static Path turned(Path file, int textTurn) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 28);
                content.setTextMatrix(textTurn == 0 ? Matrix.getTranslateInstance(120, 600)
                        : Matrix.getRotateInstance(Math.toRadians(textTurn), 400, 150));
                content.showText("Regra da cadeia");
                content.endText();
            }
            page.setRotation(90);
            document.save(file.toFile());
        }
        return file;
    }

    private static void select(Path pdf, boolean across, String shot) throws Exception {
        ReaderView[] reader = new ReaderView[1];
        Hands.play(() -> reader[0] = ReaderView.open(pdf, "Girado", ReaderSettings.DEFAULT, 0, 0, host()), 1100, 800, CSS, hands -> {
            hands.pause(60);
            Bounds[] line = new Bounds[1];
            hands.then(() -> line[0] = layer(reader[0]).localToScreen(text(pdf, layer(reader[0]))));
            hands.check(() -> (line[0].getWidth() > line[0].getHeight()) == across,
                    () -> "the line of text should run " + (across ? "across" : "down") + ": " + line[0]);
            hands.drag(() -> start(line[0]), () -> end(line[0]));
            hands.check(() -> {
                Bounds chosen = chosen(layer(reader[0]));
                return chosen != null && line[0].contains(center(layer(reader[0]).localToScreen(chosen)))
                        && length(layer(reader[0]).localToScreen(chosen)) > 0.8 * length(line[0]);
            }, () -> "the selection " + chosen(layer(reader[0])) + " is not over the line " + line[0]);
            hands.capture(shot);
        });
    }

    /** Where the letters of the page are, all of them, in the layer's coordinates. */
    private static Bounds text(Path pdf, PdfTextLayer layer) {
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            double[] all = {1, 1, 0, 0};
            for (PdfText.Box box : PdfText.read(document, 0).boxes()) {
                if (box != null) {
                    all = new double[]{Math.min(all[0], box.left()), Math.min(all[1], box.top()),
                            Math.max(all[2], box.right()), Math.max(all[3], box.bottom())};
                }
            }
            double width = layer.getWidth();
            double height = layer.getHeight();
            return new BoundingBox(all[0] * width, all[1] * height, (all[2] - all[0]) * width, (all[3] - all[1]) * height);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static PdfTextLayer layer(ReaderView reader) {
        return (PdfTextLayer) reader.lookupAll(".pdf-text-layer").iterator().next();
    }

    /** What the selection covers, in the layer's coordinates; null when nothing is selected. */
    private static Bounds chosen(PdfTextLayer layer) {
        Pane selection = (Pane) layer.getChildrenUnmodifiable().get(1);
        Bounds all = null;
        for (Node box : selection.getChildren()) {
            Bounds one = box.getBoundsInParent();
            all = all == null ? one : new BoundingBox(Math.min(all.getMinX(), one.getMinX()), Math.min(all.getMinY(), one.getMinY()),
                    Math.max(all.getMaxX(), one.getMaxX()) - Math.min(all.getMinX(), one.getMinX()),
                    Math.max(all.getMaxY(), one.getMaxY()) - Math.min(all.getMinY(), one.getMinY()));
        }
        return all;
    }

    private static Point2D start(Bounds line) {
        return line.getWidth() > line.getHeight() ? new Point2D(line.getMinX() + 3, line.getCenterY())
                : new Point2D(line.getCenterX(), line.getMinY() + 3);
    }

    private static Point2D end(Bounds line) {
        return line.getWidth() > line.getHeight() ? new Point2D(line.getMaxX() - 3, line.getCenterY())
                : new Point2D(line.getCenterX(), line.getMaxY() - 3);
    }

    private static Point2D center(Bounds box) {
        return new Point2D(box.getCenterX(), box.getCenterY());
    }

    private static double length(Bounds box) {
        return Math.max(box.getWidth(), box.getHeight());
    }

    private static ReaderView.Host host() {
        return new ReaderView.Host() {
            @Override
            public void back() {
            }

            @Override
            public void moved(int chapter, double fraction, int page, int pages, double progress) {
            }

            @Override
            public void settingsChanged(ReaderSettings before, ReaderSettings after) {
            }
        };
    }
}
