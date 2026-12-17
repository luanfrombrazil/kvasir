package io.github.luanfrombrazil.secondbrain.note;

import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;

import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Colors a Markdown source: headings, code, math, links, emphasis and the markers of lists and quotes. */
final class MarkdownHighlighter {

    private static final Pattern PATTERN = Pattern.compile(
            "(?<FENCE>^ {0,3}(?<tick>`{3,}|~{3,})[^\\n]*\\n(?:.*?\\n)?? {0,3}\\k<tick>[ \\t]*$|^ {0,3}(?:`{3,}|~{3,})[^\\n]*\\z)"
                    + "|(?<HEADING>^ {0,3}#{1,6}[ \\t][^\\n]*)"
                    + "|(?<CODE>`[^`\\n]+`)"
                    + "|(?<MATH>\\$\\$.*?\\$\\$|(?<!\\\\)\\$[^$\\n]+\\$)"
                    + "|(?<LINK>\\[\\[[^\\]\\n]+]]|!?\\[[^\\]\\n]*]\\([^)\\n]*\\)|<https?://[^>\\n]+>)"
                    + "|(?<STRONG>\\*\\*[^*\\n]+\\*\\*|__[^_\\n]+__)"
                    + "|(?<EMPHASIS>(?<![*\\w])\\*[^*\\s][^*\\n]*\\*|(?<![_\\w])_[^_\\s][^_\\n]*_(?!\\w))"
                    + "|(?<MARKER>^[ \\t]*(?:[-*+]|\\d+[.)])(?=[ \\t])(?:[ \\t]+\\[[ xX]])?|^[ \\t]*>+|^ {0,3}(?:-{3,}|\\*{3,}|_{3,})[ \\t]*$)",
            Pattern.DOTALL | Pattern.MULTILINE);
    private static final String[] GROUPS = {"FENCE", "HEADING", "CODE", "MATH", "LINK", "STRONG", "EMPHASIS", "MARKER"};
    private static final String[] STYLES = {"md-code", "md-heading", "md-code", "tex-math", "md-link", "md-strong",
            "md-emphasis", "md-marker"};

    private MarkdownHighlighter() {
    }

    static StyleSpans<Collection<String>> styles(String text) {
        Matcher matcher = PATTERN.matcher(text);
        StyleSpansBuilder<Collection<String>> spans = new StyleSpansBuilder<>();
        int last = 0;
        while (matcher.find()) {
            if (matcher.end() == matcher.start()) {
                continue;
            }
            String style = "";
            for (int i = 0; i < GROUPS.length; i++) {
                if (matcher.group(GROUPS[i]) != null) {
                    style = STYLES[i];
                    break;
                }
            }
            spans.add(List.of(), matcher.start() - last);
            spans.add(List.of(style), matcher.end() - matcher.start());
            last = matcher.end();
        }
        spans.add(List.of(), text.length() - last);
        return spans.create();
    }
}
