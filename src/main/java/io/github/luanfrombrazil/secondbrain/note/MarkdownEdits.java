package io.github.luanfrombrazil.secondbrain.note;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The edits of the .md editor, the counterparts of those of the .tex: Enter continues a list,
 * the headings menu writes #, the list button goes from bullets to numbers to tasks, and the
 * figure and the table buttons write their Markdown.
 */
final class MarkdownEdits {

    /** An item of a list: its indent, its marker ("-", "*", "+" or "1."), and a task box. */
    private static final Pattern ITEM = Pattern.compile("^(\\s*)([-*+]|(\\d+)[.)])(\\s+)(\\[[ xX]]\\s+)?");
    private static final Pattern QUOTE = Pattern.compile("^(\\s*(?:>\\s?)+)");
    private static final Pattern HEADING = Pattern.compile("^ {0,3}#{1,6}[ \\t]+");

    private MarkdownEdits() {
    }

    /**
     * Enter: in an item, a new item of the same kind (numbers count on, tasks start unticked);
     * in an empty item, the list ends; in a quote, the quote goes on. Else a new line with the indent.
     */
    static TexEdits.Edit enter(String text, int caret) {
        int lineStart = TexEnter.lineStart(text, caret);
        String before = text.substring(lineStart, caret);
        Matcher item = ITEM.matcher(before);
        if (item.find()) {
            String rest = before.substring(item.end());
            if (rest.isBlank() && caret == TexEnter.lineEnd(text, caret)) {
                // An empty item ends the list: its marker goes.
                return new TexEdits.Edit(lineStart, caret, "", lineStart, lineStart);
            }
            String marker = item.group(3) != null
                    ? (Integer.parseInt(item.group(3)) + 1) + item.group(2).substring(item.group(3).length())
                    : item.group(2);
            String next = "\n" + item.group(1) + marker + item.group(4) + (item.group(5) != null ? "[ ] " : "");
            return insert(caret, next);
        }
        Matcher quote = QUOTE.matcher(before);
        if (quote.find()) {
            if (before.substring(quote.end()).isBlank()) {
                return new TexEdits.Edit(lineStart, caret, "", lineStart, lineStart);
            }
            return insert(caret, "\n" + quote.group(1));
        }
        return insert(caret, "\n" + TexEnter.indentOf(before));
    }

    private static TexEdits.Edit insert(int at, String written) {
        return new TexEdits.Edit(at, at, written, at + written.length(), at + written.length());
    }

    /**
     * The headings menu: the lines of the selection become headings of this level, with as many #;
     * level 0 makes them plain text.
     */
    static TexEdits.Edit heading(String text, int start, int end, int level) {
        int from = TexEnter.lineStart(text, start);
        int to = TexEnter.lineEnd(text, end);
        String[] lines = text.substring(from, to).split("\n", -1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = HEADING.matcher(lines[i]).replaceFirst("");
            out.append(level == 0 ? line : "#".repeat(level) + " " + line);
            if (i < lines.length - 1) {
                out.append('\n');
            }
        }
        int caret = from + out.length();
        return new TexEdits.Edit(from, to, out.toString(), caret, caret);
    }

    /** The menu of headings, as the .tex one: plain text, then # to ####. */
    static List<String> headingLabels() {
        return List.of("Texto normal", "Título 1", "Título 2", "Título 3", "Título 4");
    }

    /**
     * The list button: plain lines become bullets; bullets become numbers; numbers become tasks;
     * tasks go back to plain lines. It changes every line of the selection.
     */
    static TexEdits.Edit list(String text, int start, int end) {
        int from = TexEnter.lineStart(text, start);
        int to = TexEnter.lineEnd(text, end);
        String[] lines = text.substring(from, to).split("\n", -1);
        Matcher first = ITEM.matcher(lines[0]);
        int kind = !first.find() ? 0 : first.group(5) != null ? 3 : first.group(3) != null ? 2 : 1;
        int next = (kind + 1) % 4;
        StringBuilder out = new StringBuilder();
        int number = 1;
        for (int i = 0; i < lines.length; i++) {
            Matcher item = ITEM.matcher(lines[i]);
            String indent;
            String rest;
            if (item.find()) {
                indent = item.group(1);
                rest = lines[i].substring(item.end());
            } else {
                indent = TexEnter.indentOf(lines[i]);
                rest = lines[i].substring(indent.length());
            }
            if (lines.length > 1 && lines[i].isBlank()) {
                out.append(lines[i]);
            } else {
                out.append(indent).append(switch (next) {
                    case 1 -> "- ";
                    case 2 -> (number++) + ". ";
                    case 3 -> "- [ ] ";
                    default -> "";
                }).append(rest);
            }
            if (i < lines.length - 1) {
                out.append('\n');
            }
        }
        int caret = from + out.length();
        return new TexEdits.Edit(from, to, out.toString(), caret, caret);
    }

    /**
     * A picture, on a line of its own, at the cursor: ![label](folder/file), with the label selected
     * to be written.
     */
    static TexEdits.Edit figure(String text, int caret, String path, String label) {
        int lineStart = TexEnter.lineStart(text, caret);
        boolean atLineStart = text.substring(lineStart, caret).isBlank();
        String before = atLineStart ? "" : "\n\n";
        int lineEnd = TexEnter.lineEnd(text, caret);
        String after = caret == lineEnd && (caret == text.length() || text.startsWith("\n\n", caret)) ? "\n" : "\n\n";
        String written = before + "![" + label + "](" + destination(path) + ")" + after;
        int labelStart = caret + before.length() + 2;
        return new TexEdits.Edit(caret, caret, written, labelStart, labelStart + label.length());
    }

    /** A path as a Markdown link: in angle brackets when it has spaces. */
    static String destination(String path) {
        return path.contains(" ") || path.contains("(") || path.contains(")") ? "<" + path + ">" : path;
    }

    /** A table of rows × columns at the cursor (the first row is the header), with its first cell selected. */
    static TexEdits.Edit table(String text, int caret, int rows, int columns) {
        int lineStart = TexEnter.lineStart(text, caret);
        String before = text.substring(lineStart, caret).isBlank() ? "" : "\n\n";
        StringBuilder table = new StringBuilder();
        for (int r = 0; r < Math.max(1, rows); r++) {
            table.append('|');
            for (int c = 0; c < columns; c++) {
                table.append(r == 0 ? " Coluna " + (c + 1) + " |" : "   |");
            }
            table.append('\n');
            if (r == 0) {
                table.append('|');
                table.append(" --- |".repeat(columns));
                table.append('\n');
            }
        }
        String written = before + table;
        int cell = caret + before.length() + 2;
        return new TexEdits.Edit(caret, caret, written, cell, cell + ("Coluna 1").length());
    }
}
