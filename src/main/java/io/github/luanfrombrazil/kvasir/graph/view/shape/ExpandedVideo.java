package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The Vídeo expanded, V2 of D-106: narrow, the whole thumbnail on top with the play button that
 * opens the video in the browser, the title, the channel, the day and the length, and below the
 * card's properties as a note shows them: type, state, date, tasks, bibliography, related.
 */
final class ExpandedVideo implements ExpandedForm {

    static final double WIDTH = 360;
    static final double THUMBNAIL = WIDTH * 9 / 16;
    private static final double TITLE_SIZE = 14.5;
    private static final double TITLE_LINE = 18;
    private static final double MARGIN = 14;
    private static final double BUTTONS = 56;
    private static final Pen LAYOUT = new Pen();
    private static final Color EMPTY = Color.web("#1e1f22");
    private static final Color SHADE = Color.web("#000000", 0.12);

    @Override
    public double[] size(CardData card) {
        return new double[]{WIDTH, top(card) + Sheet.height(rows(card)) + 14};
    }

    /** Where the rows start: under the thumbnail, the title, the line of the channel and the divider. */
    private static double top(CardData card) {
        return THUMBNAIL + 14 + title(card).size() * TITLE_LINE + 20 + 14;
    }

    private static List<String> title(CardData card) {
        Look.Video look = (Look.Video) card.look();
        String title = look.title() == null ? card.title() : look.title();
        return LAYOUT.lines(title, (WIDTH - 2 * MARGIN - BUTTONS) * 0.93, TITLE_SIZE, false, 2);
    }

    private static List<Sheet.Row> rows(CardData card) {
        return Sheet.rows(card, true, Set.of("Vídeos"));
    }

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Video look = (Look.Video) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = Math.max(3, 16 * e);
        double thumb = THUMBNAIL * e;

        g.setFill(Pen.CARD);
        g.fillRoundRect(x, y, w, h, corner, corner);
        Image picture = look.ready();
        if (picture == null) {
            g.setFill(EMPTY);
        } else {
            double scale = Math.max(w / picture.getWidth(), thumb / picture.getHeight());
            double pw = picture.getWidth() * scale;
            double ph = picture.getHeight() * scale;
            g.setFill(new ImagePattern(picture, x + (w - pw) / 2, y + (thumb - ph) / 2, pw, ph, false));
        }
        VideoPainter.topRounded(x, y, w, thumb, corner / 2).fill(g);
        if (picture != null) {
            g.setFill(SHADE);
            VideoPainter.topRounded(x, y, w, thumb, corner / 2).fill(g);
        }
        if (look.link() != null) {
            // The play button opens the video in the browser, not in the card.
            VideoPainter.play(pen, f, look, x + w / 2, y + thumb / 2, 26 * e);
        } else {
            VideoPainter.triangle(g, x + w / 2, y + thumb / 2, 14 * e, Pen.TEXT_DIM);
        }
        if (look.duration() != null) {
            VideoPainter.duration(pen, look.duration(), x + w - 9 * e, y + thumb - 14 * e, e);
        }
        VideoPainter.check(pen, f, look.done(), x + w - 20 * e, y + 22 * e, 10 * e);
        g.setFill(card.stateColor());
        pen.topBand(x, y, w, Math.max(2, 4 * e), corner / 2);

        double margin = MARGIN * e;
        List<String> title = title(card);
        double line = TITLE_LINE * e;
        double titleTop = y + thumb + 14 * e;
        Color ink = look.done() ? Pen.TEXT_DIM : Pen.TEXT;
        for (int i = 0; i < title.size(); i++) {
            pen.text(title.get(i), x + margin, titleTop + (i + 0.5) * line, w - 2 * margin - BUTTONS * e,
                    TITLE_SIZE * e, true, ink);
        }
        f.control(Control.Kind.TITLE, -1, x + margin - 4 * e, titleTop, w - 2 * margin - BUTTONS * e, title.size() * line);
        Sheet.buttons(pen, f, x + w - margin + 4 * e, titleTop + line / 2, Pen.TEXT_DIM);
        List<String> about = new ArrayList<>();
        if (look.channel() != null) {
            about.add(look.channel());
        }
        if (look.published() != null) {
            about.add(look.published());
        }
        if (look.duration() != null) {
            about.add(look.duration());
        }
        double aboutY = titleTop + title.size() * line + 9 * e;
        if (!about.isEmpty()) {
            pen.text(String.join(" · ", about), x + margin, aboutY, w - 2 * margin, 11 * e, false, Pen.TEXT_DIM);
        }
        double divider = aboutY + 11 * e;
        g.setStroke(Pen.BORDER);
        g.setLineWidth(1);
        g.strokeLine(x, divider, x + w, divider);

        Sheet.paintRows(pen, f, card, rows(card), x, y + top(card) * e, x + w - margin);

        // The blue border of an open card.
        g.setStroke(Pen.SELECTION);
        g.setLineWidth(2);
        g.strokeRoundRect(x, y, w, h, corner, corner);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }
    }
}
