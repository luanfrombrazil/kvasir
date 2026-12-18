package io.github.luanfrombrazil.kvasir.graph.view.shape;

import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The colors of the Telas v2 and the text, bar and outline helpers every shape uses. */
public final class Pen {

    public static final Color SPACE = Color.web("#1e1f22");
    public static final Color CARD = Color.web("#2b2d30");
    public static final Color ELEVATED = Color.web("#313438");
    public static final Color BORDER = Color.web("#43454a");
    public static final Color SELECTION = Color.web("#3574f0");
    public static final Color SELECTION_FILL = Color.web("#2e436e");
    public static final Color TEXT = Color.web("#dfe1e5");
    public static final Color TEXT_DIM = Color.web("#9da0a8");
    public static final Color TEXT_FAINT = Color.web("#7a7e86");
    public static final Color TRACK = Color.web("#3a3c41");
    public static final Color BLOCKED = Color.web("#e5484d");
    public static final Color AVAILABLE = Color.web("#b07d12");
    public static final Color IN_PROGRESS = Color.web("#3574f0");
    public static final Color DONE = Color.web("#3a8f5c");
    private static final Color ERROR_TINT = Color.web("#e5484d", 0.16);

    private static final double CHAR = 0.54;
    private static final double BOLD_CHAR = 0.58;
    private static final double MONO_CHAR = 0.62;

    private GraphicsContext g;
    private String family;
    private String monoFamily;
    private final Map<Integer, Font> fonts = new HashMap<>();
    private final Map<Integer, Font> boldFonts = new HashMap<>();
    private final Map<Integer, Font> monoFonts = new HashMap<>();

    public Pen use(GraphicsContext context) {
        this.g = context;
        return this;
    }

    public GraphicsContext g() {
        return g;
    }

    public static Color alpha(Color color, double opacity) {
        return Color.color(color.getRed(), color.getGreen(), color.getBlue(), opacity);
    }

    // Text

    public void text(String phrase, double x, double y, double width, double size, boolean bold, Color color) {
        write(fit(phrase, width, size, bold ? BOLD_CHAR : CHAR), x, y, font(size, bold), color, TextAlignment.LEFT);
    }

    public void centered(String phrase, double x, double y, double size, boolean bold, Color color) {
        write(phrase, x, y, font(size, bold), color, TextAlignment.CENTER);
    }

    public void mono(String phrase, double x, double y, double width, double size, Color color, TextAlignment align) {
        write(fit(phrase, width, size, MONO_CHAR), x, y, mono(size), color, align);
    }

    /** Breaks the phrase into lines that fit, the last one ending in "…" when something is left. */
    public List<String> lines(String phrase, double width, double size, boolean mono, int maxLines) {
        double charWidth = mono ? MONO_CHAR : CHAR;
        int fits = Math.max(1, (int) (width / (size * charWidth)));
        List<String> lines = new ArrayList<>();
        String rest = phrase.strip();
        while (!rest.isEmpty() && lines.size() < maxLines) {
            if (rest.length() <= fits) {
                lines.add(rest);
                rest = "";
                break;
            }
            int cut = rest.lastIndexOf(' ', fits);
            cut = cut <= 0 ? fits : cut;
            lines.add(rest.substring(0, cut).strip());
            rest = rest.substring(cut).strip();
        }
        if (!rest.isEmpty() && !lines.isEmpty()) {
            String last = lines.removeLast();
            lines.add(fit(last + " " + rest, width, size, charWidth));
        }
        return lines;
    }

    public void monoLines(List<String> lines, double x, double y, double lineHeight, double size, Color color) {
        for (int i = 0; i < lines.size(); i++) {
            write(lines.get(i), x, y + i * lineHeight, mono(size), color, TextAlignment.LEFT);
        }
    }

    public double textWidth(String phrase, double size, boolean bold, double room) {
        Text measure = new Text(fit(phrase, room, size, bold ? BOLD_CHAR : CHAR));
        measure.setFont(font(size, bold));
        return measure.getLayoutBounds().getWidth();
    }

    public double monoWidth(String phrase, double size) {
        Text measure = new Text(phrase);
        measure.setFont(mono(size));
        return measure.getLayoutBounds().getWidth();
    }

    private static String fit(String phrase, double width, double size, double charWidth) {
        int fits = (int) (width / (size * charWidth));
        return phrase.length() <= fits ? phrase : phrase.substring(0, Math.max(0, fits - 1)) + "…";
    }

    private void write(String phrase, double x, double y, Font font, Color color, TextAlignment align) {
        g.setFill(color);
        g.setFont(font);
        g.setTextBaseline(VPos.CENTER);
        g.setTextAlign(align);
        g.fillText(phrase, x, y);
        g.setTextAlign(TextAlignment.LEFT);
    }

    private Font font(double size, boolean bold) {
        if (family == null) {
            family = Font.getFamilies().contains("Roboto") ? "Roboto" : "Segoe UI";
        }
        int key = (int) Math.round(size * 2);
        return (bold ? boldFonts : fonts).computeIfAbsent(key, k -> Font.font(
                // Roboto Medium is a family of its own; without Roboto, the system font in bold.
                bold && family.equals("Roboto") ? "Roboto Medium" : family,
                bold && !family.equals("Roboto") ? FontWeight.BOLD : FontWeight.NORMAL, k / 2.0));
    }

