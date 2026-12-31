package io.github.luanfrombrazil.kvasir.note;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What Enter does in the .tex, worked out on the text alone. Inside the braces of a command it leaves
 * them, or goes to the next empty pair; inside math it leaves the math; on an \item it starts the next
 * one, and on an empty one it leaves the list. Otherwise it breaks the line keeping the indent, one level
 * more after a \begin. Shift Enter is a plain line break.
 */
public final class TexEnter {

    /** One level of indent. */
    public static final String LEVEL = "  ";

    private static final Set<String> DISPLAY = Set.of("equation", "equation*", "align", "align*", "gather",
            "gather*", "multline", "multline*", "flalign", "flalign*", "alignat", "alignat*", "eqnarray",
            "eqnarray*", "displaymath", "split", "aligned", "gathered", "cases", "matrix", "pmatrix", "bmatrix",
            "vmatrix", "array", "tabular", "verbatim", "lstlisting");
    private static final Set<String> LISTS = Set.of("itemize", "enumerate", "description");
    private static final Pattern ITEM = Pattern.compile("^(\\s*)\\\\item\\b(?:\\[[^]]*])?\\s*(.*)$");
    private static final Pattern ENV = Pattern.compile("\\\\(begin|end)\\s*\\{([^}]*)}");

    private TexEnter() {
    }

    /** The edit of Enter at the caret; never null. */
    public static TexEdits.Edit enter(String text, int caret) {
        int lineStart = lineStart(text, caret);
        int lineEnd = lineEnd(text, caret);
        String line = text.substring(lineStart, lineEnd);
        String indent = indentOf(line);
        OpenMath math = math(text, caret);
        int open = openBrace(text, caret);
        boolean braceInside = open >= 0 && (math == null || math.start < open);
        if (math != null && math.display && (open < 0 || braceInside)) {
            return lineBreak(text, caret, lineStart);
        }
        if (braceInside && command(text, open)) {
            int close = closeBrace(text, caret);
            if (close >= 0) {
                if (text.startsWith("{}", close + 1)) {
                    return new TexEdits.Edit(caret, caret, "", close + 2, close + 2);
                }
                if (math == null) {
                    return leave(text, close + 1);
                }
            }
        }
        if (math != null) {
            int end = math.end(text, caret);
            if (end >= 0) {
                return leave(text, end);
            }
            return lineBreak(text, caret, lineStart);
        }
        Matcher item = ITEM.matcher(line);
        int column = caret - lineStart;
        if (item.matches() && column >= item.end(1) + "\\item".length()) {
            if (item.group(2).isBlank() && line.substring(column).isBlank()) {
                TexEdits.Edit out = leaveList(text, lineStart, lineEnd);
                if (out != null) {
                    return out;
                }
                return new TexEdits.Edit(lineStart, lineEnd, item.group(1), lineStart + item.group(1).length(),
                        lineStart + item.group(1).length());
            }
            int rest = skipSpaces(text, caret, lineEnd);
            String head = "\n" + item.group(1) + "\\item ";
            return new TexEdits.Edit(caret, rest, head, caret + head.length(), caret + head.length());
        }
        return lineBreak(text, caret, lineStart);
    }

    /** A plain line break with the indent of the line, one level more after a \begin left open on it. */
    public static TexEdits.Edit lineBreak(String text, int caret, int lineStart) {
        String before = text.substring(lineStart, caret);
        String indent = indentOf(before.isBlank() ? text.substring(lineStart, lineEnd(text, caret)) : before);
        if (before.isBlank()) {
            indent = before;
        } else if (opensEnvironment(before)) {
            indent += LEVEL;
        }
        int rest = skipSpaces(text, caret, lineEnd(text, caret));
        String written = "\n" + indent;
        return new TexEdits.Edit(caret, rest, written, caret + written.length(), caret + written.length());
    }

    /** Leaves the line after the given place: a new line under it, the rest of the line going down too. */
    private static TexEdits.Edit leave(String text, int at) {
        int lineStart = lineStart(text, at);
        String indent = indentOf(text.substring(lineStart, at));
        int lineEnd = lineEnd(text, at);
        String line = text.substring(lineStart, lineEnd(text, lineStart));
        Matcher item = ITEM.matcher(line);
        int rest = skipSpaces(text, at, lineEnd);
        String written = "\n" + indent;
        if (item.matches() && rest == lineEnd) {
            written = "\n" + item.group(1) + "\\item ";
        } else if (opensEnvironment(text.substring(lineStart, at))) {
            written += LEVEL;
        }
        return new TexEdits.Edit(at, rest, written, at + written.length(), at + written.length());
    }

