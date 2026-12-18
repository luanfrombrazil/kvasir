package io.github.luanfrombrazil.kvasir.ui;

import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.shape.StrokeType;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import javafx.stage.Window;

/**
 * A Windows 11 caption glyph (minimize, maximize, restore, close) drawn in physical pixels:
 * every line is exactly one pixel of the screen wide, on any display scale (100%, 125%, 150%).
 * <p>
 * A 1 px line only stays sharp when its centre falls on the middle of a screen pixel. Left to the
 * layout, the square of maximize fell between pixels (the stroked bounds of a closed path are
 * wider than its drawing, so it was centred half a pixel off) and the antialiasing spread each of
 * its sides over two pixels, making it look bolder than minimize and close. Here the path is drawn
 * in screen pixels, scaled back by the display scale, and moved so its origin lands on a pixel.
 */
final class WindowGlyph extends Region {

    private final String name;
    private final SVGPath shape = new SVGPath();
    private final Translate shift = new Translate();
    private final Scale scale = new Scale();

    WindowGlyph(String name) {
        this.name = name;
        shape.setFill(Color.TRANSPARENT);
        shape.setStroke(Icons.DEFAULT);
        shape.setStrokeWidth(1);
        shape.setStrokeType(StrokeType.CENTERED);
        shape.setStrokeLineCap(StrokeLineCap.SQUARE);
        shape.setStrokeLineJoin(StrokeLineJoin.MITER);
        shape.getStyleClass().add("window-glyph");
        shape.setManaged(false);
        shape.getTransforms().setAll(shift, scale);
        getChildren().add(shape);
        setMouseTransparent(true);
        // Never stretched by the button: it stays its own size and the button centres it.
        setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);
        // Drawn again when the window moves to a screen with another scale, or the glyph moves.
        sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::renderScaleXProperty)
                .subscribe(s -> requestLayout());
        localToSceneTransformProperty().subscribe(t -> requestLayout());
    }

    private double renderScale() {
        Window window = getScene() == null ? null : getScene().getWindow();
        return window == null ? 1 : window.getRenderScaleX();
    }

    /** The side of the glyph in screen pixels: 10 at 100%, 13 at 125%, 15 at 150%. */
    private int pixels(double s) {
        return (int) Math.round(Icons.WINDOW_GLYPH * s);
    }

    @Override
    protected double computePrefWidth(double height) {
        double s = renderScale();
        return pixels(s) / s;
    }

    @Override
    protected double computePrefHeight(double width) {
        return computePrefWidth(-1);
    }

    @Override
    protected double computeMinWidth(double height) {
        return computePrefWidth(height);
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected void layoutChildren() {
        double s = renderScale();
        int n = pixels(s);
        shape.setContent(path(name, n, (int) Math.round(2 * s)));
        scale.setX(1 / s);
        scale.setY(1 / s);
        // Whatever centred this glyph may have left it between pixels: move it onto one.
        Point2D origin = localToScene(0, 0);
        shift.setX((Math.round(origin.getX() * s) - origin.getX() * s) / s);
        shift.setY((Math.round(origin.getY() * s) - origin.getY() * s) / s);
    }

    /** The glyph in an n by n grid of screen pixels; lines run through pixel centres (x.5). */
    static String path(String name, int n, int offset) {
        double a = 0.5;
        double b = n - 0.5;
        return switch (name) {
            case "minimize" -> "M" + a + " " + (n / 2 + 0.5) + "H" + b;
            case "maximize" -> "M" + a + " " + a + "H" + b + "V" + b + "H" + a + "Z";
            // The front square at the bottom left; of the back one, offset up and to the right,
            // only the part above and to the right of the front one.
            case "restore" -> "M" + a + " " + (offset + a) + "H" + (b - offset) + "V" + b + "H" + a + "Z"
                    + "M" + (offset + a) + " " + (offset + a) + "V" + a + "H" + b + "V" + (b - offset)
                    + "H" + (b - offset);
            case "close" -> "M" + a + " " + a + "L" + b + " " + b + "M" + b + " " + a + "L" + a + " " + b;
            default -> throw new IllegalArgumentException(name);
        };
    }
}
