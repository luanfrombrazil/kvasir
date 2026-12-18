package io.github.luanfrombrazil.kvasir.reader;

import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;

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
}
