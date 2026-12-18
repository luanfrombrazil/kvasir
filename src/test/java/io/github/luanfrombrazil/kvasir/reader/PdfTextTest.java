package io.github.luanfrombrazil.kvasir.reader;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.IOException;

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
}