    private Font mono(double size) {
        if (monoFamily == null) {
            monoFamily = Font.getFamilies().contains("JetBrains Mono") ? "JetBrains Mono" : "Consolas";
        }
        return monoFonts.computeIfAbsent((int) Math.round(size * 2), k -> Font.font(monoFamily, k / 2.0));
    }

    // Shapes

    public void bar(double x, double y, double width, double height, double value, Color color) {
        g.setFill(TRACK);
        g.fillRoundRect(x, y, width, height, height, height);
        if (value > 0) {
            g.setFill(color);
            g.fillRoundRect(x, y, width * Math.min(1, value), height, height, height);
        }
    }

    /** The outline of a rounded card: blue when selected, the border up close, nothing far away. */
    public void outline(Frame f, double x, double y, double w, double h, double corner) {
        if (prepareOutline(f)) {
            g.strokeRoundRect(x, y, w, h, corner, corner);
        }
    }

    /** Sets the outline's color and width; false when nothing is to be drawn. */
    public boolean prepareOutline(Frame f) {
        if (!f.selected() && f.level() == ZoomLevel.FAR) {
            return false;
        }
        g.setStroke(f.selected() ? SELECTION : BORDER);
        g.setLineWidth(f.selected() ? 2 : 1);
        return true;
    }

    /** The system's error state (D-61): faint red over the card, dashed red border. */
    public void errorMarks(double x, double y, double w, double h, double corner) {
        g.setFill(ERROR_TINT);
        g.fillRoundRect(x, y, w, h, corner, corner);
        g.setStroke(BLOCKED);
        g.setLineWidth(1.6);
        g.setLineDashes(6, 5);
        g.strokeRoundRect(x, y, w, h, corner, corner);
        g.setLineDashes((double[]) null);
    }

    /** A polygon built point by point, with arcs for the rounded parts. No clip is needed. */
    public static final class Outline {
        private double[] xs = new double[64];
        private double[] ys = new double[64];
        private int n;

        public Outline add(double x, double y) {
            if (n == xs.length) {
                xs = Arrays.copyOf(xs, n * 2);
                ys = Arrays.copyOf(ys, n * 2);
            }
            xs[n] = x;
            ys[n++] = y;
            return this;
        }

        /** Points along a circle, from angle a0 to a1 in radians, with the screen's y pointing down. */
        public Outline arc(double cx, double cy, double r, double a0, double a1, int steps) {
            for (int i = 0; i <= steps; i++) {
                double a = a0 + (a1 - a0) * i / steps;
                add(cx + r * Math.cos(a), cy + r * Math.sin(a));
            }
            return this;
        }

        public void fill(GraphicsContext g) {
            g.fillPolygon(xs, ys, n);
        }

        public void stroke(GraphicsContext g) {
            g.strokePolygon(xs, ys, n);
        }

        /** Limits what is painted next to the inside of the outline, until the next restore. */
        public void clip(GraphicsContext g) {
            g.beginPath();
            for (int i = 0; i < n; i++) {
                if (i == 0) {
                    g.moveTo(xs[i], ys[i]);
                } else {
                    g.lineTo(xs[i], ys[i]);
                }
            }
            g.closePath();
            g.clip();
        }
    }

    /** The top band of a rounded card, following its corners. */
    public void topBand(double x, double y, double w, double height, double radius) {
        // Thinner than the corner, the band is only the top of the card's own arc, so nothing sticks out;
        // half a pixel inside, so its smoothed edge does not spill past the card's own either.
        x += 0.5;
        y += 0.5;
        w -= 1;
        height -= 0.5;
        double r = Math.min(radius - 0.5, w / 2);
        double cut = height < r ? Math.asin((r - height) / r) : 0;
        Outline band = new Outline();
        if (cut == 0) {
            band.add(x, y + height);
        }
        band.arc(x + r, y + r, r, Math.PI + cut, 1.5 * Math.PI, 10);
        band.arc(x + w - r, y + r, r, 1.5 * Math.PI, 2 * Math.PI - cut, 10);
        if (cut == 0) {
            band.add(x + w, y + height);
        }
        band.fill(g);
    }

    /** A page with the top right corner cut, as the file icon. */
    public void page(double x, double y, double w, double h, Color stroke, Color fill) {
        double fold = Math.min(w, h) * 0.32;
        double[] px = {x, x + w - fold, x + w, x + w, x};
        double[] py = {y, y, y + fold, y + h, y + h};
        if (fill != null) {
            g.setFill(fill);
            g.fillPolygon(px, py, 5);
        }
        g.setStroke(stroke);
        g.strokePolygon(px, py, 5);
        g.strokePolyline(new double[]{x + w - fold, x + w - fold, x + w}, new double[]{y, y + fold, y + fold}, 3);
    }

    /** A check mark centred on (x, y). */
    public void check(double x, double y, double size, Color color, double width) {
        g.setStroke(color);
        g.setLineWidth(width);
        g.strokePolyline(new double[]{x - size * 0.5, x - size * 0.12, x + size * 0.55},
                new double[]{y, y + size * 0.38, y - size * 0.4}, 3);
    }
}
