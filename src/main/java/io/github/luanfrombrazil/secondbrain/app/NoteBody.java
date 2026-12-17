package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.graph.view.data.About;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The note's LaTeX as the expanded Nota shows it (D-106): headings, paragraphs, bullets and the
 * displayed formulas, the commands of the text taken away.
 */
final class NoteBody {

    /** More than this and the rest is left out: the editor shows the whole note. */
    static final int MAX_BLOCKS = 40;

    private static final Pattern HEADING = Pattern.compile("^\\\\(?:part|chapter|section|subsection|subsubsection|paragraph)\\*?\\s*\\{(.*)}\\s*$");
    private static final Pattern ITEM = Pattern.compile("^\\\\item(?:\\[[^]]*])?\\s*(.*)$");
    private static final Pattern MATH_BEGIN = Pattern.compile("^\\\\begin\\{(equation|align|gather|multline|eqnarray)\\*?}");
    private static final Pattern NOTE_LINK = Pattern.compile("\\\\nota\\{[^}]*}\\{([^}]*)}");
    private static final Pattern CITE = Pattern.compile("\\\\(?:paren|text|foot)?cite[a-z]*(?:\\[[^]]*])*\\{([^}]*)}");
    private static final Pattern ARGUMENT = Pattern.compile("\\\\[a-zA-Z]+\\*?(?:\\[[^]]*])?\\{([^{}]*)}");
    private static final Pattern COMMAND = Pattern.compile("\\\\[a-zA-Z]+\\*?(?:\\[[^]]*])?");

    /** The commands of math that are read as a word or a sign. */
    private static final java.util.Map<String, String> SYMBOLS = java.util.Map.ofEntries(
            java.util.Map.entry("sin", "sen"), java.util.Map.entry("cos", "cos"), java.util.Map.entry("tan", "tg"),
            java.util.Map.entry("log", "log"), java.util.Map.entry("ln", "ln"), java.util.Map.entry("exp", "exp"),
            java.util.Map.entry("lim", "lim"), java.util.Map.entry("cdot", "·"), java.util.Map.entry("circ", "∘"),
            java.util.Map.entry("times", "×"), java.util.Map.entry("to", "→"), java.util.Map.entry("infty", "∞"),
            java.util.Map.entry("le", "≤"), java.util.Map.entry("ge", "≥"), java.util.Map.entry("neq", "≠"),
            java.util.Map.entry("pi", "π"), java.util.Map.entry("alpha", "α"), java.util.Map.entry("beta", "β"),
            java.util.Map.entry("theta", "θ"), java.util.Map.entry("Delta", "Δ"), java.util.Map.entry("sum", "Σ"),
            java.util.Map.entry("int", "∫"));

    private NoteBody() {
    }

    static List<About.Block> parse(String tex) {
        List<About.Block> blocks = new ArrayList<>();
        if (tex == null || tex.isBlank()) {
            return blocks;
        }
        String body = tex;
        int begin = body.indexOf("\\begin{document}");
        if (begin >= 0) {
            body = body.substring(begin + "\\begin{document}".length());
            int end = body.indexOf("\\end{document}");
            body = end >= 0 ? body.substring(0, end) : body;
        }
        StringBuilder paragraph = new StringBuilder();
        StringBuilder formula = null;
        String closing = null;
        for (String raw : body.split("\\R")) {
            String line = withoutComment(raw).strip();
            if (formula != null) {
                int at = line.indexOf(closing);
                if (at >= 0) {
                    formula.append(' ').append(line, 0, at);
                    add(blocks, About.Kind.FORMULA, math(formula.toString()));
                    formula = null;
                    line = line.substring(at + closing.length()).strip();
                    if (line.isEmpty()) {
                        continue;
                    }
                } else {
                    formula.append(' ').append(line);
                    continue;
                }
            }
            Matcher math = MATH_BEGIN.matcher(line);
            String opener = line.startsWith("\\[") ? "\\[" : line.startsWith("$$") ? "$$" : math.find() ? math.group() : null;
            if (opener != null) {
                flush(blocks, paragraph);
                closing = opener.equals("\\[") ? "\\]" : opener.equals("$$") ? "$$" : "\\end{" + math.group(1);
                String rest = line.substring(opener.length());
                int at = rest.indexOf(closing);
                if (at >= 0) {
                    add(blocks, About.Kind.FORMULA, math(rest.substring(0, at)));
                } else {
                    formula = new StringBuilder(rest);
                }
                continue;
            }
            Matcher heading = HEADING.matcher(line);
            Matcher item = ITEM.matcher(line);
            if (line.isEmpty()) {
                flush(blocks, paragraph);
            } else if (heading.matches()) {
                flush(blocks, paragraph);
                add(blocks, About.Kind.HEADING, inline(heading.group(1)));
            } else if (item.matches()) {
                flush(blocks, paragraph);
                add(blocks, About.Kind.BULLET, inline(item.group(1)));
            } else if (line.startsWith("\\begin{") || line.startsWith("\\end{") || line.equals("\\maketitle")) {
                flush(blocks, paragraph);
            } else if (!blocks.isEmpty() && blocks.getLast().kind() == About.Kind.BULLET && paragraph.isEmpty()
                    && !raw.isBlank() && Character.isWhitespace(raw.charAt(0))) {
                // The item goes on in the next line.
                About.Block last = blocks.removeLast();
                blocks.add(new About.Block(About.Kind.BULLET, last.text() + " " + inline(line)));
            } else {
                paragraph.append(paragraph.isEmpty() ? "" : " ").append(line);
            }
        }
        flush(blocks, paragraph);
        return blocks.size() > MAX_BLOCKS ? List.copyOf(blocks.subList(0, MAX_BLOCKS)) : blocks;
    }

