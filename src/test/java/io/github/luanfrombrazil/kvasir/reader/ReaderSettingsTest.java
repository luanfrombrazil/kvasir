package io.github.luanfrombrazil.kvasir.reader;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReaderSettingsTest {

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
                    double gap = Math.abs(page.paper().getBrightness() - page.ink.getBrightness());
                    assertTrue(gap > 0.45, app + " " + page + " " + gap);
                }
                assertTrue(ReaderSettings.Theme.DARK.paper().getBrightness() < 0.4, app.label);
            }
        } finally {
            io.github.luanfrombrazil.kvasir.ui.Themes.use(io.github.luanfrombrazil.kvasir.ui.Themes.Theme.DARK, false);
        }
    }
}
