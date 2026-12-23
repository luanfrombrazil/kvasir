package io.github.luanfrombrazil.kvasir.library;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads the Biblioteca folder: every PDF and EPUB in it, with what the files say about
 * themselves. Opening every PDF is slow, so what was read is kept in a cache by path, size and
 * date, and only new or changed files are opened again.
 *
 * <p>The kind comes from the folders: anything under a folder called Slides (or Apresentações)
 * is slides, under Artigos (or Articles, Papers) an article, and the rest books.
 */
public final class LibraryScanner {

    private static final String SEARCHED = "searched";
    private static final Pattern DOI = Pattern.compile("10\\.\\d{4,9}/[^\\s\"<>]+");

    /** The documents found, and the cache to keep for the next time. */
    public record Scan(List<LibraryItem> items, Map<String, Object> cache) {
    }

    private LibraryScanner() {
    }

    public static Scan scan(Path folder, Map<String, Object> cache) throws IOException {
        List<LibraryItem> items = new ArrayList<>();
        Map<String, Object> kept = new LinkedHashMap<>();
        if (folder == null || !Files.isDirectory(folder)) {
            return new Scan(items, kept);
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(folder)) {
            files = walk.filter(Files::isRegularFile)
                    .filter(file -> LibraryItem.Format.of(file) != null)
                    .filter(file -> !hidden(folder, file))
                    .sorted()
                    .toList();
        }
        for (Path file : files) {
            String key = folder.relativize(file).toString().replace('\\', '/');
            long size = Files.size(file);
            long modified = Files.getLastModifiedTime(file).toMillis();
            LibraryItem item = null;
            boolean searched = false;
            if (cache != null && cache.get(key) instanceof Map<?, ?> entry
                    && number(entry.get("size")) == size && number(entry.get("modified")) == modified) {
                item = fromData(file, entry);
                searched = item != null && Boolean.TRUE.equals(entry.get(SEARCHED));
            }
            if (item == null) {
                item = read(file, kind(folder, file));
            }
            items.add(item);
            Map<String, Object> data = toData(item);
            data.put("size", size);
            data.put("modified", modified);
            if (searched) {
                data.put(SEARCHED, true);
            }
            kept.put(key, data);
        }
        items.sort(Comparator.comparing(i -> i.title().toLowerCase(Locale.ROOT)));
        return new Scan(items, kept);
    }

    /** Whether the online search was already asked about the document, kept with it in the cache. */
    public static boolean searched(Map<String, Object> cache, String key) {
        return cache.get(key) instanceof Map<?, ?> entry && Boolean.TRUE.equals(entry.get(SEARCHED));
    }

    /**
     * Keeps in the cache what the online search gave a document, and that it was asked, so it
     * is not asked again until the file changes.
     */
    public static void remember(Map<String, Object> cache, String key, LibraryItem item) {
        Map<String, Object> data = toData(item);
        if (cache.get(key) instanceof Map<?, ?> entry) {
            data.put("size", entry.get("size"));
            data.put("modified", entry.get("modified"));
        }
        data.put(SEARCHED, true);
        cache.put(key, data);
    }

    /** Reads one file, without the cache. A file that cannot be read still shows, by its name. */
    public static LibraryItem read(Path file, LibraryItem.Kind kind) {
        LibraryItem.Format format = LibraryItem.Format.of(file);
        try {
            return format == LibraryItem.Format.PDF ? readPdf(file, kind) : readEpub(file, kind);
        } catch (IOException | RuntimeException broken) {
            return new LibraryItem(file, kind, format, name(file), null, null, null, 0, null, null);
        }
    }

    static LibraryItem.Kind kind(Path folder, Path file) {
        for (Path part : folder.relativize(file.getParent() == null ? file : file.getParent())) {
            String name = part.toString().toLowerCase(Locale.ROOT);
            if (name.equals("slides") || name.startsWith("apresenta")) {
                return LibraryItem.Kind.SLIDES;
            }
            if (name.equals("artigos") || name.equals("articles") || name.equals("papers")) {
                return LibraryItem.Kind.ARTICLE;
            }
        }
        return LibraryItem.Kind.BOOK;
    }

    private static boolean hidden(Path folder, Path file) {
        for (Path part : folder.relativize(file)) {
            if (part.toString().startsWith(".")) {
                return true;
            }
        }
        return false;
    }

