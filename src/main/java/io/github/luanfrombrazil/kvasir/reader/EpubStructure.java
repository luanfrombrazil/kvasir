package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.EpubBook.Block;
import io.github.luanfrombrazil.kvasir.reader.EpubBook.Role;
import io.github.luanfrombrazil.kvasir.text.Fold;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds what each block of a page is: many books mark their titles only with a class. The signs
 * are read from the surest to the least sure: the heading tags, {@code epub:type} and
 * {@code role}, the names and styles of the classes, the table of contents, and how the block
 * looks at the start of a chapter. Blocks are only named here, never joined or split: the marks
 * of the reader point at them by their place.
 */
final class EpubStructure {

    /**
     * A block as it is written in the page.
     *
     * @param body    its text as a paragraph
     * @param heading its text as a title, where a line break is a space
     * @param split   where the title goes on after its number or its first line, or 0
     * @param level   1 to 6 for a heading tag, 0 for the others
     */
    record Raw(Element element, String body, String heading, int split, int level) {
    }

    /** An entry of the table of contents, and how deep it is. */
    record Label(String text, int depth) {
    }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final String NUMERAL = "(?:\\d+|[ivxlc]+|um|uma|dois|duas|tr[eê]s|quatro|cinco|seis|sete|oito|nove|dez"
            + "|one|two|three|four|five|six|seven|eight|nine|ten)";
    private static final String PART_NAME = "(?:(?:livro|parte|part|book|tomo)\\s+" + NUMERAL
            + "|(?:primeira|segunda|terceira|quarta|quinta|sexta|s[eé]tima)\\s+parte)\\b";
    private static final Pattern PART = Pattern.compile(PART_NAME, FLAGS);
    private static final String CHAPTER_NAME = "(?:cap[ií]tulo|chapter|cap\\.)\\s*" + NUMERAL + "\\b";
    private static final String APPENDIX_NAME = "(?:ap[eê]ndice|anexo|appendix)\\s+(?:" + NUMERAL + "|\\w)\\b";
    /** A line with only the number of what comes next: "Capítulo 3", "Livro I", "3". */
    private static final Pattern NUMBER_LINE = Pattern.compile("(?:" + CHAPTER_NAME + "|" + PART_NAME
            + "|\\d{1,3}|" + APPENDIX_NAME + ")[.:]?", FLAGS);
    /** The number in front of a title, in the same line: "1. ", "3.4 ", "Capítulo 3: ". */
    private static final Pattern NUMBERED = Pattern.compile("(?:\\d{1,3}(?:\\.\\d+)+\\.?|\\d{1,3}[.:)]|\\d{1,3}\\s*[–—-]|(?:"
            + CHAPTER_NAME + "|" + PART_NAME + "|" + APPENDIX_NAME + ")\\s*[.:–—-])\\s+(?=\\S)", FLAGS);

    private static final Pattern NOT_TITLE = Pattern.compile(
            "caption|legenda|figur|table|tabela|toc|sumario|index|note|nota|footer|author|autor|copyright");
    private static final Pattern TITLE = Pattern.compile("title|titulo|heading|chaphead|subhead|capitulo");
    private static final Pattern MAYBE_TITLE = Pattern.compile(
            "(?:^| )(?:chapter|chap|cap|head|part|parte|livro|sec|section|secao)(?: |$)");
    private static final Pattern EPIGRAPH = Pattern.compile("epigra");
    private static final Pattern SUMMARY = Pattern.compile("(?:^| )(?:summary|resumo|abstract)");
    private static final int LONGEST_TITLE = 180;

    private final List<Raw> raws;
    private final EpubStyles styles;
    private final List<Label> labels;
    /** The blocks already known: the cells of the tables, their titles and their notes. */
    private final Role[] known;

    private EpubStructure(List<Raw> raws, EpubStyles styles, List<Label> labels, Role[] known) {
        this.known = known;
        this.raws = raws;
        this.styles = styles;
        this.labels = labels;
    }

    static List<Block> name(List<Raw> raws, EpubStyles styles, List<Label> labels, Role[] known) {
        return new EpubStructure(raws, styles, labels, known).blocks();
    }

    /** Whether the text is only a number such as "Capítulo 3", with no title of its own. */
    static boolean isNumberLine(String text) {
        return NUMBER_LINE.matcher(text).matches();
    }

    private List<Block> blocks() {
        Role[] roles = roles();
        joinNumberLines(roles);
        List<Block> blocks = new ArrayList<>();
        for (int i = 0; i < roles.length; i++) {
            Raw raw = raws.get(i);
            Role role = roles[i] == null ? Role.BODY : roles[i];
            if (!role.heading()) {
                blocks.add(new Block(0, raw.body(), role, 0));
                continue;
            }
            int level = raw.level() > 0 ? raw.level() : role == Role.SECTION ? 2 : role == Role.SUBSECTION ? 3 : 1;
            int split = raw.split();
            if (split == 0) {
                Matcher number = NUMBERED.matcher(raw.heading());
                split = number.lookingAt() ? number.end() : 0;
            }
            blocks.add(new Block(level, raw.heading(), role, role == Role.KICKER ? 0 : split));
        }
        return blocks;
    }

