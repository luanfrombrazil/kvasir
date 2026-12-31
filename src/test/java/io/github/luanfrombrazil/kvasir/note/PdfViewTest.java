package io.github.luanfrombrazil.kvasir.note;

import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfViewTest {

    @Test
    void aPageTurnedOnItsSideIsWiderThanTall() {
        PDPage page = new PDPage(PDRectangle.A4);
        page.setRotation(90);
        double[] size = PdfView.pictureSize(page);
        assertTrue(size[0] > size[1]);
        assertEquals(PDRectangle.A4.getHeight() * 130 / 72, size[0], 0.01);
    }

    @Test
    void theCropBoxIsWhatIsDrawn() {
        PDPage page = new PDPage(PDRectangle.A4);
        page.setCropBox(new PDRectangle(0, 0, 300, 200));
        double[] size = PdfView.pictureSize(page);
        assertEquals(300 * 130 / 72.0, size[0], 0.01);
        assertEquals(200 * 130 / 72.0, size[1], 0.01);
    }
}
