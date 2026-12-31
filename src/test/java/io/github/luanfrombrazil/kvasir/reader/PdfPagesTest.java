package io.github.luanfrombrazil.kvasir.reader;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfPagesTest {

    @Test
    void theRatioFollowsTheRotationOfThePage() {
        PDPage upright = new PDPage(PDRectangle.A4);
        PDPage turned = new PDPage(PDRectangle.A4);
        turned.setRotation(270);
        assertEquals(PDRectangle.A4.getHeight() / PDRectangle.A4.getWidth(), PdfPages.ratio(upright), 1e-6);
        assertEquals(PDRectangle.A4.getWidth() / PDRectangle.A4.getHeight(), PdfPages.ratio(turned), 1e-6);
    }

    @Test
    void whatTheScreenAsksOfThePagesIsReadOnceWhenTheFileOpens() throws Exception {
        // PDFBox reads one thing at a time: the screen asks the shapes of the pages while the painter draws them.
        List<PdfPages.Shape> shapes;
        try (PDDocument document = new PDDocument()) {
            PDPage upright = new PDPage(PDRectangle.A4);
            PDPage turned = new PDPage(PDRectangle.A4);
            turned.setRotation(270);
            document.addPage(upright);
            document.addPage(turned);
            shapes = PdfPages.shapes(document);
        }
        double tall = (double) PDRectangle.A4.getHeight() / PDRectangle.A4.getWidth();
        assertEquals(List.of(new PdfPages.Shape(tall, PDRectangle.A4.getHeight()),
                new PdfPages.Shape(1 / tall, PDRectangle.A4.getHeight())), shapes);
    }

    @Test
    void inTheScrollOnlyThePagesOnScreenHaveTheirTextRead(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("livro.pdf");
        try (PDDocument document = new PDDocument()) {
            for (int i = 1; i <= 40; i++) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 14);
                    content.newLineAtOffset(72, 700);
                    content.showText("Pagina " + i);
                    content.endText();
                }
            }
            document.save(file.toFile());
        }
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        CompletableFuture<PdfPages> opened = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                PdfPages pages = new PdfPages(file);
                new Scene(new StackPane(pages.node()), 800, 600);
                pages.apply(ReaderSettings.DEFAULT.with(ReaderSettings.Mode.SCROLL));
                opened.complete(pages);
            } catch (Exception e) {
                opened.completeExceptionally(e);
            }
        });
        PdfPages pages = opened.get(30, TimeUnit.SECONDS);
        try {
            // Until the first pages are drawn and their text read: then the painter has nothing left to do.
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            int[] counted;
            do {
                Thread.sleep(100);
                CompletableFuture<int[]> seen = new CompletableFuture<>();
                Platform.runLater(() -> seen.complete(count(pages.node())));
                counted = seen.get(30, TimeUnit.SECONDS);
            } while ((counted[0] < 3 || counted[1] < 3) && System.nanoTime() < until);

            assertTrue(counted[0] >= 3, "pages drawn: " + counted[0]);
            assertTrue(counted[1] < 10, "pages whose text was read: " + counted[1] + " of 40");
        } finally {
            Platform.runLater(pages::close);
        }
    }

    /** The pages drawn and the pages whose text was read. */
    private static int[] count(Node node) {
        int[] counted = new int[2];
        Set<Node> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Node> nodes = new ArrayList<>(List.of(node));
        while (!nodes.isEmpty()) {
            Node next = nodes.removeLast();
            if (!seen.add(next)) {
                continue;
            }
            if (next instanceof ScrollPane pane && pane.getContent() != null) {
                // Outside a window the scroll has no skin to hold what it scrolls.
                nodes.add(pane.getContent());
            }
            if (next instanceof ImageView view && view.getImage() != null) {
                counted[0]++;
            }
            if (next instanceof PdfTextLayer layer && layer.firstLine() != null) {
                counted[1]++;
            }
            if (next instanceof Parent parent) {
                nodes.addAll(parent.getChildrenUnmodifiable());
            }
        }
        return counted;
    }
}