    private static final Pattern MD_HEADING = Pattern.compile("^ {0,3}#{1,6}[ \\t]+(.*?)[ \\t]*#*$");
    private static final Pattern MD_ITEM = Pattern.compile("^\\s*(?:[-*+]|\\d+[.)])\\s+(?:\\[[ xX]]\\s+)?(.*)$");
    private static final Pattern MD_FENCE = Pattern.compile("^ {0,3}(?:`{3,}|~{3,})");

    /** The same for a .md note: # headings, items, $$ formulas and paragraphs; code blocks are left out. */
    static List<About.Block> parseMarkdown(String markdown) {
        List<About.Block> blocks = new ArrayList<>();
        if (markdown == null || markdown.isBlank()) {
            return blocks;
        }
        StringBuilder paragraph = new StringBuilder();
        StringBuilder formula = null;
        boolean inCode = false;
        for (String raw : markdown.split("\\R")) {
            String line = raw.strip();
            if (MD_FENCE.matcher(raw).find()) {
                flushMarkdown(blocks, paragraph);
                inCode = !inCode;
                continue;
            }
            if (inCode) {
                continue;
            }
            if (formula != null) {
                int at = line.indexOf("$$");
                if (at >= 0) {
                    formula.append(' ').append(line, 0, at);
                    add(blocks, About.Kind.FORMULA, math(formula.toString()));
                    formula = null;
                } else {
                    formula.append(' ').append(line);
                }
                continue;
            }
            if (line.startsWith("$$")) {
                flushMarkdown(blocks, paragraph);
                String rest = line.substring(2);
                int at = rest.indexOf("$$");
                if (at >= 0) {
                    add(blocks, About.Kind.FORMULA, math(rest.substring(0, at)));
                } else {
                    formula = new StringBuilder(rest);
                }
                continue;
            }
            Matcher heading = MD_HEADING.matcher(line);
            Matcher item = MD_ITEM.matcher(raw);
            if (line.isEmpty() || line.matches("(?:-{3,}|\\*{3,}|_{3,})")) {
                flushMarkdown(blocks, paragraph);
            } else if (heading.matches()) {
                flushMarkdown(blocks, paragraph);
                add(blocks, About.Kind.HEADING, markdownInline(heading.group(1)));
            } else if (item.matches()) {
                flushMarkdown(blocks, paragraph);
                add(blocks, About.Kind.BULLET, markdownInline(item.group(1)));
            } else {
                paragraph.append(paragraph.isEmpty() ? "" : " ").append(line.replaceFirst("^>+\\s*", ""));
            }
        }
        if (!paragraph.isEmpty()) {
            add(blocks, About.Kind.PARAGRAPH, markdownInline(paragraph.toString()));
        }
        return blocks.size() > MAX_BLOCKS ? List.copyOf(blocks.subList(0, MAX_BLOCKS)) : blocks;
    }

    private static void flushMarkdown(List<About.Block> blocks, StringBuilder paragraph) {
        if (!paragraph.isEmpty()) {
            add(blocks, About.Kind.PARAGRAPH, markdownInline(paragraph.toString()));
            paragraph.setLength(0);
        }
    }

