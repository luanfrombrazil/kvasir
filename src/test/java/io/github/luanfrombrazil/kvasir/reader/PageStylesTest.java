package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The user's page styles are kept as only what changed, and read back as they were. */
class PageStylesTest {

    @Test
    void aChangedStyleIsKeptAndReadBack() {
        try {
            assertEquals(3, PageStyles.of(Style.SIMPLE).dropCap());
            assertEquals(2, PageStyles.of(Style.CLASSIC).dropCap());
            assertTrue(PageStyles.data().isEmpty());
            PageStyles.Look mine = PageStyles.standard(Style.SIMPLE).withBody("Literata").withDropCap(9).withOrnament(true);
            assertEquals(PageStyles.Look.MOST_LINES, mine.dropCap());
            PageStyles.set(Style.SIMPLE, mine);
            Map<String, Object> kept = PageStyles.data();
            PageStyles.load(Map.of());
            assertEquals(PageStyles.standard(Style.SIMPLE), PageStyles.of(Style.SIMPLE));
            PageStyles.load(kept);
            assertEquals(mine, PageStyles.of(Style.SIMPLE));
            // Its own look again takes the change away.
            PageStyles.set(Style.SIMPLE, PageStyles.standard(Style.SIMPLE));
            assertTrue(PageStyles.data().isEmpty());
            PageStyles.load(Map.of("NO_SUCH", Map.of(), "CLASSIC", "not a map"));
            assertTrue(PageStyles.data().isEmpty());
        } finally {
            PageStyles.load(Map.of());
        }
    }
}
