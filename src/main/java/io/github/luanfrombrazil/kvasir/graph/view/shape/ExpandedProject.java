package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The Projeto expanded (D-109): the owner and the name with the button that opens the repository
 * and the arrow that closes it, the description, the topics, the counts, the bar of the languages
 * with their legend, the start of the README and then the card's tasks and related cards. No type,
 * no state and no maximize.
 */
final class ExpandedProject implements ExpandedForm {

    static final double WIDTH = 380;
    private static final double MARGIN = 14;
    private static final double README_MAX = 190;
    private static final Pen LAYOUT = new Pen();
    private static final Color TOPIC = Color.web("#2e436e");
    private static final Color TOPIC_TEXT = Color.web("#8ab4ff");

    /** One line of the README as shown: its text, size, whether bold and whether a bullet. */
    record ReadmeLine(String text, double size, boolean bold, boolean bullet, boolean indent, double gapBefore) {

        double height() {
            return gapBefore + size * 1.5;
        }
    }

    /** Where each part starts, in world units from the top of the form. */
    private record Layout(List<String> description, double topics, double counts, double languages, double legend,
                          double readme, List<ReadmeLine> lines, double rows, double height) {
    }

    @Override
    public double[] size(CardData card) {
        return new double[]{WIDTH, layout(card).height()};
    }

    private static List<Sheet.Row> rows(CardData card) {
        List<Sheet.Row> rows = new ArrayList<>(Sheet.rows(card, true, Set.of("", "Propriedades")));
        rows.removeIf(row -> row.kind() == Sheet.Kind.CHIP || row.kind() == Sheet.Kind.STATE);
        return rows;
    }

    private static Layout layout(CardData card) {
        Look.Project look = (Look.Project) card.look();
        double room = WIDTH - 2 * MARGIN;
        double y = 52;
        List<String> description = look.description() == null || look.description().isBlank() ? List.of()
                : LAYOUT.lines(look.description(), room * 0.95, 12, false, 3);
        if (!description.isEmpty()) {
            y += 8 + description.size() * 18;
        }
        double topics = -1;
        if (!look.topics().isEmpty()) {
            topics = y + 8;
            y = topics + 22;
        }
        double counts = y + 14;
        y = counts + 8;
        double languages = -1;
        double legend = -1;
        if (!look.languages().isEmpty()) {
            languages = y + 8;
            legend = languages + 22;
            y = legend + 10;
        }
        y += 12;
        List<ReadmeLine> lines = readme(look.readme(), room);
        double readme = -1;
        if (!lines.isEmpty()) {
            readme = y;
            double used = 26;
            List<ReadmeLine> shown = new ArrayList<>();
            for (ReadmeLine line : lines) {
                if (used + line.height() > README_MAX) {
                    break;
                }
                shown.add(line);
                used += line.height();
            }
            lines = shown;
            y += used + 12;
        }
        double rows = y + 10;
        double height = rows + Sheet.height(rows(card)) + 14;
        return new Layout(description, topics, counts, languages, legend, readme, lines, rows, height);
    }

    /**
     * The start of the README as lines: headings bold, items with a bullet, paragraphs broken to
     * fit; what is not text (badges, pictures, code, tables, HTML) is left out.
     */
    static List<ReadmeLine> readme(String markdown, double room) {
        List<ReadmeLine> lines = new ArrayList<>();
        if (markdown == null) {
            return lines;
        }
        boolean code = false;
        StringBuilder paragraph = new StringBuilder();
        for (String raw : markdown.split("\\R")) {
            String line = raw.strip();
            if (line.startsWith("```") || line.startsWith("~~~")) {
                code = !code;
                flush(lines, paragraph, room);
                continue;
            }
            if (code || line.startsWith("<") || line.startsWith("|") || line.startsWith("![") || line.startsWith("[![")
                    || line.matches("[-=*_]{3,}")) {
                continue;
            }
            if (line.isEmpty()) {
                flush(lines, paragraph, room);
                continue;
            }
            if (line.startsWith("#")) {
                flush(lines, paragraph, room);
                int level = line.indexOf(' ') < 0 ? 1 : (int) line.substring(0, line.indexOf(' ')).chars()
                        .filter(c -> c == '#').count();
                String text = plain(line.replaceFirst("^#+\\s*", ""));
                if (!text.isEmpty()) {
                    double size = level == 1 ? 17 : 13;
                    lines.add(new ReadmeLine(LAYOUT.lines(text, room * 0.9, size, false, 1).getFirst(), size, true,
                            false, false, lines.isEmpty() ? 0 : level == 1 ? 8 : 6));
                }
                continue;
            }
            if (line.matches("^([-*+]|\\d+[.)])\\s+.*")) {
                flush(lines, paragraph, room);
                String text = plain(line.replaceFirst("^([-*+]|\\d+[.)])\\s+", ""));
                List<String> broken = LAYOUT.lines(text, (room - 14) * 0.95, 12, false, 2);
                for (int i = 0; i < broken.size(); i++) {
                    lines.add(new ReadmeLine(broken.get(i), 12, false, i == 0, true, 0));
                }
                continue;
            }
            if (!paragraph.isEmpty()) {
                paragraph.append(' ');
            }
            paragraph.append(plain(line));
        }
        flush(lines, paragraph, room);
        return lines;
    }

