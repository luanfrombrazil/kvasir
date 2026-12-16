package io.github.luanfrombrazil.secondbrain.graph.view.shape;

import io.github.luanfrombrazil.secondbrain.graph.view.GraphRenderer.Control;
import io.github.luanfrombrazil.secondbrain.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.secondbrain.graph.view.data.CardData;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

import java.util.List;

/**
 * Projeto, a repository on GitHub (D-109), as a terminal: darker than the other cards, the state
 * on top, the owner and the name, the last commit as a prompt line with its id, branch and age in
 * mono, the stars, issues and pull requests, and the bar of the languages along the bottom.
 */
final class ProjectPainter implements ShapePainter {

    static final double HEIGHT = 132;
    static final Color TERMINAL = Color.web("#1b1c1f");
    static final Color PROMPT = Color.web("#5fb878");
    static final double LANGUAGES = 4;

    static final String BRANCH = "M6 3V15 M18 9A3 3 0 1 0 18 3A3 3 0 0 0 18 9Z M6 21A3 3 0 1 0 6 15A3 3 0 0 0 6 21Z M18 9A9 9 0 0 1 9 18";
    static final String STAR = "M12 2L15.09 8.26L22 9.27L17 14.14L18.18 21.02L12 17.77L5.82 21.02L7 14.14L2 9.27L8.91 8.26L12 2Z";
    static final String ISSUE = "M12 22A10 10 0 1 0 12 2A10 10 0 0 0 12 22Z M12 13A1 1 0 1 0 12 11A1 1 0 0 0 12 13Z";
    static final String PULL = "M18 21A3 3 0 1 0 18 15A3 3 0 0 0 18 21Z M6 9A3 3 0 1 0 6 3A3 3 0 0 0 6 9Z M13 6H16A2 2 0 0 1 18 8V15 M6 9V21";
    static final String OUTSIDE = "M15 3H21V9 M10 14L21 3 M18 13V19A2 2 0 0 1 16 21H5A2 2 0 0 1 3 19V8A2 2 0 0 1 5 6H11";

    @Override
    public double height(CardData card) {
        return HEIGHT;
    }

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.Project look = (Look.Project) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double x = f.x();
        double y = f.y();
        double w = f.w();
        double h = f.h();
        double corner = f.px(16, 3);
        double r = corner / 2;
        double margin = 12 * e;
        double room = w - 2 * margin;

        g.setFill(TERMINAL);
        g.fillRoundRect(x, y, w, h, corner, corner);
        languages(g, look.languages(), x, y + h - LANGUAGES * e, w, LANGUAGES * e, rounded(x, y, w, h, r));

        String name = look.name() == null ? card.title() : look.name();
        if (f.level() == ZoomLevel.FAR) {
            Sheet.icon(g, BRANCH, x + margin, y + h / 2 - 10 * e, 20 * e, Pen.TEXT_DIM);
            pen.text(name, x + margin + 28 * e, y + h / 2, room - 28 * e, 18 * e, true, Pen.TEXT);
        } else {
            Sheet.icon(g, BRANCH, x + margin, y + 15 * e, 13 * e, Pen.TEXT_DIM);
            double nameX = x + margin + 20 * e;
            // Expand the card where it is, at the top right, as the other cards do.
            double expand = ContainerPainter.drawExpand(pen, f, x + w - margin - 9 * e, y + 21 * e);
            if (look.owner() != null) {
                pen.text(look.owner() + " /", nameX, y + 21 * e, w - margin - nameX + x - expand, 10.5 * e, false, Pen.TEXT_DIM);
            }
            pen.text(name, nameX, y + 38 * e, w - margin - nameX + x - expand, 13.5 * e, true, Pen.TEXT);
            f.control(Control.Kind.TITLE, -1, nameX - 4 * e, y + 28 * e,
                    Math.min(w - margin - nameX + x, pen.textWidth(name, 13.5 * e, true, room)) + 8 * e, 20 * e);
            if (look.message() != null) {
                pen.mono("›", x + margin, y + 63 * e, 10 * e, 12 * e, PROMPT, TextAlignment.LEFT);
                pen.text(look.message(), x + margin + 14 * e, y + 63 * e, room - 14 * e, 12 * e, false, Pen.TEXT);
                String about = commitLine(look);
                if (!about.isEmpty()) {
                    pen.mono(about, x + margin + 14 * e, y + 80 * e, room - 14 * e, 9.5 * e, Pen.TEXT_FAINT,
                            TextAlignment.LEFT);
                }
            }
            counts(pen, look, x + margin, y + 106 * e, room, e, false);
        }

        g.setFill(card.stateColor());
        pen.topBand(x, y, w, f.px(4, 2), r);
        pen.outline(f, x, y, w, h, corner);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }
    }

    /** "a3f9c12 · visual · há 2 h", with what is known. */
    static String commitLine(Look.Project look) {
        StringBuilder line = new StringBuilder();
        for (String part : new String[]{look.sha(), look.branch(), look.when()}) {
            if (part != null && !part.isBlank()) {
                if (!line.isEmpty()) {
                    line.append(" · ");
                }
                line.append(part);
            }
        }
        return line.toString();
    }

    /** The stars, the open issues and the open pull requests, each with its icon. */
    static void counts(Pen pen, Look.Project look, double x, double cy, double room, double e, boolean big) {
        GraphicsContext g = pen.g();
        double size = (big ? 11.5 : 11) * e;
        double icon = 12 * e;
        double at = x;
        String[][] items = {
                {STAR, String.valueOf(look.stars())},
                {ISSUE, look.issues() + (look.issues() == 1 ? " issue" : " issues")},
                {PULL, look.pulls() + (look.pulls() == 1 ? " PR" : " PRs")}};
        for (String[] item : items) {
            if (at + icon > x + room) {
                break;
            }
            Sheet.icon(g, item[0], at, cy - icon / 2, icon, Pen.TEXT_DIM);
            at += icon + 6 * e;
            pen.text(item[1], at, cy, x + room - at, size, false, Pen.TEXT_DIM);
            at += pen.textWidth(item[1], size, false, room) + 14 * e;
        }
    }

    /** A rectangle with its four corners rounded. */
    static Pen.Outline rounded(double x, double y, double w, double h, double r) {
        return new Pen.Outline()
                .arc(x + r, y + r, r, Math.PI, 1.5 * Math.PI, 6)
                .arc(x + w - r, y + r, r, 1.5 * Math.PI, 2 * Math.PI, 6)
                .arc(x + w - r, y + h - r, r, 0, 0.5 * Math.PI, 6)
                .arc(x + r, y + h - r, r, 0.5 * Math.PI, Math.PI, 6);
    }

    /**
     * The bar of the languages, each as long as its share, inside the rounded rectangle given
     * (the card, for the bar along its bottom).
     */
    static void languages(GraphicsContext g, List<Look.Language> languages, double x, double y, double w, double h,
                          Pen.Outline inside) {
        if (languages.isEmpty()) {
            return;
        }
        g.save();
        inside.clip(g);
        double at = x;
        double total = languages.stream().mapToDouble(Look.Language::share).sum();
        for (Look.Language language : languages) {
            double length = w * language.share() / (total <= 0 ? 1 : total);
            g.setFill(language.color());
            g.fillRect(at, y, length + 0.5, h);
            at += length;
        }
        g.restore();
    }
}
