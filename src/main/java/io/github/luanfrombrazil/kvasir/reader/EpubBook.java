package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.xml.Xml;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The text of an EPUB, read for the reader: its chapters in the order of the spine, each one a
 * list of headings and paragraphs. Pictures, tables and styles are left out; the reader sets
 * the text in its own page style (D-86).
 */
public final class EpubBook {

    /** What a block is in the book. */
    public enum Role {
        PART, CHAPTER, SECTION, SUBSECTION,
        /** A line above a title with its number: "Capítulo 3". */
        KICKER,
        EPIGRAPH,
        /** The topics or the summary at the start of a chapter. */
        SUMMARY,
        /** The title of a table, the text in its cells and the notes under it. */
        CAPTION, TABLE, NOTE,
        BODY;

        public boolean heading() {
            return ordinal() <= KICKER.ordinal();
        }
    }

    /**
     * One block of text. A heading has a level from 1 to 6; a paragraph has level 0.
     *
     * @param split where the title itself starts, after its number or label ("1. ", "Livro I "), or 0
     */
    public record Block(int level, String text, Role role, int split) {

        public Block(int level, String text) {
            this(level, text, level == 0 ? Role.BODY : level == 1 ? Role.CHAPTER : level == 2 ? Role.SECTION
                    : Role.SUBSECTION, 0);
        }

        public boolean heading() {
            return role.heading();
        }

        /** The number or label in front of the title, without the mark that ends it; "" when there is none. */
        public String label() {
            return text.substring(0, split).replaceAll("[\\s.:–—-]+$", "").replaceAll("^(\\d+)\\)$", "$1");
        }

        public String title() {
            return text.substring(split);
        }
    }

    /**
     * @param tables the tables among the blocks
     * @param number the number of the chapter, the book's own or counted, or ""
     */
    public record Chapter(String title, List<Block> blocks, List<EpubTable> tables, String number) {

        public Chapter(String title, List<Block> blocks) {
            this(title, blocks, List.of(), "");
        }

        Chapter numbered(String value) {
            return new Chapter(title, blocks, tables, value);
        }
    }

    /** What is read in one file of the book. */
    record Page(List<Block> blocks, List<EpubTable> tables) {
    }

    private static final Set<String> HEADINGS = Set.of("h1", "h2", "h3", "h4", "h5", "h6");
    private static final Set<String> PARAGRAPHS = Set.of("p", "li", "blockquote", "pre", "dd", "dt", "figcaption", "td");

    private EpubBook() {
    }

