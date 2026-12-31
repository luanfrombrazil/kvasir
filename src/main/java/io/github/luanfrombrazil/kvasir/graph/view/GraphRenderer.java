package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.kvasir.graph.view.camera.Camera;
import io.github.luanfrombrazil.kvasir.graph.view.data.PointNote;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.view.shape.ExpandedForms;
import io.github.luanfrombrazil.kvasir.graph.view.shape.Frame;
import io.github.luanfrombrazil.kvasir.graph.view.shape.Pen;
import io.github.luanfrombrazil.kvasir.graph.view.shape.ShapePainter;
import io.github.luanfrombrazil.kvasir.graph.view.shape.ShapePainters;
import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.effect.BlurType;
import javafx.scene.effect.DropShadow;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws the graph in screen coordinates, with one card drawing per zoom level. */
public final class GraphRenderer {

    /** The faint light around a card, on the dark of the space. */
    private static final double NOTE_WIDTH = 150;
    private static final double NOTE_HEIGHT = 40;

    /** How far, in pixels, a card being dragged to another column rises. */
    private static final double LIFT = 6;
    /** Vertical centre of the first task, measured from the top of the card. */
    private static final double TASKS_TOP = 50;
    private static final double ROW = 17;
    private static final double DETAILS_GAP = 12;
    private static final double FOOTER = 34;
    private static final double BUTTON = 18;
    /** Below this many pixels a control would be too small to hit, so it gets a larger target. */
    private static final double MIN_TARGET = 14;

    /** Roboto, which travels inside the app; the system font when it is missing. */
    private String fontFamily;

    private static final double HANDLE_HIT_RADIUS = 12;
    /** The line stops this fraction of the head length before the tip, just inside the head. */
    private static final double LINE_STOP = 0.8;
    // With few cards on screen every curve is smooth; quality drops gradually as the count grows.
    private static final int CARDS_AT_FULL_QUALITY = 100;
    private static final int CARDS_AT_LOWEST_QUALITY = 1000;
    private static final double FULL_QUALITY_ZONE = 1.5;
    private static final double LOWEST_QUALITY_ZONE = 0.55;
    private static final int FULL_QUALITY_BUDGET = 1000;
    private static final int LOWEST_QUALITY_BUDGET = 80;
    private static final int MAX_LINE_SEGMENTS = 16;
    private static final int LOWEST_QUALITY_SEGMENTS = 4;

    private double viewWidth;
    private double viewHeight;
    private int smoothCurvesLeft;
    private double smoothZone;
    private double minLineSegments;

    private final Map<Integer, Font> fonts =new HashMap<>();
    private final Map<Integer, Font> boldFonts = new HashMap<>();
    /** Draws the cards whose shape is not the plain card (D-82). */
    private final Pen pen = new Pen();

    int draw(GraphView t, GraphicsContext g, Camera c, double width, double height) {
        viewWidth = width;
        viewHeight = height;
        double economy = Math.clamp((t.drawn() - CARDS_AT_FULL_QUALITY)
                / (double) (CARDS_AT_LOWEST_QUALITY - CARDS_AT_FULL_QUALITY), 0, 1);
        smoothCurvesLeft = (int) (FULL_QUALITY_BUDGET + (LOWEST_QUALITY_BUDGET - FULL_QUALITY_BUDGET) * economy);
        smoothZone = FULL_QUALITY_ZONE + (LOWEST_QUALITY_ZONE - FULL_QUALITY_ZONE) * economy;
        minLineSegments = MAX_LINE_SEGMENTS + (LOWEST_QUALITY_SEGMENTS - MAX_LINE_SEGMENTS) * economy;
        g.setGlobalAlpha(1);
        g.setFill(Palette.APP);
        g.fillRect(0, 0, width, height);
        t.backdrop.draw(g, c, width, height);

        if (t.showConnections) {
            drawConnections(t, g, c, width, height);
        }
        if (t.level == ZoomLevel.NEAR) {
            if (t.showLinks) {
                drawLinks(t, g, c, width, height);
            }
        }

        controls.clear();
        int drawn = 0;
        List<CardData> expandedCards = new ArrayList<>();
        for (CardData card : t.cards.values()) {
            GraphView.Visual v = t.visuals.get(card.id());
            boolean open = v != null && showsExpanded(t, card);
            if (v == null || (open ? openOffScreen(c, v, card, width, height) : offScreen(c, v, width, height))) {
                // A card that leaves the screen closes.
                t.expanded.remove(card.id());
                continue;
            }
            drawn++;
            if (showsExpanded(t, card)) {
                // Drawn last, over its neighbours; the layout does not make room for it.
                expandedCards.add(card);
                continue;
            }
            if (card.id().equals(t.lifted)) {
                continue;
            }
            // A card the filter leaves out stays in its place, faded.
            double alpha = t.faded.contains(card.id()) ? FADED : 1;
            g.setGlobalAlpha(alpha);
            if (t.levelTransition < 1) {
                // Both levels draw the same card: it stays solid and only what is inside fades.
                if (ShapePainters.of(card.look()) == null && t.level != ZoomLevel.FARTHEST
                        && t.previousLevel != ZoomLevel.FARTHEST) {
                    double e = c.scale();
                    double w = Node.WIDTH * e;
                    double h = height(card) * e;
                    drawBody(g, card, c.screenX(v.x) - w / 2, c.screenY(v.y) - h / 2, w, h, e, false, false);
                }
                g.setGlobalAlpha(alpha * (1 - t.levelTransition));
                drawCard(t, g, c, card, v, t.previousLevel);
                g.setGlobalAlpha(alpha * t.levelTransition);
            }
            drawCard(t, g, c, card, v, t.level);
            drawProposal(t, g, c, card, v, false);
            g.setGlobalAlpha(1);
        }
        drawProposedEdgeButtons(t, g, c);
        drawLinkedElements(t, g, c);
        drawnOpen.clear();
        for (CardData card : expandedCards) {
            drawnOpen.add(openBox(c, t.visuals.get(card.id()), card));
            drawExpanded(t, g, c, card, t.visuals.get(card.id()));
            drawProposal(t, g, c, card, t.visuals.get(card.id()), true);
        }
        drawLifted(t, g, c);
        drawNumbers(t, g, c);
        if (!t.picking()) {
            drawHandles(t, g, c);
        }
        drawConnectionInProgress(t, g, c);
        drawTooltip(t, g, c);
        return drawn;
    }

    /**
     * A proposal of the AI on its card (M-15 to M-18): a ghost is tinted teal with a dashed border,
     * a card to delete is hatched teal; both have the check and the X on the top right corner.
     */
    private void drawProposal(GraphView t, GraphicsContext g, Camera c, CardData card, GraphView.Visual v, boolean open) {
        Proposal proposal = v == null ? null : t.proposals.get(card.id());
        if (proposal == null) {
            return;
        }
        double e = c.scale();
        double cx = c.screenX(v.x);
        double cy = c.screenY(v.y);
        if (t.level == ZoomLevel.FARTHEST) {
            double r = dotRadius(card) + 3;
            g.setStroke(proposal.color());
            g.setLineWidth(1.6);
            g.setLineDashes(3, 3);
            g.strokeOval(cx - r, cy - r, 2 * r, 2 * r);
            g.setLineDashes((double[]) null);
            return;
        }
        double[] size = open ? openSize(card) : new double[]{Node.WIDTH, height(card)};
        double w = size[0] * e;
        double h = size[1] * e;
        double x = cx - Node.WIDTH * e / 2;
        double y = cy - height(card) * e / 2;
        double corner = Math.max(3, 16 * e);
        g.save();
        if (proposal.ghost()) {
            g.setFill(proposal.tint());
            g.fillRoundRect(x, y, w, h, corner, corner);
            g.setStroke(proposal.color());
            g.setLineWidth(1.8);
            g.setLineDashes(7, 5);
            g.strokeRoundRect(x, y, w, h, corner, corner);
            g.setLineDashes((double[]) null);
        } else {
            g.beginPath();
            g.moveTo(x + corner / 2, y);
            g.arcTo(x + w, y, x + w, y + h, corner / 2);
            g.arcTo(x + w, y + h, x, y + h, corner / 2);
            g.arcTo(x, y + h, x, y, corner / 2);
            g.arcTo(x, y, x + w, y, corner / 2);
            g.closePath();
            g.clip();
            g.setStroke(proposal.color());
            g.setGlobalAlpha(g.getGlobalAlpha() * 0.7);
            g.setLineWidth(Math.max(1, 2.2 * e));
            double step = Math.max(6, 12 * e);
            for (double offset = -h; offset < w; offset += step) {
                g.strokeLine(x + offset, y + h, x + offset + h, y);
            }
        }
        g.restore();
        if (!proposal.ghost()) {
            g.setStroke(proposal.color());
            g.setLineWidth(1.8);
            g.strokeRoundRect(x, y, w, h, corner, corner);
        }
        double r = Math.max(9, 11 * e);
        drawAnswer(t, g, card.id(), x + w - r - 6 * e, y, r, true, proposal.color());
        drawAnswer(t, g, card.id(), x + w - 3 * r - 12 * e, y, r, false, proposal.color());
    }

    /** The check and the X of each proposed arrow between two cards that exist, at its middle (M-19). */
    private void drawProposedEdgeButtons(GraphView t, GraphicsContext g, Camera c) {
        if (t.level.compareTo(ZoomLevel.MEDIUM) < 0 || !t.showConnections) {
            return;
        }
        double r = Math.max(8, 10 * c.scale());
        java.util.Set<String> done = new java.util.HashSet<>();
        for (Map.Entry<Edge, String> entry : t.proposedEdges.entrySet()) {
            GraphView.Visual o = t.visuals.get(entry.getKey().source());
            GraphView.Visual d = t.visuals.get(entry.getKey().target());
            if (o == null || d == null || !done.add(entry.getValue() + "\n" + entry.getKey())) {
                continue;
            }
            double mx = c.screenX((o.x + d.x) / 2);
            double my = c.screenY((o.y + d.y) / 2);
            drawAnswer(t, g, Proposal.EDGE + entry.getValue(), mx + r + 2, my, r, true, Palette.PROPOSAL);
            drawAnswer(t, g, Proposal.EDGE + entry.getValue(), mx - r - 2, my, r, false, Palette.PROPOSAL);
        }
    }