    private static void flush(List<ReadmeLine> lines, StringBuilder paragraph, double room) {
        if (paragraph.isEmpty()) {
            return;
        }
        List<String> broken = LAYOUT.lines(paragraph.toString(), room * 0.95, 12.5, false, 4);
        for (int i = 0; i < broken.size(); i++) {
            lines.add(new ReadmeLine(broken.get(i), 12.5, false, false, false, i == 0 && !lines.isEmpty() ? 4 : 0));
        }
        paragraph.setLength(0);
    }

    /** The text without the marks of Markdown: links keep their text, emphasis and code their words. */
    static String plain(String text) {
        return text.replaceAll("!\\[[^]]*]\\([^)]*\\)", "")
                .replaceAll("\\[([^]]*)]\\([^)]*\\)", "$1")
                .replaceAll("(\\*\\*|__|\\*|_|`)(\\S(?:.*?\\S)?)\\1", "$2")
                .replace("`", "")
                .strip();
    }

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Project look = (Look.Project) card.look();
        Layout layout = layout(card);
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = Math.max(3, 16 * e);
        double margin = MARGIN * e;
        double left = x + margin;
        double right = x + w - margin;
        double room = right - left;

        g.setFill(Pen.CARD);
        g.fillRoundRect(x, y, w, h, corner, corner);
        g.setFill(card.stateColor());
        pen.topBand(x, y, w, Math.max(2, 4 * e), corner / 2);

        // The head: the branch, the owner over the name, and on the right the link out and the arrow.
        Sheet.icon(g, ProjectPainter.BRANCH, left, y + 18 * e, 14 * e, Pen.TEXT_DIM);
        double nameX = left + 22 * e;
        double nameRoom = right - 56 * e - nameX;
        String name = look.name() == null ? card.title() : look.name();
        if (look.owner() != null) {
            pen.text(look.owner() + " /", nameX, y + 22 * e, nameRoom, 11 * e, false, Pen.TEXT_DIM);
        }
        pen.text(name, nameX, y + 39 * e, nameRoom, 15 * e, true, Pen.TEXT);
        f.control(Control.Kind.TITLE, -1, nameX - 4 * e, y + 28 * e,
                Math.min(nameRoom, pen.textWidth(name, 15 * e, true, nameRoom)) + 8 * e, 22 * e);
        buttons(pen, f, look, right + 4 * e, y + 26 * e);

        double at = y + 52 * e;
        for (int i = 0; i < layout.description().size(); i++) {
            pen.text(layout.description().get(i), left, at + (8 + 9 + i * 18) * e, room, 12 * e, false, Pen.TEXT);
        }
        if (layout.topics() >= 0) {
            topics(pen, look.topics(), left, y + layout.topics() * e, room, e);
        }
        ProjectPainter.counts(pen, look, left, y + layout.counts() * e, room, e, true);
        if (layout.languages() >= 0) {
            double barY = y + layout.languages() * e;
            double barH = Math.max(3, 6 * e);
            ProjectPainter.languages(g, look.languages(), left, barY, room, barH,
                    ProjectPainter.rounded(left, barY, room, barH, barH / 2));
            legend(pen, look.languages(), left, y + layout.legend() * e, room, e);
        }

