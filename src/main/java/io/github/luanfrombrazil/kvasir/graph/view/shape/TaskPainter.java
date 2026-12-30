package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/** Atividade: a ticket, with a stub showing the deadline, a perforation, the tasks and a countdown. */
final class TaskPainter implements ShapePainter {

    private static final double STUB = 58;
    private static final double NOTCH = 6;
    private static final int MAX_TASKS = 2;
    private static final Locale PORTUGUESE = Locale.of("pt", "BR");

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Task look = (Look.Task) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double r = f.px(10, 3);
        double n = f.px(NOTCH, 2);
        double stubX = x + STUB * e;
        // Done, the stub is torn off and a little tilted, as on the open ticket (A3).
        // Late (D-110), the stub is torn off too, red and crumpled.
        boolean late = ExpandedActivity.overdue(look);
        boolean torn = look.done() || late;
        double bodyX = torn ? stubX + TORN * e : stubX;

        if (torn) {
            Pen.Outline body = ExpandedActivity.body(bodyX, y, x + w, h, r, n);
            g.setFill(Palette.PANEL);
            body.fill(g);
            if (pen.prepareOutline(f)) {
                body.stroke(g);
            }
            tornStub(pen, look, card.id(), late, x, y, h, r, n, e, f.level() != ZoomLevel.FAR);
        } else {
            g.setFill(Palette.PANEL);
            ticket(x, y, w, h, r, stubX, n).fill(g);
            g.setFill(Palette.alpha(card.stateColor(), 0.16));
            stub(x, y, h, r, stubX, n).fill(g);
            if (pen.prepareOutline(f)) {
                ticket(x, y, w, h, r, stubX, n).stroke(g);
            }
        }
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, r);
        }
        if (f.level() == ZoomLevel.FAR) {
            return;
        }

        double stubCenter = x + STUB * e / 2;
        if (!torn) {
            // The perforation.
            g.setStroke(Palette.BORDER);
            g.setLineWidth(1);
            g.setLineDashes(Math.max(2, 3 * e), Math.max(2, 3 * e));
            g.strokeLine(stubX, y + n + 3 * e, stubX, y + h - n - 3 * e);
            g.setLineDashes((double[]) null);
        }
        if (torn) {
            // Drawn with the torn stub.
        } else if (look.due() == null) {
            pen.centered("—", stubCenter, y + h / 2, 20 * e, true, Palette.TEXT_2);
        } else {
            pen.centered(String.format("%02d", look.due().getDayOfMonth()), stubCenter, y + h / 2 - 6 * e, 21 * e, true,
                    Palette.TEXT);
            pen.mono(month(look.due()), stubCenter, y + h / 2 + 13 * e, STUB * e, 10 * e, card.stateColor(),
                    TextAlignment.CENTER);
        }

        double left = bodyX + 12 * e;
        // The ˅ at the top right opens the ticket in place, as on the other cards.
        double expandX = x + w - 18 * e;
        double right = expandX - ContainerPainter.drawExpand(pen, f, expandX,
                f.level() == ZoomLevel.MEDIUM ? y + h / 2 : y + 20 * e) / 2 - 4 * e;
        if (f.level() == ZoomLevel.MEDIUM) {
            title(pen, card, look, left, y + h / 2, right - left, 17 * e, e);
            // Where the title is, so renaming types over it, right of the stub.
            f.control(Control.Kind.TITLE, -1, left - 4 * e, y + h / 2 - 14 * e, right - left + 8 * e, 28 * e);
            return;
        }

        // The circle to mark it done, then the title.
        double circleY = y + 20 * e;
        double radius = 6 * e;
        double circleX = left + radius;
        // A click on the circle marks the activity done, or no longer, as on the open ticket.
        double target = Math.max(16, 2 * radius + 6 * e);
        boolean hovered = f.control(Control.Kind.DONE, -1, circleX - target / 2, circleY - target / 2, target, target);
        if (look.done()) {
            g.setFill(Palette.DONE);
            g.fillOval(circleX - radius, circleY - radius, 2 * radius, 2 * radius);
            pen.check(circleX, circleY, 7 * e, Palette.TEXT, Math.max(1, 1.4 * e));
        } else {
            g.setStroke(hovered ? Palette.DONE : late ? Palette.BLOCKED : Palette.TEXT_2);
            g.setLineWidth(Math.max(1, 1.2 * e));
            g.strokeOval(circleX - radius, circleY - radius, 2 * radius, 2 * radius);
        }
        double titleX = left + 2 * radius + 7 * e;
        title(pen, card, look, titleX, circleY, right - titleX, 13 * e, e);
        f.control(Control.Kind.TITLE, -1, titleX - 4 * e, circleY - 12 * e, right - titleX + 8 * e, 24 * e);

        List<CardData.Task> tasks = card.tasks();
        for (int i = 0; i < Math.min(MAX_TASKS, tasks.size()); i++) {
            drawTask(pen, f, tasks.get(i), i, left + 3 * e, y + (42 + i * 19) * e, right - left - 3 * e);
        }
        // The countdown, as in the screens; no task count on the ticket.
        // Done, the stamp on the torn stub says it.
        if (!look.done() && look.due() != null) {
            long days = ChronoUnit.DAYS.between(io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.today(), look.due());
            chip(pen, countdown(look.due(), io.github.luanfrombrazil.kvasir.calendar.CalendarSettings.today()), left, y + h - 16 * e, e,
                    days < 0 ? Palette.LATE : days == 0 ? Palette.TODAY : card.stateColor());
        }
    }

    /** The gap the torn stub leaves before the ticket. */
    private static final double TORN = 6;

    /**
     * The stub of a done Atividade, torn off and tilted, green, with the day and month of the
     * deadline (or a check with none) and stamped ENTREGUE, as the open ticket shows it.
     */
    private static void tornStub(Pen pen, Look.Task look, String id, boolean late, double x, double y, double h,
                                 double r, double n, double e, boolean details) {
        Color tint = late ? Palette.BLOCKED : Palette.DONE;
        GraphicsContext g = pen.g();
        double stubW = STUB * e;
        double stubH = h - 6 * e;
        g.save();
        g.translate(x + stubW / 2, y + h / 2);
        g.rotate(-4);
        g.translate(-stubW / 2, -stubH / 2);
        if (late) {
            ExpandedActivity.crumpled(g, stubW, stubH, r, n, e, id);
        } else {
            g.setFill(Palette.STUB_SHADOW);
            stub(1.5 * e, 3 * e, stubH, r, stubW + 1.5 * e, n).fill(g);
            g.setFill(Palette.PANEL);
            stub(0, 0, stubH, r, stubW, n).fill(g);
            g.setFill(Palette.alpha(Palette.DONE, 0.2));
            stub(0, 0, stubH, r, stubW, n).fill(g);
        }
        if (details && !late) {
            g.setStroke(Palette.alpha(Palette.DONE, 0.6));
            g.setLineWidth(1);
            g.setLineDashes(Math.max(2, 3 * e), Math.max(2, 3 * e));
            g.strokeLine(stubW, n + 3 * e, stubW, stubH - n - 3 * e);
            g.setLineDashes((double[]) null);
        }
        if (details) {
            double cx = stubW / 2;
            double middle = stubH / 2;
            if (look.due() != null) {
                pen.centered(String.format("%02d", look.due().getDayOfMonth()), cx, middle - 14 * e, 20 * e, true, Palette.TEXT);
                pen.mono(month(look.due()), cx, middle + 3 * e, stubW, 9 * e, tint, TextAlignment.CENTER);
            } else {
                pen.check(cx, middle - 8 * e, 18 * e, tint, Math.max(1.5, 2.5 * e));
            }
            g.save();
            g.translate(cx, middle + 21 * e);
            g.rotate(late ? -8 : -14);
            double stampW = 50 * e;
            double stampH = 15 * e;
            g.setStroke(tint);
            g.setLineWidth(Math.max(1, 1.3 * e));
            g.strokeRoundRect(-stampW / 2, -stampH / 2, stampW, stampH, 4 * e, 4 * e);
            pen.centered(late ? "VENCIDA" : "ENTREGUE", 0, 0, 7.5 * e, true, tint);
            g.restore();
        }
        g.restore();
    }

    private static void title(Pen pen, CardData card, Look.Task look, double x, double y, double width, double size,
                              double e) {
        pen.text(card.title(), x, y, width, size, true, look.done() ? Palette.TEXT_2 : Palette.TEXT);
        if (look.done()) {
            double length = Math.min(width, pen.textWidth(card.title(), size, true, width));
            pen.g().setStroke(Palette.TEXT_2);
            pen.g().setLineWidth(Math.max(0.8, e));
            pen.g().strokeLine(x, y, x + length, y);
        }
    }

    private static void drawTask(Pen pen, Frame f, CardData.Task task, int index, double x, double y, double width) {
        double e = f.e();
        double side = 8 * e;
        double target = Math.max(14, side + 8 * e);
        boolean hovered = f.control(Control.Kind.TASK, index, x + side / 2 - target / 2, y - target / 2, target, target);
        GraphicsContext g = pen.g();
        g.setStroke(hovered ? Palette.TEXT : Palette.TEXT_2);
        g.setLineWidth(1);
        g.strokeRect(x, y - side / 2, side, side);
        if (task.done()) {
            g.setFill(Palette.DONE);
            g.fillRect(x + 2 * e, y - side / 2 + 2 * e, side - 4 * e, side - 4 * e);
        }
        double size = 11 * e;
        double textX = x + 14 * e;
        double room = width - 14 * e;
        pen.text(task.text(), textX, y, room, size, false, Palette.TEXT_2);
        if (task.done()) {
            g.setStroke(Palette.TEXT_2);
            g.setLineWidth(Math.max(0.8, e));
            g.strokeLine(textX, y, textX + Math.min(room, pen.textWidth(task.text(), size, false, room)), y);
        }
    }

    private static final String CLOCK = "M12 22C17.52 22 22 17.52 22 12C22 6.48 17.52 2 12 2C6.48 2 2 6.48 2 12C2 17.52 6.48 22 12 22Z M12 6V12L16 14";

    /** The deadline chip of the screens: a clock and the countdown in the given color, on the raised gray. */
    static void chip(Pen pen, String phrase, double x, double centerY, double e, Color color) {
        double size = 11 * e;
        double icon = 11 * e;
        double width = pen.textWidth(phrase, size, false, 200 * e) + icon + 16 * e;
        double height = 17 * e;
        GraphicsContext g = pen.g();
        g.setFill(Palette.RAISED);
        g.fillRoundRect(x, centerY - height / 2, width, height, 8 * e, 8 * e);
        g.save();
        g.translate(x + 6 * e, centerY - icon / 2);
        g.scale(icon / 24, icon / 24);
        g.setStroke(color);
        g.setLineWidth(2);
        g.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        g.beginPath();
        g.appendSVGPath(CLOCK);
        g.stroke();
        g.restore();
        pen.text(phrase, x + 10 * e + icon, centerY, width, size, false, color);
    }

    /** "hoje", "amanhã", "em 4 dias", "ontem", "há 3 dias". */
    static String countdown(LocalDate due, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, due);
        if (days == 0) {
            return "hoje";
        }
        if (days == 1) {
            return "amanhã";
        }
        if (days == -1) {
            return "ontem";
        }
        return days > 0 ? "em " + days + " dias" : "há " + -days + " dias";
    }

    static String month(LocalDate day) {
        String name = day.getMonth().getDisplayName(TextStyle.SHORT, PORTUGUESE).replace(".", "");
        return name.toUpperCase(PORTUGUESE);
    }

    /** The whole ticket: rounded corners and a half-circle notch at each end of the perforation. */
    static Pen.Outline ticket(double x, double y, double w, double h, double r, double stubX, double n) {
        Pen.Outline o = new Pen.Outline();
        o.arc(x + r, y + r, r, Math.PI, 1.5 * Math.PI, 5);
        o.arc(stubX, y, n, Math.PI, 0, 8);
        o.arc(x + w - r, y + r, r, 1.5 * Math.PI, 2 * Math.PI, 5);
        o.arc(x + w - r, y + h - r, r, 0, 0.5 * Math.PI, 5);
        o.arc(stubX, y + h, n, 0, -Math.PI, 8);
        o.arc(x + r, y + h - r, r, 0.5 * Math.PI, Math.PI, 5);
        return o;
    }

    /** The part left of the perforation. */
    static Pen.Outline stub(double x, double y, double h, double r, double stubX, double n) {
        Pen.Outline o = new Pen.Outline();
        o.arc(x + r, y + r, r, Math.PI, 1.5 * Math.PI, 5);
        o.arc(stubX, y, n, Math.PI, 0.5 * Math.PI, 4);
        o.arc(stubX, y + h, n, -0.5 * Math.PI, -Math.PI, 4);
        o.arc(x + r, y + h - r, r, 0.5 * Math.PI, Math.PI, 5);
        return o;
    }
}