    /** One round button of a proposal: the check, teal, or the X, dark with a teal ring. */
    private void drawAnswer(GraphView t, GraphicsContext g, String id, double cx, double cy, double r, boolean accept,
                            javafx.scene.paint.Color color) {
        Control control = new Control(id, accept ? Control.Kind.ACCEPT : Control.Kind.REFUSE, -1,
                cx - r, cy - r, 2 * r, 2 * r);
        controls.add(control);
        boolean hover = control.contains(t.mouseX, t.mouseY);
        g.setFill(accept ? (hover ? color.brighter() : color) : (hover ? Palette.BORDER : Palette.PANEL));
        g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
        g.setStroke(color);
        g.setLineWidth(1.5);
        g.strokeOval(cx - r, cy - r, 2 * r, 2 * r);
        // The check is drawn over the color, the X over the panel: each in the color that stands out on it, in any theme.
        g.setStroke(accept ? Palette.ON_COLOR : color);
        g.setLineWidth(Math.max(1.5, r / 5));
        double k = r * 0.45;
        if (accept) {
            g.strokePolyline(new double[]{cx - k, cx - k / 4, cx + k}, new double[]{cy, cy + k * 0.7, cy - k * 0.6}, 3);
        } else {
            g.strokeLine(cx - k * 0.8, cy - k * 0.8, cx + k * 0.8, cy + k * 0.8);
            g.strokeLine(cx - k * 0.8, cy + k * 0.8, cx + k * 0.8, cy - k * 0.8);
        }
    }

    /** The order of the cards being picked, on the corner of each one. */
    private void drawNumbers(GraphView t, GraphicsContext g, Camera c) {
        for (int i = 0; i < t.picked.size(); i++) {
            GraphView.Visual v = t.visuals.get(t.picked.get(i));
            if (v == null) {
                continue;
            }
            String number = String.valueOf(i + 1);
            double width = 10 + 8 * number.length();
            double x = c.screenX(v.x - (t.level == ZoomLevel.FARTHEST ? 0 : Node.WIDTH / 2)) - width / 2;
            double y = c.screenY(v.y - (t.level == ZoomLevel.FARTHEST ? 0 : t.heightOf(t.picked.get(i)) / 2)) - 9;
            g.setFill(Palette.ACCENT);
            g.fillRoundRect(x, y, width, 16, 16, 16);
            text(g, number, x + (width - 7 * number.length()) / 2, y + 8, width, 11, true, Palette.ON_COLOR, VPos.CENTER);
        }
    }

    /** A clickable part of a card, as drawn on screen: the expand button, and each checkbox. */
    public record Control(String cardId, Kind kind, int index, double x, double y, double width, double height) {
        /** SCROLL is the column of an opened Módulo, under the wheel; SCROLL_BAR its bar, to drag. */
        public enum Kind { EXPAND, TASK, REVEAL, MINIGRAPH, TITLE, LINK, PLAY, DONE, RELATED, OPEN, ADD_TASK, COLOR, SCROLL,
            SCROLL_BAR, ACCEPT, REFUSE }

        boolean contains(double screenX, double screenY) {
            return screenX >= x && screenX <= x + width && screenY >= y && screenY <= y + height;
        }
    }

    private final List<Control> controls = new ArrayList<>();

    List<Control> controls() {
        return List.copyOf(controls);
    }

    /** The control under the screen point, or null. The last drawn wins, as it is on top. */
    Control controlAt(double screenX, double screenY) {
        for (int i = controls.size() - 1; i >= 0; i--) {
            if (controls.get(i).contains(screenX, screenY)) {
                return controls.get(i);
            }
        }
        return null;
    }

    private static boolean showsExpanded(GraphView t, CardData card) {
        // An open card keeps its open shape while zooming out; only the dots close it.
        return t.level != ZoomLevel.FARTHEST && !card.isFile() && t.expanded.contains(card.id());
    }

    /**
     * How tall the closed card is in world units: its shape says. The plain card keeps the common height
     * with tasks or progress; without them it has one line of what matters most, or only its title.
     */
    public static double height(CardData card) {
        ShapePainter painter = ShapePainters.of(card.look());
        return painter != null ? painter.height(card)
                : !card.tasks().isEmpty() || card.showsProgress() ? Node.HEIGHT
                : card.headline() != null ? HEADLINE_HEIGHT : THIN_HEIGHT;
    }

    /** A plain card without tasks: the title and the one line of what matters most in it. */
    static final double HEADLINE_HEIGHT = 84;
    /** A plain card with nothing but its title. */
    static final double THIN_HEIGHT = 56;
    private static final double HEADLINE_ROW = 60;

    /** The opened card in world units, {width, height}: the Módulo grows sideways too, the other cards only down. */
    static double[] openSize(CardData card) {
        return ExpandedForms.applies(card) ? ExpandedForms.size(card) : new double[]{Node.WIDTH, expandedHeight(card)};
    }

    /** Height of the expanded card, in world units: header, every task, the other properties and the footer. */
    static double expandedHeight(CardData card) {
        double height = TASKS_TOP - OPEN_ROW / 2 + card.tasks().size() * OPEN_ROW;
        long plain = card.details().stream().filter(d -> d.section() == null).count();
        height += plain == 0 ? 0 : DETAILS_GAP + plain * ROW;
        String section = null;
        for (CardData.Detail detail : card.details()) {
            if (detail.section() == null) {
                continue;
            }
            if (!detail.section().equals(section)) {
                section = detail.section();
                height += SECTION_HEAD;
            }
            height += detail.image() != null || "video".equals(detail.icon()) ? VIDEO_ITEM : ITEM;
        }
        return Math.max(Node.HEIGHT, height + FOOTER);
    }

    private static final double SECTION_HEAD = 30;
    /** The rows of the tasks of an open card, wider than in the closed card, as in the screens. */
    private static final double OPEN_ROW = 23;
    private static final double ITEM = 32;
    /** A video: its thumbnail, 16:9, beside the title and the channel. */
    private static final double VIDEO_ITEM = 46;
    /** How much of a card the filter leaves out still shows. */
    private static final double FADED = 0.22;

    /** Where the i-th linked element sits, relative to the card: rows of three above, then below. */
    static double[] slotOffset(int index, double cardHeight) {
        double[] columns = {0, -1, 1};
        int row = index / 6;
        int inRow = index % 6;
        double sign = inRow < 3 ? -1 : 1;
        return new double[]{
                columns[inRow % 3] * (NOTE_WIDTH + 14),
                sign * (cardHeight / 2 + NOTE_HEIGHT / 2 + 28 + row * (NOTE_HEIGHT + 12))};
    }

    private record LinkedElement(String title, double fromX, double fromY, boolean ghost, String elementId, String noteId) {

        LinkedElement(String title, double fromX, double fromY, boolean ghost, String elementId) {
            this(title, fromX, fromY, ghost, elementId, null);
        }
    }

    /** The yellow of a post-it, faded for its ghost. */
    private static final Color POST_IT = Color.web("#F2D16B");

    /**
     * A ghost card as drawn on screen, to find it under the mouse.
     *
     * @param noteId for a ghost post-it, the note of the reader it would make; null otherwise
     */
    record Ghost(String cardId, String title, String elementId, String noteId, double x, double y, double width, double height) {

        /** Whether the screen point is on the X that dismisses the suggestion, at the right of a ghost. */
        boolean onClose(double screenX, double screenY) {
            return elementId == null && screenX >= x + width - height && screenX <= x + width
                    && screenY >= y && screenY <= y + height;
        }
    }

    private final List<Ghost> drawnGhosts = new ArrayList<>();

    /** The open cards as last drawn, {x, y, width, height} on the screen: over the chips below them. */
    private final List<double[]> drawnOpen = new ArrayList<>();

    /** The ghost under the screen point, or null; one covered by an open card is not seen, nor clicked. */
    Ghost ghostAt(double screenX, double screenY) {
        for (double[] open : drawnOpen) {
            if (screenX >= open[0] && screenX <= open[0] + open[2] && screenY >= open[1] && screenY <= open[1] + open[3]) {
                return null;
            }
        }
        for (Ghost ghost : drawnGhosts) {
            if (screenX >= ghost.x() && screenX <= ghost.x() + ghost.width()
                    && screenY >= ghost.y() && screenY <= ghost.y() + ghost.height()) {
                return ghost;
            }
        }
        return null;
    }

