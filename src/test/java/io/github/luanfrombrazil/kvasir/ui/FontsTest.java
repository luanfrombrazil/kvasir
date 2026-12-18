package io.github.luanfrombrazil.kvasir.ui;

import javafx.scene.text.Font;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FontsTest {

    /** The page styles of the reader find their fonts inside the app, whatever is installed (D-86). */
    @Test
    void theReaderFontsComeWithTheApp() {
        Fonts.load();
        var families = Font.getFamilies();
        System.out.println("Families: " + families.stream().filter(f -> f.matches("(?i).*(lm|latin|garamond|literata|source).*")).toList());
        for (String family : new String[]{"LM Roman 10", "EB Garamond", "Literata", "Source Serif 4"}) {
            assertTrue(families.contains(family), family + " is not loaded");
        }
    }
}
