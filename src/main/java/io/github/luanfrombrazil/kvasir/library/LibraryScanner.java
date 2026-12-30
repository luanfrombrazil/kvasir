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

    private static final Pattern DOI = Pattern.compile("10\\.\\d{4,9}/[^\\s\"<>]+");
    /** Bumped when the cache keeps something new, so the files are read once more. */
    private static final int CACHE_VERSION = 2;
    /** About what fits on a printed page of a book, to give an EPUB a number of pages. */
    private static final int LETTERS_PER_PAGE = 2000;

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
            Map<?, ?> entry = cache != null && cache.get(key) instanceof Map<?, ?> map ? map : null;
            if (entry != null && number(entry.get("size")) == size && number(entry.get("modified")) == modified
                    && number(entry.get("v")) == CACHE_VERSION) {
                item = fromData(file, entry);
            }
            if (item == null) {
                item = read(file, kind(folder, file));
            }
            // The day it came in stays when the file changes; the first time, the file's own creation.
            long added = entry != null && number(entry.get("added")) > 0 ? number(entry.get("added")) : created(file);
            item = item.withAdded(added);
            items.add(item);
            Map<String, Object> data = toData(item);
            data.put("size", size);
            data.put("modified", modified);
            data.put("added", added);
            data.put("v", CACHE_VERSION);
            kept.put(key, data);
        }
        items.sort(Comparator.comparing(i -> i.title().toLowerCase(Locale.ROOT)));
        return new Scan(items, kept);
    }

    /** Reads one file, without the cache. A file that cannot be read still shows, by its name. */
    public static LibraryItem read(Path file, LibraryItem.Kind kind) {
        LibraryItem.Format format = LibraryItem.Format.of(file);
        if (format == LibraryItem.Format.DJVU) {
            // Its data is not read: shown by its name.
            return new LibraryItem(file, kind, format, name(file), null, null, null, 0, null, null);
        }
        try {
            return format == LibraryItem.Format.PDF ? readPdf(file, kind) : readEpub(file, kind);
        } catch (IOException | RuntimeException broken) {
            return new LibraryItem(file, kind, format, name(file), null, null, null, 0, null, null);
        }
    }

    private static long created(Path file) {
        try {
            return Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes.class).creationTime().toMillis();
        } catch (IOException unreadable) {
            return 0;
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
                    null, year, document.getNumberOfPages(), subject, doi,
                    blankToNull(document.getDocumentCatalog().getLanguage()), 0);
        }
    }

    private static LibraryItem readEpub(Path file, LibraryItem.Kind kind) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            Document container = xml(zip, zip.getEntry("META-INF/container.xml"));
            Element rootfile = (Element) container.getElementsByTagNameNS("*", "rootfile").item(0);
            String opfPath = rootfile.getAttribute("full-path");
            Document opf = xml(zip, zip.getEntry(opfPath));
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
                    date != null && date.length() >= 4 ? date.substring(0, 4) : null, pages(zip, opf, opfPath),
                    dc(opf, "description"), doi, dc(opf, "language"), 0);
        }
    }

    /** The pages an EPUB would have in print: the letters of the text in its spine, by a page's worth. */
    static int pages(ZipFile zip, Document opf, String opfPath) {
        Map<String, String> hrefs = new HashMap<>();
        NodeList items = opf.getElementsByTagNameNS("*", "item");
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            hrefs.put(item.getAttribute("id"), item.getAttribute("href"));
        }
        int slash = opfPath.lastIndexOf('/');
        String base = slash < 0 ? "" : opfPath.substring(0, slash + 1);
        long letters = 0;
        NodeList spine = opf.getElementsByTagNameNS("*", "itemref");
        for (int i = 0; i < spine.getLength(); i++) {
            String href = hrefs.get(((Element) spine.item(i)).getAttribute("idref"));
            ZipEntry entry = href == null ? null : zip.getEntry(base + java.net.URLDecoder.decode(href,
                    java.nio.charset.StandardCharsets.UTF_8));
            if (entry == null) {
                continue;
            }
            try (InputStream in = zip.getInputStream(entry)) {
                letters += letters(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            } catch (IOException unreadable) {
                // the other chapters still count
            }
        }
        return letters == 0 ? 0 : (int) Math.max(1, Math.round((double) letters / LETTERS_PER_PAGE));
    }

    /** The letters a page of XHTML shows: no markup, no styles or scripts, spaces run together. */
    static int letters(String xhtml) {
        String text = xhtml.replaceAll("(?is)<(head|style|script)\\b.*?</\\1>", " ")
                .replaceAll("(?s)<[^>]*>", " ")
                .replaceAll("&[#a-zA-Z0-9]+;", "x")
                .replaceAll("\\s+", " ")
                .strip();
        return text.length();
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
        putIfSet(data, "language", item.language());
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
                    (int) number(data.get("pages")), text(data.get("summary")), text(data.get("doi")),
                    text(data.get("language")), 0);
        } catch (RuntimeException old) {
            return null;
        }
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
