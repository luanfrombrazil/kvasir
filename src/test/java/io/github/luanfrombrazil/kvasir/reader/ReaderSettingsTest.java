package io.github.luanfrombrazil.kvasir.reader;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReaderSettingsTest {

    @Test
    void twoBooksOpenEachGiveEveryBookOnlyWhatTheyChanged() {
        // Both opened with the settings of every book; one changes the size, the other the theme.
        ReaderSettings opened = ReaderSettings.DEFAULT;
        ReaderSettings every = opened.withSize(22).over(opened, opened);
        every = opened.with(ReaderSettings.Theme.SEPIA).over(opened, every);
        assertEquals(opened.withSize(22).with(ReaderSettings.Theme.SEPIA), every, "a change of one book undid the other's");
    }

    @Test
    void everyMarginGivesAnotherColumnAtAnyWidth() {
        for (double room : new double[]{420, 560, 700, 900, 1200, 1800, 2600}) {
            double none = ReaderSettings.Margins.NONE.columnFor(room);
            double narrow = ReaderSettings.Margins.NARROW.columnFor(room);
            double normal = ReaderSettings.Margins.NORMAL.columnFor(room);
            double wide = ReaderSettings.Margins.WIDE.columnFor(room);
            assertTrue(none > narrow && narrow > normal && normal > wide, "room " + room);
            assertTrue(narrow - normal > 15 && normal - wide > 30, "room " + room);
        }
    }

    /** Under every theme of the app, each page keeps its ink far from its paper, and the Escuro stays dark. */
    @Test
    void eachPageIsReadUnderEveryThemeOfTheApp() {
        try {
            for (var app : io.github.luanfrombrazil.kvasir.ui.Themes.Theme.values()) {
                io.github.luanfrombrazil.kvasir.ui.Themes.use(app, false);
                for (ReaderSettings.Theme page : ReaderSettings.Theme.values()) {
                    double ratio = contrast(page.paper(), page.ink());
                    assertTrue(ratio >= 4.5, app + " " + page + " " + ratio);
                }
                assertTrue(ReaderSettings.Theme.DARK.paper().getBrightness() < 0.4, app.label);
                assertTrue(ReaderSettings.Theme.APP.paper().equals(io.github.luanfrombrazil.kvasir.ui.Palette.APP), app.label);
                assertTrue(ReaderSettings.Theme.APP.isDark() == app.isDark(), app.label);
            }
        } finally {
            io.github.luanfrombrazil.kvasir.ui.Themes.use(io.github.luanfrombrazil.kvasir.ui.Themes.Theme.DARK, false);
        }
    }

    /** The contrast ratio of WCAG between two colors, from 1 to 21. */
    private static double contrast(javafx.scene.paint.Color a, javafx.scene.paint.Color b) {
        double x = luminance(a);
        double y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double luminance(javafx.scene.paint.Color c) {
        return 0.2126 * linear(c.getRed()) + 0.7152 * linear(c.getGreen()) + 0.0722 * linear(c.getBlue());
    }

    private static double linear(double v) {
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
}