    /** The point notes and linked cards of the focused card, sliding from where they are to around it. */
    private void drawLinkedElements(GraphView t, GraphicsContext g, Camera c) {
        drawnGhosts.clear();
        GraphView.Visual v = t.focus == null ? null : t.visuals.get(t.focus);
        if (v == null || t.focusProgress <= 0) {
            return;
        }
        List<LinkedElement> elements = new ArrayList<>();
        for (PointNote note : t.pointNotes) {
            if (note.linkedTo().contains(t.focus)) {
                elements.add(new LinkedElement(note.title(), v.x, v.y, false, note.elementId()));
            }
        }
        if (t.showLinks) {
            for (Edge link : t.graph.looseLinks()) {
                String other = link.source().equals(t.focus) ? link.target()
                        : link.target().equals(t.focus) ? link.source() : null;
                GraphView.Visual position = other == null ? null : t.visuals.get(other);
                if (position != null && offScreen(c, position, t.getWidth(), t.getHeight())) {
                    elements.add(new LinkedElement(t.cards.get(other).title(), position.x, position.y, false, null));
                }
            }
        }
        for (String title : t.ghosts.getOrDefault(t.focus, List.of())) {
            elements.add(new LinkedElement(title, v.x, v.y, true, null));
        }
        for (GraphView.NoteGhost note : t.noteGhosts.getOrDefault(t.focus, List.of())) {
            elements.add(new LinkedElement(note.title(), v.x, v.y, true, null, note.id()));
        }

        double eased = t.focusProgress * t.focusProgress * (3 - 2 * t.focusProgress);
        double w = NOTE_WIDTH * c.scale();
        double h = NOTE_HEIGHT * c.scale();
        g.setGlobalAlpha(eased);
        for (int i = 0; i < elements.size(); i++) {
            LinkedElement element = elements.get(i);
            double[] slot = slotOffset(i, t.heightOf(t.focus));
            double x = element.fromX() + (v.x + slot[0] - element.fromX()) * eased;
            double y = element.fromY() + (v.y + slot[1] - element.fromY()) * eased;
            double[] border = onBorder(v.x, v.y, x, y, t.heightOf(t.focus) / 2);
            g.setStroke(Palette.LINK);
            g.setLineWidth(1.2);
            g.setLineDashes(5, 5);
            g.strokeLine(c.screenX(x), c.screenY(y), c.screenX(border[0]), c.screenY(border[1]));
            g.setLineDashes((double[]) null);
            double px = c.screenX(x) - w / 2;
            double py = c.screenY(y) - h / 2;
            boolean postIt = element.noteId() != null;
            g.setFill(element.ghost() ? Palette.APP : Palette.PANEL);
            g.fillRoundRect(px, py, w, h, postIt ? 2 : 8, postIt ? 2 : 8);
            if (postIt) {
                // A ghost post-it: the yellow of a Nota, faded, with its corner turned.
                g.setFill(POST_IT.deriveColor(0, 1, 1, 0.28));
                g.fillRect(px, py, w, h);
            }
            g.setStroke(postIt ? POST_IT : element.ghost() ? Palette.TEXT_2 : Palette.LINK);
            if (element.ghost()) {
                // A ghost: a dashed suggestion that a click turns into a card.
                g.setLineDashes(4, 4);
                drawnGhosts.add(new Ghost(t.focus, element.title(), null, element.noteId(), px, py, w, h));
            } else if (element.elementId() != null) {
                drawnGhosts.add(new Ghost(t.focus, element.title(), element.elementId(), null, px, py, w, h));
            }
            if (postIt) {
                double fold = 10 * c.scale();
                g.strokeRect(px, py, w, h);
                g.setLineDashes((double[]) null);
                g.setFill(POST_IT.deriveColor(0, 1, 0.8, 0.55));
                g.fillPolygon(new double[]{px + w - fold, px + w, px + w - fold}, new double[]{py + h, py + h - fold, py + h - fold}, 3);
            } else {
                g.strokeRoundRect(px, py, w, h, 8, 8);
            }
            g.setLineDashes((double[]) null);
            double room = w - 16 * c.scale();
            if (element.ghost()) {
                // The X at the right dismisses the suggestion, as Recusar sugestão does.
                double arm = Math.min(h, 24 * c.scale()) * 0.18;
                double cx = px + w - h / 2;
                double cy = py + h / 2;
                g.setStroke(Palette.TEXT_2);
                g.setLineWidth(1.4);
                g.strokeLine(cx - arm, cy - arm, cx + arm, cy + arm);
                g.strokeLine(cx - arm, cy + arm, cx + arm, cy - arm);
                room -= h - 8 * c.scale();
            }
            text(g, element.ghost() ? "+ " + element.title() : element.title(), px + 8 * c.scale(), py + h / 2, room,
                    12 * c.scale(), false, Palette.TEXT, VPos.CENTER);
        }
        g.setGlobalAlpha(1);
    }

    /** The card whose connection handle is at the screen point, or null. */
    /** Where the handle that starts a connection sits: the right border, at the middle of the card or of the open Módulo. */
    private static double[] handle(GraphView t, CardData card, GraphView.Visual v) {
        if (showsExpanded(t, card) && ExpandedForms.applies(card)) {
            double[] size = ExpandedForms.size(card);
            return new double[]{v.x - Node.WIDTH / 2 + size[0], v.y - height(card) / 2 + size[1] / 2};
        }
        return new double[]{v.x + Node.WIDTH / 2, v.y};
    }

    String handleAt(GraphView t, Camera c, double screenX, double screenY) {
        if (t.level.compareTo(ZoomLevel.FAR) < 0) {
            return null;
        }
        for (CardData card : t.cards.values()) {
            GraphView.Visual v = t.visuals.get(card.id());
            double[] handle = v == null ? null : handle(t, card, v);
            if (v != null && Math.hypot(c.screenX(handle[0]) - screenX, c.screenY(handle[1]) - screenY) <= HANDLE_HIT_RADIUS) {
                return card.id();
            }
        }
        return null;
    }

    private void drawHandles(GraphView t, GraphicsContext g, Camera c) {
        if (t.level.compareTo(ZoomLevel.FAR) < 0) {
            return;
        }
        double radius = Math.max(5, 7 * c.scale());
        for (String id : java.util.Arrays.asList(t.hovered, t.selected, t.connectingFrom)) {
            GraphView.Visual v = id == null ? null : t.visuals.get(id);
            if (v != null && t.cards.containsKey(id)) {
                double[] handle = handle(t, t.cards.get(id), v);
                double x = c.screenX(handle[0]);
                double y = c.screenY(handle[1]);
                g.setFill(Palette.DONE);
                g.fillOval(x - radius, y - radius, 2 * radius, 2 * radius);
                g.setStroke(Palette.APP);
                g.setLineWidth(1.5);
                g.strokeOval(x - radius, y - radius, 2 * radius, 2 * radius);
            }
        }
    }

    private void drawConnectionInProgress(GraphView t, GraphicsContext g, Camera c) {
        GraphView.Visual from = t.connectingFrom == null ? null : t.visuals.get(t.connectingFrom);
        if (from == null || !t.linking) {
            return;
        }
        boolean invalid = t.dropTarget != null && !t.graph.canConnect(t.connectingFrom, t.dropTarget)
                && !t.graph.connected(t.connectingFrom, t.dropTarget);
        Color color = invalid ? Palette.BLOCKED : Palette.EDGE_HIGHLIGHT;
        double x1 = c.screenX(from.x + Node.WIDTH / 2);
        double y1 = c.screenY(from.y);
        g.setStroke(color);
        g.setFill(color);
        g.setLineWidth(2);
        g.strokeLine(x1, y1, t.mouseX, t.mouseY);
        drawArrowhead(g, x1, y1, t.mouseX, t.mouseY, 12);

        GraphView.Visual to = t.dropTarget == null ? null : t.visuals.get(t.dropTarget);
        if (to != null) {
            double w = Node.WIDTH * c.scale();
            double h = t.heightOf(t.dropTarget) * c.scale();
            double corner = Math.max(3, 16 * c.scale());
            g.setLineWidth(2.5);
            g.strokeRoundRect(c.screenX(to.x) - w / 2, c.screenY(to.y) - h / 2, w, h, corner, corner);
        }
    }

    /** Whether the screen point is on the card or less than the margin, in screen pixels, away from its edge. */
    boolean around(GraphView t, Camera c, String id, double screenX, double screenY, double margin) {
        CardData card = t.cards.get(id);
        GraphView.Visual v = t.visuals.get(id);
        if (card == null || v == null) {
            return false;
        }
        if (t.level == ZoomLevel.FARTHEST) {
            return Math.hypot(c.screenX(v.x) - screenX, c.screenY(v.y) - screenY) <= dotRadius(card) + 3 + margin;
        }
        double width = Node.WIDTH;
        double height = height(card);
        double half = height / 2;
        if (showsExpanded(t, card)) {
            double[] open = openSize(card);
            width = open[0];
            height = open[1];
        }
        double left = c.screenX(v.x - Node.WIDTH / 2);
        double top = c.screenY(v.y - half);
        double right = c.screenX(v.x - Node.WIDTH / 2 + width);
        double bottom = c.screenY(v.y - half + height);
        return screenX >= left - margin && screenX <= right + margin && screenY >= top - margin && screenY <= bottom + margin;
    }

    /** The card under the screen point, or null. */
    String cardAt(GraphView t, Camera c, double screenX, double screenY) {
        double worldX = c.worldX(screenX);
        double worldY = c.worldY(screenY);
        // An expanded card covers its neighbours, so it is found first.
        for (CardData card : t.cards.values()) {
            GraphView.Visual v = t.visuals.get(card.id());
            double[] open = v == null ? null : openSize(card);
            if (v != null && showsExpanded(t, card) && worldX >= v.x - Node.WIDTH / 2 && worldX <= v.x - Node.WIDTH / 2 + open[0]
                    && worldY >= v.y - height(card) / 2 && worldY <= v.y - height(card) / 2 + open[1]) {
                return card.id();
            }
        }
        String found = null;
        for (CardData card : t.cards.values()) {
            GraphView.Visual v = t.visuals.get(card.id());
            if (v == null) {
                continue;
            }
            if (t.level == ZoomLevel.FARTHEST) {
                double radius = dotRadius(card) + 3;
                if (Math.hypot(c.screenX(v.x) - screenX, c.screenY(v.y) - screenY) <= radius) {
                    found = card.id();
                }
            } else if (Math.abs(worldX - v.x) <= Node.WIDTH / 2 && Math.abs(worldY - v.y) <= height(card) / 2) {
                found = card.id();
            }
        }
        return found;
    }

