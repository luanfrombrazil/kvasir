package io.github.luanfrombrazil.kvasir.note;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The tables of the .tex, worked out on the text alone: a new table with a placeholder in each cell,
 * and the moves between cells (Tab, Shift Tab, Enter), which align the columns by their & and take a
 * new row past the last cell.
 */
public final class TexTable {

    /** What a cell says until something is written in it; going to it selects it. */
    public static final String PLACEHOLDER = "·";

    /** Where Tab, Shift Tab and Enter go. */
    public enum Move { NEXT, PREVIOUS, DOWN }

    private static final Pattern TABULAR = Pattern.compile("\\\\(begin|end)\\s*\\{(tabular\\*?|tabularx|array)}");

    private TexTable() {
    }

    /** A table of rows × columns on lines of its own at the cursor, the first cell selected. */
    public static TexEdits.Edit create(String text, int caret, int rows, int columns) {
        int lineStart = TexEnter.lineStart(text, caret);
        int lineEnd = TexEnter.lineEnd(text, caret);
        String line = text.substring(lineStart, lineEnd);
        String indent = TexEnter.indentOf(line);
        int at;
        int end;
        String lead = "";
        String tail = "";
        if (line.isBlank()) {
            at = lineStart;
            end = lineEnd;
            indent = line;
        } else if (text.substring(lineStart, caret).isBlank()) {
            at = lineStart;
            end = lineStart;
            tail = "\n";
        } else {
            at = lineEnd;
            end = lineEnd;
            lead = "\n";
            if (TexEnter.opensEnvironment(line)) {
                indent += TexEnter.LEVEL;
            }
        }
        String inner = indent + TexEnter.LEVEL;
        String cells = inner + TexEnter.LEVEL;
        StringBuilder block = new StringBuilder(lead);
        block.append(indent).append("\\begin{table}[h]\n")
                .append(inner).append("\\centering\n")
                .append(inner).append("\\begin{tabular}{|").append("l|".repeat(columns)).append("}\n")
                .append(cells).append("\\hline\n");
        int first = -1;
        for (int r = 0; r < rows; r++) {
            block.append(cells);
            for (int c = 0; c < columns; c++) {
                if (first < 0) {
                    first = block.length();
                }
                block.append(PLACEHOLDER).append(c < columns - 1 ? " & " : " \\\\\n");
            }
            block.append(cells).append("\\hline\n");
        }
        block.append(inner).append("\\end{tabular}\n")
                .append(inner).append("\\caption{}\n")
                .append(inner).append("\\label{tab:}\n")
                .append(indent).append("\\end{table}").append(tail);
        int cell = at + first;
        return new TexEdits.Edit(at, end, block.toString(), cell, cell + PLACEHOLDER.length());
    }

    /** A row of the body: the line it is on, its cells and what follows its \\. */
    private record Row(int start, int end, String indent, List<String> cells, List<int[]> spans, String after) {
    }