    /** The text of a line of Markdown without its marks: [[name|text]] is text, **x** is x, $x^2$ is x². */
    static String markdownInline(String text) {
        String result = text.replaceAll("\\[\\[([^\\]|]+)\\|([^\\]]*)]]", "$2").replaceAll("\\[\\[([^\\]]+)]]", "$1")
                .replaceAll("!?\\[([^\\]]*)]\\([^)]*\\)", "$1")
                .replaceAll("\\*\\*|__|~~|`", "")
                .replaceAll("(?<![\\w*])\\*(?=\\S)|(?<=\\S)\\*(?![\\w*])", "")
                .replaceAll("(?<!\\w)_(?=\\S)|(?<=\\S)_(?!\\w)", "");
        Matcher math = Pattern.compile("\\$([^$]+)\\$").matcher(result);
        result = math.replaceAll(m -> Matcher.quoteReplacement(math(m.group(1))));
        return result.replaceAll("\\s+", " ").strip();
    }

    private static void flush(List<About.Block> blocks, StringBuilder paragraph) {
        if (!paragraph.isEmpty()) {
            add(blocks, About.Kind.PARAGRAPH, inline(paragraph.toString()));
            paragraph.setLength(0);
        }
    }

    private static void add(List<About.Block> blocks, About.Kind kind, String text) {
        if (!text.isBlank()) {
            blocks.add(new About.Block(kind, text.strip()));
        }
    }

    /** The text without its commands: \textbf{x} is x, \nota{id}{x} is x, a citation in brackets. */
    static String inline(String text) {
        String result = NOTE_LINK.matcher(text).replaceAll(m -> Matcher.quoteReplacement(m.group(1)));
        result = CITE.matcher(result).replaceAll(m -> Matcher.quoteReplacement("[" + m.group(1).replace(" ", "") + "]"));
        String before;
        do {
            before = result;
            result = ARGUMENT.matcher(result).replaceAll(m -> Matcher.quoteReplacement(m.group(1)));
        } while (!result.equals(before));
        for (var symbol : SYMBOLS.entrySet()) {
            result = result.replaceAll("\\\\" + symbol.getKey() + "(?![a-zA-Z])", Matcher.quoteReplacement(symbol.getValue()));
        }
        result = COMMAND.matcher(result).replaceAll("");
        result = result.replace("\\\\", " ").replace("~", " ").replace("``", "“").replace("''", "”")
                .replaceAll("(?<!\\\\)\\$", "").replace("\\$", "$").replace("\\%", "%").replace("\\&", "&")
                .replace("{", "").replace("}", "");
        return result.replaceAll("\\s+", " ").strip();
    }

    /** A displayed formula read as plain signs: (f ∘ g)'(x) = f'(g(x)) · g'(x), a/b, x². */
    static String math(String tex) {
        String result = tex.replace("\\\\", " ").replace("&", "").replaceAll("\\\\[,;:! ]", " ")
                .replaceAll("\\\\q?quad(?![a-zA-Z])", " ").replaceAll("\\\\(left|right)(?![a-zA-Z])", "");
        String before;
        do {
            before = result;
            result = FRACTION.matcher(result).replaceAll(m -> Matcher.quoteReplacement(
                    group(m.group(1)) + "/" + group(m.group(2))));
            result = ROOT.matcher(result).replaceAll(m -> Matcher.quoteReplacement("√" + group(m.group(1))));
        } while (!result.equals(before));
        for (var symbol : SYMBOLS.entrySet()) {
            result = result.replaceAll("\\\\" + symbol.getKey() + "(?![a-zA-Z])", Matcher.quoteReplacement(symbol.getValue()));
        }
        result = result.replace("^2", "²").replace("^3", "³").replace("^{2}", "²").replace("^{3}", "³");
        result = COMMAND.matcher(result).replaceAll("").replace("{", "").replace("}", "").replace("_", " ");
        return result.replaceAll("\\s+", " ").strip();
    }

    private static final Pattern FRACTION = Pattern.compile("\\\\[dt]?frac\\{([^{}]*)}\\{([^{}]*)}");
    private static final Pattern ROOT = Pattern.compile("\\\\sqrt\\{([^{}]*)}");

    /** A part of a fraction in parentheses when it has more than one term. */
    private static String group(String part) {
        String trimmed = part.strip();
        return trimmed.matches("[\\w.²³]+") ? trimmed : "(" + trimmed + ")";
    }

    private static String withoutComment(String line) {
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '%' && (i == 0 || line.charAt(i - 1) != '\\')) {
                return line.substring(0, i);
            }
        }
        return line;
    }
}