    /** An open card only closes when all of it has left the screen, not when the middle of the closed card has. */
    private static boolean openOffScreen(Camera c, GraphView.Visual v, CardData card, double width, double height) {
        double[] box = openBox(c, v, card);
        return box[0] > width || box[1] > height || box[0] + box[2] < 0 || box[1] + box[3] < 0;
    }

    /** Where an open card is drawn on the screen, {x, y, width, height}: from the top left corner of the closed card. */
    private static double[] openBox(Camera c, GraphView.Visual v, CardData card) {
        double[] size = openSize(card);
        return new double[]{c.screenX(v.x - Node.WIDTH / 2), c.screenY(v.y - height(card) / 2),
                size[0] * c.scale(), size[1] * c.scale()};
    }

    private boolean offScreen(Camera c, GraphView.Visual v, double width, double height) {
        double gap = Math.max(20, Node.WIDTH * c.scale());
        double x = c.screenX(v.x);
        double y = c.screenY(v.y);
        return x < -gap || y < -gap || x > width + gap || y > height + gap;
    }

    // Arrows: straight in the radial and force layouts. In the dependency layout, curved when the
    // parent has several children or the child has several parents; otherwise straight.

    /**
     * How strong an arrow is drawn, 0 when it is not drawn at all: the click asks the same, so an
     * arrow that is not seen is never the one under the mouse.
     */
    private double arrowOpacity(GraphView t, Camera c, Edge a, double width, double height) {
        if (!t.showConnections) {
            return 0;
        }
        String focus = t.hovered != null ? t.hovered : t.selected;
        boolean highlight = focus != null && (a.source().equals(focus) || a.target().equals(focus));
        if (t.level == ZoomLevel.FARTHEST && !highlight) {
            return 0;
        }
        GraphView.Visual o = t.visuals.get(a.source());
        GraphView.Visual d = t.visuals.get(a.target());
        if (o == null || d == null || segmentOffScreen(c, o, d, width, height)) {
            return 0;
        }
        boolean ofFocusedCard = touches(a, t.focus) || touches(a, t.selected) || touches(a, t.hovered);
        return ofFocusedCard || t.level == ZoomLevel.FARTHEST ? 1 : Math.min(
                closeness(c.screenX(o.x), c.screenY(o.y), width, height),
                closeness(c.screenX(d.x), c.screenY(d.y), width, height));
    }

    /** Whether a link is drawn: near enough, with both of its cards on the screen. */
    private boolean linkShown(GraphView t, Camera c, GraphView.Visual o, GraphView.Visual d, double width, double height) {
        return t.showLinks && t.level == ZoomLevel.NEAR && o != null && d != null
                && !offScreen(c, o, width, height) && !offScreen(c, d, width, height);
    }

    private void drawConnections(GraphView t, GraphicsContext g, Camera c, double width, double height) {
        boolean dots = t.level == ZoomLevel.FARTHEST;
        String focus = t.hovered != null ? t.hovered : t.selected;
        double base = t.parameters().arrowWidth;
        double thickness = Math.clamp(base * c.scale(), base * 0.45, base * 1.2);
        for (Edge a : t.connections()) {
            boolean highlight = focus != null && (a.source().equals(focus) || a.target().equals(focus));
            GraphView.Visual o = t.visuals.get(a.source());
            GraphView.Visual d = t.visuals.get(a.target());
            double opacity = arrowOpacity(t, c, a, width, height);
            if (opacity <= 0) {
                continue;
            }
            if (t.faded.contains(a.source()) || t.faded.contains(a.target())) {
                opacity *= FADED;
            }
            g.setGlobalAlpha(opacity);
            boolean proposed = t.proposed(a);
            Color color = proposed ? t.proposedColor(a) : highlight ? Palette.EDGE_HIGHLIGHT : Palette.EDGE;
            g.setStroke(color);
            g.setFill(color);
            g.setLineWidth(highlight ? thickness + 0.8 : thickness);
            if (proposed) {
                g.setLineDashes(7, 5);
            }
            drawArrow(t, g, c, a, o, d, dots);
            g.setLineDashes((double[]) null);
        }
        g.setGlobalAlpha(1);
    }

    private static boolean touches(Edge edge, String id) {
        return id != null && (edge.source().equals(id) || edge.target().equals(id));
    }

    /**
     * 1 on screen, fading to 0 three quarters of a screen away. Up close, a connection fades
     * out with its farthest end, so distant cards do not clutter what is being looked at.
     */
    static double closeness(double x, double y, double width, double height) {
        double outsideX = Math.max(0, Math.max(-x, x - width));
        double outsideY = Math.max(0, Math.max(-y, y - height));
        return Math.max(0, 1 - Math.hypot(outsideX, outsideY) / (0.75 * Math.max(width, height)));
    }

    private boolean segmentOffScreen(Camera c, GraphView.Visual o, GraphView.Visual d, double width, double height) {
        double gap = Node.WIDTH * c.scale();
        double ax = c.screenX(o.x);
        double bx = c.screenX(d.x);
        double ay = c.screenY(o.y);
        double by = c.screenY(d.y);
        return Math.max(ax, bx) < -gap || Math.min(ax, bx) > width + gap
                || Math.max(ay, by) < -gap || Math.min(ay, by) > height + gap;
    }

    /**
     * The connection or link drawn under this point, within a few pixels of its line, or null:
     * {connection, source, target}, with connection "1" for an arrow and "0" for a dashed link.
     */
    String[] edgeAt(GraphView t, Camera c, double screenX, double screenY) {
        double best = EDGE_REACH;
        String[] found = null;
        boolean dots = t.level == ZoomLevel.FARTHEST;
        for (Edge a : t.connections()) {
            GraphView.Visual o = t.visuals.get(a.source());
            GraphView.Visual d = t.visuals.get(a.target());
            if (arrowOpacity(t, c, a, t.getWidth(), t.getHeight()) <= 0) {
                continue;
            }
            double[] p = arrowEnds(t, c, a, o, d, dots);
            double distance = p[4] == 0
                    ? toSegment(screenX, screenY, p[0], p[1], p[2], p[3])
                    : toCurve(screenX, screenY, p[0], p[1], p[2], p[3], p[5]);
            if (distance < best) {
                best = distance;
                found = new String[]{"1", a.source(), a.target()};
            }
        }
        if (found != null) {
            return found;
        }
        for (Edge a : t.graph.looseLinks()) {
            GraphView.Visual o = t.visuals.get(a.source());
            GraphView.Visual d = t.visuals.get(a.target());
            if (linkShown(t, c, o, d, t.getWidth(), t.getHeight())) {
                double distance = toSegment(screenX, screenY,
                        c.screenX(o.x), c.screenY(o.y), c.screenX(d.x), c.screenY(d.y));
                if (distance < best) {
                    best = distance;
                    found = new String[]{"0", a.source(), a.target()};
                }
            }
        }
        return found;
    }

    private static final double EDGE_REACH = 6;

    private static double toSegment(double x, double y, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double length = dx * dx + dy * dy;
        double s = length == 0 ? 0 : Math.clamp(((x - x1) * dx + (y - y1) * dy) / length, 0, 1);
        return Math.hypot(x - (x1 + s * dx), y - (y1 + s * dy));
    }

    private static double toCurve(double x, double y, double x1, double y1, double x2, double y2, double gap) {
        double[] xs = {x1, x1 + gap, x2 - gap, x2};
        double[] ys = {y1, y1, y2, y2};
        double best = Double.MAX_VALUE;
        double previousX = x1;
        double previousY = y1;
        for (int i = 1; i <= 24; i++) {
            double s = i / 24.0;
            double u = 1 - s;
            double px = u * u * u * xs[0] + 3 * u * u * s * xs[1] + 3 * u * s * s * xs[2] + s * s * s * xs[3];
            double py = u * u * u * ys[0] + 3 * u * u * s * ys[1] + 3 * u * s * s * ys[2] + s * s * s * ys[3];
            best = Math.min(best, toSegment(x, y, previousX, previousY, px, py));
            previousX = px;
            previousY = py;
        }
        return best;
    }

    /** Where an arrow starts and ends on screen: {x1, y1, x2, y2, curved (0 or 1), gap of the curve}. */
    private double[] arrowEnds(GraphView t, Camera c, Edge a,
                               GraphView.Visual o, GraphView.Visual d, boolean fromCenters) {
        List<String> siblings = t.graph.dependentsOf(a.source());
        List<String> parents = t.graph.dependenciesOf(a.target());
        boolean horizontal = t.layout.curvesConnections() && d.x > o.x;
        boolean curved = horizontal && (siblings.size() >= 2 || parents.size() >= 2);
        double sx;
        double sy;
        double ex;
        double ey;
        if (fromCenters) {
            sx = o.x;
            sy = o.y;
            ex = d.x;
            ey = d.y;
        } else if (horizontal) {
            CardData from = t.cards.get(a.source());
            CardData to = t.cards.get(a.target());
            boolean fromOpen = from != null && showsExpanded(t, from) && ExpandedForms.applies(from);
            boolean toOpen = to != null && showsExpanded(t, to) && ExpandedForms.applies(to);
            sx = fromOpen ? o.x - Node.WIDTH / 2 + ExpandedForms.size(from)[0] : o.x + Node.WIDTH / 2;
            sy = fromOpen && curved ? o.y - height(from) / 2 + ExpandedForms.size(from)[1] / 2 : o.y;
            ex = d.x - Node.WIDTH / 2;
            ey = toOpen && curved ? d.y - height(to) / 2 + ExpandedForms.size(to)[1] / 2 : d.y;
            // A straight arrow stays level: it meets the side of an open card at the height of the other one.
            if (!curved && toOpen && fromOpen) {
                double[] heights = levelBetween(o.y - height(from) / 2, ExpandedForms.size(from)[1],
                        d.y - height(to) / 2, ExpandedForms.size(to)[1]);
                sy = heights[0];
                ey = heights[1];
            } else if (!curved && toOpen) {
                ey = level(sy, d.y - height(to) / 2, ExpandedForms.size(to)[1]);
            } else if (!curved && fromOpen) {
                sy = level(ey, o.y - height(from) / 2, ExpandedForms.size(from)[1]);
            }
        } else {
            double[] output = onBorder(o.x, o.y, d.x, d.y, t.heightOf(a.source()) / 2);
            double[] arrival = onBorder(d.x, d.y, o.x, o.y, t.heightOf(a.target()) / 2);
            sx = output[0];
            sy = output[1];
            ex = arrival[0];
            ey = arrival[1];
        }
        double x1 = c.screenX(sx);
        double x2 = c.screenX(ex);
        return new double[]{x1, c.screenY(sy), x2, c.screenY(ey), curved ? 1 : 0,
                Math.max(30 * c.scale(), (x2 - x1) / 2)};
    }

