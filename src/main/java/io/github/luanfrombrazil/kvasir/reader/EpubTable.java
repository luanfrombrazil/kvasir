package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.EpubBook.Role;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A table of an EPUB. Its text stays in the blocks of the chapter, in the order it is written, so
 * the marks keep their places; the table only says which part of which block each cell shows.
 *
 * @param first      the first block with text of the table
 * @param last       the block after the last one
 * @param headerRows how many rows at the top are the header
 * @param cells      the cells, in order; the ones with no text too
 * @param caption    the title written inside the table, or nothing
 */
public record EpubTable(int first, int last, int rows, int columns, int headerRows, List<Cell> cells, List<Piece> caption) {

    /** A cell, with its place and how many rows and columns it takes. */
    public record Cell(int row, int column, int rows, int columns, List<Piece> pieces) {
    }

    /** Characters of a block with the same looks, end excluded. */
    public record Piece(int block, int from, int to, boolean italic, boolean bold) {
    }

    /** Whether a row has text only in its first cell: the title of the rows under it. */
    boolean isSection(int row) {
        List<Cell> written = cells.stream().filter(c -> c.row() == row && !c.pieces().isEmpty()).toList();
        return row >= headerRows && written.size() == 1 && written.getFirst().column() == 0 && written.getFirst().rows() == 1
                && cells.stream().noneMatch(c -> c.row() < row && c.row() + c.rows() > row);
    }

