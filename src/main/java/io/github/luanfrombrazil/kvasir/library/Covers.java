package io.github.luanfrombrazil.kvasir.library;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.RenderedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The real cover of a document, when it has one: the cover picture inside an EPUB, or the first
 * page of a PDF. Covers are kept as small pictures in a cache folder, named after the file, its
 * size and its date, so a document is only opened again when it changes. A blank first page
 * is not a cover.
 */
public final class Covers {

    /** The width of the kept picture: twice the cover on the shelf, for sharp screens. */
    private static final int WIDTH = 360;
    /** The most points of a picture read for a cover, far more than any cover has. */
    private static final long MOST_POINTS = 40_000_000L;

    private Covers() {
    }

    /**
     * The cover picture of the document, made if needed, or null when it has none.
     *
     * @param cache the folder of the kept pictures
     */
    public static Path cover(LibraryItem item, Path cache) {
        try {
            Path file = item.file();
            String stamp = file.toAbsolutePath() + "|" + Files.size(file) + "|" + Files.getLastModifiedTime(file).toMillis();
            String name = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-1")
                    .digest(stamp.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            Path kept = cache.resolve(name + ".png");
            Path none = cache.resolve(name + ".none");
            if (Files.exists(kept)) {
                return kept;
            }
            if (Files.exists(none)) {
                return null;
            }
            if (!item.format().readHere()) {
                return null;
            }
            BufferedImage picture = item.format() == LibraryItem.Format.EPUB ? epubCover(file) : pdfFirstPage(file);
            Files.createDirectories(cache);
            if (picture == null || blank(picture)) {
                Files.writeString(none, "");
                return null;
            }
            keep(shrink(picture), kept);
            return kept;
        } catch (IOException | RuntimeException | java.security.NoSuchAlgorithmException broken) {
            return null;
        }
    }

    /**
     * Writes the picture beside the kept one and puts it in its place at once: a writing cut in the
     * middle leaves the picture there was, or none, never half of one that would stay so. Each writing
     * has a file of its own, as the scan of the library and the graph can draw the same cover at once.
     */
    static void keep(RenderedImage picture, Path kept) throws IOException {
        Path part = Files.createTempFile(kept.getParent(), kept.getFileName().toString(), ".part");
        try {
            if (!ImageIO.write(picture, "png", part.toFile())) {
                throw new IOException("No writer of PNG");
            }
            Files.move(part, kept, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(part);
        }
    }

    /**
     * The thumbnail of any file shown in the graph: the PDF's first page, the EPUB's cover or the
     * picture itself; null for other files or when there is none.
     */
    public static Path thumbnail(Path file, Path cache) {
        LibraryItem.Format format = LibraryItem.Format.of(file);
        if (format != null) {
            return cover(new LibraryItem(file, LibraryItem.Kind.BOOK, format, "", null, null, null, 0, null, null), cache);
        }
        String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        if (!name.matches(".*\\.(png|jpe?g|gif|bmp)$")) {
            return null;
        }
        try {
            String stamp = file.toAbsolutePath() + "|" + Files.size(file) + "|" + Files.getLastModifiedTime(file).toMillis();
            String key = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-1")
                    .digest(stamp.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            Path kept = cache.resolve(key + ".png");
            if (!Files.exists(kept)) {
                BufferedImage picture;
                try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
                    picture = picture(in);
                }
                if (picture == null) {
                    return null;
                }
                Files.createDirectories(cache);
                keep(shrink(picture), kept);
            }
            return kept;
        } catch (IOException | RuntimeException | java.security.NoSuchAlgorithmException broken) {
            return null;
        }
    }

    private static BufferedImage pdfFirstPage(Path file) throws IOException {
        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            if (document.getNumberOfPages() == 0) {
                return null;
            }
            float width = document.getPage(0).getMediaBox().getWidth();
            float scale = width <= 0 ? 1 : WIDTH / width;
            return new PDFRenderer(document).renderImage(0, scale, ImageType.RGB);
        }
    }

    /** The picture the EPUB names as its cover (EPUB 3 cover-image, or the EPUB 2 meta "cover"). */
    private static BufferedImage epubCover(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            Document container = LibraryScanner.xml(zip, zip.getEntry("META-INF/container.xml"));
            Element rootfile = (Element) container.getElementsByTagNameNS("*", "rootfile").item(0);
            String opfPath = rootfile.getAttribute("full-path");
            Document opf = LibraryScanner.xml(zip, zip.getEntry(opfPath));
            String coverId = null;
            NodeList metas = opf.getElementsByTagNameNS("*", "meta");
            for (int i = 0; i < metas.getLength(); i++) {
                Element meta = (Element) metas.item(i);
                if ("cover".equals(meta.getAttribute("name"))) {
                    coverId = meta.getAttribute("content");
                }
            }
            String href = null;
            String guess = null;
            NodeList items = opf.getElementsByTagNameNS("*", "item");
            for (int i = 0; i < items.getLength(); i++) {
                Element item = (Element) items.item(i);
                boolean image = item.getAttribute("media-type").startsWith("image/");
                if (!image) {
                    continue;
                }
                if (item.getAttribute("properties").contains("cover-image") || item.getAttribute("id").equals(coverId)) {
                    href = item.getAttribute("href");
                    break;
                }
                if (guess == null && (item.getAttribute("id") + item.getAttribute("href")).toLowerCase().contains("cover")) {
                    guess = item.getAttribute("href");
                }
            }
            if (href == null) {
                href = guess;
            }
            if (href == null) {
                return null;
            }
            int slash = opfPath.lastIndexOf('/');
            String path = normalize((slash < 0 ? "" : opfPath.substring(0, slash + 1))
                    + java.net.URLDecoder.decode(href, java.nio.charset.StandardCharsets.UTF_8));
            ZipEntry entry = zip.getEntry(path);
            if (entry == null) {
                return null;
            }
            try (InputStream zipped = zip.getInputStream(entry); ImageInputStream in = ImageIO.createImageInputStream(zipped)) {
                return picture(in);
            }
        }
    }