    /**
     * Where a straight arrow leaves one open card and reaches another: level across the heights
     * both sides share, or, with none shared, as close to level as the two sides allow.
     *
     * @return {height on the side it leaves, height on the side it reaches}
     */
    static double[] levelBetween(double fromTop, double fromHeight, double toTop, double toHeight) {
        double top = Math.max(fromTop, toTop);
        double bottom = Math.min(fromTop + fromHeight, toTop + toHeight);
        double middle = top <= bottom ? (top + bottom) / 2 : (fromTop + fromHeight / 2 + toTop + toHeight / 2) / 2;
        double from = level(middle, fromTop, fromHeight);
        return new double[]{from, level(from, toTop, toHeight)};
    }

    /** The height y kept on the side of an open card, away from its rounded corners. */
    private static double level(double y, double top, double height) {
        double margin = Math.min(24, height / 2);
        return Math.clamp(y, top + margin, top + height - margin);
    }

    private void drawArrow(GraphView t, GraphicsContext g, Camera c, Edge a,
                              GraphView.Visual o, GraphView.Visual d, boolean fromCenters) {
        // An open Módulo keeps the arrows on its own border, at the middle of its height (D-95); a curve
        // leaves from the middle of its border, a straight arrow stays level, at the height of the card.
        double[] ends = arrowEnds(t, c, a, o, d, fromCenters);
        double x1 = ends[0];
        double y1 = ends[1];
        double x2 = ends[2];
        double y2 = ends[3];
        boolean curved = ends[4] == 1;
        double head = fromCenters ? 0 : Math.clamp(11 * c.scale(), 5, 13) * Math.max(1, t.parameters().arrowWidth / 2.2);
        double lineEnd = head * LINE_STOP;
        if (!curved) {
            double length = Math.max(1, Math.hypot(x2 - x1, y2 - y1));
            double keep = Math.max(0, 1 - lineEnd / length);
            g.strokeLine(x1, y1, x1 + (x2 - x1) * keep, y1 + (y2 - y1) * keep);
            if (!fromCenters) {
                drawArrowhead(g, x1, y1, x2, y2, head);
            }
            return;
        }

        double gap = Math.max(30 * c.scale(), (x2 - x1) / 2);
        double[] xs = {x1, x1 + gap, x2 - gap, x2};
        double[] ys = {y1, y1, y2, y2};
        double[] lineX = subcurve(xs, parameterAtDistance(xs, ys, lineEnd));
        double[] lineY = subcurve(ys, parameterAtDistance(xs, ys, lineEnd));

        double fromCenter = Math.hypot((x1 + x2) / 2 - viewWidth / 2, (y1 + y2) / 2 - viewHeight / 2)
                / (Math.hypot(viewWidth, viewHeight) / 2);
        boolean smooth = t.level.compareTo(ZoomLevel.MEDIUM) >= 0
                || (fromCenter < smoothZone && smoothCurvesLeft > 0);
        if (!smooth) {
            int segments = (int) Math.round(MAX_LINE_SEGMENTS
                    - (MAX_LINE_SEGMENTS - minLineSegments) * Math.min(1, fromCenter));
            strokeCurveAsLines(g, lineX[0], lineY[0], lineX[1], lineY[1], lineX[2], lineY[2], lineX[3], lineY[3], segments);
        } else {
            smoothCurvesLeft--;
            g.beginPath();
            g.moveTo(lineX[0], lineY[0]);
            g.bezierCurveTo(lineX[1], lineY[1], lineX[2], lineY[2], lineX[3], lineY[3]);
            g.stroke();
        }
        if (!fromCenters) {
            // The head points along the curve as it enters the head, not along the final tangent.
            double atBase = parameterAtDistance(xs, ys, head);
            drawArrowhead(g, subcurve(xs, atBase)[3], subcurve(ys, atBase)[3], x2, y2, head);
        }
    }

    /** The curve parameter whose point is this far from the end of the curve (0 if the curve is shorter). */
    static double parameterAtDistance(double[] xs, double[] ys, double distance) {
        if (distance <= 0) {
            return 1;
        }
        double low = 0;
        double high = 1;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2;
            double dx = subcurve(xs, middle)[3] - xs[3];
            double dy = subcurve(ys, middle)[3] - ys[3];
            if (Math.hypot(dx, dy) > distance) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return low;
    }

    /** One coordinate of the first part of a cubic curve, cut at parameter t (de Casteljau). */
    static double[] subcurve(double[] p, double t) {
        double p01 = p[0] + (p[1] - p[0]) * t;
        double p12 = p[1] + (p[2] - p[1]) * t;
        double p23 = p[2] + (p[3] - p[2]) * t;
        double p012 = p01 + (p12 - p01) * t;
        double p123 = p12 + (p23 - p12) * t;
        return new double[]{p[0], p01, p012, p012 + (p123 - p012) * t};
    }

    private static void drawArrowhead(GraphicsContext g, double fromX, double fromY, double x, double y, double size) {
        double angle = Math.atan2(y - fromY, x - fromX);
        double spread = 0.45;
        g.fillPolygon(
                new double[]{x, x - size * Math.cos(angle - spread), x - size * Math.cos(angle + spread)},
                new double[]{y, y - size * Math.sin(angle - spread), y - size * Math.sin(angle + spread)},
                3);
    }

    /** Where the line from the center (ax, ay) toward (bx, by) crosses the card border. */
    private static double[] onBorder(double ax, double ay, double bx, double by, double halfHeight) {
        double dx = bx - ax;
        double dy = by - ay;
        if (dx == 0 && dy == 0) {
            return new double[]{ax, ay};
        }
        double t = Math.min(
                dx == 0 ? Double.MAX_VALUE : Node.WIDTH / 2 / Math.abs(dx),
                dy == 0 ? Double.MAX_VALUE : halfHeight / Math.abs(dy));
        return new double[]{ax + dx * t, ay + dy * t};
    }

    /** Separate short lines are much faster than one stroked curve; from afar they look the same. */
    private static void strokeCurveAsLines(GraphicsContext g, double x0, double y0, double x1, double y1,
                                           double x2, double y2, double x3, double y3, int segments) {
        double previousX = x0;
        double previousY = y0;
        for (int i = 1; i <= segments; i++) {
            double t = (double) i / segments;
            double u = 1 - t;
            double x = u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3;
            double y = u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3;
            g.strokeLine(previousX, previousY, x, y);
            previousX = x;
            previousY = y;
        }
    }

    /**
     * Only links with both ends on screen: the ones leading off screen would just cross the view. A link
     * of two cards an arrow joins is not drawn: the arrow is.
     */
    private void drawLinks(GraphView t, GraphicsContext g, Camera c, double width, double height) {
        g.setStroke(Palette.LINK);
        g.setLineWidth(1.4);
        g.setLineDashes(6, 6);
        for (Edge a : t.graph.looseLinks()) {
            GraphView.Visual o = t.visuals.get(a.source());
            GraphView.Visual d = t.visuals.get(a.target());
            // A link between two cards on the screen is a dashed line, the focused card's too; a chip
            // around the focused card stands only for a linked card off the screen.
            if (linkShown(t, c, o, d, width, height)) {
                g.strokeLine(c.screenX(o.x), c.screenY(o.y), c.screenX(d.x), c.screenY(d.y));
            }
        }
        g.setLineDashes((double[]) null);
    }


    // Cards

    private double dotRadius(CardData card) {
        return 3 + 9 * card.weight();
    }

    /** The card being dragged to another column: raised a little, with a soft shadow under it, over everything. */
    private void drawLifted(GraphView t, GraphicsContext g, Camera c) {
        CardData card = t.lifted == null ? null : t.cards.get(t.lifted);
        GraphView.Visual v = card == null ? null : t.visuals.get(card.id());
        if (v == null || showsExpanded(t, card)) {
            return;
        }
        double e = c.scale();
        GraphView.Visual raised = new GraphView.Visual(new Point(v.x, v.y - LIFT / e));
        if (t.level != ZoomLevel.FARTHEST) {
            double w = Node.WIDTH * e;
            double h = height(card) * e;
            double corner = Math.max(3, 16 * e);
            g.save();
            g.setEffect(new DropShadow(BlurType.GAUSSIAN, Palette.SHADOW_STRONG, 24, 0, 0, LIFT + 4));
            g.setFill(Palette.PANEL);
            g.fillRoundRect(c.screenX(raised.x) - w / 2, c.screenY(raised.y) - h / 2, w, h, corner, corner);
            g.restore();
        }
        drawCard(t, g, c, card, raised, t.level);
    }