    /**
     * The move from the cell of the cursor, the columns aligned on the way; null when the cursor is
     * not in a cell of a table.
     */
    public static TexEdits.Edit move(String text, int caret, Move move) {
        int[] body = body(text, caret);
        if (body == null) {
            return null;
        }
        List<Row> rows = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        int rowOfCaret = -1;
        int cellOfCaret = -1;
        int at = body[0];
        for (String line : text.substring(body[0], body[1]).split("\n", -1)) {
            Row row = row(line, at);
            if (row != null) {
                if (caret >= at && caret <= at + line.length()) {
                    rowOfCaret = rows.size();
                    cellOfCaret = 0;
                    for (int i = 0; i < row.spans().size(); i++) {
                        if (caret >= row.spans().get(i)[0]) {
                            cellOfCaret = i;
                        }
                    }
                }
                rows.add(row);
            }
            lines.add(line);
            at += line.length() + 1;
        }
        if (rowOfCaret < 0) {
            return null;
        }
        int targetRow = rowOfCaret;
        int targetCell = cellOfCaret;
        int width = rows.get(rowOfCaret).cells().size();
        switch (move) {
            case NEXT -> {
                targetCell++;
                if (targetCell >= width) {
                    targetCell = 0;
                    targetRow++;
                }
            }
            case PREVIOUS -> {
                targetCell--;
                if (targetCell < 0) {
                    targetRow--;
                    targetCell = targetRow < 0 ? 0 : rows.get(targetRow).cells().size() - 1;
                }
            }
            case DOWN -> targetRow++;
        }
        if (targetRow < 0) {
            targetRow = 0;
            targetCell = 0;
        }
        boolean grow = targetRow >= rows.size();
        // The text of the body again, aligned, and where the target cell lands in it.
        int[] widths = new int[64];
        for (Row row : rows) {
            for (int i = 0; i < row.cells().size() && i < widths.length; i++) {
                widths[i] = Math.max(widths[i], row.cells().get(i).length());
            }
        }
        if (grow) {
            widths[0] = Math.max(widths[0], PLACEHOLDER.length());
        }
        StringBuilder out = new StringBuilder();
        int target = -1;
        int targetLength = 0;
        int rowIndex = 0;
        boolean hlines = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (i > 0) {
                out.append('\n');
            }
            Row row = row(line, 0);
            if (row == null) {
                out.append(line.isBlank() ? line : TexEnter.indentOf(line) + line.strip());
                hlines |= line.strip().startsWith("\\hline");
                continue;
            }
            out.append(row.indent());
            for (int c = 0; c < row.cells().size(); c++) {
                String cell = row.cells().get(c);
                if (rowIndex == targetRow && c == Math.min(targetCell, row.cells().size() - 1)) {
                    target = body[0] + out.length();
                    targetLength = cell.length();
                }
                out.append(c < widths.length ? pad(cell, widths[c], c == row.cells().size() - 1) : cell);
                out.append(c < row.cells().size() - 1 ? " & " : " \\\\");
            }
            out.append(row.after());
            rowIndex++;
            if (grow && rowIndex == rows.size()) {
                // The new row goes after the last one and its rule.
                int rule = i + 1 < lines.size() && lines.get(i + 1).strip().startsWith("\\hline") ? 1 : 0;
                for (int k = 0; k < rule; k++) {
                    i++;
                    out.append('\n').append(TexEnter.indentOf(lines.get(i))).append(lines.get(i).strip());
                }
                out.append('\n').append(row.indent());
                for (int c = 0; c < row.cells().size(); c++) {
                    if (c == 0) {
                        target = body[0] + out.length();
                        targetLength = PLACEHOLDER.length();
                    }
                    out.append(c < widths.length ? pad(PLACEHOLDER, widths[c], c == row.cells().size() - 1)
                            : PLACEHOLDER);
                    out.append(c < row.cells().size() - 1 ? " & " : " \\\\");
                }
                if (rule == 1 || hlines) {
                    out.append('\n').append(row.indent()).append("\\hline");
                }
            }
        }
        String written = out.toString();
        if (target < 0) {
            return null;
        }
        String cell = written.substring(target - body[0], target - body[0] + targetLength);
        boolean placeholder = cell.equals(PLACEHOLDER);
        int selectStart = placeholder ? target : target + targetLength;
        int selectEnd = target + targetLength;
        return new TexEdits.Edit(body[0], body[1], written, selectStart, selectEnd);
    }

    /**
     * Where the placeholder is when an edit of [start, end) falls in a cell of a table that holds
     * only the placeholder (spaces around it aside): what is typed, pasted or completed there takes
     * its place. -1 when the edit is anywhere else.
     */
    public static int placeholderAt(String text, int start, int end) {
        int lineStart = TexEnter.lineStart(text, start);
        int lineEnd = TexEnter.lineEnd(text, start);
        if (end > lineEnd || body(text, start) == null) {
            return -1;
        }
        String line = text.substring(lineStart, lineEnd);
        for (int[] cell : cells(line)) {
            int from = lineStart + cell[0];
            int to = lineStart + cell[1];
            if (start >= from && end <= to) {
                String rest = text.substring(from, start) + text.substring(end, to);
                if (!rest.strip().equals(PLACEHOLDER)) {
                    return -1;
                }
                int dot = text.indexOf(PLACEHOLDER, from);
                return dot >= start && dot < end ? -1 : dot;
            }
        }
        return -1;
    }

    /**
     * The text to compile: a cell of a table that still holds only the placeholder comes out empty
     * in the PDF. The placeholder becomes a space, so every line and column stays where it was.
     */
    public static String blankPlaceholders(String text) {
        if (!text.contains(PLACEHOLDER)) {
            return text;
        }
        StringBuilder out = new StringBuilder(text);
        int at = 0;
        while (at < text.length()) {
            int lineEnd = TexEnter.lineEnd(text, at);
            String line = text.substring(at, lineEnd);
            if (line.contains(PLACEHOLDER) && body(text, at) != null) {
                for (int[] cell : cells(line)) {
                    String content = line.substring(cell[0], cell[1]);
                    if (content.strip().equals(PLACEHOLDER)) {
                        out.setCharAt(at + cell[0] + content.indexOf(PLACEHOLDER), ' ');
                    }
                }
            }
            at = lineEnd + 1;
        }
        return out.toString();
    }

    /** The cells of a line as [from, to) in it: between the unescaped &, and before its \. */
    private static List<int[]> cells(String line) {
        String code = TexEnter.uncommented(line);
        int end = rowEnd(code);
        int stop = end < 0 ? code.length() : end;
        List<int[]> cells = new ArrayList<>();
        int from = 0;
        for (int i = 0; i <= stop; i++) {
            if (i == stop || code.charAt(i) == '&' && !TexEnter.escaped(code, i)) {
                cells.add(new int[]{from, i});
                from = i + 1;
            }
        }
        return cells;
    }

    private static String pad(String cell, int width, boolean last) {
        return cell + " ".repeat(Math.max(0, width - cell.length()));
    }

    /** A row of cells, or null for a rule or anything else. */
    private static Row row(String line, int start) {
        String code = TexEnter.uncommented(line);
        int end = rowEnd(code);
        if (end < 0 && code.indexOf('&') < 0) {
            return null;
        }
        String cellsText = end < 0 ? code : code.substring(0, end);
        String after = end < 0 ? "" : line.substring(end + 2);
        String indent = TexEnter.indentOf(line);
        List<String> cells = new ArrayList<>();
        List<int[]> spans = new ArrayList<>();
        int from = 0;
        for (int i = 0; i <= cellsText.length(); i++) {
            if (i == cellsText.length() || cellsText.charAt(i) == '&' && !TexEnter.escaped(cellsText, i)) {
                String raw = cellsText.substring(from, i);
                cells.add(raw.strip());
                spans.add(new int[]{start + from});
                from = i + 1;
            }
        }
        if (cells.size() == 1 && end < 0) {
            return null;
        }
        return new Row(start, start + line.length(), indent, cells, spans, after.stripTrailing());
    }

    private static int rowEnd(String code) {
        for (int i = code.indexOf("\\\\"); i >= 0; i = code.indexOf("\\\\", i + 1)) {
            if (!TexEnter.escaped(code, i)) {
                return i;
            }
        }
        return -1;
    }

    /** The body of the tabular around the caret: from the line after its \begin to the line of its \end. */
    private static int[] body(String text, int caret) {
        Matcher env = TABULAR.matcher(text);
        int open = -1;
        int depth = 0;
        List<Integer> opens = new ArrayList<>();
        while (env.find()) {
            if (env.start() >= caret) {
                if (env.group(1).equals("end") && !opens.isEmpty()) {
                    if (depth == 0) {
                        open = opens.getLast();
                        int bodyStart = TexEnter.lineEnd(text, open) + 1;
                        int bodyEnd = TexEnter.lineStart(text, env.start());
                        if (bodyStart > bodyEnd || caret < bodyStart) {
                            return null;
                        }
                        return new int[]{bodyStart, Math.max(bodyStart, bodyEnd - 1)};
                    }
                    depth--;
                } else if (env.group(1).equals("begin")) {
                    depth++;
                }
                continue;
            }
            if (env.group(1).equals("begin")) {
                opens.add(env.start());
            } else if (!opens.isEmpty()) {
                opens.removeLast();
            }
        }
        return null;
    }
}
