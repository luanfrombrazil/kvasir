package io.github.luanfrombrazil.kvasir.reader;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.util.Matrix;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfTextTest {

    private static PDDocument twoLines() throws IOException {
        PDDocument document = new PDDocument();
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        try (PDPageContentStream content = new PDPageContentStream(document, page)) {
            content.beginText();
            content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 20);
            content.newLineAtOffset(72, 700);
            content.showText("Primeira linha");
            content.newLineAtOffset(0, -40);
            content.showText("Segunda linha");
            content.endText();
        }
        return document;
    }

    @Test
    void theTextOfThePageHasABoxForEveryPrintedLetter() throws IOException {
        try (PDDocument document = twoLines()) {
            PdfText.Page page = PdfText.read(document, 0);
            assertTrue(page.text().startsWith("Primeira linha"), page.text());
            assertTrue(page.text().contains("Segunda linha"), page.text());
            assertEquals(page.text().length(), page.boxes().size());
            PdfText.Box first = page.boxes().getFirst();
            // 72 points from the left of a page 595 points wide; the line 700 points up of 842.
            assertEquals(72 / PDRectangle.A4.getWidth(), first.left(), 0.01);
            assertTrue(first.top() < (842 - 700) / 842.0 && first.bottom() > (842 - 700) / 842.0 - 0.01);
        }
    }

    @Test
    void aDragOverTwoLinesGivesOneBoxPerLine() throws IOException {
        try (PDDocument document = twoLines()) {
            PdfText.Page page = PdfText.read(document, 0);
            PdfText.Box first = page.boxes().getFirst();
            assertEquals(0, page.indexAt(first.left() + 0.001, first.middleY()));
            assertEquals(2, page.lines(0, page.text().indexOf("Segunda") + 3).size());
        }
    }

    @Test
    void onATurnedPageTheLettersAreWhereThePageDrawsThem() throws IOException {
        // The page turned, and the text turned on it as well, as a landscape page turned back shows it upright.
        for (int rotation : new int[]{0, 90, 180, 270}) {
            for (int text : new int[]{0, 90, 180, 270}) {
                check(rotation, text);
            }
        }
    }

    private static void check(int rotation, int textTurn) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage turned = new PDPage(PDRectangle.A4);
            document.addPage(turned);
            try (PDPageContentStream content = new PDPageContentStream(document, turned)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 20);
                content.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(textTurn), 300, 420));
                content.showText("Primeira linha");
                content.endText();
            }
            turned.setRotation(rotation);
            double[] letters = {1, 1, 0, 0};
            for (PdfText.Box box : PdfText.read(document, 0).boxes()) {
                if (box != null) {
                    letters = new double[]{Math.min(letters[0], box.left()), Math.min(letters[1], box.top()),
                            Math.max(letters[2], box.right()), Math.max(letters[3], box.bottom())};
                }
            }
            double[] ink = ink(new PDFRenderer(document).renderImage(0, 1));
            for (int side = 0; side < 4; side++) {
                assertEquals(ink[side], letters[side], 0.02, "turned " + rotation + ", text " + textTurn + ": the letters are at "
                        + Arrays.toString(letters) + ", drawn at " + Arrays.toString(ink));
            }
        }
    }

    /** Left, top, right and bottom of what is drawn on the picture, each over its side. */
    private static double[] ink(BufferedImage drawn) {
        double[] ink = {1, 1, 0, 0};
        for (int y = 0; y < drawn.getHeight(); y++) {
            for (int x = 0; x < drawn.getWidth(); x++) {
                if ((drawn.getRGB(x, y) & 0xff) < 128) {
                    double left = (double) x / drawn.getWidth();
                    double top = (double) y / drawn.getHeight();
                    ink = new double[]{Math.min(ink[0], left), Math.min(ink[1], top),
                            Math.max(ink[2], (x + 1.0) / drawn.getWidth()), Math.max(ink[3], (y + 1.0) / drawn.getHeight())};
                }
            }
        }
        return ink;
    }
}
