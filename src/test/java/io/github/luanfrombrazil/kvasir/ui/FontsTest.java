package io.github.luanfrombrazil.kvasir.ui;

import javafx.scene.text.Font;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FontsTest {

    /** The page styles of the reader find their fonts inside the app, whatever is installed (D-86). */
    @Test
    void theReaderFontsComeWithTheApp() {
        Fonts.load();
        // Asked by name, not from Font.getFamilies(): that list is read once, and another test of the
        // suite may have read it before the fonts were loaded.
        for (String family : new String[]{"LM Roman 10", "EB Garamond", "Literata", "Source Serif 4"}) {
            assertTrue(Font.font(family, 12).getFamily().equals(family), family + " is not loaded: " + Font.font(family, 12).getFamily());
        }
    }
}
