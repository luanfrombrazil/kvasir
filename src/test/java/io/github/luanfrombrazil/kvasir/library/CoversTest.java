package io.github.luanfrombrazil.kvasir.library;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void twoWritingsOfTheSameCoverAtOnceKeepAWholeOne() throws Exception {
        Path kept = cache.resolve("capa.png");
        CountDownLatch firstHalf = new CountDownLatch(1);
        CountDownLatch secondHalf = new CountDownLatch(1);
        CountDownLatch firstGoesOn = new CountDownLatch(1);
        CountDownLatch secondGoesOn = new CountDownLatch(1);
        BufferedImage red = pausing(0xff0000, firstHalf, firstGoesOn);
        BufferedImage blue = pausing(0x0000ff, secondHalf, secondGoesOn);
        ExecutorService writers = Executors.newFixedThreadPool(2);
        try {
            // The scan and the graph draw the same cover: the second starts while the first is halfway.
            Future<?> first = writers.submit(() -> {
                Covers.keep(red, kept);
                return null;
            });
            assertTrue(firstHalf.await(30, TimeUnit.SECONDS));
            Future<?> second = writers.submit(() -> {
                Covers.keep(blue, kept);
                return null;
            });
            assertTrue(secondHalf.await(30, TimeUnit.SECONDS));
            firstGoesOn.countDown();
            finish(first);
            assertColor(0xff0000, kept);
            secondGoesOn.countDown();
            finish(second);
            assertColor(0x0000ff, kept);
        } finally {
            firstGoesOn.countDown();
            secondGoesOn.countDown();
            writers.shutdownNow();
        }
        try (Stream<Path> left = Files.list(cache)) {
            assertEquals(List.of(kept), left.toList(), "a writing left its file behind");
        }
    }

    /** A picture of one color whose writing stops halfway until it is let go on. */
    private static BufferedImage pausing(int color, CountDownLatch halfway, CountDownLatch goOn) {
        BufferedImage picture = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB) {
            private int rows;

            @Override
            public WritableRaster getRaster() {
                if (++rows == 20) {
                    halfway.countDown();
                    try {
                        goOn.await(30, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                return super.getRaster();
            }
        };
        for (int y = 0; y < 40; y++) {
            for (int x = 0; x < 40; x++) {
                picture.setRGB(x, y, color);
            }
        }
        return picture;
    }

    private static void finish(Future<?> writing) throws Exception {
        try {
            writing.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException failed) {
            // a writing that fails keeps nothing, which the picture kept shows
        }
    }

    private static void assertColor(int color, Path kept) throws Exception {
        BufferedImage read = ImageIO.read(kept.toFile());
        assertNotNull(read, "the cover kept is not a whole picture");
        assertEquals(40, read.getHeight());
        assertEquals(color, read.getRGB(20, 39) & 0xffffff);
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