    /** The empty \item goes, and the cursor lands on a new line after the end of its list. */
    private static TexEdits.Edit leaveList(String text, int lineStart, int lineEnd) {
        Matcher env = ENV.matcher(text);
        env.region(lineEnd, text.length());
        int depth = 0;
        while (env.find()) {
            if (env.group(1).equals("begin")) {
                depth++;
            } else if (depth > 0) {
                depth--;
            } else {
                if (!LISTS.contains(env.group(2).strip())) {
                    return null;
                }
                int endLine = lineStart(text, env.start());
                String endIndent = indentOf(text.substring(endLine, env.start()));
                int from = Math.min(lineEnd + 1, text.length());
                String kept = text.substring(from, env.end());
                int rest = skipSpaces(text, env.end(), lineEnd(text, env.end()));
                String written = kept + "\n" + endIndent;
                int caret = lineStart + written.length();
                return new TexEdits.Edit(lineStart, rest, written, caret, caret);
            }
        }
        return null;
    }

    /** Whether a \begin on the line is not closed on it. */
    static boolean opensEnvironment(String line) {
        int open = 0;
        Matcher env = ENV.matcher(uncommented(line));
        while (env.find()) {
            if (env.group(1).equals("begin")) {
                if (!env.group(2).strip().equals("document")) {
                    open++;
                }
            } else if (open > 0) {
                open--;
            }
        }
        return open > 0;
    }

