package io.github.luanfrombrazil.kvasir.focus;

import io.github.luanfrombrazil.kvasir.focus.FocusSettings.Block;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

import java.util.List;

/** The analog clock of the session: focus and breaks around it, each hour a ring further in. */
final class FocusClock extends Canvas {

    static final Color FOCUS = Palette.ACCENT;
    static final Color BREAK = Palette.BREAK;
    /** The clock is drawn on a 200 by 200 grid, scaled to its size on screen. */
    private static final double SIZE = 200;
    /** Its size on screen, in the scale of the app's other menus. */
    static final double SHOWN = 136;
    private static final double SCALE = SHOWN / SIZE;
    private static final double CENTER = SIZE / 2;
    private static final double EDGE = 92;
    private static final int TURN = 60;

    FocusClock() {
        super(SHOWN, SHOWN);
    }

    /** @param elapsed the minutes passed, or a negative number while the session is being built */
    void draw(List<Block> blocks, double elapsed) {
        GraphicsContext g = getGraphicsContext2D();
        g.clearRect(0, 0, SHOWN, SHOWN);
        g.save();
        g.scale(SCALE, SCALE);
        g.setFill(Palette.APP);
        g.fillOval(1, 1, SIZE - 2, SIZE - 2);
        g.setStroke(Palette.BORDER);
        g.setLineWidth(1);
        g.strokeOval(1, 1, SIZE - 2, SIZE - 2);
        int total = blocks.stream().mapToInt(Block::minutes).sum();
        int turns = Math.max(1, (total + TURN - 1) / TURN);
        double width = turns == 1 ? 9 : 6;
        double pitch = width + 2;
        double from = 0;
        for (Block block : blocks) {
            double end = from + block.minutes();
            // Cut where a turn ends and where the hand is.
            for (double at = from; at < end; ) {
                int turn = (int) (at / TURN);
                double to = Math.min(end, (turn + 1) * TURN);
                boolean ahead = elapsed >= 0 && at >= elapsed;
                if (elapsed > at && elapsed < to) {
                    to = elapsed;
                }
                g.setLineCap(StrokeLineCap.BUTT);
                g.setLineWidth(width);
                arc(g, at, to, EDGE - width / 2 - turn * pitch, block.focus() ? FOCUS : BREAK, ahead, to == end);
                at = to;
            }
            from = end;
        }
        double inner = EDGE - (turns - 1) * pitch - 2;
        ticks(g, turns == 1 ? inner : inner - width);
        hand(g, Math.max(0, elapsed), inner);
        g.restore();
    }

    private static void arc(GraphicsContext g, double from, double to, double radius, Color color, boolean ahead, boolean gap) {
        double start = 90 - from * 360 / TURN;
        double extent = -(to - from) * 360 / TURN + (gap ? 1 : 0);
        g.setStroke(ahead ? color.deriveColor(0, 1, 1, 0.4) : color);
        g.strokeArc(CENTER - radius, CENTER - radius, 2 * radius, 2 * radius, start, Math.min(extent, -0.1), ArcType.OPEN);
    }

    private static void ticks(GraphicsContext g, double radius) {
        for (int minute = 0; minute < TURN; minute++) {
            boolean big = minute % 5 == 0;
            double angle = Math.toRadians(minute * 6);
            double out = radius - 4;
            double in = radius - (big ? 14 : 9);
            g.setStroke(big ? Palette.TEXT : Palette.TEXT_3);
            g.setLineWidth(big ? 1.5 : 1);
            g.strokeLine(CENTER + Math.sin(angle) * out, CENTER - Math.cos(angle) * out,
                    CENTER + Math.sin(angle) * in, CENTER - Math.cos(angle) * in);
        }
        g.setFill(Palette.TEXT_3);
        // The numbers keep their size on screen, whatever the clock's.
        g.setFont(Font.font("JetBrains Mono", 9 / SCALE));
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        double at = radius - 32;
        g.fillText("60", CENTER, CENTER - at);
        g.fillText("15", CENTER + at, CENTER);
        g.fillText("30", CENTER, CENTER + at);
        g.fillText("45", CENTER - at, CENTER);
    }

    private static void hand(GraphicsContext g, double minutes, double radius) {
        double angle = Math.toRadians(minutes * 6);
        double length = radius - 20;
        g.setStroke(Palette.KNOB);
        g.setLineWidth(2);
        g.setLineCap(StrokeLineCap.ROUND);
        g.strokeLine(CENTER, CENTER, CENTER + Math.sin(angle) * length, CENTER - Math.cos(angle) * length);
        g.setFill(Palette.KNOB);
        g.fillOval(CENTER - 4, CENTER - 4, 8, 8);
    }
}
