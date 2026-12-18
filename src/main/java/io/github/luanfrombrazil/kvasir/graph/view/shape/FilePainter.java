package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;

import java.util.Locale;

/**
 * Arquivo: a header with the name and the extension and, below, the thumbnail: the PDF's page,
 * the EPUB's cover or the picture itself. Narrower than a card.
 */
final class FilePainter implements ShapePainter {

    private static final Color WELL = Color.web("#232528");
    private static final double WIDTH_SHARE = 0.68;
    private static final double HEADER = 28;
    private static final double LEAF_WIDTH = 10;
    private static final double LEAF_HEIGHT = 13;

    @Override
    public void paint(Pen pen, CardData card, Frame f) {
        Look.File look = (Look.File) card.look();
        GraphicsContext g = pen.g();
        double e = f.e();
        double w = f.w() * WIDTH_SHARE;
        double h = f.h();
        double x = f.x() + (f.w() - w) / 2;
        double y = f.y();
        double corner = f.px(8, 3);

        g.setFill(Pen.CARD);
        g.fillRoundRect(x, y, w, h, corner, corner);
        pen.outline(f, x, y, w, h, corner);

        double wellX = x + 8 * e;
        double wellY = y + (HEADER + 6) * e;
        double wellW = w - 16 * e;
        double wellH = h - (HEADER + 14) * e;
        if (f.level() != ZoomLevel.FAR) {
            double margin = 10 * e;
            double centerY = y + HEADER * e / 2 + 1 * e;
            g.setLineWidth(Math.max(1, 1.2 * e));
            pen.page(x + margin, centerY - 6 * e, 9.5 * e, 12 * e, Pen.TEXT_DIM, null);
            String extension = look.extension().toUpperCase(Locale.ROOT);
            double extensionWidth = extension.isEmpty() ? 0 : pen.monoWidth(extension, 10 * e) + 6 * e;
            String name = card.title();
            if (!look.extension().isEmpty() && name.toLowerCase(Locale.ROOT).endsWith("." + look.extension())) {
                name = name.substring(0, name.length() - look.extension().length() - 1);
            }
            pen.text((card.inError() ? "⚠ " : "") + name, x + margin + 15 * e, centerY,
                    w - 2 * margin - 15 * e - extensionWidth, 12 * e, true, Pen.TEXT);
            pen.mono(extension, x + w - margin, centerY, extensionWidth + 10, 10 * e, Pen.TEXT_DIM, TextAlignment.RIGHT);
            g.setStroke(Pen.BORDER);
            g.setLineWidth(1);
            g.strokeLine(x, y + HEADER * e, x + w, y + HEADER * e);
        }
        thumbnail(pen, look.thumbnail(), wellX, wellY, wellW, wellH, e, f.level() == ZoomLevel.FAR);
        if (card.inError()) {
            pen.errorMarks(x, y, w, h, corner);
        }
    }

    /** The image fills the well, cut to keep its proportions; without one, a page stands in for it. */
    private static void thumbnail(Pen pen, Image image, double x, double y, double w, double h, double e, boolean far) {
        GraphicsContext g = pen.g();
        if (image != null && image.getWidth() > 0 && image.getHeight() > 0) {
            double scale = Math.max(w / image.getWidth(), h / image.getHeight());
            double sw = w / scale;
            double sh = h / scale;
            g.drawImage(image, (image.getWidth() - sw) / 2, 0, sw, sh, x, y, w, h);
            return;
        }
        // TODO: draw the real thumbnail once the vault generates them (first PDF page, EPUB cover, image).
        g.setFill(WELL);
        g.fillRoundRect(x, y, w, h, 4 * e, 4 * e);
        if (far) {
            return;
        }
        double pageH = Math.min(h - 10 * e, 44 * e);
        double pageW = pageH * 0.78;
        double px = x + (w - pageW) / 2;
        double py = y + (h - pageH) / 2;
        g.setLineWidth(1);
        pen.page(px, py, pageW, pageH, Pen.TEXT_FAINT, Pen.CARD);
        g.setStroke(Pen.alpha(Pen.TEXT_FAINT, 0.6));
        for (int i = 0; i < 3; i++) {
            double lineY = py + pageH * (0.45 + i * 0.16);
            g.strokeLine(px + pageW * 0.18, lineY, px + pageW * (i == 2 ? 0.6 : 0.82), lineY);
        }
    }

    /** A small leaf with its corner cut, outlined. */
    @Override
    public boolean paintDot(Pen pen, CardData card, double x, double y, double radius, boolean selected) {
        GraphicsContext g = pen.g();
        g.setLineWidth(selected ? 1.8 : 1.3);
        pen.page(x - LEAF_WIDTH / 2, y - LEAF_HEIGHT / 2, LEAF_WIDTH, LEAF_HEIGHT,
                selected ? Pen.SELECTION : card.inError() ? Pen.BLOCKED : card.stateColor(), Pen.SPACE);
        return true;
    }
}