    private void drawCard(GraphView t, GraphicsContext g, Camera c, CardData card,
                              GraphView.Visual v, ZoomLevel renderLevel) {
        double cx = c.screenX(v.x);
        double cy = c.screenY(v.y);
        boolean selected = t.isSelected(card.id());
        ShapePainter painter = ShapePainters.of(card.look());
        if (renderLevel == ZoomLevel.FARTHEST) {
            double r = dotRadius(card);
            if (painter != null && painter.paintDot(pen.use(g), card, cx, cy, r, selected)) {
                return;
            }
            g.setFill(card.stateColor());
            g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
            if (selected) {
                g.setStroke(Palette.ACCENT);
                g.setLineWidth(1.5);
                g.strokeOval(cx - r - 2, cy - r - 2, 2 * r + 4, 2 * r + 4);
            }
            return;
        }

        double e = c.scale();
        double w = Node.WIDTH * e;
        double h = height(card) * e;
        double x = cx - w / 2;
        double y = cy - h / 2;
        if (painter != null) {
            painter.paint(pen.use(g), card, new Frame(x, y, w, h, e, renderLevel, selected, renderLevel == t.level,
                    t.revealed.contains(card.id()), (owner, kind, index, cx0, cy0, cw, ch) -> {
                        Control control = new Control(owner == null ? card.id() : owner, kind, index, cx0, cy0, cw, ch);
                        controls.add(control);
                        return control.contains(t.mouseX, t.mouseY);
                    }));
            return;
        }
        if (renderLevel != ZoomLevel.FAR) {
            g.setFill(Palette.alpha(Palette.VEIL, 0.05));
            double corner = Math.max(3, 16 * e);
            g.fillRoundRect(x - 2, y - 2, w + 4, h + 4, corner + 3, corner + 3);
        }
        drawBody(g, card, x, y, w, h, e, selected, renderLevel != ZoomLevel.FAR);

        double margin = 14 * e;
        double usableWidth = w - 2 * margin;
        double barY = y + h - 14 * e;
        if (card.showsProgress()) {
            drawBar(g, x + margin, barY, usableWidth, Math.max(2, 5 * e), card.progress());
        }

        switch (renderLevel) {
            // Up to the middle of a short card, above the bar in a full one.
            case MEDIUM -> text(g, card.title(), x + margin, y + Math.min(42 * e, h / 2), usableWidth,
                    21 * e, true, Palette.TEXT, VPos.CENTER);
            case NEAR -> {
                drawFullCard(t, g, card, x, y, w, margin, e, renderLevel == t.level, false);
                if (!card.tasks().isEmpty()) {
                    text(g, card.tasksDone() + "/" + card.tasks().size(), x + w - margin - 28 * e, y + 82 * e,
                            30 * e, 10.5 * e, false, Palette.TEXT_2, VPos.CENTER);
                } else if (card.headline() != null) {
                    drawHeadline(g, card.headline(), x + margin, y + HEADLINE_ROW * e, usableWidth, e);
                }
            }
            default -> {
            }
        }
    }

    /**
     * The card opened downwards with everything it holds: every task, then the other properties,
     * then the progress. It keeps the card's top and width and covers the cards below it.
     */
    private void drawExpanded(GraphView t, GraphicsContext g, Camera c, CardData card, GraphView.Visual v) {
        double e = c.scale();
        if (ExpandedForms.applies(card)) {
            // The Módulo, the Vídeo, the Atividade and the Nota open to the right and down, from their own
            // top left corner (D-95, D-106).
            double[] size = ExpandedForms.size(card);
            double mx = c.screenX(v.x) - Node.WIDTH * e / 2;
            double my = c.screenY(v.y) - height(card) * e / 2;
            double shade = ExpandedForms.shadowLeft(card) * e;
            g.setFill(Palette.SHADOW_SOFT);
            g.fillRoundRect(mx + shade - 3, my + 2, size[0] * e - shade + 6, size[1] * e + 8, 22, 22);
            ExpandedForms.paint(pen.use(g), card, new Frame(mx, my, size[0] * e, size[1] * e, e, ZoomLevel.NEAR,
                    t.isSelected(card.id()), true, false, (owner, kind, index, cx0, cy0, cw, ch) -> {
                        Control control = new Control(owner == null ? card.id() : owner, kind, index, cx0, cy0, cw, ch);
                        controls.add(control);
                        return control.contains(t.mouseX, t.mouseY);
                    }));
            return;
        }
        double w = Node.WIDTH * e;
        double h = expandedHeight(card) * e;
        double x = c.screenX(v.x) - w / 2;
        double y = c.screenY(v.y) - height(card) * e / 2;
        double corner = Math.max(3, 16 * e);
        g.setFill(Palette.SHADOW_SOFT);
        g.fillRoundRect(x - 3, y + 2, w + 6, h + 8, corner + 6, corner + 6);
        drawBody(g, card, x, y, w, h, e, t.isSelected(card.id()), true);

        double margin = 14 * e;
        drawFullCard(t, g, card, x, y, w, margin, e, true, true);

        double row = y + (TASKS_TOP + card.tasks().size() * OPEN_ROW - OPEN_ROW / 2 + ROW / 2) * e;
        List<CardData.Detail> plainDetails = card.details().stream().filter(d -> d.section() == null).toList();
        if (!plainDetails.isEmpty()) {
            double rule = row - ROW / 2 * e + DETAILS_GAP / 2 * e;
            g.setStroke(Palette.BORDER);
            g.setLineWidth(1);
            g.strokeLine(x + margin, rule, x + w - margin, rule);
            row += DETAILS_GAP * e;
            double labelWidth = (w - 2 * margin) * 0.42;
            for (CardData.Detail detail : plainDetails) {
                if (detail.value() == null) {
                    // A free text, without a name: it takes the whole line.
                    text(g, detail.label(), x + margin, row, w - 2 * margin, 11.5 * e, false, Palette.TEXT, VPos.CENTER);
                    row += ROW * e;
                    continue;
                }
                text(g, detail.label(), x + margin, row, labelWidth - 6 * e, 11 * e, false, Palette.TEXT_2, VPos.CENTER);
                text(g, detail.value(), x + margin + labelWidth, row, w - 2 * margin - labelWidth, 11.5 * e,
                        false, Palette.TEXT, VPos.CENTER);
                row += ROW * e;
            }
        }
        // The blocks of the screens: a line across, the heading, then each line with its icon.
        double top = row - ROW / 2 * e;
        String section = null;
        for (int index = 0; index < card.details().size(); index++) {
            CardData.Detail detail = card.details().get(index);
            if (detail.section() == null) {
                continue;
            }
            if (!detail.section().equals(section)) {
                section = detail.section();
                g.setStroke(Palette.BORDER);
                g.setLineWidth(1);
                g.strokeLine(x, top + 4 * e, x + w, top + 4 * e);
                text(g, section, x + margin, top + 20 * e, w - 2 * margin, 11 * e, false, Palette.TEXT_2, VPos.CENTER);
                top += SECTION_HEAD * e;
            }
            if (detail.image() != null || "video".equals(detail.icon())) {
                // A video: the thumbnail, then the title and, below, the channel and the date.
                double thumbW = 64 * e;
                double thumbH = 36 * e;
                double thumbY = top + 2 * e;
                if (detail.link() != null) {
                    controls.add(new Control(card.id(), Control.Kind.LINK, index, x + margin - 4 * e, top,
                            w - 2 * margin + 8 * e, (VIDEO_ITEM - 4) * e));
                }
                javafx.scene.image.Image picture = detail.image() == null ? null : picture(t, detail.image());
                g.setFill(Palette.MEDIA_WELL);
                g.fillRoundRect(x + margin, thumbY, thumbW, thumbH, 6 * e, 6 * e);
                if (picture != null && picture.getProgress() >= 1 && !picture.isError()) {
                    g.drawImage(picture, x + margin, thumbY, thumbW, thumbH);
                } else {
                    double cx = x + margin + thumbW / 2;
                    double cy = thumbY + thumbH / 2;
                    g.setFill(Palette.TEXT_2);
                    g.fillPolygon(new double[]{cx - 4 * e, cx - 4 * e, cx + 6 * e},
                            new double[]{cy - 6 * e, cy + 6 * e, cy}, 3);
                }
                double textX = x + margin + thumbW + 10 * e;
                double room = x + w - margin - textX;
                text(g, detail.label(), textX, top + 12 * e, room, 12 * e, false, Palette.TEXT, VPos.CENTER);
                if (detail.value() != null) {
                    text(g, detail.value(), textX, top + 29 * e, room, 10 * e, false, Palette.TEXT_2, VPos.CENTER);
                }
                top += VIDEO_ITEM * e;
                continue;
            }
            if (detail.link() != null) {
                controls.add(new Control(card.id(), Control.Kind.LINK, index, x + margin - 4 * e, top,
                        w - 2 * margin + 8 * e, (ITEM - 2) * e));
            }
            if (detail.ghost()) {
                g.setGlobalAlpha(0.45);
            }
            detailIcon(g, detail.icon(), x + margin, top + 3 * e, 14 * e);
            text(g, detail.label(), x + margin + 22 * e, top + 9 * e, w - 2 * margin - 22 * e, 12.5 * e, false,
                    Palette.TEXT, VPos.CENTER);
            if (detail.value() != null) {
                text(g, detail.value(), x + margin + 22 * e, top + 23 * e, w - 2 * margin - 22 * e, 10 * e, false,
                        Palette.TEXT_2, VPos.CENTER);
            }
            g.setGlobalAlpha(1);
            top += ITEM * e;
        }
        // The foot: a line across, then the progress with the count beside it.
        double footY = y + h - 16 * e;
        if (card.showsProgress() || !card.tasks().isEmpty()) {
            g.setStroke(Palette.BORDER);
            g.setLineWidth(1);
            g.strokeLine(x, y + h - FOOTER * e + 4 * e, x + w, y + h - FOOTER * e + 4 * e);
        }
        double countWidth = card.tasks().isEmpty() ? 0 : 34 * e;
        if (card.showsProgress()) {
            drawBar(g, x + margin, footY - 2 * e, w - 2 * margin - countWidth, Math.max(2, 4 * e), card.progress());
        }
        if (!card.tasks().isEmpty()) {
            text(g, card.tasksDone() + "/" + card.tasks().size(), x + w - margin - countWidth + 8 * e, footY,
                    countWidth, 10.5 * e, false, Palette.TEXT_2, VPos.CENTER);
        }
    }