    private static final Pattern TITLE = Pattern.compile("(?:tabela|quadro|table)\\s+(?:\\d|[IVXLC]+\\b).*",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern NOTE = Pattern.compile("(?:[*†‡]|(?:notas?|fontes?|source|notes?)\\s*:).*",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    /** More than this in one cell is a page laid out with a table, not a table. */
    private static final int LONGEST_CELL = 1500;

    /** The tables among the blocks of a page. */
    static List<EpubTable> find(List<EpubStructure.Raw> raws, EpubStyles styles) {
        Reader reader = new Reader(raws, styles);
        List<EpubTable> tables = new ArrayList<>();
        int at = 0;
        while (at < raws.size()) {
            EpubTable table = reader.tableAt(at);
            if (table != null) {
                tables.add(table);
            }
            at = table == null ? at + 1 : table.last();
        }
        return tables;
    }

    /** What the tables say about the blocks: their cells, their titles and their notes; null for the others. */
    static Role[] roles(List<EpubTable> tables, List<EpubStructure.Raw> raws) {
        Role[] roles = new Role[raws.size()];
        for (EpubTable table : tables) {
            for (int i = table.first(); i < table.last(); i++) {
                roles[i] = Role.TABLE;
            }
        }
        for (EpubTable table : tables) {
            for (int i : new int[]{table.first() - 1, table.last()}) {
                if (i >= 0 && i < roles.length && roles[i] == null && raws.get(i).level() == 0 && raws.get(i).body().length() < 300
                        && TITLE.matcher(raws.get(i).body()).matches()
                        // After the table, a sentence about it is not its title.
                        && (i < table.first() || !raws.get(i).body().endsWith("."))) {
                    roles[i] = Role.CAPTION;
                    break;
                }
            }
            for (int i = table.last(); i < roles.length && i < table.last() + 5; i++) {
                if (roles[i] == Role.CAPTION) {
                    continue;
                }
                if (roles[i] != null || raws.get(i).level() > 0 || !NOTE.matcher(raws.get(i).body()).matches()) {
                    break;
                }
                roles[i] = Role.NOTE;
            }
        }
        return roles;
    }

    private enum Kind {TABLE, GROUP, ROW, CELL, OTHER}

    private static final class Reader {
        private final List<EpubStructure.Raw> raws;
        private final EpubStyles styles;
        private final Map<Element, Kind> kinds = new IdentityHashMap<>();
        private final Set<Element> rejected = Collections.newSetFromMap(new IdentityHashMap<>());

        Reader(List<EpubStructure.Raw> raws, EpubStyles styles) {
            this.raws = raws;
            this.styles = styles;
        }

        EpubTable tableAt(int first) {
            Element table = null;
            for (Node node = raws.get(first).element(); node instanceof Element e && table == null; node = node.getParentNode()) {
                table = kind(e) == Kind.TABLE ? e : null;
            }
            if (table == null || rejected.contains(table)) {
                return null;
            }
            int last = first;
            while (last < raws.size() && isInside(raws.get(last).element(), table)) {
                last++;
            }
            EpubTable read = new Content(table).read(first, last);
            if (read == null) {
                rejected.add(table);
            }
            return read;
        }

        private static boolean isInside(Node node, Element table) {
            while (node != null && node != table) {
                node = node.getParentNode();
            }
            return node != null;
        }

        private Kind kind(Element element) {
            Kind known = kinds.get(element);
            if (known == null) {
                known = read(element);
                kinds.put(element, known);
            }
            return known;
        }

        /** By the tag, by how the style sheet shows it or by the name of its class. */
        private Kind read(Element element) {
            String tag = EpubBook.nameOf(element);
            switch (tag) {
                case "table" -> {
                    return Kind.TABLE;
                }
                case "thead", "tbody", "tfoot" -> {
                    return Kind.GROUP;
                }
                case "tr" -> {
                    return Kind.ROW;
                }
                case "td", "th" -> {
                    return Kind.CELL;
                }
                case "body", "html", "caption", "colgroup", "col" -> {
                    return Kind.OTHER;
                }
                default -> {
                }
            }
            String display = styles.display(element);
            String names = " " + EpubStructure.words(element.getAttribute("class")) + " ";
            if (display.equals("table-row") || names.matches(".* (row|linha|tr) .*")) {
                return Kind.ROW;
            }
            if (display.equals("table-cell") || names.matches(".* (cell|celula|td|th) .*")) {
                return Kind.CELL;
            }
            if (display.matches("table-(row|header|footer)-group")) {
                return Kind.GROUP;
            }
            if (display.equals("table") || display.equals("inline-table") || names.matches(".* (table|tabela|tbl) .*")) {
                // A box shown as a table only to be centered has no rows in it.
                for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
                    if (child instanceof Element inner && (kind(inner) == Kind.ROW || kind(inner) == Kind.GROUP)) {
                        return Kind.TABLE;
                    }
                }
            }
            return Kind.OTHER;
        }

        /** One table being read: its grid, and to which cell each written character belongs. */
        private final class Content {
            private final Element table;
            private final List<List<Element>> rows = new ArrayList<>();
            private final List<Boolean> inHead = new ArrayList<>();
            private boolean nested;
            private final Map<Element, Integer> numbers = new IdentityHashMap<>();
            private final StringBuilder written = new StringBuilder();
            private final List<int[]> looks = new ArrayList<>();

            Content(Element table) {
                this.table = table;
                rows(table, false);
            }

            private void rows(Element parent, boolean head) {
                for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
                    if (!(child instanceof Element e)) {
                        continue;
                    }
                    switch (kind(e)) {
                        case TABLE -> nested = true;
                        case ROW -> {
                            List<Element> cells = new ArrayList<>();
                            cells(e, cells);
                            if (!cells.isEmpty()) {
                                rows.add(cells);
                                inHead.add(head);
                            }
                        }
                        default -> rows(e, head || EpubBook.nameOf(e).equals("thead")
                                || styles.display(e).equals("table-header-group"));
                    }
                }
            }

            private void cells(Element row, List<Element> cells) {
                for (Node child = row.getFirstChild(); child != null; child = child.getNextSibling()) {
                    if (child instanceof Element e && kind(e) == Kind.CELL) {
                        cells.add(e);
                        nested |= e.getElementsByTagNameNS("*", "table").getLength() > 0;
                    } else if (child instanceof Element e) {
                        cells(e, cells);
                    }
                }
            }

            EpubTable read(int first, int last) {
                if (nested || rows.size() < 2) {
                    return null;
                }
                List<int[]> places = new ArrayList<>();
                int columns = place(places);
                if (columns < 2) {
                    return null;
                }
                characters(table, -1);
                List<List<Piece>> pieces = new ArrayList<>();
                for (int i = 0; i <= places.size(); i++) {
                    pieces.add(new ArrayList<>());
                }
                if (!share(first, last, pieces)) {
                    return null;
                }
                List<Cell> cells = new ArrayList<>();
                for (int i = 0; i < places.size(); i++) {
                    int[] p = places.get(i);
                    if (pieces.get(i + 1).stream().mapToInt(x -> x.to() - x.from()).sum() > LONGEST_CELL) {
                        return null;
                    }
                    cells.add(new Cell(p[0], p[1], p[2], p[3], List.copyOf(pieces.get(i + 1))));
                }
                return new EpubTable(first, last, rows.size(), columns, headerRows(cells), cells, List.copyOf(pieces.getFirst()));
            }

            /** Puts each cell in its column, past the ones that come down from the rows above. */
            private int place(List<int[]> places) {
                List<Integer> takenUntil = new ArrayList<>();
                for (int row = 0; row < rows.size(); row++) {
                    int column = 0;
                    for (Element cell : rows.get(row)) {
                        while (column < takenUntil.size() && takenUntil.get(column) > row) {
                            column++;
                        }
                        int down = Math.min(rows.size() - row, span(cell, "rowspan"));
                        int across = Math.min(100, span(cell, "colspan"));
                        numbers.put(cell, places.size());
                        places.add(new int[]{row, column, down, across});
                        for (int i = 0; i < across; i++, column++) {
                            while (takenUntil.size() <= column) {
                                takenUntil.add(0);
                            }
                            takenUntil.set(column, row + down);
                        }
                    }
                }
                return takenUntil.size();
            }

            private static int span(Element cell, String name) {
                String value = cell.getAttribute(name).strip();
                return value.matches("[1-9]\\d{0,3}") ? Integer.parseInt(value) : 1;
            }

            private void characters(Element element, int cell) {
                int here = numbers.getOrDefault(element, cell);
                int[] look = look(element, here);
                for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
                    if (child instanceof Element inner) {
                        // A power or the call of a note, as the blocks have it: in raised or lowered characters.
                        String raised = EpubBook.script(inner);
                        if (raised != null) {
                            write(raised, look(inner, numbers.getOrDefault(inner, here)));
                        } else if (!EpubBook.nameOf(inner).matches("script|style")) {
                            characters(inner, here);
                        }
                    } else if (child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) {
                        write(child.getTextContent(), look);
                    }
                }
            }

            private int[] look(Element element, int cell) {
                return new int[]{cell, styles.italic(element) ? 1 : 0, styles.bold(element) ? 1 : 0};
            }

            private void write(String text, int[] look) {
                for (char c : text.toCharArray()) {
                    if (!isSpace(c)) {
                        written.append(c);
                        looks.add(look);
                    }
                }
            }

            private static boolean isSpace(char c) {
                return Character.isWhitespace(c) || c == ' ';
            }

            /** Gives each part of the blocks to its cell; the first list is for what is in none. */
            private boolean share(int first, int last, List<List<Piece>> pieces) {
                int at = 0;
                for (int block = first; block < last; block++) {
                    String text = raws.get(block).body();
                    int from = 0;
                    int end = 0;
                    int[] look = null;
                    for (int i = 0; i < text.length(); i++) {
                        if (isSpace(text.charAt(i))) {
                            continue;
                        }
                        if (at >= written.length() || written.charAt(at) != text.charAt(i)) {
                            return false;
                        }
                        int[] next = looks.get(at++);
                        if (look != null && !java.util.Arrays.equals(look, next)) {
                            // Between two looks of a cell the space stays; between two cells it goes.
                            add(pieces, block, from, look[0] == next[0] ? i : end, look);
                            from = i;
                        } else if (look == null) {
                            from = i;
                        }
                        look = next;
                        end = i + 1;
                    }
                    if (look != null) {
                        add(pieces, block, from, end, look);
                    }
                }
                return at == written.length();
            }

            private static void add(List<List<Piece>> pieces, int block, int from, int to, int[] look) {
                pieces.get(look[0] + 1).add(new Piece(block, from, to, look[1] == 1, look[2] == 1));
            }

            private int headerRows(List<Cell> cells) {
                int count = 0;
                for (int row = 0; row < rows.size() - 1; row++) {
                    int at = row;
                    List<Cell> here = cells.stream().filter(c -> c.row() == at && !c.pieces().isEmpty()).toList();
                    boolean marked = inHead.get(row) || rows.get(row).stream().allMatch(e -> EpubBook.nameOf(e).equals("th"));
                    boolean looksSo = row == 0 && here.size() > 1 && here.stream().allMatch(this::stands);
                    if (!marked && !looksSo) {
                        break;
                    }
                    count++;
                }
                return count;
            }

            /** In bold or in capitals. */
            private boolean stands(Cell cell) {
                StringBuilder text = new StringBuilder();
                cell.pieces().forEach(p -> text.append(raws.get(p.block()).body(), p.from(), p.to()));
                String words = text.toString();
                return cell.pieces().stream().allMatch(Piece::bold)
                        || words.matches("(?s).*\\p{L}{2}.*") && words.equals(words.toUpperCase(Locale.ROOT));
            }
        }
    }
}
