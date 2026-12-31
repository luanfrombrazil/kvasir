package io.github.luanfrombrazil.kvasir.note;

import org.commonmark.Extension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.ext.task.list.items.TaskListItemsExtension;
import org.commonmark.node.Block;
import org.commonmark.node.Document;
import org.commonmark.node.Node;
import org.commonmark.node.SourceSpan;
import org.commonmark.parser.IncludeSourceSpans;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.DefaultUrlSanitizer;
import org.commonmark.renderer.html.HtmlRenderer;
import org.commonmark.renderer.html.UrlSanitizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Turns the text of a .md note into the HTML of its paper (4.5). Each block keeps, in data-line,
 * the line of the .md it came from, counted from 0, so a double click on the paper finds it.
 * Formulas, $…$ and $$…$$, are kept out of the Markdown and left for KaTeX on the paper; a
 * reference [[name]] becomes a link to the note "note:name".
 *
 * <p>A note may come from someone else (an imported track, a .zip, the AI), so the HTML written in
 * it is shown as text, and its links keep only the web, e-mail and other notes.
 */
public final class MarkdownRenderer {

    private static final String NOTE = "note";
    /** The scheme of a link to another note, as in note:Limites. */
    public static final String NOTE_SCHEME = NOTE + ":";
    /** What a link of a note may open outside the app: a page of the web or an e-mail. */
    private static final List<String> OUTSIDE = List.of("http", "https", "mailto");
    private static final UrlSanitizer LINKS = new DefaultUrlSanitizer(
            Stream.concat(OUTSIDE.stream(), Stream.of(NOTE)).toList());
    /** A picture comes from the note's folder, the web or the text itself. */
    private static final UrlSanitizer PICTURES = new DefaultUrlSanitizer(List.of("http", "https", "data"));

    private static final List<Extension> EXTENSIONS = List.of(TablesExtension.create(),
            StrikethroughExtension.create(), TaskListItemsExtension.create());
    private static final Parser PARSER = Parser.builder().extensions(EXTENSIONS)
            .includeSourceSpans(IncludeSourceSpans.BLOCKS).build();
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder().extensions(EXTENSIONS)
            .attributeProviderFactory(context -> MarkdownRenderer::lineOf)
            .escapeHtml(true)
            .sanitizeUrls(true)
            .urlSanitizer(new UrlSanitizer() {
                @Override
                public String sanitizeLinkUrl(String url) {
                    return onNetwork(url) ? "" : LINKS.sanitizeLinkUrl(url);
                }

                @Override
                public String sanitizeImageUrl(String url) {
                    return onNetwork(url) ? "" : PICTURES.sanitizeImageUrl(url);
                }
            })
            .build();