    public static List<Chapter> read(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            Document container = xml(zip, "META-INF/container.xml");
            Element rootfile = (Element) container.getElementsByTagNameNS("*", "rootfile").item(0);
            String opfPath = rootfile.getAttribute("full-path");
            Document opf = xml(zip, opfPath);
            Map<String, String> manifest = new HashMap<>();
            NodeList items = opf.getElementsByTagNameNS("*", "item");
            for (int i = 0; i < items.getLength(); i++) {
                Element item = (Element) items.item(i);
                manifest.put(item.getAttribute("id"), item.getAttribute("href"));
            }
            Map<String, List<EpubStructure.Label>> contents = contents(zip, opf, opfPath);
            Map<String, String> sheets = new HashMap<>();
            List<Chapter> chapters = new ArrayList<>();
            NodeList spine = opf.getElementsByTagNameNS("*", "itemref");
            for (int i = 0; i < spine.getLength(); i++) {
                String href = manifest.get(((Element) spine.item(i)).getAttribute("idref"));
                if (href == null) {
                    continue;
                }
                String path = resolve(opfPath, href);
                List<EpubStructure.Label> labels = contents.getOrDefault(path, List.of());
                Page read;
                try {
                    Document page = xml(zip, path);
                    read = page(page, styles(zip, path, page, sheets), labels);
                } catch (IOException broken) {
                    continue;
                }
                List<Block> blocks = read.blocks();
                if (blocks.isEmpty()) {
                    continue;
                }
                String title = labels.isEmpty() ? null : labels.getFirst().text();
                if (title == null) {
                    title = blocks.stream().filter(Block::heading).map(Block::text).findFirst()
                            .orElse("Capítulo " + (chapters.size() + 1));
                }
                chapters.add(new Chapter(title, blocks, read.tables(), ""));
            }
            return numbered(chapters);
        }
    }

    private static final Pattern CHAPTER_NUMBER = Pattern.compile(
            "(?:(?:cap[ií]tulo|chapter|cap\\.)\\s*)?(\\d+(?:\\.\\d+)*|[IVXLC]+)[.:]?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    /** What comes before and after the chapters of a book, and is not counted among them. */
    private static final Pattern UNNUMBERED = Pattern.compile(
            "(?:pref[aá]cio|pr[oó]logo|ep[ií]logo|posf[aá]cio|introdu|apresenta|agradec|sum[aá]rio|[ií]ndice|gloss|refer[eê]nc"
                    + "|bibliog|notas|sobre |cr[eé]ditos|capa|folha de rosto|dedicat|ap[eê]ndice|anexo|preface|prologue|epilogue"
                    + "|foreword|introduction|acknowledg|contents|index|notes|about |copyright|cover|dedication|appendix"
                    + "|ficha t[eé]cnica|colof[aã]o|colophon|imprint|direitos|table of contents).*",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** The number a label carries, "3" of "Capítulo 3" or "3.4", or "". */
    static String number(String label) {
        Matcher number = CHAPTER_NUMBER.matcher(label.strip());
        return number.matches() ? number.group(1) : "";
    }

    /** Gives each chapter its number: the book's own or, in a book with none, its place among the chapters. */
    private static List<Chapter> numbered(List<Chapter> chapters) {
        List<Chapter> result = new ArrayList<>();
        for (Chapter chapter : chapters) {
            List<Block> blocks = chapter.blocks();
            String number = "";
            for (int i = 0; i < blocks.size(); i++) {
                if (blocks.get(i).role() == Role.CHAPTER) {
                    number = number(blocks.get(i).label());
                    if (number.isEmpty() && i > 0 && blocks.get(i - 1).role() == Role.KICKER) {
                        number = number(blocks.get(i - 1).text());
                    }
                    if (number.isEmpty()) {
                        number = number(blocks.get(i).title());
                    }
                    break;
                }
            }
            result.add(chapter.numbered(number));
        }
        if (result.stream().anyMatch(c -> !c.number().isEmpty())) {
            return result;
        }
        int count = 0;
        for (int i = 0; i < result.size(); i++) {
            Chapter chapter = result.get(i);
            Block title = chapter.blocks().stream().filter(b -> b.role() == Role.CHAPTER).findFirst().orElse(null);
            if (title != null && !UNNUMBERED.matcher(title.text()).matches()
                    && chapter.blocks().stream().anyMatch(b -> b.role() == Role.BODY && b.text().length() > 150)) {
                result.set(i, chapter.numbered(String.valueOf(++count)));
            }
        }
        return result;
    }

    /** Elements that end the paragraph being gathered: what comes after them starts a new one. */
    private static final Set<String> BLOCKS = Set.of("div", "section", "article", "header", "footer", "aside", "nav",
            "main", "figure", "ul", "ol", "dl", "table", "thead", "tbody", "tfoot", "tr", "hr", "body", "center");

    /** The headings and paragraphs of a page of XHTML, for tests. */
    static List<Block> blocks(String xhtml, EpubStructure.Label... labels) throws IOException {
        return page(xhtml, labels).blocks();
    }

    static Page page(String xhtml, EpubStructure.Label... labels) throws IOException {
        Document page = Xml.parse(new ByteArrayInputStream(xhtml.getBytes(StandardCharsets.UTF_8)));
        return page(page, styles(null, "", page, new HashMap<>()), List.of(labels));
    }

    private static Page page(Document page, EpubStyles styles, List<EpubStructure.Label> labels) {
        List<EpubStructure.Raw> raws = new ArrayList<>();
        NodeList bodies = page.getElementsByTagNameNS("*", "body");
        if (bodies.getLength() > 0) {
            collect(bodies.item(0), raws, styles);
        }
        List<EpubTable> tables = EpubTable.find(raws, styles);
        return new Page(EpubStructure.name(raws, styles, labels, EpubTable.roles(tables, raws)), tables);
    }

    /** The style sheets of a page: the ones it links to, read once for the whole book, and its own. */
    private static EpubStyles styles(ZipFile zip, String path, Document page, Map<String, String> sheets) {
        EpubStyles styles = new EpubStyles();
        NodeList links = page.getElementsByTagNameNS("*", "link");
        for (int i = 0; zip != null && i < links.getLength(); i++) {
            Element link = (Element) links.item(i);
            if (link.getAttribute("rel").contains("stylesheet")) {
                styles.add(sheets.computeIfAbsent(resolve(path, link.getAttribute("href")), name -> text(zip, name)));
            }
        }
        NodeList own = page.getElementsByTagNameNS("*", "style");
        for (int i = 0; i < own.getLength(); i++) {
            styles.add(own.item(i).getTextContent());
        }
        return styles;
    }

    private static String text(ZipFile zip, String name) {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) {
            return "";
        }
        try (InputStream in = zip.getInputStream(entry)) {
            return new String(Xml.read(in), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            return "";
        }
    }

    /** Where a title may go on after its number or its first line; never part of the text. */
    private static final char BREAK = '';

    /**
     * The headings and paragraphs, in order. Text and inline elements (a link, an italic, a span)
     * are gathered into one paragraph, which only ends where a block starts (a paragraph, a div,
     * a heading, a list item) or at two line breaks in a row. A block with blocks inside is split into them.
     */
    private static void collect(Node node, List<EpubStructure.Raw> into, EpubStyles styles) {
        StringBuilder paragraph = new StringBuilder();
        boolean afterBreak = false;
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) {
                String text = child.getTextContent();
                paragraph.append(text);
                if (!text.isBlank()) {
                    afterBreak = false;
                }
                continue;
            }
            if (child.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            String name = nameOf(child);
            if (name.equals("script") || name.equals("style")) {
                continue;
            }
            if (name.equals("br")) {
                if (afterBreak) {
                    flush(node, 0, paragraph, into);
                    afterBreak = false;
                } else {
                    paragraph.append(' ').append(BREAK);
                    afterBreak = true;
                }
                continue;
            }
            afterBreak = false;
            if (HEADINGS.contains(name)) {
                flush(node, 0, paragraph, into);
                inline(child, paragraph);
                flush(child, name.charAt(1) - '0', paragraph, into);
            } else if (PARAGRAPHS.contains(name) || BLOCKS.contains(name) || hasBlocks(child)) {
                flush(node, 0, paragraph, into);
                collect(child, into, styles);
            } else {
                // An inline element: its text joins the paragraph, with the spaces around it as written.
                boolean first = paragraph.toString().isBlank();
                boolean glued = !paragraph.isEmpty() && Character.isLetter(paragraph.charAt(paragraph.length() - 1));
                if (smallCapitals(child, node, styles, glued)) {
                    appendSmallCapitals(child.getTextContent(), paragraph);
                    continue;
                }
                String raised = script(child);
                if (raised != null) {
                    paragraph.append(raised);
                    continue;
                }
                inline(child, paragraph);
                if (first && isNumber(child)) {
                    paragraph.append(BREAK);
                }
            }
        }
        flush(node, 0, paragraph, into);
    }

    /** The text of an element, with the line breaks and the number it starts with marked. */
    private static void inline(Node node, StringBuilder into) {
        boolean first = true;
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) {
                into.append(child.getTextContent());
            } else if (child.getNodeType() == Node.ELEMENT_NODE && nameOf(child).equals("br")) {
                into.append(BREAK);
            } else if (child.getNodeType() == Node.ELEMENT_NODE && script(child) != null) {
                into.append(script(child));
            } else if (child.getNodeType() == Node.ELEMENT_NODE) {
                inline(child, into);
                if (first && isNumber(child)) {
                    into.append(BREAK);
                }
            } else {
                continue;
            }
            first &= child.getTextContent().isBlank();
        }
    }

    private static final String DIGITS = "0123456789+-=()n";
    private static final String SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿ";
    private static final String SUBSCRIPTS = "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₙ";

    /**
     * The text of a sup or a sub in the raised or lowered characters of Unicode, as the reader
     * sets the text in one size: the call of a note ("TERROR³⁴"), a power, an index. Null when it
     * is not one, holds blocks, or holds a character with no such form (it is then read as
     * written). The text of the blocks and the cells of a table both take it from here.
     */
    static String script(Node node) {
        String name = nameOf(node);
        if (!name.equals("sup") && !name.equals("sub") || hasBlocks(node)) {
            return null;
        }
        String text = node.getTextContent().strip();
        if (text.isEmpty()) {
            return null;
        }
        String forms = name.equals("sup") ? SUPERSCRIPTS : SUBSCRIPTS;
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            int at = DIGITS.indexOf(c);
            if (at < 0) {
                return null;
            }
            out.append(forms.charAt(at));
        }
        return out.toString();
    }

    /**
     * Whether an element holds words typed in capitals and set smaller, as small capitals are
     * faked ("<small>TODOS OS MORALISTAS</small> em que..."). The reader sets the text in one
     * size, so these words would read as shouting. A single word counts only when glued to the
     * letter before it ("c<small>ONSAGRADO</small>"); alone it is an acronym or a sign.
     */
    private static boolean smallCapitals(Node node, Node parent, EpubStyles styles, boolean glued) {
        String text = node.getTextContent().strip();
        String words = glued ? ".*\\p{L}{2}.*" : ".*\\p{L}{2}.*\\s.*\\p{L}{2}.*";
        if (!text.matches(words) || !text.equals(text.toUpperCase(java.util.Locale.ROOT))
                || !(node instanceof Element element) || !(parent instanceof Element around)) {
            return false;
        }
        return nameOf(element).equals("small") || styles.size(element) < styles.size(around) * 0.9;
    }

    /**
     * Adds small capitals to the paragraph as a sentence would be written: a capital where a
     * sentence starts and lowercase after it. A letter glued in front of them is the capital of
     * the first word, which some books lost in the conversion ("c<small>ONSAGRADO</small>").
     */
    private static void appendSmallCapitals(String text, StringBuilder paragraph) {
        StringBuilder lower = new StringBuilder(text.toLowerCase(java.util.Locale.ROOT));
        int end = paragraph.length();
        if (end > 0 && Character.isLetter(paragraph.charAt(end - 1))) {
            paragraph.setCharAt(end - 1, Character.toUpperCase(paragraph.charAt(end - 1)));
        } else {
            String before = paragraph.toString().strip();
            boolean starts = before.isEmpty() || before.matches("(?s).*[.!?:—–\"“]$");
            for (int i = 0; starts && i < lower.length(); i++) {
                if (Character.isLetter(lower.charAt(i))) {
                    lower.setCharAt(i, Character.toUpperCase(lower.charAt(i)));
                    break;
                }
            }
        }
        Matcher sentence = Pattern.compile("[.!?]\\s+(\\p{L})").matcher(lower);
        while (sentence.find()) {
            lower.setCharAt(sentence.start(1), Character.toUpperCase(lower.charAt(sentence.start(1))));
        }
        paragraph.append(lower);
    }

    private static boolean isNumber(Node node) {
        return node.getTextContent().strip().matches("\\d+(\\.\\d+)*");
    }

    private static void flush(Node node, int level, StringBuilder paragraph, List<EpubStructure.Raw> into) {
        String raw = paragraph.toString();
        paragraph.setLength(0);
        String text = clean(raw.replace(String.valueOf(BREAK), ""));
        if (text.isEmpty()) {
            return;
        }
        String heading = clean(raw.replace(BREAK, ' '));
        int split = 0;
        for (int at = raw.indexOf(BREAK); at >= 0 && split == 0; at = raw.indexOf(BREAK, at + 1)) {
            int before = clean(raw.substring(0, at).replace(BREAK, ' ')).length();
            split = before > 0 && before < heading.length() ? before + 1 : 0;
        }
        into.add(new EpubStructure.Raw((Element) node, text, heading, split, level));
    }

    static String nameOf(Node node) {
        return (node.getLocalName() == null ? node.getNodeName() : node.getLocalName()).toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean hasBlocks(Node node) {
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                String name = nameOf(child);
                if (HEADINGS.contains(name) || PARAGRAPHS.contains(name) || BLOCKS.contains(name) || hasBlocks(child)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The entries of the table of contents, by the file they point at (EPUB 3 nav, or EPUB 2 NCX). */
    private static Map<String, List<EpubStructure.Label>> contents(ZipFile zip, Document opf, String opfPath) {
        Map<String, List<EpubStructure.Label>> labels = new HashMap<>();
        NodeList items = opf.getElementsByTagNameNS("*", "item");
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            boolean ncx = "application/x-dtbncx+xml".equals(item.getAttribute("media-type"));
            if (!ncx && !item.getAttribute("properties").contains("nav")) {
                continue;
            }
            String path = resolve(opfPath, item.getAttribute("href"));
            try {
                Document read = xml(zip, path);
                NodeList points = ncx ? read.getElementsByTagNameNS("*", "navPoint")
                        : tableOfContents(read).getElementsByTagNameNS("*", "a");
                for (int p = 0; p < points.getLength(); p++) {
                    Element point = (Element) points.item(p);
                    Element label = ncx ? (Element) point.getElementsByTagNameNS("*", "text").item(0) : point;
                    Element target = ncx ? (Element) point.getElementsByTagNameNS("*", "content").item(0) : point;
                    if (label == null || target == null) {
                        continue;
                    }
                    int depth = ncx ? 1 : 0;
                    for (Node up = point.getParentNode(); up != null; up = up.getParentNode()) {
                        if (up.getNodeType() == Node.ELEMENT_NODE && nameOf(up).equals(ncx ? "navpoint" : "ol")) {
                            depth++;
                        }
                    }
                    labels.computeIfAbsent(withoutAnchor(resolve(path, target.getAttribute(ncx ? "src" : "href"))),
                            f -> new ArrayList<>()).add(new EpubStructure.Label(clean(label.getTextContent()), depth));
                }
            } catch (IOException | RuntimeException ignored) {
                // a book without a usable table of contents takes the titles from its headings
            }
        }
        return labels;
    }

    /** The EPUB 3 nav of the contents: not the page list nor the landmarks; the first nav when none says. */
    private static Element tableOfContents(Document nav) {
        NodeList navs = nav.getElementsByTagNameNS("*", "nav");
        for (int i = 0; i < navs.getLength(); i++) {
            Element candidate = (Element) navs.item(i);
            if (EpubStructure.types(candidate).contains(" toc ")) {
                return candidate;
            }
        }
        return navs.getLength() > 0 ? (Element) navs.item(0) : nav.getDocumentElement();
    }

    private static String withoutAnchor(String path) {
        int hash = path.indexOf('#');
        return hash < 0 ? path : path.substring(0, hash);
    }

    /** A path inside the zip, relative to the file that mentions it. */
    static String resolve(String from, String href) {
        int slash = from.lastIndexOf('/');
        String base = slash < 0 ? "" : from.substring(0, slash + 1);
        String target = java.net.URLDecoder.decode(href.replace("+", "%2B"), StandardCharsets.UTF_8);
        java.util.Deque<String> parts = new java.util.ArrayDeque<>();
        for (String part : (base + target).split("/")) {
            if (part.equals("..")) {
                parts.pollLast();
            } else if (!part.isEmpty() && !part.equals(".")) {
                parts.addLast(part);
            }
        }
        return String.join("/", parts);
    }

    private static String clean(String text) {
        return text == null ? "" : text.replace(' ', ' ').replaceAll("\\s+", " ").strip();
    }

    private static Document xml(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) {
            throw new IOException("Missing entry in EPUB: " + name);
        }
        try (InputStream in = zip.getInputStream(entry)) {
            return Xml.parse(in);
        }
    }

}
