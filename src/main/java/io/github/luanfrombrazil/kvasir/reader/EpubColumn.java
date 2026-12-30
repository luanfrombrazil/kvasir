package io.github.luanfrombrazil.kvasir.reader;

import io.github.luanfrombrazil.kvasir.reader.EpubBook.Block;
import io.github.luanfrombrazil.kvasir.reader.EpubBook.Role;
import io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.text.TextBoundsType;
import javafx.scene.text.TextFlow;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One chapter of an EPUB set in a page style (D-86): its opening, its sections and its
 * paragraphs, in one column. Parts and chapters in the middle of it ask for a page of their own.
 */
final class EpubColumn {

    /** Style classes the cutting into pages looks at. */
    static final String KEEP = "keep-with-next";
    static final String PAGE_START = "page-start";
    static final String PAGE_END = "page-end";
    /** On a section's title: what the running head of its page says. */
    static final String SECTION = "kvasir.section";
    private static final Locale PT = Locale.of("pt", "BR");

    private final List<EpubBook.Chapter> chapters;
    private final int index;
    private final ReaderSettings settings;
    private final Style style;
    private final double width;
    private final double size;
    private final double lineGap;
    private final Font body;
    private final Color ink;
    private final Color faint;
    private final Color accent;
    private final PageStyles.Look look;
    private final VBox column = new VBox();
    /** The number of the chapter being set, and of its sections. */
    private String number = "";
    private int section;
    private int subsection;

    private EpubColumn(List<EpubBook.Chapter> chapters, int index, ReaderSettings settings, double width) {
        this.chapters = chapters;
        this.index = index;
        this.settings = settings;
        this.style = settings.style();
        this.width = width;
        size = settings.size();
        body = Font.font(style.body(), size);
        // The spacing is a multiple of the size, whatever room the font itself leaves between lines.
        lineGap = Math.max(0, size * settings.spacing().lines - new TextHeight(body).line);
        ink = settings.theme().ink();
        faint = ink.deriveColor(0, 1, 1, 0.55);
        accent = accent(settings);
        look = PageStyles.of(style);
    }

    static VBox of(List<EpubBook.Chapter> chapters, int index, ReaderSettings settings, double width) {
        return new EpubColumn(chapters, index, settings, width).set();
    }

    private static Color accent(ReaderSettings settings) {
        boolean dark = settings.theme().isDark();
        if (settings.style() == Style.MODERN) {
            return Palette.ACCENT;
        }
        return Color.web(dark ? "#cf6a52" : "#8e3a2f");
    }

    /** The height of a line of a font, and where its letters stand in it. */
    private static final class TextHeight {
        final double line;
        final double baseline;

        TextHeight(Font font) {
            Text probe = new Text("Ag");
            probe.setFont(font);
            line = probe.getLayoutBounds().getHeight();
            baseline = probe.getBaselineOffset();
        }
    }