    private static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,})");
    private static final Pattern INLINE_CODE = Pattern.compile("(`+)(?:(?!\\1).)+?\\1");
    private static final Pattern LINK = Pattern.compile("\\[\\[([^\\]|\\n]+)(?:\\|([^\\]\\n]*))?]]");
    /** $x$, with no space inside the dollars and no digit after the closing one, as in Pandoc. */
    private static final Pattern INLINE_MATH = Pattern.compile("(?<![\\\\$])\\$(?![\\s$])((?:\\\\.|[^$\\\\\\n])+?)(?<!\\s)\\$(?!\\d)");
    private static final Pattern DISPLAY_ON_LINE = Pattern.compile("(?<!\\\\)\\$\\$(.+?)(?<!\\\\)\\$\\$");
    private static final Pattern TOKEN = Pattern.compile("\u0002([ID])(\\d+)\u0003");

    private MarkdownRenderer() {
    }

    /** The HTML of the note's body, without the page around it. */
    public static String body(String markdown) {
        List<String> formulas = new ArrayList<>();
        String prepared = prepare(markdown, formulas);
        Document document = (Document) PARSER.parse(prepared);
        String html = RENDERER.render(document);
        return restore(html, formulas);
    }

    /** True for an address that a click on a link of the paper may open outside the app. */
    public static boolean opensOutside(String address) {
        int colon = address.indexOf(':');
        return colon > 0 && OUTSIDE.contains(address.substring(0, colon).toLowerCase(Locale.ROOT));
    }

    /**
     * {@code //host/x} or {@code \\host\x}: with no scheme it looks like a place in the note's folder, but the
     * paper would fetch it from another computer of the network. The paper reads the address without
     * its tabs, line breaks and control characters, so they are taken out before looking.
     */
    private static boolean onNetwork(String url) {
        return url.replaceAll("[\\x00-\\x20]", "").replace('\\', '/').startsWith("//");
    }

    private static void lineOf(Node node, String tag, Map<String, String> attributes) {
        if (!(node instanceof Block) || node instanceof Document) {
            return;
        }
        List<SourceSpan> spans = node.getSourceSpans();
        if (!spans.isEmpty()) {
            attributes.put("data-line", Integer.toString(spans.getFirst().getLineIndex()));
        }
    }

    /**
     * The text with each formula replaced by a token the Markdown leaves alone, and each [[…]]
     * by a Markdown link. A formula of several lines keeps its lines, as blank ones, so every
     * block after it keeps its line number.
     */
    static String prepare(String markdown, List<String> formulas) {
        String[] lines = markdown.split("\\R", -1);
        StringBuilder out = new StringBuilder();
        String fence = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (fence != null) {
                if (closes(line, fence)) {
                    fence = null;
                }
                out.append(line);
            } else {
                Matcher open = FENCE.matcher(line);
                if (open.find()) {
                    fence = open.group(1);
                    out.append(line);
                } else if (line.strip().startsWith("$$") && !DISPLAY_ON_LINE.matcher(line.strip()).lookingAt()) {
                    // A formula over several lines, up to the line that closes it; one closed on its own
                    // line, even with text after it, is that line's.
                    int end = i;
                    StringBuilder tex = new StringBuilder(line.strip().substring(2));
                    while (++end < lines.length) {
                        int close = lines[end].indexOf("$$");
                        if (close >= 0) {
                            tex.append('\n').append(lines[end], 0, close);
                            break;
                        }
                        tex.append('\n').append(lines[end]);
                    }
                    if (end >= lines.length) {
                        out.append(prose(line, formulas));
                    } else {
                        String indent = line.substring(0, line.indexOf("$$"));
                        out.append(indent).append(token('D', formulas, tex.toString().strip()));
                        String after = lines[end].substring(lines[end].indexOf("$$") + 2);
                        // The blank lines keep the numbering; text after the closing $$ goes on the last.
                        for (int k = i + 1; k < end; k++) {
                            out.append('\n');
                        }
                        out.append('\n').append(prose(after, formulas));
                        i = end;
                    }
                } else {
                    out.append(prose(line, formulas));
                }
            }
            if (i < lines.length - 1) {
                out.append('\n');
            }
        }
        return out.toString();
    }

    /** One line outside code: its formulas and references, leaving its inline code as it is. */
    private static String prose(String line, List<String> formulas) {
        StringBuilder out = new StringBuilder();
        Matcher code = INLINE_CODE.matcher(line);
        int last = 0;
        while (code.find()) {
            out.append(inline(line.substring(last, code.start()), formulas)).append(code.group());
            last = code.end();
        }
        return out.append(inline(line.substring(last), formulas)).toString();
    }

    private static String inline(String text, List<String> formulas) {
        Matcher display = DISPLAY_ON_LINE.matcher(text);
        StringBuilder step = new StringBuilder();
        while (display.find()) {
            display.appendReplacement(step, Matcher.quoteReplacement(token('D', formulas, display.group(1).strip())));
        }
        display.appendTail(step);
        Matcher math = INLINE_MATH.matcher(step.toString());
        StringBuilder withMath = new StringBuilder();
        while (math.find()) {
            math.appendReplacement(withMath, Matcher.quoteReplacement(token('I', formulas, math.group(1))));
        }
        math.appendTail(withMath);
        Matcher link = LINK.matcher(withMath.toString());
        StringBuilder out = new StringBuilder();
        while (link.find()) {
            String name = link.group(1).strip();
            String shown = link.group(2) == null || link.group(2).isBlank() ? name : link.group(2).strip();
            String markdownLink = "[" + shown.replace("[", "\\[").replace("]", "\\]") + "](<" + NOTE_SCHEME
                    + name.replace("<", "").replace(">", "") + ">)";
            link.appendReplacement(out, Matcher.quoteReplacement(markdownLink));
        }
        link.appendTail(out);
        return out.toString();
    }

    private static String token(char kind, List<String> formulas, String tex) {
        formulas.add(tex);
        return "\u0002" + kind + (formulas.size() - 1) + "\u0003";
    }

    private static boolean closes(String line, String fence) {
        String strip = line.strip();
        return strip.length() >= fence.length() && strip.chars().allMatch(c -> c == fence.charAt(0));
    }

    /** Puts each formula back, as a span KaTeX draws on the paper; its TeX stays as the text, for copying. */
    private static String restore(String html, List<String> formulas) {
        Matcher matcher = TOKEN.matcher(html);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            int index = Integer.parseInt(matcher.group(2));
            String tex = index < formulas.size() ? formulas.get(index) : "";
            String kind = matcher.group(1).equals("D") ? "math display" : "math inline";
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    "<span class=\"" + kind + "\">" + escape(tex) + "</span>"));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