        if (layout.readme() >= 0) {
            double top = y + layout.readme() * e;
            g.setStroke(Pen.BORDER);
            g.setLineWidth(1);
            g.strokeLine(x, top, x + w, top);
            pen.mono("README.md", left, top + 20 * e, room, 10.5 * e, Pen.TEXT_FAINT, TextAlignment.LEFT);
            double line = top + 26 * e;
            List<ReadmeLine> lines = layout.lines();
            for (int i = 0; i < lines.size(); i++) {
                ReadmeLine shown = lines.get(i);
                line += shown.gapBefore() * e;
                double cy = line + shown.size() * 0.75 * e;
                // The last line fades: there is more in the repository.
                Color ink = i == lines.size() - 1 && lines.size() > 2 ? Pen.TEXT_FAINT : Pen.TEXT;
                double textX = left;
                if (shown.bullet()) {
                    g.setFill(ink);
                    g.fillOval(left + 2 * e, cy - 1.75 * e, 3.5 * e, 3.5 * e);
                }
                if (shown.indent()) {
                    textX += 14 * e;
                }
                pen.text(shown.text(), textX, cy, right - textX, shown.size() * e, shown.bold(), ink);
                line += shown.size() * 1.5 * e;
            }
            double bottom = y + (layout.rows() - 10) * e;
            g.setStroke(Pen.BORDER);
            g.strokeLine(x, bottom, x + w, bottom);
        }

        Sheet.paintRows(pen, f, card, rows(card), x, y + layout.rows() * e, right);

        g.setStroke(Pen.SELECTION);
        g.setLineWidth(2);
        g.strokeRoundRect(x, y, w, h, corner, corner);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }
    }

    /** The link out, which opens the repository in the browser, and the arrow that closes the card. */
    private static void buttons(Pen pen, Frame f, Look.Project look, double right, double cy) {
        double e = f.e();
        double size = 18 * e;
        double target = Math.max(16, size);
        GraphicsContext g = pen.g();
        double collapseX = right - 9 * e;
        double outX = collapseX - 22 * e;
        if (f.control(Control.Kind.EXPAND, -1, collapseX - target / 2, cy - target / 2, target, target)) {
            g.setFill(Color.web("#ffffff", 0.08));
            g.fillRoundRect(collapseX - size / 2, cy - size / 2, size, size, size / 3, size / 3);
        }
        if (look.url() != null
                && f.control(Control.Kind.PLAY, -1, outX - target / 2, cy - target / 2, target, target)) {
            g.setFill(Color.web("#ffffff", 0.08));
            g.fillRoundRect(outX - size / 2, cy - size / 2, size, size, size / 3, size / 3);
        }
        double arm = 4.5 * e;
        g.setStroke(Pen.TEXT_DIM);
        g.setLineWidth(Math.max(1, 1.5 * e));
        g.setLineCap(StrokeLineCap.ROUND);
        g.strokePolyline(new double[]{collapseX - arm, collapseX, collapseX + arm},
                new double[]{cy + arm / 2, cy - arm / 2, cy + arm / 2}, 3);
        g.setLineCap(StrokeLineCap.SQUARE);
        if (look.url() != null) {
            Sheet.icon(g, ProjectPainter.OUTSIDE, outX - 6.5 * e, cy - 6.5 * e, 13 * e, Pen.TEXT_DIM);
        }
    }

    /** The topics as small blue chips, as many as fit in one line. */
    private static void topics(Pen pen, List<String> topics, double x, double top, double room, double e) {
        GraphicsContext g = pen.g();
        double size = 11 * e;
        double at = x;
        for (String topic : topics) {
            double width = pen.textWidth(topic, size, false, room) + 18 * e;
            if (at + width > x + room) {
                break;
            }
            g.setFill(TOPIC);
            g.fillRoundRect(at, top, width, 20 * e, 20 * e, 20 * e);
            pen.text(topic, at + 9 * e, top + 10 * e, width, size, false, TOPIC_TEXT);
            at += width + 6 * e;
        }
    }

    /** Each language: its dot, its name and its share. */
    private static void legend(Pen pen, List<Look.Language> languages, double x, double cy, double room, double e) {
        GraphicsContext g = pen.g();
        double at = x;
        for (Look.Language language : languages) {
            String share = String.format(Locale.ROOT, "%d%%", Math.round(language.share() * 100));
            double nameW = pen.textWidth(language.name(), 11 * e, false, room);
            double shareW = pen.monoWidth(share, 10 * e);
            double width = 10 * e + nameW + 5 * e + shareW;
            if (at + width > x + room) {
                break;
            }
            g.setFill(language.color());
            g.fillOval(at, cy - 3 * e, 6 * e, 6 * e);
            pen.text(language.name(), at + 10 * e, cy, nameW * 1.3 + 8 * e, 11 * e, false, Pen.TEXT_DIM);
            pen.mono(share, at + 10 * e + nameW + 5 * e, cy, shareW * 1.3 + 8 * e, 10 * e, Pen.TEXT_FAINT, TextAlignment.LEFT);
            at += width + 14 * e;
        }
    }
}
