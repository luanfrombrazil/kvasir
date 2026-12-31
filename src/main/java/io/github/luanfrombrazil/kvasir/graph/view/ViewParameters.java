package io.github.luanfrombrazil.kvasir.graph.view;

import java.util.Locale;

/** The tunable numbers of how the graph is drawn. The values here are the defaults. */
public final class ViewParameters {

    public double arrowWidth = 2.2;

    /**
     * The scale of the camera at which each zoom level turns into the next, from farthest to
     * nearest: dot to miniature at 14%, miniature to medium at 41.25%, medium to near at 70.25%.
     * Fixed for the whole system: they were the levels 5, 25 and 45 of the old setting.
     */
    public static final double[] ZOOM_THRESHOLDS = {0.14, 0.4125, 0.7025};

    /** The thresholds in use; only the graph lab tunes them. */
    public final double[] zoomThresholds = ZOOM_THRESHOLDS.clone();

    public String asText() {
        return String.format(Locale.ROOT, "arrowWidth = %.1f%nzoomThresholds = %.2f, %.2f, %.2f%n",
                arrowWidth, zoomThresholds[0], zoomThresholds[1], zoomThresholds[2]);
    }
}
