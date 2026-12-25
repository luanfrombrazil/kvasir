package io.github.luanfrombrazil.kvasir.pdf;

import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * What the paper of the note and the Leitor share to show a PDF: the thread that draws, the page
 * drawn at a resolution, and the picture JavaFX shows. Each keeps only its own screen.
 */
public final class PdfPictures {

    /**
     * PDFBox warns, once and harmlessly, when it cannot free file memory early. The warning
     * depends on how the program is started (Maven, an IDE, the installer), so it is muted here.
     * The logger is kept in a field because Java forgets loggers nobody holds.
     */
    private static final Logger PDFBOX_MEMORY_WARNING = Logger.getLogger("org.apache.pdfbox.io.IOUtils");

    static {
        PDFBOX_MEMORY_WARNING.setLevel(Level.OFF);
    }

    private PdfPictures() {
    }

    /** PDFBox reads one thing at a time: a single thread, named, that does not keep the app open. */
    public static ExecutorService painter(String name) {
        return Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    /** The page, from 0, drawn at that resolution, ready for an ImageView. */
    public static WritableImage page(PDFRenderer renderer, int index, float dpi) throws IOException {
        return toImage(renderer.renderImageWithDPI(index, dpi, ImageType.RGB));
    }

    /** The page of the document, from 0, drawn at that resolution. */
    public static WritableImage page(PDDocument document, int index, float dpi) throws IOException {
        return page(new PDFRenderer(document), index, dpi);
    }

    /** The picture of AWT as one JavaFX shows, pixel for pixel. */
    public static WritableImage toImage(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int[] pixels = source.getRGB(0, 0, width, height, null, 0, width);
        WritableImage image = new WritableImage(width, height);
        image.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
        return image;
    }
}