    private Role[] roles() {
        Role[] roles = new Role[raws.size()];
        int top = raws.stream().mapToInt(Raw::level).filter(l -> l > 0).min().orElse(0);
        double common = commonSize();
        boolean longText = raws.stream().anyMatch(r -> r.level() == 0 && r.body().length() > 150);
        boolean titled = false;
        boolean started = false;
        int opening = 0;
        String chapterClass = null;
        for (int i = 0; i < roles.length; i++) {
            Raw raw = raws.get(i);
            if (known[i] != null) {
                roles[i] = known[i];
                started = true;
                continue;
            }
            Element element = raw.element();
            Role role;
            if (inMatter(element)) {
                // The table of contents or the imprint of the book: its first title, and lines.
                roles[i] = titled ? null : Role.CHAPTER;
                titled = true;
                continue;
            }
            if (raw.level() > 0) {
                // A file that starts in the middle of a chapter has only its sections.
                int rank = raw.level() - top + (started && !titled && top > 1 ? 1 : 0);
                role = rank == 0 ? Role.CHAPTER : rank == 1 ? Role.SECTION : Role.SUBSECTION;
            } else {
                role = declared(raw);
                if (role == null && raw.heading().length() <= LONGEST_TITLE && !inList(element)) {
                    role = titleRole(raw, titled, started, longText, common, chapterClass);
                }
                if (role == null && titled && !started && opening < 4 && longText && raw.body().length() <= 700
                        && !inList(element) && styles.mostlyItalic(element)) {
                    // Right under the title, in italics: the topics of the chapter, or a quotation.
                    role = raw.body().contains(" — ") || raw.body().contains(" – ") ? Role.SUMMARY : Role.EPIGRAPH;
                    opening++;
                }
            }
            if (role == Role.CHAPTER) {
                if (isPart(raw)) {
                    role = Role.PART;
                } else if (chapterClass == null && raw.level() == 0 && !element.getAttribute("class").isBlank()) {
                    chapterClass = element.getAttribute("class");
                }
                titled = true;
                started = false;
                opening = 0;
            } else if (role == null && !NUMBER_LINE.matcher(raw.heading()).matches()) {
                started = true;
            }
            roles[i] = role;
        }
        return roles;
    }

    /** Whether a short block with no tag of its own is a title, and which. */
    private Role titleRole(Raw raw, boolean titled, boolean started, boolean longText, double common, String chapterClass) {
        Element element = raw.element();
        String text = raw.heading();
        boolean sentence = text.matches(".*[.;,]$");
        String names = names(element);
        boolean named = TITLE.matcher(names.replace(" ", "")).find();
        boolean large = !sentence && styles.size(element) >= common * 1.25;
        boolean marked = (named || large) && !NOT_TITLE.matcher(words(element.getAttribute("class")).replace(" ", "")).find();
        boolean likely = !started && !sentence
                && (MAYBE_TITLE.matcher(names).find() || longText && text.length() <= 120 && looksLikeTitle(element, text));
        Label label = label(raw);
        if (!marked && !likely && label == null) {
            return null;
        }
        if (!titled && !started || chapterClass != null && chapterClass.equals(element.getAttribute("class"))
                || label != null && label.depth() <= labels.getFirst().depth()) {
            return Role.CHAPTER;
        }
        return names.contains("sub") || styles.italic(element) ? Role.SUBSECTION : Role.SECTION;
    }

    /** A line with only a number, right before a title, belongs to that title. */
    private void joinNumberLines(Role[] roles) {
        boolean started = false;
        for (int i = 0; i < roles.length; i++) {
            String text = raws.get(i).heading();
            boolean free = roles[i] == null || roles[i].heading();
            if (free && NUMBER_LINE.matcher(text).matches() && !inList(raws.get(i).element())) {
                Role next = i + 1 < roles.length ? roles[i + 1] : null;
                boolean title = next == Role.CHAPTER || next == Role.PART
                        || next == Role.SECTION && (roles[i] == Role.CHAPTER || roles[i] == Role.PART);
                if (title) {
                    roles[i] = Role.KICKER;
                    roles[i + 1] = PART.matcher(text).lookingAt() ? Role.PART : next == Role.PART ? Role.PART : Role.CHAPTER;
                    continue;
                }
                if (roles[i] == null && !started && !text.matches("\\d+[.:]?")) {
                    roles[i] = PART.matcher(text).lookingAt() ? Role.PART : Role.CHAPTER;
                }
            }
            started |= roles[i] == null;
        }
    }

