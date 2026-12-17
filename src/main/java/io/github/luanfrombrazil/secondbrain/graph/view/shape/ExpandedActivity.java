package io.github.luanfrombrazil.secondbrain.graph.view.shape;

import io.github.luanfrombrazil.secondbrain.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.secondbrain.graph.view.data.About;
import io.github.luanfrombrazil.secondbrain.graph.view.data.CardData;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * The Atividade expanded (D-106). A1 while it is open: the ticket grown, the stub with the day of
 * the deadline, the countdown and the big circle that marks it done; on the right the subtasks and
 * a column with the reminders, the bibliography and what it depends on. A3 once done: the stub torn
 * off, tilted and stamped ENTREGUE, and the ticket with every subtask struck through.
 */
final class ExpandedActivity implements ExpandedForm {

    static final double WIDTH = 660;
    static final double DONE_WIDTH = 600;
    private static final double STUB = 132;
    private static final double NOTCH = 8;
    private static final double BODY_LEFT = 156;
    private static final double COLUMN = 250;
    private static final double SIDE_LEFT = 446;
    private static final double MIN_HEIGHT = 330;
    private static final double TASK_ROW = 26;
    private static final double TOP = 80;
    private static final double SIDE_ROW = 24;
    private static final double SIDE_TALL = 36;
    private static final double SIDE_TITLE = 22;
    private static final double SIDE_GAP = 12;

    private static final double DONE_STUB = 112;
    private static final double DONE_BODY = 124;
    private static final double DONE_MIN = 180;
    private static final int DONE_TASKS = 4;
    private static final double DONE_ROW = 24;
    private static final Color LATE = Color.web("#f08a8d");
    private static final Color TODAY = Color.web("#e0b450");
    private static final Color OVERDUE = Color.web("#e5484d");
    private static final Color CRUMPLED = Color.web("#73363a");

    @Override
    public double[] size(CardData card) {
        Look.Task look = (Look.Task) card.look();
        if (look.done() || overdue(look)) {
            int shown = Math.min(DONE_TASKS, card.tasks().size());
            boolean more = card.tasks().size() > DONE_TASKS;
            return new double[]{DONE_WIDTH, Math.max(DONE_MIN, 96 + shown * DONE_ROW + (more ? DONE_ROW : 0) + 10)};
        }
        double tasks = 38 + card.tasks().size() * TASK_ROW + 34;
        double side = 0;
        for (Group group : side(card)) {
            side += SIDE_TITLE + group.lines().stream().mapToDouble(l -> l.detail() == null ? SIDE_ROW : SIDE_TALL).sum()
                    + SIDE_GAP;
        }
        return new double[]{WIDTH, Math.max(MIN_HEIGHT, TOP + Math.max(tasks, side) + 18)};
    }

    /** The torn stub of A3 has a shadow of its own. */
    @Override
    public double shadowLeft(CardData card) {
        Look.Task look = (Look.Task) card.look();
        return look.done() || overdue(look) ? DONE_BODY : 0;
    }

    /** The deadline passed and it was not done (D-110). */
    static boolean overdue(Look.Task look) {
        return !look.done() && look.due() != null && look.due().isBefore(LocalDate.now());
    }

    /** A block of the right column: its title and its lines. */
    private record Group(String title, List<Line> lines) {
    }

    /** One line of the right column, with the detail it opens, or -1. */
    private record Line(String icon, String text, String detail, int link, boolean faded) {
    }