    /** The pictures of the details, such as thumbnails, loaded once and away from the drawing. */
    private final java.util.Map<String, javafx.scene.image.Image> pictures = new java.util.HashMap<>();

    private javafx.scene.image.Image picture(GraphView t, String uri) {
        return pictures.computeIfAbsent(uri, address -> {
            javafx.scene.image.Image image = new javafx.scene.image.Image(address, 128, 72, false, true, true);
            // Drawn again once it has arrived.
            image.progressProperty().addListener((o, a, b) -> {
                if (b.doubleValue() >= 1) {
                    t.markDirty();
                }
            });
            return image;
        });
    }

    private static final java.util.Map<String, String> DETAIL_ICONS = java.util.Map.of(
            "calendar", "M19 4H5C3.9 4 3 4.9 3 6V20C3 21.1 3.9 22 5 22H19C20.1 22 21 21.1 21 20V6C21 4.9 20.1 4 19 4Z M16 2V6M8 2V6M3 10H21",
            "document", "M14.5 2H6C4.9 2 4 2.9 4 4V20C4 21.1 4.9 22 6 22H18C19.1 22 20 21.1 20 20V7.5L14.5 2Z M14 2V8H20M16 13H8M16 17H8",
            "tag", "M20.59 13.41L13.42 20.58C13.03 20.97 12.4 20.97 12.01 20.58L2 10.58V2H10.59L20.59 12C20.98 12.39 20.98 13.02 20.59 13.41Z M7 7H7.01",
            "book", "M4 19.5V4.5C4 3.12 5.12 2 6.5 2H20V22H6.5C5.12 22 4 20.88 4 19.5ZM4 19.5C4 18.12 5.12 17 6.5 17H20",
            "play", "M7 4.5V19.5L19.5 12Z",
            "link", "M10 13A5 5 0 0 0 17.54 13.54L20.54 10.54A5 5 0 0 0 13.46 3.46L11.75 5.16M14 11A5 5 0 0 0 6.46 10.46L3.46 13.46A5 5 0 0 0 10.54 20.54L12.24 18.84");

    private static void detailIcon(GraphicsContext g, String name, double x, double y, double size) {
        detailIcon(g, name, x, y, size, Palette.TEXT_2);
    }

    private static void detailIcon(GraphicsContext g, String name, double x, double y, double size, Color color) {
        String path = name == null ? null : DETAIL_ICONS.get(name);
        if (path == null) {
            return;
        }
        g.save();
        g.translate(x, y);
        g.scale(size / 24, size / 24);
        g.setStroke(color);
        g.setLineWidth(2);
        g.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        g.setLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        g.beginPath();
        g.appendSVGPath(path);
        g.stroke();
        g.restore();
    }

    /** The card's shape: the state stripe, the body, the border and the error marks. */
    private static final int ARC_STEPS = 6;
    private static final double INSET = 0.5;
    private final double[] bandX = new double[2 * ARC_STEPS + 6];
    private final double[] bandY = new double[2 * ARC_STEPS + 6];

    /**
     * The top band of a rounded card, of the given height, following the rounded corners.
     * Drawn as a polygon so no clip is needed, which would slow down a graph with many cards.
     */
    private void fillTopBand(GraphicsContext g, double x, double y, double w, double height, double radius) {
        // Half a pixel inside the card, so the smoothed edge of the band does not spill past the card's own.
        x += INSET;
        y += INSET;
        w -= 2 * INSET;
        height -= INSET;
        radius -= INSET;
        double bottom = y + height;
        int n = 0;
        // Left corner, from the band's bottom edge up to the top, then the right corner down again.
        bandX[n] = x + cornerInset(radius, height);
        bandY[n++] = bottom;
        for (int i = 0; i <= ARC_STEPS; i++) {
            double angle = Math.PI + Math.PI / 2 * i / ARC_STEPS;
            double py = y + radius + radius * Math.sin(angle);
            if (py <= bottom) {
                bandX[n] = x + radius + radius * Math.cos(angle);
                bandY[n++] = py;
            }
        }
        for (int i = 0; i <= ARC_STEPS; i++) {
            double angle = -Math.PI / 2 + Math.PI / 2 * i / ARC_STEPS;
            double py = y + radius + radius * Math.sin(angle);
            if (py <= bottom) {
                bandX[n] = x + w - radius + radius * Math.cos(angle);
                bandY[n++] = py;
            }
        }
        bandX[n] = x + w - cornerInset(radius, height);
        bandY[n++] = bottom;
        g.fillPolygon(bandX, bandY, n);
    }

    /** How far in from the side the rounded corner is, at that height below the top. */
    private static double cornerInset(double radius, double height) {
        if (height >= radius) {
            return 0;
        }
        double up = radius - height;
        return radius - Math.sqrt(radius * radius - up * up);
    }

    private void drawBody(GraphicsContext g, CardData card, double x, double y, double w, double h, double e,
                          boolean selected, boolean bordered) {
        double corner = Math.max(3, 16 * e);
        double strip = Math.max(2, 4 * e);
        // The body first, then only the band of the stripe over it. Laying the body over a colored
        // card would show the color through the body while the card fades between zoom levels.
        g.setFill(Palette.PANEL);
        g.fillRoundRect(x, y, w, h, corner, corner);
        g.setFill(card.stateColor());
        fillTopBand(g, x, y, w, strip, corner / 2);

        if (selected || bordered) {
            g.setStroke(selected ? Palette.ACCENT : Palette.BORDER);
            g.setLineWidth(selected ? 2 : 1);
            g.strokeRoundRect(x, y, w, h, corner, corner);
        }
        if (card.inError()) {
            // The system's error state: faint red over the card, dashed red border.
            g.setFill(Palette.ERROR_TINT);
            g.fillRoundRect(x, y, w, h, corner, corner);
            g.setStroke(Palette.BLOCKED);
            g.setLineWidth(1.6);
            g.setLineDashes(6, 5);
            g.strokeRoundRect(x, y, w, h, corner, corner);
            g.setLineDashes((double[]) null);
        }
    }

    /**
     * Title, header buttons and tasks of the card up close. Collapsed it shows the first two tasks still to do.
     *
     * @param interactive whether the buttons and checkboxes can be clicked; false while the card fades out
     */
    private void drawFullCard(GraphView t, GraphicsContext g, CardData card, double x, double y, double w,
                              double margin, double e, boolean interactive, boolean expanded) {
        double buttonsWidth = drawHeaderButtons(t, g, card, x + w - margin, y + 28 * e, e, interactive, expanded);
        if (interactive && !card.isFile()) {
            // Where the title is: a second slow click there renames the card, open or not.
            controls.add(new Control(card.id(), Control.Kind.TITLE, -1, x + margin - 4 * e, y + 16 * e,
                    w - 2 * margin - buttonsWidth + 4 * e, 24 * e));
        }
        text(g, card.title(), x + margin, y + 28 * e, w - 2 * margin - buttonsWidth, 15 * e, true, Palette.TEXT, VPos.CENTER);
        List<CardData.Task> tasks = card.tasks();
        List<Integer> shown = expanded ? java.util.stream.IntStream.range(0, tasks.size()).boxed().toList()
                : collapsedTasks(tasks);
        for (int row = 0; row < shown.size(); row++) {
            drawTask(t, g, card, shown.get(row), x + margin, y + (TASKS_TOP + row * (expanded ? OPEN_ROW : ROW)) * e,
                    w - 2 * margin, e, interactive, expanded);
        }
    }

    /**
     * The tasks a collapsed card shows, by index: the first two still to do, so a task marked done
     * gives its place to the next one; with fewer than two left, the done ones fill the rest.
     */
    static List<Integer> collapsedTasks(List<CardData.Task> tasks) {
        List<Integer> shown = new ArrayList<>();
        for (int pass = 0; pass < 2 && shown.size() < 2; pass++) {
            for (int i = 0; i < tasks.size() && shown.size() < 2; i++) {
                if (tasks.get(i).done() == (pass == 1)) {
                    shown.add(i);
                }
            }
        }
        return shown;
    }

    /** The line of a card without tasks: an icon, the text and, fainter, what follows it. */
    private void drawHeadline(GraphicsContext g, io.github.luanfrombrazil.kvasir.graph.view.data.Headline line,
                              double x, double centerY, double width, double e) {
        double icon = 12 * e;
        detailIcon(g, line.icon(), x, centerY - icon / 2, icon, line.alert() ? Palette.BLOCKED : Palette.TEXT_2);
        double left = x + icon + 6 * e;
        double room = x + width - left;
        Font font = fontFor(11.5 * e, false);
        Font small = fontFor(10.5 * e, false);
        double gap = 6 * e;
        // The text takes what it needs; the detail gets the rest, and at least a third when both are long.
        double detailNeeds = line.detail() == null ? 0 : measured(line.detail(), small) + gap;
        double textNeeds = measured(line.text(), font);
        double textRoom = Math.min(textNeeds, Math.max(room - detailNeeds, room * 0.6));
        String text = fitted(line.text(), textRoom, font);
        g.setTextBaseline(VPos.CENTER);
        g.setFill(Palette.TEXT);
        g.setFont(font);
        g.fillText(text, left, centerY);
        if (line.detail() != null) {
            double after = left + measured(text, font) + gap;
            g.setFill(line.alert() ? Palette.BLOCKED : Palette.TEXT_2);
            g.setFont(small);
            g.fillText(fitted(line.detail(), x + width - after, small), after, centerY);
        }
    }

