package io.github.luanfrombrazil.kvasir.app;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The texts of the .zip chosen in Importar trilha, with no window. */
class ImportTrackDialogTest {

    @Test
    void sizesReadAsPeopleReadThem() {
        assertEquals("512 B", ImportTrackDialog.size(512));
        assertEquals("830 KB", ImportTrackDialog.size(830 * 1024));
        assertEquals("12 MB", ImportTrackDialog.size(12L * 1024 * 1024));
        assertEquals("1,5 GB", ImportTrackDialog.size(3L * 512 * 1024 * 1024));
    }

    @Test
    void theHomeFolderIsATilde() {
        Path file = Path.of(System.getProperty("user.home"), "Downloads", "idiomas.zip");
        assertEquals("~/Downloads/idiomas.zip", ImportTrackDialog.shortPath(file));
    }
}
