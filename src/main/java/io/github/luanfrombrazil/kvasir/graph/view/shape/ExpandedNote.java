package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.kvasir.graph.view.data.About;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Nota expanded, N1 of D-106: the sheet of glass grown, held by its tape, with the title in the
 * note's color and the note's text in full as it compiles, headings, paragraphs, formulas and
 * bullets; at the foot the links of the note and the colors to choose from.
 */
final class ExpandedNote implements ExpandedForm {

    static final double WIDTH = 460;
    /** The colors of the dots, in the order of the note colors. */
    static final List<Color> COLORS = Arrays.stream(NoteColor.values()).map(c -> Color.web(c.hex())).toList();
    private static final double MIN_HEIGHT = 200;
    private static final double MAX_HEIGHT = 640;
    private static final double MARGIN = 22;
    private static final double TOP = 64;
    private static final double FOOT = 50;
    private static final double TEXT = 12.5;
    private static final double LINE = 18;
    private static final double MATH = 13.5;
    private static final double MATH_LINE = 19;
    private static final double TASK = 22;
    private static final Pen LAYOUT = new Pen();

    /** A block laid out: its lines and its height in world units. */
    private record Laid(About.Block block, List<String> lines, double height) {
    }

    @Override
    public double[] size(CardData card) {
        double height = TOP + laid(card).stream().mapToDouble(Laid::height).sum() + card.tasks().size() * TASK + 10 + FOOT;
        return new double[]{WIDTH, Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, height))};
    }

    private static List<Laid> laid(CardData card) {
        List<Laid> laid = new ArrayList<>();
        double room = WIDTH - 2 * MARGIN;
        List<About.Block> body = card.about() == null ? List.of() : card.about().body();
        for (About.Block block : body) {
            switch (block.kind()) {
                case HEADING -> {
                    List<String> lines = LAYOUT.lines(block.text(), room * 0.93, 13.5, false, 3);
                    laid.add(new Laid(block, lines, 8 + lines.size() * 20));
                }
                case PARAGRAPH -> {
                    List<String> lines = LAYOUT.lines(block.text(), room, TEXT, false, 60);
                    laid.add(new Laid(block, lines, lines.size() * LINE + 8));
                }
                case BULLET -> {
                    List<String> lines = LAYOUT.lines(block.text(), room - 16, TEXT, false, 20);
                    laid.add(new Laid(block, lines, lines.size() * LINE + 2));
                }
                case FORMULA -> {
                    List<String> lines = LAYOUT.lines(block.text(), room - 32, MATH, false, 8);
                    laid.add(new Laid(block, lines, lines.size() * MATH_LINE + 20 + 10));
                }
            }
        }
        return laid;
    }

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Note look = (Look.Note) card.look();
        Color color = look.color() == null ? io.github.luanfrombrazil.kvasir.ui.Palette.TEXT_2 : look.color();
        Color ink = look.color() == null ? Palette.TEXT : color;
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = Math.max(1, 3 * e);

        // Glass over the card's own grey, so what is behind does not get in the way of the text.
        g.setFill(Palette.PANEL);
        g.fillRoundRect(x, y, w, h, corner, corner);
        g.setFill(new LinearGradient(x, y, x + w, y + h, false, CycleMethod.NO_CYCLE,
                new Stop(0, Palette.alpha(color, 0.20)), new Stop(1, Palette.alpha(color, 0.12))));
        g.fillRoundRect(x, y, w, h, corner, corner);

        double margin = MARGIN * e;
        double right = x + w - margin;
        double titleY = y + 36 * e;
        double titleRoom = w - 2 * margin - 56 * e;
        pen.text(card.title(), x + margin, titleY, titleRoom, 17 * e, true, ink);
        f.control(Control.Kind.TITLE, -1, x + margin - 4 * e, titleY - 13 * e,
                Math.min(titleRoom, pen.textWidth(card.title(), 17 * e, true, titleRoom)) + 8 * e, 26 * e);
        Sheet.buttons(pen, f, right + 8 * e, titleY, Palette.alpha(ink, 0.85));

        // The text, until the foot; what does not fit ends in "…", the editor has it all.
        double bottom = y + h - (FOOT + 10) * e;
        double row = y + TOP * e;
        double room = w - 2 * margin;
        boolean cut = false;
        for (Laid laid : laid(card)) {
            if (row + laid.height() * e > bottom) {
                cut = true;
                break;
            }
            About.Block block = laid.block();
            switch (block.kind()) {
                case HEADING -> {
                    for (int i = 0; i < laid.lines().size(); i++) {
                        pen.text(laid.lines().get(i), x + margin, row + (8 + 10 + i * 20) * e, room, 13.5 * e, true, ink);
                    }
                }
                case PARAGRAPH -> {
                    for (int i = 0; i < laid.lines().size(); i++) {
                        pen.text(laid.lines().get(i), x + margin, row + (i + 0.5) * LINE * e, room, TEXT * e, false,
                                Palette.alpha(Palette.TEXT, 0.92));
                    }
                }
                case BULLET -> {
                    g.setFill(ink);
                    g.fillOval(x + margin + 3 * e, row + LINE * e / 2 - 2 * e, 4 * e, 4 * e);
                    for (int i = 0; i < laid.lines().size(); i++) {
                        pen.text(laid.lines().get(i), x + margin + 16 * e, row + (i + 0.5) * LINE * e, room - 16 * e,
                                TEXT * e, false, Palette.alpha(Palette.TEXT, 0.92));
                    }
                }
                case FORMULA -> {
                    double boxH = (laid.lines().size() * MATH_LINE + 20) * e;
                    g.setFill(Palette.alpha(Palette.SHADE, 0.22));
                    g.fillRoundRect(x + margin, row, room, boxH, 8 * e, 8 * e);
                    g.setFill(Palette.alpha(color, 0.7));
                    g.fillRect(x + margin, row + 4 * e, Math.max(1.5, 2.5 * e), boxH - 8 * e);
                    for (int i = 0; i < laid.lines().size(); i++) {
                        pen.centered(laid.lines().get(i), x + w / 2, row + (10 + (i + 0.5) * MATH_LINE) * e, MATH * e, false,
                                Palette.TEXT);
                    }
                }
            }
            row += laid.height() * e;
        }
        if (cut) {
            pen.text("…", x + margin, row + 8 * e, room, 13 * e, false, Palette.TEXT_2);
        } else {
            for (int i = 0; i < card.tasks().size() && row + TASK * e <= bottom; i++) {
                CardData.Task task = card.tasks().get(i);
                Sheet.task(pen, f, card.id(), i, task.text(), task.done(), x + margin, row + TASK * e / 2, room, 12.5);
                row += TASK * e;
            }
        }

        // The foot: the links of the note, then the colors.
        double footY = y + h - FOOT * e;
        g.setStroke(Palette.alpha(color, 0.35));
        g.setLineWidth(1);
        g.strokeLine(x + margin, footY, right, footY);
        double cy = footY + FOOT * e / 2;
        double dot = 6 * e;
        double dotsLeft = right - (COLORS.size() - 1) * 20 * e - dot;
        for (int i = 0; i < COLORS.size(); i++) {
            double dx = dotsLeft + i * 20 * e;
            boolean chosen = COLORS.get(i).equals(look.color());
            boolean hovered = f.control(Control.Kind.COLOR, i, dx - 9 * e, cy - 9 * e, 18 * e, 18 * e);
            g.setFill(COLORS.get(i));
            g.fillOval(dx - dot, cy - dot, 2 * dot, 2 * dot);
            if (chosen || hovered) {
                g.setStroke(chosen ? Palette.TEXT : Palette.TEXT_2);
                g.setLineWidth(Math.max(1, 1.5 * e));
                g.strokeOval(dx - dot - 3 * e, cy - dot - 3 * e, 2 * dot + 6 * e, 2 * dot + 6 * e);
            }
        }
        double chipX = x + margin;
        double chipRight = dotsLeft - dot - 14 * e;
        List<CardData.Detail> details = card.details();
        for (int i = 0; i < details.size(); i++) {
            CardData.Detail d = details.get(i);
            String icon = "Vídeos".equals(d.section()) ? Sheet.VIDEO : "Relacionados".equals(d.section()) ? Sheet.LINK
                    : "Bibliografia".equals(d.section()) ? Sheet.BOOK : null;
            if (icon == null || d.link() == null) {
                continue;
            }
            // As wide as the text is counted, so it is never cut short.
            double width = Math.min(170 * e, (d.label().length() * 11 * 0.54 + 36) * e);
            if (chipX + width > chipRight) {
                break;
            }
            boolean hovered = f.control(Control.Kind.LINK, i, chipX, cy - 10 * e, width, 20 * e);
            Color fill = hovered ? Palette.alpha(Palette.VEIL, 0.14) : Palette.alpha(Palette.VEIL, 0.07);
            g.setFill(fill);
            g.fillRoundRect(chipX, cy - 10 * e, width, 20 * e, 10 * e, 10 * e);
            Sheet.icon(g, icon, chipX + 8 * e, cy - 6 * e, 12 * e, ink);
            pen.text(d.label(), chipX + 25 * e, cy, width - 31 * e, 11 * e, false, Palette.TEXT);
            chipX += width + 8 * e;
        }

        g.setStroke(Palette.ACCENT);
        g.setLineWidth(2);
        g.strokeRoundRect(x, y, w, h, corner, corner);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }
        NotePainter.tape(pen, x + w / 2, y + 1 * e, 84 * e, look.tapeAngle(), e);
    }
}
