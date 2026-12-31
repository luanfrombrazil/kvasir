package io.github.luanfrombrazil.kvasir.update;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The versions of the tags and of the installers compare number by number, then by label. */
class VersionTest {

    private static Version v(String text) {
        return Version.of(text).orElseThrow();
    }

    @Test
    void readsTagsAndInstallerVersions() {
        assertEquals(List.of(0, 2), v("v0.2").numbers());
        assertEquals(List.of(1, 10), v("1.10").numbers());
        assertEquals(List.of(0, 1, 0), v("0.1.0-SNAPSHOT").numbers());
        assertEquals("1.10", v("v1.10").toString());
    }

    @Test
    void whatIsNotAVersionIsEmpty() {
        assertEquals(Optional.empty(), Version.of(null));
        assertEquals(Optional.empty(), Version.of(""));
        assertEquals(Optional.empty(), Version.of("alpha"));
        assertEquals(Optional.empty(), Version.of("v1..2"));
        assertEquals(Optional.empty(), Version.of("v0.1-"));
        assertEquals(Optional.empty(), Version.of("v0.1-al pha"));
    }

    @Test
    void aLabelMakesAPreReleaseThatKeepsIt() {
        Version alpha = v("v0.1-alpha");
        assertEquals(List.of(0, 1), alpha.numbers());
        assertTrue(alpha.preRelease());
        assertFalse(v("v0.1").preRelease());
        assertEquals("0.1-alpha", alpha.toString());
    }

    @Test
    void aPreReleaseComesBeforeItsVersionAndAfterTheOlderOnes() {
        assertTrue(v("v0.1").isNewerThan(v("0.1-alpha")));
        assertFalse(v("v0.1-alpha").isNewerThan(v("0.1")));
        assertTrue(v("v0.2-alpha").isNewerThan(v("0.1")));
        assertTrue(v("v0.1-alpha").isNewerThan(v("0.0.9")));
        assertFalse(v("v0.1-alpha").isNewerThan(v("0.1-alpha")));
    }

    @Test
    void labelsComparePartByPart() {
        assertTrue(v("0.1-beta").isNewerThan(v("0.1-alpha")));
        assertTrue(v("0.1-alpha.1").isNewerThan(v("0.1-alpha")));
        assertTrue(v("0.1-alpha.10").isNewerThan(v("0.1-alpha.2")));
        assertTrue(v("0.1-alpha.beta").isNewerThan(v("0.1-alpha.2")));
        assertTrue(v("0.1-rc.1").isNewerThan(v("0.1-beta.11")));
    }

    @Test
    void comparesNumberByNumber() {
        assertTrue(v("v0.10").isNewerThan(v("0.9")));
        assertTrue(v("v1.0").isNewerThan(v("0.99")));
        assertFalse(v("v0.1").isNewerThan(v("0.1.0")));
        assertFalse(v("v0.1").isNewerThan(v("0.2")));
        assertTrue(v("0.1.1").isNewerThan(v("0.1")));
    }
}
