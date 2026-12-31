package io.github.luanfrombrazil.kvasir.reader;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