    /**
     * The picture a stream holds, or null when it holds none or one too large to draw a cover from: a few
     * bytes can say a picture of billions of points, which would fill the memory.
     */
    static BufferedImage picture(ImageInputStream in) throws IOException {
        Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
        if (readers == null || !readers.hasNext()) {
            return null;
        }
        ImageReader reader = readers.next();
        try {
            reader.setInput(in, true, true);
            if ((long) reader.getWidth(0) * reader.getHeight(0) > MOST_POINTS) {
                return null;
            }
            return reader.read(0);
        } finally {
            reader.dispose();
        }
    }

    private static String normalize(String path) {
        java.util.Deque<String> parts = new java.util.ArrayDeque<>();
        for (String part : path.split("/")) {
            if (part.equals("..")) {
                parts.pollLast();
            } else if (!part.isEmpty() && !part.equals(".")) {
                parts.addLast(part);
            }
        }
        return String.join("/", parts);
    }

    /** Almost every pixel the same light color: an empty page, which would only show a white cover. */
    static boolean blank(BufferedImage picture) {
        int steps = 40;
        int first = picture.getRGB(0, 0);
        int different = 0;
        for (int y = 0; y < steps; y++) {
            for (int x = 0; x < steps; x++) {
                int rgb = picture.getRGB(x * (picture.getWidth() - 1) / (steps - 1), y * (picture.getHeight() - 1) / (steps - 1));
                if (Math.abs(((rgb >> 16) & 0xff) - ((first >> 16) & 0xff)) + Math.abs(((rgb >> 8) & 0xff) - ((first >> 8) & 0xff))
                        + Math.abs((rgb & 0xff) - (first & 0xff)) > 24) {
                    different++;
                }
            }
        }
        return different < steps * steps / 200;
    }

    private static BufferedImage shrink(BufferedImage picture) {
        if (picture.getWidth() <= WIDTH) {
            return picture;
        }
        int height = Math.max(1, picture.getHeight() * WIDTH / picture.getWidth());
        BufferedImage small = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(picture, 0, 0, WIDTH, height, null);
        g.dispose();
        return small;
    }
}