    private static List<Group> side(CardData card) {
        List<Group> groups = new ArrayList<>();
        List<CardData.Detail> details = card.details();
        About about = card.about();
        List<Line> dates = new ArrayList<>();
        List<Line> properties = new ArrayList<>();
        List<Line> works = new ArrayList<>();
        List<Line> videos = new ArrayList<>();
        List<Line> related = new ArrayList<>();
        for (int i = 0; i < details.size(); i++) {
            CardData.Detail d = details.get(i);
            String section = d.section() == null ? "" : d.section();
            switch (section) {
                case "Datas" -> dates.add(new Line(Sheet.CLOCK,
                        d.label().equals("Data") ? d.value() : d.label() + " · " + d.value(), null, -1, d.ghost()));
                case "Bibliografia" -> works.add(new Line(Sheet.BOOK, d.label(), d.value(), d.link() == null ? -1 : i,
                        d.ghost()));
                case "Vídeos" -> videos.add(new Line(Sheet.VIDEO, d.label(), null, i, d.ghost()));
                case "Relacionados" -> related.add(new Line(Sheet.LINK, d.label(), null, i, d.ghost()));
                case "Propriedades" -> properties.add(new Line("tag".equals(d.icon()) ? Sheet.TAG : Sheet.DOCUMENT,
                        d.label(), d.value(), -1, false));
                default -> properties.add(new Line(null, d.label(), null, -1, false));
            }
        }
        add(groups, "Datas", dates);
        if (about != null) {
            add(groups, "Lembretes", about.reminders().stream().map(r -> new Line(Sheet.BELL, r, null, -1, false)).toList());
        }
        add(groups, "Propriedades", properties);
        add(groups, "Bibliografia", works);
        add(groups, "Vídeos", videos);
        if (about != null) {
            add(groups, "Depende de", about.prerequisites().stream().map(p -> new Line(Sheet.ARROW, p, null, -1, false))
                    .toList());
        }
        add(groups, "Relacionados", related);
        return groups;
    }