    private final javafx.scene.text.Text measure = new javafx.scene.text.Text();

    private double measured(String phrase, Font font) {
        measure.setFont(font);
        measure.setText(phrase);
        return measure.getLayoutBounds().getWidth();
    }

    /** The phrase cut with an ellipsis where it stops fitting, measured in the font itself. */
    private String fitted(String phrase, double width, Font font) {
        if (measured(phrase, font) <= width) {
            return phrase;
        }
        int low = 0;
        int high = phrase.length();
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (measured(phrase.substring(0, middle).stripTrailing() + "…", font) <= width) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low == 0 ? "" : phrase.substring(0, low).stripTrailing() + "…";
    }

    /**
     * The expand arrow at the right end of the header; the inner graph opens from the card menu.
     *
     * @return the width they take, which the title leaves free
     */
    private double drawHeaderButtons(GraphView t, GraphicsContext g, CardData card, double right, double centerY,
                                     double e, boolean interactive, boolean expanded) {
        double size = BUTTON * e;
        double expandX = right - size / 2;
        drawButton(t, g, card.id(), Control.Kind.EXPAND, expandX, centerY, size, interactive);
        double arm = 4.5 * e;
        double lift = expanded ? -arm / 2 : arm / 2;
        g.setStroke(Palette.TEXT_2);
        g.setLineWidth(Math.max(1, 1.4 * e));
        g.strokePolyline(new double[]{expandX - arm, expandX, expandX + arm},
                new double[]{centerY - lift, centerY + lift, centerY - lift}, 3);
        if (card.look() instanceof io.github.luanfrombrazil.kvasir.graph.view.data.Look.Topic topic && topic.done() != null) {
            return size + 4 * e + drawCheck(t, g, card, topic.done(), expandX - size - 2 * e, centerY, e, interactive);
        }
        return size + 4 * e;
    }

    /**
     * The check of a card without tasks, before the expand arrow: a ring that a click fills, done.
     *
     * @return the width it takes
     */
    private double drawCheck(GraphView t, GraphicsContext g, CardData card, boolean done, double centerX,
                             double centerY, double e, boolean interactive) {
        double radius = 7 * e;
        boolean hovered = false;
        if (interactive) {
            double target = Math.max(MIN_TARGET, BUTTON * e);
            Control control = new Control(card.id(), Control.Kind.DONE, -1, centerX - target / 2, centerY - target / 2,
                    target, target);
            controls.add(control);
            hovered = control.contains(t.mouseX, t.mouseY);
        }
        if (done) {
            g.setFill(Palette.DONE);
            g.fillOval(centerX - radius, centerY - radius, 2 * radius, 2 * radius);
            pen.use(g).check(centerX, centerY, radius * 0.9, Palette.ON_COLOR, Math.max(1, 1.5 * e));
        } else {
            g.setStroke(hovered ? Palette.DONE : Palette.TEXT_2);
            g.setLineWidth(Math.max(1, 1.3 * e));
            g.strokeOval(centerX - radius, centerY - radius, 2 * radius, 2 * radius);
            if (hovered) {
                pen.use(g).check(centerX, centerY, radius * 0.9, Palette.DONE, Math.max(1, 1.5 * e));
            }
        }
        return BUTTON * e + 2 * e;
    }

    /** Registers a square button around the centre and lights it under the mouse. */
    private void drawButton(GraphView t, GraphicsContext g, String cardId, Control.Kind kind,
                            double centerX, double centerY, double size, boolean interactive) {
        if (!interactive) {
            return;
        }
        double target = Math.max(MIN_TARGET, size);
        Control control = new Control(cardId, kind, -1, centerX - target / 2, centerY - target / 2, target, target);
        controls.add(control);
        if (control.contains(t.mouseX, t.mouseY)) {
            g.setFill(Palette.HOVER_VEIL);
            g.fillRoundRect(centerX - size / 2, centerY - size / 2, size, size, size / 3, size / 3);
        }
    }

    /** One checklist line: a clickable box, and the text struck through once it is done. */
    private void drawTask(GraphView t, GraphicsContext g, CardData card, int index, double x, double centerY,
                          double width, double e, boolean interactive, boolean open) {
        CardData.Task task = card.tasks().get(index);
        double side = (open ? 12 : 9) * e;
        boolean hovered = false;
        if (interactive) {
            double target = Math.max(MIN_TARGET, side + 8 * e);
            Control control = new Control(card.id(), Control.Kind.TASK, index,
                    x + side / 2 - target / 2, centerY - target / 2, target, target);
            controls.add(control);
            hovered = control.contains(t.mouseX, t.mouseY);
        }
        if (open) {
            // The open card, as in the screens: a rounded box, green with a check when done.
            if (task.done()) {
                g.setFill(Palette.DONE);
                g.fillRoundRect(x, centerY - side / 2, side, side, 3 * e, 3 * e);
                g.setStroke(Palette.TEXT);
                g.setLineWidth(Math.max(1, 1.5 * e));
                g.strokePolyline(new double[]{x + side * 0.22, x + side * 0.42, x + side * 0.78},
                        new double[]{centerY, centerY + side * 0.2, centerY - side * 0.22}, 3);
            } else {
                g.setStroke(hovered ? Palette.TEXT : Palette.TEXT_2);
                g.setLineWidth(1);
                g.strokeRoundRect(x, centerY - side / 2, side, side, 3 * e, 3 * e);
            }
        } else {
            g.setStroke(hovered ? Palette.TEXT : Palette.TEXT_2);
            g.setLineWidth(1);
            g.strokeRect(x, centerY - side / 2, side, side);
            if (task.done()) {
                g.setFill(Palette.DONE);
                g.fillRect(x + 2 * e, centerY - side / 2 + 2 * e, side - 4 * e, side - 4 * e);
            }
        }
        double size = (open ? 12.5 : 11.5) * e;
        double textX = x + (open ? 20 : 15) * e;
        double room = width - (open ? 20 : 15) * e;
        text(g, task.text(), textX, centerY, room, size, false,
                open && !task.done() ? Palette.TEXT : Palette.TEXT_2, VPos.CENTER);
        if (task.done()) {
            double length = Math.min(room, textWidth(task.text(), size, room));
            g.setStroke(Palette.TEXT_2);
            g.setLineWidth(Math.max(0.8, e));
            g.strokeLine(textX, centerY, textX + length, centerY);
        }
    }

    private double textWidth(String phrase, double size, double room) {
        int fits = (int) (room / (size * 0.54));
        javafx.scene.text.Text measure = new javafx.scene.text.Text(phrase.length() <= fits ? phrase
                : phrase.substring(0, Math.max(0, fits - 1)) + "…");
        measure.setFont(fontFor(size, false));
        return measure.getLayoutBounds().getWidth();
    }

    private void drawBar(GraphicsContext g, double x, double y, double width, double height, double value) {
        g.setFill(Palette.TRACK);
        g.fillRoundRect(x, y, width, height, height, height);
        if (value > 0) {
            g.setFill(Palette.DONE);
            g.fillRoundRect(x, y, width * Math.min(1, value), height, height, height);
        }
    }

    private void drawTooltip(GraphView t, GraphicsContext g, Camera c) {
        if (t.hovered == null || t.level.compareTo(ZoomLevel.FAR) > 0) {
            return;
        }
        CardData card = t.cards.get(t.hovered);
        GraphView.Visual v = t.visuals.get(t.hovered);
        if (card == null || v == null) {
            return;
        }
        String phrase = card.title() + "  ·  " + Math.round(card.progress() * 100) + "%";
        double width = phrase.length() * 6.9 + 18;
        double x = c.screenX(v.x) - width / 2;
        double lift = t.level == ZoomLevel.FARTHEST ? 12 : t.heightOf(t.hovered) * c.scale() / 2;
        double y = c.screenY(v.y) - lift - 34;
        g.setFill(Palette.TIP);
        g.fillRoundRect(x, y, width, 26, 8, 8);
        g.setStroke(Palette.BORDER);
        g.setLineWidth(1);
        g.strokeRoundRect(x, y, width, 26, 8, 8);
        text(g, phrase, x + 9, y + 13, width, 12, false, Palette.TEXT, VPos.CENTER);
    }

    private void text(GraphicsContext g, String phrase, double x, double y, double width, double size,
                       boolean bold, Color color, VPos base) {
        int fits = (int) (width / (size * (bold ? 0.58 : 0.54)));
        String output = phrase.length() <= fits ? phrase : phrase.substring(0, Math.max(0, fits - 1)) + "…";
        g.setFill(color);
        g.setFont(fontFor(size, bold));
        g.setTextBaseline(base);
        g.fillText(output, x, y);
    }

    private String family() {
        if (fontFamily == null) {
            fontFamily = Font.getFamilies().contains("Roboto") ? "Roboto" : "Segoe UI";
        }
        return fontFamily;
    }

    private Font fontFor(double size, boolean bold) {
        int key = (int) Math.round(size * 2);
        return (bold ? boldFonts : fonts).computeIfAbsent(key, k -> Font.font(
                // Roboto Medium is a family of its own; without Roboto, the system font in bold.
                bold && family().equals("Roboto") ? "Roboto Medium" : family(),
                bold && !family().equals("Roboto") ? FontWeight.BOLD : FontWeight.NORMAL, k / 2.0));
    }
}
