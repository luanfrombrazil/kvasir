package io.github.luanfrombrazil.kvasir.note;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The indent of the .tex: each environment one level of two spaces deeper, the document itself not.
 * Worked out on the text alone; the editor only applies it.
 */
public final class TexIndent {

    private static final Pattern ENV = Pattern.compile("\\\\(begin|end)\\s*\\{([^}]*)}");
    private static final Pattern END_LINE = Pattern.compile("^(\\s*)\\\\end\\b.*");
    /** The environments whose text is written as it is, not read as TeX. */
    static final Set<String> RAW = Set.of("verbatim", "verbatim*", "lstlisting", "minted", "comment");

    private TexIndent() {
    }

    /** The indent the \end on the line starting there should have: that of the \begin it closes. */
    public static String beginIndent(String text, int lineStart) {
        Deque<String> indents = new ArrayDeque<>();
        Matcher env = ENV.matcher(text);
        env.region(0, lineStart);
        while (env.find()) {
            if (TexEnter.inCommentAt(text, env.start()) || env.group(2).strip().equals("document")) {
                continue;
            }
            if (env.group(1).equals("begin")) {
                int start = TexEnter.lineStart(text, env.start());
                indents.push(TexEnter.indentOf(text.substring(start, env.start())));
            } else if (!indents.isEmpty()) {
                indents.pop();
            }
        }
        return indents.isEmpty() ? null : indents.peek();
    }

    /** The edit that aligns a line starting with \end with its \begin, or null when it already is. */
    public static TexEdits.Edit alignEnd(String text, int caret) {
        int lineStart = TexEnter.lineStart(text, caret);
        String line = text.substring(lineStart, TexEnter.lineEnd(text, caret));
        Matcher end = END_LINE.matcher(line);
        if (!end.matches()) {
            return null;
        }
        String want = beginIndent(text, lineStart);
        String has = end.group(1);
        if (want == null || want.equals(has)) {
            return null;
        }
        int moved = Math.max(lineStart + want.length(), caret - has.length() + want.length());
        return new TexEdits.Edit(lineStart, lineStart + has.length(), want, moved, moved);
    }

    /** The whole text with each line at the depth of its environments; blank lines lose their spaces. */
    public static String reformat(String text) {
        String[] lines = text.split("\n", -1);
        StringBuilder out = new StringBuilder(text.length() + 64);
        int depth = 0;
        String raw = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (i > 0) {
                out.append('\n');
            }
            if (raw != null) {
                if (line.contains("\\end{" + raw + "}")) {
                    raw = null;
                    depth = Math.max(0, depth - 1);
                    out.append(TexEnter.LEVEL.repeat(depth)).append(line.strip());
                } else {
                    out.append(line);
                }
                continue;
            }
            String content = line.strip();
            if (content.isEmpty()) {
                continue;
            }
            String code = TexEnter.uncommented(content);
            int lineDepth = depth;
            if (closesFirst(code)) {
                lineDepth--;
            }
            out.append(TexEnter.LEVEL.repeat(Math.max(0, lineDepth))).append(content);
            Matcher env = ENV.matcher(code);
            while (env.find()) {
                String name = env.group(2).strip();
                if (name.equals("document")) {
                    continue;
                }
                if (env.group(1).equals("begin")) {
                    depth++;
                    if (RAW.contains(name) && !code.substring(env.end()).contains("\\end{" + name + "}")) {
                        raw = name;
                    }
                } else {
                    depth--;
                }
            }
            depth += count(code, "\\[") - count(code, "\\]");
            depth = Math.max(0, depth);
        }
        return out.toString();
    }

    private static boolean closesFirst(String code) {
        return code.startsWith("\\]") || code.startsWith("\\end") && !code.startsWith("\\end{document}");
    }

    private static int count(String code, String what) {
        int n = 0;
        for (int i = code.indexOf(what); i >= 0; i = code.indexOf(what, i + what.length())) {
            if (!TexEnter.escaped(code, i)) {
                n++;
            }
        }
        return n;
    }

    /**
     * Tab and Shift Tab: the lines of the selection one level in or out. With nothing selected, Tab
     * writes one level at the cursor and Shift Tab takes one from the line.
     */
    public static TexEdits.Edit shift(String text, int start, int end, boolean out) {
        if (start == end && !out) {
            return new TexEdits.Edit(start, start, TexEnter.LEVEL, start + 2, start + 2);
        }
        int first = TexEnter.lineStart(text, start);
        int lastAt = end > start && end > first && text.charAt(end - 1) == '\n' ? end - 1 : end;
        int last = TexEnter.lineEnd(text, lastAt);
        String[] lines = text.substring(first, last).split("\n", -1);
        StringBuilder block = new StringBuilder();
        int firstChange = 0;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String changed;
            if (out) {
                int drop = line.startsWith("\t") ? 1 : line.startsWith("  ") ? 2 : line.startsWith(" ") ? 1 : 0;
                changed = line.substring(drop);
            } else {
                changed = line.isBlank() ? line : TexEnter.LEVEL + line;
            }
            if (i == 0) {
                firstChange = changed.length() - line.length();
            }
            block.append(i > 0 ? "\n" : "").append(changed);
        }
        String written = block.toString();
        if (start == end) {
            int caret = Math.max(first, start + firstChange);
            return new TexEdits.Edit(first, last, written, caret, caret);
        }
        return new TexEdits.Edit(first, last, written, first, first + written.length());
    }

    /**
     * Pasted text on several lines keeps its own nesting, moved to the indent of the place. Copied with
     * the spaces before it, the first line goes there and the others keep their depth against it; copied
     * from where its text starts, its depth is not known, and the least indented of the others goes there.
     */
    public static String pasted(String clip, String indent) {
        String text = clip.replace("\r\n", "\n").replace('\r', '\n');
        if (text.indexOf('\n') < 0) {
            return text;
        }
        String[] lines = text.split("\n", -1);
        int base = TexEnter.indentOf(lines[0]).length();
        if (base == 0) {
            base = Integer.MAX_VALUE;
            for (int i = 1; i < lines.length; i++) {
                if (!lines[i].isBlank()) {
                    base = Math.min(base, TexEnter.indentOf(lines[i]).length());
                }
            }
            if (base == Integer.MAX_VALUE) {
                base = 0;
            }
        }
        StringBuilder out = new StringBuilder(lines[0].stripLeading());
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            out.append('\n');
            if (!line.isBlank()) {
                int own = TexEnter.indentOf(line).length();
                // A line less indented than the first goes back as far as it was, no further than the margin.
                String placed = own >= base ? indent + line.substring(base, own)
                        : indent.substring(0, Math.max(0, indent.length() - (base - own)));
                out.append(placed).append(line.substring(own));
            }
        }
        return out.toString();
    }
}