    private static boolean isPart(Raw raw) {
        if (PART.matcher(raw.heading()).lookingAt()) {
            return true;
        }
        for (Node node = raw.element(); node instanceof Element e; node = node.getParentNode()) {
            String types = types(e);
            if (types.contains(" chapter ") || types.contains(" doc-chapter ")) {
                return false;
            }
            if (types.contains(" part ") || types.contains(" doc-part ")) {
                return true;
            }
        }
        return false;
    }

    /** What {@code epub:type}, {@code role} or a name such as "epigraph" says, or null. */
    private static Role declared(Raw raw) {
        boolean alone = raw.heading().length() <= LONGEST_TITLE;
        for (Node node = raw.element(); node instanceof Element e && !EpubBook.nameOf(e).equals("body"); node = node.getParentNode()) {
            String types = types(e);
            String names = words(e.getAttribute("class"));
            if (types.contains("epigraph ") || EPIGRAPH.matcher(names).find()) {
                return Role.EPIGRAPH;
            }
            if (types.contains("abstract ") || SUMMARY.matcher(names).find() && !TITLE.matcher(names).find()) {
                return Role.SUMMARY;
            }
            // Of what is around, only a box with the title alone says something about it.
            if (!alone) {
                continue;
            }
            if (types.matches(".* (title|chapter|part|doc-chapter|doc-part) .*")) {
                return Role.CHAPTER;
            }
            if (types.matches(".* (subtitle|doc-subtitle|bridgehead) .*")) {
                return Role.SECTION;
            }
            alone = isAlone(e);
        }
        return null;
    }

    /**
     * Whether the block is in the table of contents or the imprint ({@code epub:type} "toc",
     * "imprint", "copyright-page"…), where the entries are often set as headings and the lines
     * as centered titles.
     */
    private static boolean inMatter(Element element) {
        for (Node node = element; node instanceof Element e; node = node.getParentNode()) {
            if (types(e).matches(".* (toc|doc-toc|landmarks|page-list|imprint|copyright-page|colophon|doc-colophon"
                    + "|imprimatur|errata|doc-errata) .*")) {
                return true;
            }
        }
        return false;
    }

    /** The epub:type and the role of an element, each word between spaces. */
    static String types(Element element) {
        String type = element.getAttributeNS("http://www.idpf.org/2007/ops", "type");
        return " " + (type.isEmpty() ? element.getAttribute("epub:type") : type) + " " + element.getAttribute("role") + " ";
    }

    private boolean looksLikeTitle(Element element, String text) {
        return styles.centered(element) || styles.uppercase(element)
                || text.equals(text.toUpperCase(Locale.ROOT)) && text.matches(".*\\p{L}{2}.*");
    }

    /** The entry of the table of contents, among the ones of this file, with the block's text. */
    private Label label(Raw raw) {
        String text = plain(raw.heading());
        String first = plain(raw.heading().substring(0, raw.split()));
        return labels.stream().filter(l -> !plain(l.text()).isEmpty())
                .filter(l -> plain(l.text()).equals(text) || plain(l.text()).equals(first)).findFirst().orElse(null);
    }

    private static String plain(String text) {
        return Fold.plain(text).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** The size most of the text has, so a book set large does not turn into titles. */
    private double commonSize() {
        Map<Double, Integer> lengths = new HashMap<>();
        for (Raw raw : raws) {
            if (raw.level() == 0) {
                lengths.merge(styles.size(raw.element()), raw.body().length(), Integer::sum);
            }
        }
        // A page with only a title has no common size: it is compared with the normal one.
        return lengths.entrySet().stream().filter(e -> e.getValue() > LONGEST_TITLE)
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(1.0);
    }

    private static boolean inList(Element element) {
        for (Node node = element; node instanceof Element e; node = node.getParentNode()) {
            if (EpubBook.nameOf(e).matches("li|td|th|dt|dd|pre|figcaption|figure|nav|table|aside")) {
                return true;
            }
        }
        return false;
    }

    /** The names given to the block, or to a box with nothing else in it. */
    private static String names(Element element) {
        StringBuilder names = new StringBuilder();
        for (Node node = element; node instanceof Element e && !EpubBook.nameOf(e).matches("body|section|article"); node = node.getParentNode()) {
            names.append(words(e.getAttribute("class"))).append(' ').append(words(e.getAttribute("id"))).append(' ');
            if (!isAlone(e)) {
                break;
            }
        }
        return names.toString();
    }

    /** Whether there is no other text in the box around an element. */
    private static boolean isAlone(Element element) {
        for (Node node = element.getParentNode() == null ? null : element.getParentNode().getFirstChild(); node != null;
             node = node.getNextSibling()) {
            if (node != element && !node.getTextContent().isBlank()) {
                return false;
            }
        }
        return true;
    }

    /** "chapterTitle_2" as "chapter title", with no accents. */
    static String words(String name) {
        return Fold.plain(name.replaceAll("(\\p{Ll})(\\p{Lu})", "$1 $2")).replaceAll("[^a-z]+", " ").strip();
    }
}