    private static void add(List<Group> groups, String title, List<Line> lines) {
        if (!lines.isEmpty()) {
            groups.add(new Group(title, lines));
        }
    }

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Task look = (Look.Task) card.look();
        if (look.done() || overdue(look)) {
            paintDone(pen, card, f, overdue(look));
        } else {
            paintOpen(pen, card, f);
        }
    }

    // A1

    private static void paintOpen(Pen pen, CardData card, Frame f) {
        Look.Task look = (Look.Task) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double r = Math.max(3, 14 * e);
        double n = NOTCH * e;
        double stubX = x + STUB * e;
        Color state = card.stateColor();

        g.setFill(Pen.CARD);
        TaskPainter.ticket(x, y, w, h, r, stubX, n).fill(g);
        g.setFill(Pen.alpha(state, 0.16));
        TaskPainter.stub(x, y, h, r, stubX, n).fill(g);
        g.setStroke(Pen.BORDER);
        g.setLineWidth(1);
        g.setLineDashes(Math.max(2, 4 * e), Math.max(2, 4 * e));
        g.strokeLine(stubX, y + n + 4 * e, stubX, y + h - n - 4 * e);
        g.setLineDashes((double[]) null);

        // The stub: the day, the month, the weekday and time, the countdown and the big circle.
        double cx = x + STUB * e / 2;
        About about = card.about();
        LocalDate due = look.due();
        if (due == null) {
            pen.centered("—", cx, y + 74 * e, 34 * e, true, Pen.TEXT_DIM);
        } else {
            pen.centered(String.format("%02d", due.getDayOfMonth()), cx, y + 68 * e, 40 * e, true, Pen.TEXT);
            pen.mono(TaskPainter.month(due), cx, y + 102 * e, STUB * e, 13 * e, state, TextAlignment.CENTER);
            if (about != null && about.time() != null) {
                pen.centered(about.time(), cx, y + 124 * e, 11 * e, false, Pen.TEXT_DIM);
            }
            long days = ChronoUnit.DAYS.between(LocalDate.now(), due);
            String countdown = TaskPainter.countdown(due, LocalDate.now());
            double chipW = pen.textWidth(countdown, 11 * e, false, 200 * e) + 27 * e;
            TaskPainter.chip(pen, countdown, cx - chipW / 2, y + 170 * e, e,
                    days < 0 ? LATE : days == 0 ? TODAY : state);
        }
        double big = 18 * e;
        double bigY = y + h - 54 * e;
        boolean hovered = f.control(Control.Kind.DONE, -1, cx - big - 4 * e, bigY - big - 4 * e, 2 * big + 8 * e,
                2 * big + 8 * e);
        if (hovered) {
            g.setFill(Pen.alpha(Pen.DONE, 0.25));
            g.fillOval(cx - big, bigY - big, 2 * big, 2 * big);
            pen.check(cx, bigY, big * 0.8, Pen.TEXT, Math.max(1.5, 2.2 * e));
        }
        g.setStroke(hovered ? Pen.DONE : Pen.TEXT_DIM);
        g.setLineWidth(Math.max(1.2, 2 * e));
        g.strokeOval(cx - big, bigY - big, 2 * big, 2 * big);

        // The header: the circle, the title, where it lives and its state, and the buttons.
        double left = x + BODY_LEFT * e;
        double right = x + w - 16 * e;
        double titleY = y + 26 * e;
        circle(pen, f, left + 8 * e, titleY, 8 * e, false, Pen.TEXT_DIM);
        double titleX = left + 26 * e;
        double titleRoom = right - 56 * e - titleX;
        pen.text(card.title(), titleX, titleY, titleRoom, 16 * e, true, Pen.TEXT);
        f.control(Control.Kind.TITLE, -1, titleX - 4 * e, titleY - 12 * e,
                Math.min(titleRoom, pen.textWidth(card.title(), 16 * e, true, titleRoom)) + 8 * e, 24 * e);
        Sheet.buttons(pen, f, right + 4 * e, titleY, Pen.TEXT_DIM);
        String where = where(about);
        if (where != null) {
            pen.text(where, titleX, titleY + 22 * e, titleRoom, 11.5 * e, false, Pen.TEXT_DIM);
        }

        // The subtasks.
        double top = y + TOP * e;
        double columnW = COLUMN * e;
        pen.text("Subtarefas", left, top + 6 * e, columnW, 11 * e, false, Pen.TEXT_FAINT);
        if (!card.tasks().isEmpty()) {
            pen.mono(card.tasksDone() + "/" + card.tasks().size(), left + columnW, top + 6 * e, 60 * e, 11 * e,
                    Pen.TEXT_DIM, TextAlignment.RIGHT);
            pen.bar(left, top + 20 * e, columnW, Math.max(2, 4 * e), (double) card.tasksDone() / card.tasks().size(),
                    Pen.DONE);
        }
        double row = top + 38 * e;
        for (int i = 0; i < card.tasks().size(); i++) {
            CardData.Task task = card.tasks().get(i);
            Sheet.task(pen, f, card.id(), i, task.text(), task.done(), left, row + TASK_ROW * e / 2, columnW, 12.5);
            row += TASK_ROW * e;
        }
        // Adding a subtask is done in the card's editor.
        double boxH = 26 * e;
        boolean overAdd = f.control(Control.Kind.OPEN, -1, left, row + 4 * e, columnW, boxH);
        g.setStroke(overAdd ? Pen.TEXT_DIM : Pen.BORDER);
        g.setLineWidth(1);
        g.setLineDashes(Math.max(2, 4 * e), Math.max(2, 3 * e));
        g.strokeRoundRect(left, row + 4 * e, columnW, boxH, 8 * e, 8 * e);
        g.setLineDashes((double[]) null);
        pen.text("+ Nova subtarefa", left + 12 * e, row + 4 * e + boxH / 2, columnW - 24 * e, 11.5 * e, false,
                overAdd ? Pen.TEXT : Pen.TEXT_FAINT);

        // The right column.
        double sideX = x + SIDE_LEFT * e;
        double sideW = right - sideX;
        double sy = top;
        List<CardData.Detail> details = card.details();
        for (Group group : side(card)) {
            if (sy + SIDE_TITLE * e > y + h - 10 * e) {
                break;
            }
            pen.text(group.title(), sideX, sy + 6 * e, sideW, 11 * e, false, Pen.TEXT_FAINT);
            sy += SIDE_TITLE * e;
            for (Line line : group.lines()) {
                double lh = (line.detail() == null ? SIDE_ROW : SIDE_TALL) * e;
                if (sy + lh > y + h - 8 * e) {
                    pen.text("…", sideX, sy + 8 * e, sideW, 12 * e, false, Pen.TEXT_FAINT);
                    return;
                }
                double cy = sy + (line.detail() == null ? lh / 2 : 11 * e);
                if (line.link() >= 0 && line.link() < details.size()
                        && f.control(Control.Kind.LINK, line.link(), sideX - 4 * e, sy, sideW + 8 * e, lh)) {
                    g.setFill(Color.web("#ffffff", 0.05));
                    g.fillRoundRect(sideX - 4 * e, sy + 1 * e, sideW + 8 * e, lh - 2 * e, 6 * e, 6 * e);
                }
                double textX = sideX;
                if (line.icon() != null) {
                    Sheet.icon(g, line.icon(), sideX, cy - 6.5 * e, 13 * e, Pen.TEXT_DIM);
                    textX += 20 * e;
                }
                pen.text(line.text(), textX, cy, right - textX, 12 * e, false, line.faded() ? Pen.TEXT_FAINT : Pen.TEXT);
                if (line.detail() != null) {
                    pen.text(line.detail(), textX, cy + 15 * e, right - textX, 10.5 * e, false, Pen.TEXT_FAINT);
                }
                sy += lh;
            }
            sy += SIDE_GAP * e;
        }

        g.setStroke(Pen.SELECTION);
        g.setLineWidth(2);
        TaskPainter.ticket(x, y, w, h, r, stubX, n).stroke(g);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, r);
        }
    }

    private static String where(About about) {
        if (about == null) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        if (about.context() != null && !about.context().isBlank()) {
            parts.add(about.context());
        }
        if (about.state() != null) {
            parts.add(about.state().toLowerCase(java.util.Locale.ROOT));
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }

    /** The small circle before the title: a click marks the activity done, or no longer. */
    private static void circle(Pen pen, Frame f, double cx, double cy, double radius, boolean done, Color ring) {
        GraphicsContext g = pen.g();
        double e = f.e();
        double target = Math.max(16, 2 * radius + 6 * e);
        boolean hovered = f.control(Control.Kind.DONE, -1, cx - target / 2, cy - target / 2, target, target);
        if (done) {
            g.setFill(Pen.DONE);
            g.fillOval(cx - radius, cy - radius, 2 * radius, 2 * radius);
            pen.check(cx, cy, radius * 0.9, Pen.TEXT, Math.max(1, 1.6 * e));
        } else {
            g.setStroke(hovered ? Pen.DONE : ring);
            g.setLineWidth(Math.max(1, 1.4 * e));
            g.strokeOval(cx - radius, cy - radius, 2 * radius, 2 * radius);
        }
    }

    // A3

    /**
     * A3 once done, green and stamped ENTREGUE; the same loose stub when the deadline passed (D-110),
     * red, crumpled and stamped VENCIDA, with the circle red and empty and the bar red.
     */
    private static void paintDone(Pen pen, CardData card, Frame f, boolean late) {
        Look.Task look = (Look.Task) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double r = Math.max(3, 14 * e);
        double n = NOTCH * e;
        Color green = late ? OVERDUE : Pen.DONE;

        // The stub, torn off and a little tilted, stamped ENTREGUE (or crumpled and stamped VENCIDA).
        double stubW = DONE_STUB * e;
        double stubH = Math.min(h - 16 * e, 200 * e);
        double sx = x;
        double sy = y + (h - stubH) / 2;
        g.save();
        g.translate(sx + stubW / 2, sy + stubH / 2);
        g.rotate(-4);
        g.translate(-stubW / 2, -stubH / 2);
        if (late) {
            crumpled(g, stubW, stubH, e, card.id());
        } else {
            g.setFill(Color.web("#000000", 0.25));
            TaskPainter.stub(2 * e, 4 * e, stubH, r, stubW + 2 * e, n).fill(g);
            g.setFill(Pen.CARD);
            TaskPainter.stub(0, 0, stubH, r, stubW, n).fill(g);
            g.setFill(Pen.alpha(green, 0.2));
            TaskPainter.stub(0, 0, stubH, r, stubW, n).fill(g);
            g.setStroke(Pen.alpha(green, 0.6));
            g.setLineWidth(1);
            g.setLineDashes(Math.max(2, 4 * e), Math.max(2, 4 * e));
            g.strokeLine(stubW, n + 4 * e, stubW, stubH - n - 4 * e);
            g.setLineDashes((double[]) null);
        }
        double cx = stubW / 2;
        LocalDate due = look.due();
        if (due != null) {
            pen.centered(String.format("%02d", due.getDayOfMonth()), cx, 38 * e, 34 * e, true, Pen.TEXT);
            pen.mono(TaskPainter.month(due), cx, 66 * e, stubW, 12 * e, green, TextAlignment.CENTER);
        } else {
            pen.check(cx, 44 * e, 26 * e, green, Math.max(1.5, 3 * e));
        }
        g.save();
        g.translate(cx, stubH / 2 + 30 * e);
        g.rotate(late ? -8 : -14);
        double stampW = 88 * e;
        double stampH = 26 * e;
        g.setStroke(green);
        g.setLineWidth(Math.max(1.2, 2 * e));
        g.strokeRoundRect(-stampW / 2, -stampH / 2, stampW, stampH, 6 * e, 6 * e);
        pen.centered(late ? "VENCIDA" : "ENTREGUE", 0, 0, 12.5 * e, true, green);
        g.restore();
        if (due != null) {
            String day = String.format("%02d/%02d", due.getDayOfMonth(), due.getMonthValue());
            About about = card.about();
            if (late) {
                if (about != null && about.time() != null) {
                    day += " · " + about.time();
                }
                pen.mono(day, cx, stubH - 22 * e, stubW, 10.5 * e, Pen.alpha(Pen.TEXT, 0.55), TextAlignment.CENTER);
            } else {
                pen.centered(day, cx, stubH - 22 * e, 11 * e, false, Pen.TEXT_DIM);
            }
        }
        g.restore();

        // The ticket without its stub.
        double bx = x + DONE_BODY * e;
        Pen.Outline body = body(bx, y, x + w, h, r, n);
        g.setFill(Pen.CARD);
        body.fill(g);
        double left = bx + 22 * e;
        double right = x + w - 16 * e;
        double titleY = y + 26 * e;
        circle(pen, f, left + 8 * e, titleY, 9 * e, !late, green);
        double titleX = left + 26 * e;
        double titleRoom = right - 56 * e - titleX;
        pen.text(card.title(), titleX, titleY, titleRoom, 16 * e, true, Pen.TEXT);
        f.control(Control.Kind.TITLE, -1, titleX - 4 * e, titleY - 12 * e,
                Math.min(titleRoom, pen.textWidth(card.title(), 16 * e, true, titleRoom)) + 8 * e, 24 * e);
        Sheet.buttons(pen, f, right + 4 * e, titleY, Pen.TEXT_DIM);
        String where = late ? lateFor(due, LocalDate.now()) : where(card.about());
        if (where != null) {
            pen.text(where, titleX, titleY + 20 * e, titleRoom, 11.5 * e, false, late ? green : Pen.TEXT_DIM);
        }
        double row = y + 70 * e;
        if (!card.tasks().isEmpty()) {
            double barW = right - left - 50 * e;
            pen.bar(left, row - 2 * e, barW, Math.max(2, 4 * e), (double) card.tasksDone() / card.tasks().size(), green);
            pen.mono(card.tasksDone() + "/" + card.tasks().size(), right, row, 50 * e, 11 * e, Pen.TEXT_DIM,
                    TextAlignment.RIGHT);
            row += 26 * e;
            int shown = Math.min(DONE_TASKS, card.tasks().size());
            for (int i = 0; i < shown; i++) {
                CardData.Task task = card.tasks().get(i);
                Sheet.task(pen, f, card.id(), i, task.text(), task.done(), left, row, right - left, 12.5);
                row += DONE_ROW * e;
            }
            if (card.tasks().size() > shown) {
                pen.text("+ " + (card.tasks().size() - shown), left, row, right - left, 11.5 * e, false, Pen.TEXT_FAINT);
            }
        }

        g.setStroke(Pen.SELECTION);
        g.setLineWidth(2);
        body.stroke(g);
        if (card.inError()) {
            pen.errorMarks(bx, y, x + w - bx, h, r);
        }
    }

    /** What shows under the title of an activity past its deadline. */
    static String lateFor(LocalDate due, LocalDate today) {
        long days = ChronoUnit.DAYS.between(due, today);
        return days == 1 ? "venceu ontem" : "venceu há " + days + " dias";
    }

    /**
     * The stub of an activity past its deadline, crumpled: an irregular outline and small facets in
     * reds very close to each other, the same for the same card at every paint.
     */
    private static void crumpled(GraphicsContext g, double w, double h, double e, String id) {
        java.util.Random random = new java.util.Random(id == null ? 0 : id.hashCode());
        double step = 9 * e;
        double jag = 3 * e;
        Pen.Outline edge = new Pen.Outline();
        for (double t = 0; t < w; t += step) {
            edge.add(t, (random.nextDouble() - 0.5) * jag);
        }
        for (double t = 0; t < h; t += step) {
            edge.add(w + (random.nextDouble() - 0.5) * jag, t);
        }
        for (double t = w; t > 0; t -= step) {
            edge.add(t, h + (random.nextDouble() - 0.5) * jag);
        }
        for (double t = h; t > 0; t -= step) {
            edge.add((random.nextDouble() - 0.5) * jag, t);
        }
        g.setFill(Color.web("#000000", 0.3));
        g.save();
        g.translate(2 * e, 4 * e);
        edge.fill(g);
        g.restore();
        g.save();
        edge.clip(g);
        g.setFill(CRUMPLED);
        g.fillRect(-jag, -jag, w + 2 * jag, h + 2 * jag);
        int cols = Math.max(2, (int) Math.round(w / (16 * e)));
        int rows = Math.max(2, (int) Math.round(h / (16 * e)));
        double cw = (w + 2 * jag) / cols;
        double ch = (h + 2 * jag) / rows;
        double[][] px = new double[rows + 1][cols + 1];
        double[][] py = new double[rows + 1][cols + 1];
        for (int i = 0; i <= rows; i++) {
            for (int j = 0; j <= cols; j++) {
                boolean inner = i > 0 && i < rows && j > 0 && j < cols;
                px[i][j] = -jag + j * cw + (inner ? (random.nextDouble() - 0.5) * cw * 0.7 : 0);
                py[i][j] = -jag + i * ch + (inner ? (random.nextDouble() - 0.5) * ch * 0.7 : 0);
            }
        }
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                facet(g, random, px[i][j], py[i][j], px[i][j + 1], py[i][j + 1], px[i + 1][j], py[i + 1][j]);
                facet(g, random, px[i][j + 1], py[i][j + 1], px[i + 1][j + 1], py[i + 1][j + 1], px[i + 1][j],
                        py[i + 1][j]);
            }
        }
        g.restore();
        g.setStroke(Pen.alpha(OVERDUE, 0.55));
        g.setLineWidth(1);
        edge.stroke(g);
    }

    private static void facet(GraphicsContext g, java.util.Random random, double x0, double y0, double x1, double y1,
                              double x2, double y2) {
        double shade = (random.nextDouble() - 0.5) * 0.14;
        g.setFill(shade >= 0 ? CRUMPLED.interpolate(Color.web("#a0494d"), shade * 4)
                : CRUMPLED.interpolate(Color.web("#4a2023"), -shade * 4));
        g.fillPolygon(new double[]{x0, x1, x2}, new double[]{y0, y1, y2}, 3);
    }

    /** The ticket right of the perforation: half notches where the stub was torn off. */
    /** The ticket without its stub, from the torn edge at bx; the closed Atividade done uses it too. */
    static Pen.Outline body(double bx, double y, double right, double h, double r, double n) {
        Pen.Outline o = new Pen.Outline();
        o.arc(bx, y, n, 0.5 * Math.PI, 0, 4);
        o.arc(right - r, y + r, r, 1.5 * Math.PI, 2 * Math.PI, 5);
        o.arc(right - r, y + h - r, r, 0, 0.5 * Math.PI, 5);
        o.arc(bx, y + h, n, 0, -0.5 * Math.PI, 4);
        return o;
    }
}
