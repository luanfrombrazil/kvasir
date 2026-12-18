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
            assertTrue(narrow - normal > 30 && normal - wide > 30, "room " + room);
        }
    }
}