    private static LibraryItem readPdf(Path file, LibraryItem.Kind kind) throws IOException {
        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            PDDocumentInformation info = document.getDocumentInformation();
            String title = blankToNull(info.getTitle());
            String year = info.getCreationDate() == null ? null
                    : String.valueOf(info.getCreationDate().get(java.util.Calendar.YEAR));
            String subject = blankToNull(info.getSubject());
            String doi = null;
            for (String text : new String[]{subject, info.getKeywords(), title}) {
                Matcher matcher = text == null ? null : DOI.matcher(text);
                if (matcher != null && matcher.find()) {
                    doi = matcher.group();
                    break;
                }
            }
            // Many PDFs carry a title made by the program that wrote them, such as "Microsoft Word - x.docx".
            if (title == null || title.matches("(?i).*(microsoft|untitled|\\.docx?|\\.tex|\\.pdf).*")) {
                title = name(file);
            }
            return new LibraryItem(file, kind, LibraryItem.Format.PDF, title, blankToNull(info.getAuthor()),
                    null, year, document.getNumberOfPages(), subject, doi);
        }
    }

    private static LibraryItem readEpub(Path file, LibraryItem.Kind kind) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            Document container = xml(zip, zip.getEntry("META-INF/container.xml"));
            Element rootfile = (Element) container.getElementsByTagNameNS("*", "rootfile").item(0);
            Document opf = xml(zip, zip.getEntry(rootfile.getAttribute("full-path")));
            String title = dc(opf, "title");
            String date = dc(opf, "date");
            String identifier = dc(opf, "identifier");
            String doi = null;
            if (identifier != null) {
                Matcher matcher = DOI.matcher(identifier);
                doi = matcher.find() ? matcher.group() : null;
            }
            return new LibraryItem(file, kind, LibraryItem.Format.EPUB, title == null ? name(file) : title,
                    dc(opf, "creator"), dc(opf, "publisher"),
                    date != null && date.length() >= 4 ? date.substring(0, 4) : null, 0,
                    dc(opf, "description"), doi);
        }
    }

    static Document xml(ZipFile zip, ZipEntry entry) throws IOException {
        if (entry == null) {
            throw new IOException("Missing entry in EPUB");
        }
        try (InputStream in = zip.getInputStream(entry)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(in);
        } catch (javax.xml.parsers.ParserConfigurationException | org.xml.sax.SAXException e) {
            throw new IOException(e);
        }
    }

    private static String dc(Document opf, String name) {
        NodeList nodes = opf.getElementsByTagNameNS("http://purl.org/dc/elements/1.1/", name);
        return nodes.getLength() == 0 ? null : blankToNull(nodes.item(0).getTextContent());
    }

    /** "calculo-vol1_stewart.pdf" becomes "calculo vol1 stewart". */
    static String name(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return (dot > 0 ? name.substring(0, dot) : name).replaceAll("[-_]+", " ").strip();
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static long number(Object value) {
        return value instanceof Number n ? n.longValue() : -1;
    }

    private static Map<String, Object> toData(LibraryItem item) {
        Map<String, Object> data = new HashMap<>();
        data.put("kind", item.kind().name());
        data.put("format", item.format().name());
        data.put("title", item.title());
        putIfSet(data, "author", item.author());
        putIfSet(data, "publisher", item.publisher());
        putIfSet(data, "year", item.year());
        data.put("pages", item.pages());
        putIfSet(data, "summary", item.summary());
        putIfSet(data, "doi", item.doi());
        return data;
    }

    private static void putIfSet(Map<String, Object> data, String key, String value) {
        if (value != null) {
            data.put(key, value);
        }
    }

    private static LibraryItem fromData(Path file, Map<?, ?> data) {
        try {
            return new LibraryItem(file, LibraryItem.Kind.valueOf(String.valueOf(data.get("kind"))),
                    LibraryItem.Format.valueOf(String.valueOf(data.get("format"))), String.valueOf(data.get("title")),
                    text(data.get("author")), text(data.get("publisher")), text(data.get("year")),
                    (int) number(data.get("pages")), text(data.get("summary")), text(data.get("doi")));
        } catch (RuntimeException old) {
            return null;
        }
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