    static String uncommented(String line) {
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '%' && !escaped(line, i)) {
                return line.substring(0, i);
            }
        }
        return line;
    }

    /** Whether the brace at the index belongs to a command: \name, maybe a star, options and arguments before. */
    private static boolean command(String text, int brace) {
        int i = brace - 1;
        while (i >= 0) {
            char c = text.charAt(i);
            if (c == '}' && !escaped(text, i)) {
                i = backOver(text, i, '{', '}');
            } else if (c == ']') {
                i = backOver(text, i, '[', ']');
            } else {
                break;
            }
            if (i < 0) {
                return false;
            }
            i--;
        }
        if (i >= 0 && text.charAt(i) == '*') {
            i--;
        }
        int letters = 0;
        while (i >= 0 && Character.isLetter(text.charAt(i))) {
            i--;
            letters++;
        }
        return letters > 0 && i >= 0 && text.charAt(i) == '\\' && !escaped(text, i);
    }

    /** The index of the opening of the group that closes at the index, or -1. */
    private static int backOver(String text, int close, char opening, char closing) {
        int depth = 0;
        for (int i = close; i >= 0 && close - i < 2000; i--) {
            char c = text.charAt(i);
            if (escaped(text, i)) {
                continue;
            }
            if (c == closing) {
                depth++;
            } else if (c == opening && --depth == 0) {
                return i;
            }
        }
        return -1;
    }

    /** The brace left open before the caret, within the paragraph, or -1. */
    private static int openBrace(String text, int caret) {
        int depth = 0;
        for (int i = caret - 1; i >= 0; i--) {
            char c = text.charAt(i);
            if (c == '\n' && i > 0 && text.charAt(i - 1) == '\n') {
                return -1;
            }
            if ((c == '{' || c == '}') && !escaped(text, i) && !inCommentAt(text, i)) {
                if (c == '}') {
                    depth++;
                } else if (depth == 0) {
                    return i;
                } else {
                    depth--;
                }
            }
        }
        return -1;
    }

    /** The brace that closes the one open at the caret, within the paragraph, or -1. */
    private static int closeBrace(String text, int caret) {
        int depth = 0;
        for (int i = caret; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                return -1;
            }
            if (c == '%' && !escaped(text, i)) {
                i = lineEnd(text, i);
                continue;
            }
            if ((c == '{' || c == '}') && !escaped(text, i)) {
                if (c == '{') {
                    depth++;
                } else if (depth == 0) {
                    return i;
                } else {
                    depth--;
                }
            }
        }
        return -1;
    }

    static boolean inCommentAt(String text, int index) {
        int start = lineStart(text, index);
        for (int i = start; i < index; i++) {
            if (text.charAt(i) == '%' && !escaped(text, i)) {
                return true;
            }
        }
        return false;
    }

    /** The math open at the caret: where it starts, how it ends, and whether it is a display environment. */
    private record OpenMath(int start, String closing, boolean display) {

        /** The index just after the closing of the math, or -1. */
        int end(String text, int caret) {
            for (int i = caret; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '\\') {
                    if (closing.length() == 2 && closing.charAt(0) == '\\' && text.startsWith(closing, i)) {
                        return i + 2;
                    }
                    i++;
                } else if (c == '%') {
                    i = lineEnd(text, i);
                } else if (c == '$' && closing.startsWith("$")) {
                    if (closing.equals("$$")) {
                        if (text.startsWith("$$", i)) {
                            return i + 2;
                        }
                    } else {
                        return i + 1;
                    }
                }
            }
            return -1;
        }
    }

    /** Where a \verb at that backslash ends, at its closing mark or the end of its line; -1 when it is no \verb. */
    private static int verbEnd(String text, int backslash) {
        int mark = backslash + 5;
        if (!text.startsWith("\\verb", backslash) || mark >= text.length()) {
            return -1;
        }
        if (text.charAt(mark) == '*') {
            mark++;
        }
        if (mark >= text.length() || Character.isLetter(text.charAt(mark)) || Character.isWhitespace(text.charAt(mark))) {
            return -1;
        }
        int close = text.indexOf(text.charAt(mark), mark + 1);
        int line = lineEnd(text, mark);
        return close < 0 || close > line ? line : close;
    }

    /** The math open at the caret, read from the start of the text, or null. */
    private static OpenMath math(String text, int caret) {
        OpenMath open = null;
        Deque<String> environments = new ArrayDeque<>();
        Matcher env = ENV.matcher(text);
        for (int i = 0; i < caret; i++) {
            char c = text.charAt(i);
            if (c == '%') {
                i = lineEnd(text, i);
            } else if (c == '\\') {
                if (i + 1 >= text.length()) {
                    break;
                }
                char next = text.charAt(i + 1);
                int verb = open == null ? verbEnd(text, i) : -1;
                if (verb >= 0) {
                    // \verb|...| is written as it is: a $ in it opens nothing.
                    if (verb >= caret) {
                        return null;
                    }
                    i = verb;
                    continue;
                }
                if (open == null && (next == '(' || next == '[')) {
                    open = new OpenMath(i, next == '(' ? "\\)" : "\\]", false);
                } else if (open != null && (next == ')' || next == ']') && open.closing.equals("\\" + next)) {
                    open = null;
                } else if (Character.isLetter(next) && env.region(i, text.length()).lookingAt()) {
                    String name = env.group(2).strip();
                    if (open == null && env.group(1).equals("begin") && TexIndent.RAW.contains(name)) {
                        // The text of a verbatim is written as it is, up to its \end: a $ in it opens nothing.
                        int end = text.indexOf("\\end{" + name + "}", env.end());
                        if (end < 0 || end >= caret) {
                            return new OpenMath(-1, "", true);
                        }
                        i = end + ("\\end{" + name + "}").length() - 1;
                        continue;
                    }
                    if (env.group(1).equals("begin")) {
                        environments.push(name);
                    } else if (!environments.isEmpty()) {
                        environments.pop();
                    }
                    if (env.end() > caret) {
                        break;
                    }
                    i = env.end() - 1;
                    continue;
                }
                i++;
            } else if (c == '$') {
                boolean twice = i + 1 < text.length() && text.charAt(i + 1) == '$' && i + 1 < caret;
                if (open == null) {
                    open = new OpenMath(i, twice ? "$$" : "$", false);
                } else if (open.closing.startsWith("$")) {
                    open = null;
                }
                if (twice) {
                    i++;
                }
            }
        }
        if (open != null) {
            return open;
        }
        for (String name : environments) {
            if (DISPLAY.contains(name)) {
                return new OpenMath(-1, "", true);
            }
        }
        return null;
    }

    static boolean escaped(String text, int index) {
        int slashes = 0;
        for (int i = index - 1; i >= 0 && text.charAt(i) == '\\'; i--) {
            slashes++;
        }
        return slashes % 2 == 1;
    }

    static int lineStart(String text, int at) {
        return at == 0 ? 0 : text.lastIndexOf('\n', at - 1) + 1;
    }

    static int lineEnd(String text, int at) {
        int end = text.indexOf('\n', at);
        return end < 0 ? text.length() : end;
    }

    static String indentOf(String line) {
        int i = 0;
        while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) {
            i++;
        }
        return line.substring(0, i);
    }

    private static int skipSpaces(String text, int from, int limit) {
        int i = from;
        while (i < limit && (text.charAt(i) == ' ' || text.charAt(i) == '\t')) {
            i++;
        }
        return i;
    }
}
