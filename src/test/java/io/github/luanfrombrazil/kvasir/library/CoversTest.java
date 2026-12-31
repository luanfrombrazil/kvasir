package io.github.luanfrombrazil.kvasir.library;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** A cover written halfway is never kept (N-29): the one there was stays, whole. */
class CoversTest {

    @TempDir
    Path cache;

    @Test
    void aCoverCutInTheMiddleLeavesTheOneThereWas() throws Exception {
        Path kept = cache.resolve("capa.png");
        byte[] before = {1, 2, 3, 4};
        Files.write(kept, before);
        // A picture that breaks after a few of its rows are written, as a disk that fills up would.
        BufferedImage breaking = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB) {
            private int rows;

            @Override
            public WritableRaster getRaster() {
                if (++rows > 5) {
                    throw new IllegalStateException("cortada");
                }
                return super.getRaster();
            }
        };
        try {
            Covers.keep(breaking, kept);
        } catch (Exception cut) {
            // the writing failed, as wanted
        }
        assertArrayEquals(before, Files.readAllBytes(kept), "the cover there was is gone or cut");
    }

    @Test
    void aPictureOfMorePointsThanACoverCouldHaveIsNotRead(@TempDir Path folder) throws Exception {
        Path small = folder.resolve("pequena.png");
        Path huge = folder.resolve("enorme.png");
        ImageIO.write(new BufferedImage(40, 60, BufferedImage.TYPE_BYTE_BINARY), "png", small.toFile());
        // A few kilobytes on the disk, a picture of a hundred million points once read.
        ImageIO.write(new BufferedImage(10_000, 10_000, BufferedImage.TYPE_BYTE_BINARY), "png", huge.toFile());

        assertNotNull(Covers.thumbnail(small, folder.resolve("capas")));
        assertNull(Covers.thumbnail(huge, folder.resolve("capas")));
    }
}