    private VBox set() {
        column.getStyleClass().add("reader-column");
        column.setPrefWidth(width);
        column.setMaxWidth(width);
        column.setMinWidth(width);
        List<Block> blocks = chapters.get(index).blocks();
        String label = "";
        boolean first = true;
        boolean written = false;
        // The classic book opens the text of each chapter with a large initial.
        boolean initial = false;
        boolean numbered = false;
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            int from = column.getChildren().size();
            switch (block.role()) {
                case KICKER -> {
                    label = block.text();
                    continue;
                }
                case PART -> {
                    part(block, i, block.split() > 0 ? block.label() : label);
                    column.getChildren().getLast().getStyleClass().add(PAGE_END);
                    initial = false;
                }
                case CHAPTER -> {
                    String name = block.split() > 0 ? block.label() : label;
                    number = EpubBook.number(name.isEmpty() ? block.title() : name);
                    if (number.isEmpty() && !numbered) {
                        number = chapters.get(index).number();
                    }
                    numbered = true;
                    section = 0;
                    subsection = 0;
                    chapter(block, i, name);
                    initial = look.dropCap() > 0;
                }
                case SECTION, SUBSECTION -> section(block, i);
                case EPIGRAPH, SUMMARY -> {
                    Role next = i + 1 < blocks.size() ? blocks.get(i + 1).role() : Role.BODY;
                    quiet(block, i, next == block.role());
                }
                case CAPTION -> caption(block, i);
                case TABLE -> {
                    int at = i;
                    EpubTable table = chapters.get(index).tables().stream().filter(t -> t.first() == at).findFirst().orElse(null);
                    if (table != null) {
                        table(table, blocks);
                        i = table.last() - 1;
                    }
                }
                case NOTE -> note(block, i);
                default -> {
                    if (!initial || !dropCap(block, i)) {
                        paragraph(block, i, first);
                    }
                    initial = false;
                }
            }
            if ((block.role() == Role.PART || block.role() == Role.CHAPTER) && written && column.getChildren().size() > from) {
                column.getChildren().get(from).getStyleClass().add(PAGE_START);
            }
            label = "";
            first = block.role().ordinal() < Role.CAPTION.ordinal();
            written |= block.role() == Role.BODY || block.role() == Role.PART;
        }
        return column;
    }

    // ----- openings

    /** A part has a page of its own, centered. */
    private void part(Block block, int at, String label) {
        double top = size * 7;
        if (!label.isEmpty()) {
            boolean small = style == Style.CLASSIC || style == Style.MODERN;
            Text line = text(style == Style.TEXTBOOK ? upper(label) : label, style == Style.CLASSIC
                    ? Font.font(style.body(), FontPosture.ITALIC, size * 1.1)
                    : font(style == Style.TEXTBOOK ? 0.8 : small ? 1.2 : 2.07, !small), style.latex ? ink : small ? faint : accent);
            line(top, size * (style.latex ? 1.4 : 0.7), TextAlignment.CENTER, line);
            top = 0;
        }
        if (style == Style.SIMPLE) {
            capsTitle(block, at, top, size * 1.5, 2.1);
        } else {
            title(block, at, top, size * 1.5, TextAlignment.CENTER,
                    text(block.title(), font(style.latex ? 2.49 : 2.1, style != Style.CLASSIC), ink));
        }
        if (look.ornament()) {
            ornament();
        }
    }

    private void chapter(Block block, int at, String label) {
        boolean bare = block.split() == 0 && EpubStructure.isNumberLine(block.text());
        // "Capítulo 3", or what the book calls it: "Epílogo".
        String name = bare ? "" : number.isEmpty() ? label : "Capítulo " + number;
        String shown = bare ? "" : number;
        switch (style) {
            case LATEX_BOOK -> {
                double top = size * 5;
                if (!name.isEmpty()) {
                    line(top, size * 1.6, TextAlignment.LEFT, text(name, font(2.07, true), ink));
                    top = 0;
                }
                title(block, at, top, size * 3, TextAlignment.LEFT, text(block.title(), font(2.49, true), ink));
            }
            case LATEX -> {
                if (shown.isEmpty() && !name.isEmpty()) {
                    line(size, size * 0.3, TextAlignment.LEFT, text(name, font(1.1, true), ink));
                }
                Text title = text(block.title(), font(1.6, true), ink);
                title(block, at, shown.isEmpty() && !name.isEmpty() ? 0 : size, size * 1.1, TextAlignment.LEFT,
                        shown.isEmpty() ? new Text[]{title} : new Text[]{text(shown + " ", font(1.6, true), ink), title});
            }
            case CLASSIC -> {
                double top = size * 4.5;
                if (!name.isEmpty()) {
                    int dot = number.indexOf('.');
                    String line = dot < 0 ? name : "Capítulo " + number.substring(0, dot) + " · Seção " + number.substring(dot + 1);
                    line(top, size * 0.6, TextAlignment.CENTER,
                            text(line, Font.font(style.body(), FontPosture.ITALIC, size * 0.85), faint));
                    top = 0;
                }
                title(block, at, top, size * 0.5, TextAlignment.CENTER, text(block.title(), font(1.85, false), ink));
            }
            case MODERN -> {
                double top = size * 2.5;
                if (!name.isEmpty()) {
                    line(top, size * 0.1, TextAlignment.LEFT,
                            text(shown.isEmpty() ? name : shown, font(shown.isEmpty() ? 1.2 : 3.1, false), ink.deriveColor(0, 1, 1, 0.35)));
                    top = 0;
                }
                title(block, at, top, size * 0.5, TextAlignment.LEFT, text(block.title(), font(1.65, true), ink));
                rule(size * 2.6, 2, accent, new Insets(0, 0, size * 1.6, 0));
            }
            case TEXTBOOK -> {
                rule(width, 1, ink.deriveColor(0, 1, 1, 0.25), new Insets(size * 0.5, 0, size * 0.7, 0));
                String part = partName();
                String kicker = name.isEmpty() ? part : part.isEmpty() ? name : name + " · " + part;
                if (!kicker.isEmpty()) {
                    line(0, size * 1.8, TextAlignment.LEFT, text(upper(kicker), font(0.66, true), accent));
                }
                Text title = text(block.title(), font(1.6, true), ink);
                title(block, at, 0, size * 1.5, TextAlignment.LEFT,
                        shown.isEmpty() ? new Text[]{title} : new Text[]{text(shown + " ", font(1.6, true), accent), title});
            }
            case SIMPLE -> {
                // The chapter over the page in small capitals; "Capítulo 3" over its own title, when it has one.
                boolean named = !name.isEmpty() && !EpubStructure.isNumberLine(block.title())
                        && !block.title().equalsIgnoreCase(name);
                double top = size * 3.5;
                if (named) {
                    line(top, size * 0.7, TextAlignment.CENTER, caps(name, 1.15, faint));
                    top = 0;
                }
                capsTitle(block, at, top, look.ornament() ? size : size * 3, named ? 1.75 : 2.1);
            }
        }
        if (look.ornament()) {
            ornament();
        }
    }

    /**
     * Small capitals, as JavaFX has none: the first letter of each word as a capital, the others
     * as smaller capitals, in the font of the titles.
     */
    private Text[] caps(String words, double scale, Color color) {
        // Cinzel has only capitals: its lowercase letters are already small capitals.
        if (style.headings().startsWith("Cinzel")) {
            return new Text[]{text(words, Font.font(style.headings(), size * scale), color)};
        }
        java.util.List<Text> texts = new java.util.ArrayList<>();
        Font large = Font.font(style.headings(), size * scale);
        Font small = Font.font(style.headings(), size * scale * 0.78);
        StringBuilder run = new StringBuilder();
        boolean runLarge = true;
        boolean start = true;
        for (int i = 0; i < words.length(); i++) {
            char c = words.charAt(i);
            boolean big = start || Character.isUpperCase(c) || !Character.isLetter(c);
            if (run.length() > 0 && big != runLarge) {
                texts.add(text(upper(run.toString()), runLarge ? large : small, color));
                run.setLength(0);
            }
            runLarge = big;
            run.append(c);
            start = Character.isWhitespace(c) || c == '-';
        }
        if (run.length() > 0) {
            texts.add(text(upper(run.toString()), runLarge ? large : small, color));
        }
        return texts.toArray(Text[]::new);
    }

    /** The title in small capitals, centered: it can be selected as any paragraph. */
    private void capsTitle(Block block, int at, double top, double bottom, double scale) {
        Text[] texts = caps(block.title(), scale, ink);
        int length = 0;
        for (Text text : texts) {
            length += text.getText().length();
        }
        TextFlow flow = line(top, bottom, TextAlignment.CENTER, texts);
        if (length == block.title().length()) {
            selectable(flow, at, block, block.split(), block.text().length(), -block.split());
        }
    }

    /** The name of the part this chapter is in, as the book calls it, or "". */
    private String partName() {
        for (int i = index; i >= 0; i--) {
            List<Block> blocks = chapters.get(i).blocks();
            for (int b = 0; b < blocks.size(); b++) {
                if (blocks.get(b).role() == Role.PART) {
                    Block part = blocks.get(b);
                    return part.split() > 0 ? part.label() : b > 0 && blocks.get(b - 1).role() == Role.KICKER
                            ? blocks.get(b - 1).text() : part.title();
                }
            }
        }
        return "";
    }

    private void section(Block block, int at) {
        boolean main = block.role() == Role.SECTION;
        String own = block.split() > 0 ? block.label() : "";
        if (main) {
            section++;
            subsection = 0;
        } else {
            subsection++;
        }
        if (own.isEmpty() && style.latex && !number.isEmpty() && (main || section > 0)) {
            own = number + "." + section + (main ? "" : "." + subsection);
        }
        double scale = style.latex ? main ? 1.44 : 1.2 : main ? 1.25 : 1.08;
        Node set;
        if (style == Style.CLASSIC) {
            String words = own.isEmpty() ? block.title() : own + "  " + block.title();
            // Small capitals for the sections, italics for what is under them.
            set = own.isEmpty() ? title(block, at, size * 1.3, size * 0.8, TextAlignment.CENTER,
                    main ? text(upper(block.title()), font(0.88, false), ink) : text(words, Font.font(style.body(), FontPosture.ITALIC, size * 1.08), ink))
                    : title(block, at, size * 1.3, size * 0.8, TextAlignment.CENTER, text(own + "  ", font(0.95, false), faint),
                    main ? text(upper(block.title()), font(0.88, false), ink) : text(block.title(), Font.font(style.body(), FontPosture.ITALIC, size * 1.08), ink));
        } else {
            Text title = text(block.title(), font(scale, true), ink);
            set = title(block, at, size * (main ? 1.4 : 1.1), size * 0.8, TextAlignment.LEFT, own.isEmpty() ? new Text[]{title}
                    : new Text[]{text(own + " ", font(scale, true), style == Style.TEXTBOOK ? accent : ink), title});
        }
        if (main) {
            set.getProperties().put(SECTION, own.isEmpty() ? block.title() : own + " " + block.title());
        }
    }

    private void ornament() {
        line(0, size * 1.4, TextAlignment.CENTER, text("❧", Font.font(style.body(), size * 1.2), faint));
    }

    private void rule(double length, double thickness, Color color, Insets margin) {
        Region rule = new Region();
        rule.setMinSize(0, thickness);
        rule.setPrefSize(length, thickness);
        rule.setMaxSize(length, thickness);
        rule.setStyle("-fx-background-color: " + Palette.rgba(color) + ";");
        rule.getStyleClass().add(KEEP);
        VBox.setMargin(rule, margin);
        column.getChildren().add(rule);
    }

    /** A line of an opening: it stays with what follows it, never alone at the foot of a page. */
    private TextFlow line(double top, double bottom, TextAlignment alignment, Text... texts) {
        TextFlow flow = new TextFlow(texts);
        flow.setTextAlignment(alignment);
        flow.setLineSpacing(2);
        flow.getStyleClass().add(KEEP);
        VBox.setMargin(flow, new Insets(top, 0, bottom, 0));
        column.getChildren().add(flow);
        return flow;
    }

    /** The line with the title itself, the last of the texts: it can be selected as any paragraph. */
    private TextFlow title(Block block, int at, double top, double bottom, TextAlignment alignment, Text... texts) {
        TextFlow flow = line(top, bottom, alignment, texts);
        int before = 0;
        for (int i = 0; i < texts.length - 1; i++) {
            before += texts[i].getText().length();
        }
        selectable(flow, at, block, block.split(), block.text().length(), before - block.split());
        return flow;
    }

    // ----- text

    private void paragraph(Block block, int at, boolean first) {
        boolean indented = style != Style.MODERN;
        TextFlow flow = new TextFlow();
        // Every style but the modern ebook indents its paragraphs, except the first after a heading.
        if (indented && !first) {
            Region indent = new Region();
            indent.setPrefWidth(size * 1.5);
            indent.setMinWidth(size * 1.5);
            flow.getChildren().add(indent);
        }
        flow.getChildren().add(text(block.text(), body, ink));
        // The modern ebook separates paragraphs with space; the others only by the indent.
        finish(flow, indented ? lineGap : size * 0.9);
        selectable(flow, at, block, 0, block.text().length(), indented && !first ? 1 : 0);
        column.getChildren().add(flow);
    }

    /** An epigraph or the summary of a chapter: smaller, in italics, with room on both sides. */
    private void quiet(Block block, int at, boolean more) {
        Font font = Font.font(style.body(), FontPosture.ITALIC, size * 0.92);
        TextFlow flow = new TextFlow(text(block.text(), font, ink.deriveColor(0, 1, 1, 0.82)));
        finish(flow, lineGap);
        if (style == Style.CLASSIC) {
            flow.setTextAlignment(TextAlignment.CENTER);
        }
        VBox.setMargin(flow, new Insets(0, size * 1.8, more ? 0 : size * 0.8, size * 1.8));
        selectable(flow, at, block, 0, block.text().length(), 0);
        column.getChildren().add(flow);
    }

    private void caption(Block block, int at) {
        boolean small = style == Style.CLASSIC;
        TextFlow flow = line(size * 1.3, size * 0.55, TextAlignment.CENTER, small ? text(upper(block.text()), font(0.78, false), ink)
                : text(block.text(), font(0.84, true), ink));
        selectable(flow, at, block, 0, block.text().length(), 0);
    }

    private void table(EpubTable table, List<Block> blocks) {
        boolean titled = table.first() > 0 && blocks.get(table.first() - 1).role() == Role.CAPTION;
        if (!table.caption().isEmpty()) {
            EpubTable.Piece from = table.caption().getFirst();
            caption(blocks.get(from.block()), from.block());
            titled = true;
        }
        List<Region> rows = new EpubTableRows(table, blocks, index, settings, width).rows();
        boolean noted = table.last() < blocks.size() && blocks.get(table.last()).role() == Role.NOTE;
        VBox.setMargin(rows.getFirst(), new Insets(titled ? 0 : size * 1.2, 0, 0, 0));
        VBox.setMargin(rows.getLast(), new Insets(0, 0, noted ? size * 0.5 : size * 1.4, 0));
        column.getChildren().addAll(rows);
    }

    /** A note under a table, in small text. */
    private void note(Block block, int at) {
        TextFlow flow = new TextFlow(text(block.text(), Font.font(style.body(), size * 0.78), ink.deriveColor(0, 1, 1, 0.82)));
        finish(flow, size * 0.6);
        flow.setLineSpacing(lineGap * 0.5);
        selectable(flow, at, block, 0, block.text().length(), 0);
        column.getChildren().add(flow);
    }

    private void finish(TextFlow flow, double bottom) {
        flow.setLineSpacing(lineGap);
        flow.setTextAlignment(settings.justified() ? TextAlignment.JUSTIFY : TextAlignment.LEFT);
        flow.setPadding(new Insets(0, 0, bottom, 0));
    }

    /**
     * The first letter as many lines high as the look of the style says, with those lines beside it. The lines and the rest of
     * the paragraph are two texts; both know their place in the block, for selecting and marking.
     *
     * @return false when the paragraph does not take it: it starts with no letter, or is too short
     */
    private boolean dropCap(Block block, int at) {
        String words = block.text();
        int letter = 0;
        while (letter < words.length() && !Character.isLetter(words.charAt(letter))) {
            letter++;
        }
        if (letter > 1 || letter >= words.length()) {
            return false;
        }
        TextHeight height = new TextHeight(body);
        double pitch = height.line + lineGap;
        int high = look.dropCap();
        Color color = look.colored() ? accent : ink;
        Text tall = text("H", Font.font(style.headings(), 100), color);
        tall.setBoundsType(TextBoundsType.VISUAL);
        double capital = tall.getLayoutBounds().getHeight() / 100;
        // From the top of the first line's capitals to where the letters of its last line stand.
        Text cap = text(words.substring(0, letter + 1), Font.font(style.headings(), ((high - 1) * pitch + capital * size) / capital), color);
        cap.setTextOrigin(VPos.BASELINE);
        cap.setY((high - 1) * pitch + height.baseline);
        double room = Math.ceil(cap.getLayoutBounds().getWidth() + size * 0.2);

        String rest = words.substring(letter + 1);
        Text probe = text(rest, body, ink);
        probe.setTextOrigin(VPos.TOP);
        probe.setLineSpacing(lineGap);
        probe.setWrappingWidth(width - room);
        int lines = (int) Math.round((probe.getLayoutBounds().getHeight() + lineGap) / pitch);
        if (lines < high) {
            return false;
        }
        int split = lines == high ? rest.length() : probe.hitTest(new Point2D(1, pitch * (high + 0.4))).getCharIndex();
        // A little more text than fits, behind the clip: the second line is then justified as any other.
        TextFlow beside = new TextFlow(text(rest.substring(0, Math.min(rest.length(), split + 120)), body, ink));
        finish(beside, 0);
        beside.setManaged(false);
        beside.resizeRelocate(room, 0, width - room, pitch * high);
        beside.setClip(new Rectangle(-4, 0, width - room + 8, pitch * high));
        selectable(beside, at, block, 0, letter + 1 + split, -letter - 1);
        Pane opening = new Pane(cap, beside);
        opening.getStyleClass().add("drop-cap");
        opening.setMinHeight(pitch * high);
        opening.setPrefHeight(pitch * high);
        opening.setMaxHeight(pitch * high);
        column.getChildren().add(opening);
        if (split < rest.length()) {
            TextFlow flow = new TextFlow(text(rest.substring(split), body, ink));
            finish(flow, lineGap);
            selectable(flow, at, block, letter + 1 + split, words.length(), -letter - 1 - split);
            column.getChildren().add(flow);
        }
        return true;
    }

    /** The place in the book of the text a flow shows, for selecting and marking. */
    private void selectable(TextFlow flow, int at, Block block, int from, int to, int offset) {
        selectable(flow, index, at, block.text(), from, to, offset);
    }

    static void selectable(TextFlow flow, int index, int at, String text, int from, int to, int offset) {
        flow.getProperties().put(SelectionLayer.CHAPTER, index);
        flow.getProperties().put(SelectionLayer.BLOCK, at);
        flow.getProperties().put(SelectionLayer.OFFSET, offset);
        flow.getProperties().put(SelectionLayer.TEXT, text);
        flow.getProperties().put(SelectionLayer.FROM, from);
        flow.getProperties().put(SelectionLayer.TO, to);
    }

    private Font font(double scale, boolean bold) {
        return Font.font(style.headings(), bold ? FontWeight.BOLD : FontWeight.NORMAL, size * scale);
    }

    private static Text text(String words, Font font, Color color) {
        Text text = new Text(words);
        text.setFont(font);
        text.setFill(color);
        return text;
    }

    private static String upper(String text) {
        return text.toUpperCase(PT);
    }

    // ----- the head and the foot of each page

    /** What is written over or under a page, on the left, in the middle and on the right; null for nothing. */
    record Running(Text left, Text center, Text right) {
        static final Running NONE = new Running(null, null, null);

        List<Text> texts() {
            List<Text> texts = new ArrayList<>();
            for (Text text : new Text[]{left, center, right}) {
                if (text != null) {
                    texts.add(text);
                }
            }
            return texts;
        }
    }

    /**
     * The head and the foot of a page of the chapter.
     *
     * @param number  the page's number in the chapter, from 1
     * @param onRight whether it is a page of the right side of the book
     * @param section the section the page is in, or null
     */
    static Running[] running(EpubBook.Chapter chapter, ReaderSettings settings, int number, boolean onRight, String section) {
        Style style = settings.style();
        Color faint = settings.theme().ink().deriveColor(0, 1, 1, 0.5);
        double small = Math.max(10, settings.size() * 0.68);
        String page = String.valueOf(number);
        Block block = chapter.blocks().stream().filter(b -> b.role() == Role.CHAPTER || b.role() == Role.PART).findFirst().orElse(null);
        String title = block == null ? chapter.title() : block.title();
        String count = chapter.number();
        boolean opening = number == 1;
        Font plain = Font.font(style.headings(), small);
        Font italic = Font.font(style.body(), FontPosture.ITALIC, small);
        Text pageText = text(page, plain, faint);
        return switch (style) {
            case LATEX_BOOK -> {
                if (opening) {
                    yield new Running[]{Running.NONE, new Running(null, pageText, null)};
                }
                String head = upper(onRight && section != null ? section : count.isEmpty() ? title : "Capítulo " + count + ". " + title);
                Text words = text(shorten(head), italic, faint);
                yield new Running[]{onRight ? new Running(words, null, pageText) : new Running(pageText, null, words), Running.NONE};
            }
            case LATEX, SIMPLE -> new Running[]{Running.NONE, new Running(null, pageText, null)};
            case CLASSIC -> new Running[]{opening ? Running.NONE
                    : new Running(null, text(spaced(upper(shorten(title))), Font.font(style.body(), small * 0.9), faint), null),
                    new Running(null, pageText, null)};
            case MODERN -> new Running[]{opening ? new Running(pageText, null, null)
                    : new Running(text(shorten(title), italic, faint), null, pageText), Running.NONE};
            case TEXTBOOK -> new Running[]{opening ? Running.NONE
                    : new Running(text(shorten(count.isEmpty() ? title : count + "  " + title), plain, faint), null, null),
                    onRight ? new Running(null, null, pageText) : new Running(pageText, null, null)};
        };
    }

    private static String shorten(String text) {
        return text.length() <= 60 ? text : text.substring(0, text.lastIndexOf(' ', 58) > 20 ? text.lastIndexOf(' ', 58) : 58) + "…";
    }

    /** Capitals with a little room between them. */
    private static String spaced(String text) {
        return String.join(" ", text.split(""));
    }
}
