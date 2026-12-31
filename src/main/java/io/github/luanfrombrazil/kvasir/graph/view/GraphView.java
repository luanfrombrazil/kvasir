package io.github.luanfrombrazil.kvasir.graph.view;

import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.graph.layout.AnimatedLayout;
import io.github.luanfrombrazil.kvasir.graph.layout.ColumnLayout;
import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.graph.layout.LayoutRun;
import io.github.luanfrombrazil.kvasir.graph.view.camera.ZoomLevel;
import io.github.luanfrombrazil.kvasir.graph.view.camera.Camera;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrop;
import io.github.luanfrombrazil.kvasir.graph.view.backdrop.Backdrops;
import io.github.luanfrombrazil.kvasir.graph.view.data.PointNote;
import io.github.luanfrombrazil.kvasir.graph.view.data.CardData;
import io.github.luanfrombrazil.kvasir.graph.Edge;
import io.github.luanfrombrazil.kvasir.graph.view.shape.ExpandedForms;
import io.github.luanfrombrazil.kvasir.graph.Graph;
import io.github.luanfrombrazil.kvasir.graph.Node;
import io.github.luanfrombrazil.kvasir.graph.Point;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The infinite canvas. Handles camera, animation and mouse; drawing is done by {@link GraphRenderer}.
 * Everything goes on one Canvas, in screen coordinates, so text stays sharp at any zoom.
 */
public final class GraphView extends Region {

    private static final double CARD_SPEED = 7;
    private static final double LEVEL_TRANSITION_SECONDS = 0.18;
    private static final double MIN_DRAG = 4;
    /** How far, in pixels on the screen, the mouse goes past the edge of a card before a right drag draws its arrow. */
    static final double LINK_MARGIN = 14;
    private static final double FOCUS_SECONDS = 0.3;
    private static final int MAX_CARDS_TO_FADE = 400;

    /** Where the card is and where it is going. */
    static final class Visual {
        double x;
        double y;
        double targetX;
        double targetY;
        /** Where the layout puts the card; the target moves away from it only to make room for an open Módulo. */
        double baseX;
        double baseY;

        Visual(Point p) {
            x = targetX = baseX = p.x();
            y = targetY = baseY = p.y();
        }
    }

    private final Canvas canvas = new Canvas();
    private final Camera camera = new Camera();
    private final ViewParameters parameters;
    private final GraphRenderer renderer = new GraphRenderer();

    Graph graph = new Graph(List.of(), List.of(), List.of());
    final Map<String, CardData> cards = new LinkedHashMap<>();
    final Map<String, Visual> visuals = new HashMap<>();
    List<PointNote> pointNotes = List.of();
    Map<String, List<String>> ghosts = Map.of();
    /** The notes of the reader each card's note names with \nota{…} that are not Notas of the level yet. */
    Map<String, List<NoteGhost>> noteGhosts = Map.of();
    /** What the AI proposed, by node, and the proposed arrows between cards that exist, by change. */
    Map<String, Proposal> proposals = Map.of();
    Map<io.github.luanfrombrazil.kvasir.graph.Edge, String> proposedEdges = Map.of();

    Layout layout;
    Backdrop backdrop = Backdrops.DEFAULT;
    boolean showConnections = true;
    boolean showLinks = true;
    ZoomLevel level = ZoomLevel.MEDIUM;
    ZoomLevel previousLevel = ZoomLevel.MEDIUM;
    double levelTransition = 1;
    /** Cards opened with the arrow; they show everything they hold, up close only. */
    final java.util.Set<String> expanded = new java.util.HashSet<>();
    /** Flashcards whose answer shows. */
    final java.util.Set<String> revealed = new java.util.HashSet<>();
    String selected;
    final java.util.Set<String> multiSelected = new java.util.LinkedHashSet<>();
    String hovered;
    String focus;
    double focusProgress;
    private double focusAnchorX = Double.NaN;
    private double focusAnchorY = Double.NaN;
    private String followed;
    private boolean frameWhenSettled;
    private boolean frameAfterLayout;
    String connectingFrom;
    /** The arrow of a connection is drawn: in a right drag, only once the mouse is out of the card and its margin. */
    boolean linking;
    /** The arrow of this right drag was drawn at some point: letting go on the card is then no longer a click. */
    private boolean linked;
    private boolean rightDrag;
    private GraphEditor editor;
    String dropTarget;
    /** The card being dragged to another snap column (D-83), drawn lifted while it moves. */
    String lifted;
    private String moving;
    private double movingStartX;
    private double movingGrab;
    double mouseX;
    double mouseY;

    private LayoutRun simulation;
    private boolean dirty = true;
    private long previousFrame;
    private double pressX;
    private double pressY;
    private double lastX;
    private double lastY;
    private boolean dragged;
    private int looseCount;
    private double fps;
    private int drawn;

    private final AnimationTimer loop = new AnimationTimer() {
        @Override
        public void handle(long now) {
            double seconds = previousFrame == 0 ? 0.016 : Math.min(0.05, (now - previousFrame) / 1e9);
            previousFrame = now;
            advance(seconds);
            if (dirty) {
                drawNow();
                fps += (1 / Math.max(0.001, seconds) - fps) * 0.1;
            }
        }
    };

    public GraphView(ViewParameters parameters, Layout initialLayout) {
        this.parameters = parameters;
        this.layout = initialLayout;
        getChildren().add(canvas);
        setMinSize(0, 0);
        canvas.addEventHandler(MouseEvent.ANY, this::onMouse);
        canvas.setOnDragOver(e -> {
            if (editor != null && e.getDragboard().hasFiles()) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.COPY_OR_MOVE);
            }
            e.consume();
        });
        canvas.setOnDragDropped(e -> {
            boolean done = false;
            if (editor != null && e.getDragboard().hasFiles()) {
                String card = renderer.cardAt(this, camera, e.getX(), e.getY());
                editor.filesDropped(card, e.getDragboard().getFiles().stream().map(java.io.File::toPath).toList(),
                        camera.worldX(e.getX()), camera.worldY(e.getY()));
                done = true;
            }
            e.setDropCompleted(done);
            e.consume();
        });
        // Enter on the selected card opens it, as a double click does.
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (Shortcuts.matches(Shortcuts.OPEN_CARD, e)
                    && openSelected()) {
                e.consume();
            }
        });
        canvas.setOnScroll(e -> {
            // The keys of WheelKeys say whether the wheel moves the view sideways, up and down, or zooms.
            WheelKeys.Action action = WheelKeys.action(e);
            double[] move = action == WheelKeys.Action.HORIZONTAL || action == WheelKeys.Action.VERTICAL
                    ? WheelKeys.move(action, e) : null;
            GraphRenderer.Control column = WheelKeys.plain(e) ? scrollArea(e.getX(), e.getY()) : null;
            if (column != null) {
                // Over the column of an opened Módulo the wheel scrolls it, as long as there is more to see.
                if (io.github.luanfrombrazil.kvasir.graph.view.shape.ExpandedModule.scroll(column.cardId(),
                        -e.getDeltaY() / camera.scale())) {
                    dirty = true;
                    e.consume();
                    return;
                }
            }
            if (move != null) {
                camera.drag(move[0], move[1]);
                followed = null;
                dirty = true;
                e.consume();
                return;
            }
            if (action != WheelKeys.Action.ZOOM) {
                return;
            }
            // With Shift some systems send the turn of the wheel as a sideways one.
            double turn = e.getDeltaY() != 0 ? e.getDeltaY() : e.getDeltaX();
            camera.zoomAtCursor(e.getX(), e.getY(), Math.pow(1.0018, turn));
            focusAnchorX = e.getX();
            focusAnchorY = e.getY();
            followed = null;
            dirty = true;
        });
        loop.start();
    }

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        if (frameAfterLayout && getWidth() > 0) {
            frameAfterLayout = false;
            frameTargets();
            camera.jumpToTarget();
        }
        dirty = true;
    }

    public void show(Graph newGraph, Map<String, CardData> newCards, List<PointNote> notes) {
        cards.clear();
        cards.putAll(newCards);
        graph = sized(newGraph);
        pointNotes = notes;
        visuals.clear();
        selected = null;
        hovered = null;
        focus = null;
        focusProgress = 0;
        followed = null;
        simulation = null;
        Map<String, Point> positions;
        if (layout instanceof AnimatedLayout animated) {
            simulation = animated.start(laidOut(), Map.of());
            positions = simulation.positions();
            frameWhenSettled = true;
        } else {
            positions = layout.compute(laidOut());
        }
        withBeside(positions).forEach((id, p) -> visuals.put(id, new Visual(p)));
        // A Módulo still open, as when coming back from its inner graph, gets its room at once.
        makeRoom();
        visuals.values().forEach(v -> {
            v.x = v.targetX;
            v.y = v.targetY;
        });
        frameTargets();
        camera.jumpToTarget();
        frameAfterLayout = getWidth() == 0;
        dirty = true;
    }

    /** The graph with each card as tall as its shape draws it, so the layouts stack them without overlap. */
    private Graph sized(Graph g) {
        return g.withHeights(id -> {
            CardData card = cards.get(id);
            return card == null ? Node.HEIGHT : GraphRenderer.height(card);
        });
    }

    /** How tall the card is in world units, closed. */
    double heightOf(String id) {
        return id == null ? Node.HEIGHT : graph.height(id);
    }

    /** The layout the next {@link #show} arranges with, as when a track with its own layout opens; nothing moves now. */
    public void useLayout(Layout next) {
        layout = next;
    }

    /** Changing or forcing the layout sends loose cards to the strip (D-58) and recenters the camera. */
    public void reorganize(Layout next) {
        layout = next;
        graph = graph.withoutFixedPoints();
        recompute();
        frameTargets();
        frameWhenSettled = layout instanceof AnimatedLayout;
    }

    /** A parameter changed: arranges again without touching the camera or loose cards. */
    public void recompute() {
        if (layout instanceof AnimatedLayout animated) {
            // From where the layout put them: the room of an open Módulo is added after, never into the layout.
            simulation = animated.start(laidOut(), basePositions());
        } else {
            simulation = null;
            setTargets(layout.compute(laidOut()));
        }
        dirty = true;
    }

    /** Creates a loose card at a point in space: it stays there and its neighbours move away. */
    public void createLooseCard(double worldX, double worldY) {
        looseCount++;
        String id = "loose-" + looseCount;
        Point point = new Point(worldX, worldY);
        graph = graph.withNode(new Node(id, null, point));
        cards.put(id, new CardData(id, "Card solto " + looseCount, Palette.AVAILABLE,
                0, 0.4, List.of(), List.of(), false, true, false, false));
        visuals.put(id, new Visual(point));
        selected = id;
        recompute();
    }

    /**
     * Connects two cards: the source becomes a prerequisite of the target. The camera follows
     * the target, so the card the user just dropped on does not jump away.
     */
    public void connect(String source, String target) {
        graph = graph.withConnection(source, target);
        followed = target;
        recompute();
    }

    /** A setting changed: arranges again with the camera locked on the card at the center of the screen. */
    public void recomputeFollowingCenter() {
        if (followed == null) {
            followed = closestTo(getWidth() / 2, getHeight() / 2);
        }
        recompute();
    }

    private void connectOrDelegate(String source, String target) {
        if (editor == null) {
            connect(source, target);
        } else {
            followed = target;
            editor.connect(source, target);
        }
    }

    private javafx.scene.control.ContextMenu spaceMenu;

    /** The menu of the empty space (D-99): Novo, with Card and the track's types, creates a card where the right click was. */
    private void showSpaceMenu(double x, double y, double screenX, double screenY) {
        if (spaceMenu != null) {
            spaceMenu.hide();
        }
        if (editor != null && editor.spaceMenu(camera.worldX(x), camera.worldY(y), x, y, screenX, screenY)) {
            return;
        }
        List<io.github.luanfrombrazil.kvasir.ui.NewMenu.Item> kinds = new ArrayList<>();
        if (editor != null) {
            java.util.Map<String, String> icons = editor.cardKindIcons();
            editor.cardKinds().forEach((kindId, name) ->
                    kinds.add(new io.github.luanfrombrazil.kvasir.ui.NewMenu.Item(kindId, name, icons.get(kindId))));
        }
        io.github.luanfrombrazil.kvasir.ui.NewMenu.show(this, screenX, screenY,
                new io.github.luanfrombrazil.kvasir.ui.NewMenu.Item(null, "Card", "card"), kinds, kindId -> {
                    if (kindId == null) {
                        createOrDelegate(x, y);
                    } else {
                        editor.createCardAt(camera.worldX(x), camera.worldY(y), x, y, kindId);
                    }
                });
    }

    /** The menu of a card: Abrir, Renomear, the inner graph (Criar or Abrir) and Excluir. */
    private void showCardMenu(String id, double screenX, double screenY) {
        if (spaceMenu != null) {
            spaceMenu.hide();
        }
        renameWait.stop();
        // A right click on a card outside the selection picks that card alone, as in Windows.
        if (!isSelected(id)) {
            multiSelected.clear();
            selected = id;
            if (editor != null) {
                editor.cardSelected(id);
                editor.selectionChanged(selection());
            }
            dirty = true;
        }
        if (editor != null && editor.cardMenu(id, selection(), screenX, screenY)) {
            return;
        }
        javafx.scene.control.MenuItem open = new javafx.scene.control.MenuItem("Abrir");
        open.setOnAction(a -> {
            if (editor != null) {
                editor.editCard(id);
            }
        });
        javafx.scene.control.MenuItem rename = new javafx.scene.control.MenuItem("Renomear");
        rename.setOnAction(a -> startRename(id));
        CardData card = cards.get(id);
        javafx.scene.control.MenuItem inner = new javafx.scene.control.MenuItem(
                card != null && card.hasInnerGraph() ? "Abrir grafo interno" : "Criar grafo interno");
        inner.setOnAction(a -> {
            if (editor != null) {
                editor.openInnerGraph(id);
            }
        });
        inner.setVisible(card == null || !card.isFile());
        javafx.scene.control.MenuItem delete = new javafx.scene.control.MenuItem("Excluir");
        delete.setOnAction(a -> {
            if (editor != null) {
                editor.deleteCard(id);
            }
        });
        spaceMenu = new javafx.scene.control.ContextMenu(open, rename, inner,
                new javafx.scene.control.SeparatorMenuItem(), delete);
        spaceMenu.show(this, screenX, screenY);
    }

    private void createOrDelegate(double screenX, double screenY) {
        if (editor == null) {
            createLooseCard(camera.worldX(screenX), camera.worldY(screenY));
        } else {
            editor.createCardAt(camera.worldX(screenX), camera.worldY(screenY), screenX, screenY);
        }
    }

    /** When set, the edits made on the canvas go to the editor instead of changing the sample graph. */
    public void setEditor(GraphEditor editor) {
        this.editor = editor;
    }

    /** Shows new data keeping the camera and the cards that are still there. */
    public void refresh(Graph newGraph, Map<String, CardData> newCards, List<PointNote> notes) {
        cards.clear();
        cards.putAll(newCards);
        graph = sized(newGraph);
        pointNotes = notes;
        visuals.keySet().retainAll(cards.keySet());
        if (selected != null && !cards.containsKey(selected)) {
            selected = null;
        }
        if (hovered != null && !cards.containsKey(hovered)) {
            hovered = null;
        }
        recompute();
    }

    /** The proposals of the AI in this graph (M-15 to M-19); their ghost nodes are already in the graph. */
    /**
     * The marks of the proposals and the arrows they bring; beside holds each copy of a card that a
     * suggestion changes, with the card it goes beside.
     */
    public void setProposals(Map<String, Proposal> marks, Map<Edge, String> edges,
                             Map<String, String> beside) {
        proposals = Map.copyOf(marks);
        proposedEdges = Map.copyOf(edges);
        // In their order, so the copies of one card keep their places from one drawing to the next.
        this.beside = Collections.unmodifiableMap(new LinkedHashMap<>(beside));
        dirty = true;
    }

    /** The copies of cards a suggestion changes, by id, with the card each goes beside. */
    private Map<String, String> beside = Map.of();

    /**
     * The graph the layouts arrange: without the copies beside their cards, which go where their
     * card went after it ({@link #withBeside}), so they never push the layout around. The room they
     * take is made after it, as for an open Módulo ({@link #makeRoom}).
     */
    private Graph laidOut() {
        return graph.without(beside.keySet());
    }

    private static final double BESIDE_GAP = 40;

    /** How far from its card the copy stands: the copies of one card one after the other, to its right. */
    private double besideOffset(String copy) {
        String card = beside.get(copy);
        int place = 1;
        for (var entry : beside.entrySet()) {
            if (entry.getKey().equals(copy)) {
                break;
            }
            if (entry.getValue().equals(card) && graph.node(entry.getKey()) != null) {
                place++;
            }
        }
        return place * (Node.WIDTH + BESIDE_GAP);
    }

    /** How many copies stand to the right of the card. */
    private int copiesBeside(String card) {
        int copies = 0;
        for (var entry : beside.entrySet()) {
            if (entry.getValue().equals(card) && graph.node(entry.getKey()) != null) {
                copies++;
            }
        }
        return copies;
    }

    /** The positions with each copy to the right of the place its card has now. */
    private Map<String, Point> withBeside(Map<String, Point> positions) {
        if (beside.isEmpty()) {
            return positions;
        }
        Map<String, Point> all = new HashMap<>(positions);
        beside.forEach((copy, card) -> {
            Point at = positions.get(card);
            if (at != null && graph.node(copy) != null) {
                all.put(copy, new Point(at.x() + besideOffset(copy), at.y()));
            }
        });
        return all;
    }

    public Map<String, Proposal> proposals() {
        return proposals;
    }

    /** Teal for an arrow of the AI, orange for one of an author's suggestion. */
    javafx.scene.paint.Color proposedColor(io.github.luanfrombrazil.kvasir.graph.Edge edge) {
        Proposal source = proposals.get(edge.source());
        Proposal target = proposals.get(edge.target());
        boolean author = !proposedEdges.containsKey(edge) && (source != null && source.ghost() && source.author()
                || target != null && target.ghost() && target.author());
        return author ? io.github.luanfrombrazil.kvasir.ui.Palette.AUTHOR : io.github.luanfrombrazil.kvasir.ui.Palette.PROPOSAL;
    }

    /** Whether an arrow is drawn as proposed: teal and dashed (M-19). */
    boolean proposed(io.github.luanfrombrazil.kvasir.graph.Edge edge) {
        if (proposedEdges.containsKey(edge)) {
            return true;
        }
        Proposal source = proposals.get(edge.source());
        Proposal target = proposals.get(edge.target());
        return source != null && source.ghost() || target != null && target.ghost();
    }

    /**
     * The proposals a check or an X answers: the one clicked or, when its node is among the
     * selected ones, those of every selected node (M-20).
     */
    List<String> answered(String nodeId) {
        Proposal clicked = proposals.get(nodeId);
        if (clicked == null) {
            return List.of();
        }
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        if (multiSelected.contains(nodeId)) {
            for (String id : multiSelected) {
                Proposal proposal = proposals.get(id);
                if (proposal != null) {
                    ids.add(proposal.changeId());
                }
            }
        }
        ids.add(clicked.changeId());
        return List.copyOf(ids);
    }

    /** The headings of each card's note that could become cards of their own. */
    public void setGhosts(Map<String, List<String>> newGhosts) {
        ghosts = newGhosts;
        dirty = true;
    }

    /** A note of the reader that a card's note links to: drawn as a ghost post-it beside the card, to be created. */
    public record NoteGhost(String id, String title) {
    }

    /** The ghost post-its of each card, from the \nota{…} of its note. */
    public void setNoteGhosts(Map<String, List<NoteGhost>> newGhosts) {
        noteGhosts = newGhosts;
        dirty = true;
    }

    public String selectedCard() {
        return selected;
    }

    /**
     * Opens the selected card for editing, as a double click on it does.
     *
     * @return false when no card is selected or nobody edits this graph
     */
    public boolean openSelected() {
        if (selected == null || editor == null || !cards.containsKey(selected)) {
            return false;
        }
        renameWait.stop();
        holdStill();
        editor.editCard(selected);
        dirty = true;
        return true;
    }

    /**
     * The camera and the cards stop where they are: a card opened for editing does not keep
     * sliding to the center, and the simulation does not keep pushing the cards around it.
     */
    public void holdStill() {
        camera.stop();
        followed = null;
        frameWhenSettled = false;
        if (simulation != null) {
            simulation = null;
            for (Visual v : visuals.values()) {
                v.targetX = v.baseX = v.x;
                v.targetY = v.baseY = v.y;
            }
        }
        dirty = true;
    }

    /** Cards picked together with Ctrl, plus the one selected last. */
    public java.util.Set<String> selection() {
        java.util.Set<String> all = new java.util.LinkedHashSet<>(multiSelected);
        if (selected != null) {
            all.add(selected);
        }
        return all;
    }

    /** Shows these cards as selected, as the explorer asks when several rows are picked there. */
    public void setSelection(java.util.Collection<String> ids) {
        multiSelected.clear();
        multiSelected.addAll(ids);
        selected = ids.isEmpty() ? null : ids.iterator().next();
        dirty = true;
    }

    boolean isSelected(String id) {
        return id.equals(selected) || multiSelected.contains(id);
    }

    /** Ctrl and a click add the card to the selection, or take it out. */
    private void toggleInSelection(String id) {
        if (selected != null) {
            multiSelected.add(selected);
        }
        if (!multiSelected.remove(id)) {
            multiSelected.add(id);
        }
        selected = multiSelected.isEmpty() ? null : multiSelected.iterator().next();
        if (editor != null) {
            editor.selectionChanged(selection());
        }
    }

    /** Selects a card and moves the camera to it. */
    public void focusCard(String id) {
        Visual visual = visuals.get(id);
        if (visual != null) {
            multiSelected.clear();
            selected = id;
            followed = id;
            camera.centerOn(visual.targetX, visual.targetY, getWidth(), getHeight());
            dirty = true;
        }
    }

    public void recenter() {
        frameTargets();
        dirty = true;
    }

    public void setBackdrop(Backdrop next) {
        backdrop = next;
        dirty = true;
    }

    public void setShowConnections(boolean value) {
        showConnections = value;
        dirty = true;
    }

    public void setShowLinks(boolean value) {
        showLinks = value;
        dirty = true;
    }

    /** Cards left out by the filter: drawn faded, in their place, so the layout does not change. */
    java.util.Set<String> faded = java.util.Set.of();

    public void setFaded(java.util.Set<String> ids) {
        faded = java.util.Set.copyOf(ids);
        dirty = true;
    }

    /** The cards being picked, in order, and who hears of the clicks on cards meanwhile; null the rest of the time. */
    List<String> picked = List.of();
    private java.util.function.Consumer<String> picker;

    /** While there is a picker, a click on a card only picks it: it does not open, select or connect anything. */
    public void pickCards(java.util.function.Consumer<String> handler) {
        picker = handler;
        picked = List.of();
        multiSelected.clear();
        selected = null;
        dirty = true;
    }

    boolean picking() {
        return picker != null;
    }

    /** Numbers the cards picked. */
    public void showPicked(List<String> ids) {
        picked = List.copyOf(ids);
        selected = picked.isEmpty() ? null : picked.getLast();
        dirty = true;
    }

    /** The middle of a card, in the coordinates of this view. */
    public javafx.geometry.Point2D cardOnScreen(String id) {
        Visual v = visuals.get(id);
        return new javafx.geometry.Point2D(camera.screenX(v.x), camera.screenY(v.y));
    }

    public List<String> picked() {
        return picked;
    }

    public Graph graph() {
        return graph;
    }

    public java.util.Set<String> faded() {
        return faded;
    }

    public void markDirty() {
        dirty = true;
    }

    ViewParameters parameters() {
        return parameters;
    }

    public Layout currentLayout() {
        return layout;
    }

    public Camera camera() {
        return camera;
    }

    public ZoomLevel level() {
        return level;
    }

    public double fps() {
        return fps;
    }

    public int drawn() {
        return drawn;
    }

    public int totalCards() {
        return cards.size();
    }

    public boolean simulating() {
        return simulation != null;
    }

    /** Finishes animations and simulation at once. Used for screenshots. */
    public void settle() {
        if (simulation != null) {
            while (simulation.step()) {
                // until it settles
            }
            apply(simulation.positions());
            simulation = null;
        }
        visuals.values().forEach(v -> {
            v.x = v.targetX;
            v.y = v.targetY;
        });
        camera.jumpToTarget();
        updateLevel();
        levelTransition = 1;
        updateFocus(FOCUS_SECONDS);
        updateFocus(FOCUS_SECONDS);
    }

    public void drawNow() {
        drawn = renderer.draw(this, canvas.getGraphicsContext2D(), camera, canvas.getWidth(), canvas.getHeight());
        // Drawing closes the cards that left the screen: the room they took is given back.
        if (!expanded.equals(roomFor)) {
            makeRoom();
        }
        dirty = false;
    }

    public void stopAnimation() {
        loop.stop();
    }

    public Canvas canvas() {
        return canvas;
    }

    /** Ajustar à tela (Ctrl 0): the camera flies until every card fits. */
    public void fit() {
        followed = null;
        frameTargets();
        dirty = true;
    }

    /** Renomear (F2): the title of the card opens for typing where it is drawn. */
    public void rename(String id) {
        if (visuals.containsKey(id)) {
            startRename(id);
        }
    }

    /** Selecionar tudo (Ctrl A). */
    public void selectAll() {
        setSelection(List.copyOf(visuals.keySet()));
        if (editor != null) {
            editor.selectionChanged(selection());
        }
    }

    /** Where the card is on the screen, for a menu opened with the keyboard; null when it is not drawn. */
    public javafx.geometry.Point2D screenPoint(String id) {
        Visual v = visuals.get(id);
        if (v == null) {
            return null;
        }
        return localToScreen(camera.screenX(v.x), camera.screenY(v.y));
    }

    /** Opens the menu of the selected card, as a right click on it would (Shift F10). */
    public boolean showSelectedMenu() {
        javafx.geometry.Point2D point = selected == null ? null : screenPoint(selected);
        if (point == null) {
            return false;
        }
        showCardMenu(selected, point.getX(), point.getY());
        return true;
    }

    public void frameImmediately() {
        frameTargets();
        camera.jumpToTarget();
    }

    private void advance(double seconds) {
        boolean cameraMoved = camera.update(seconds);
        if (cameraMoved) {
            dirty = true;
        }
        Visual tracked = followed == null ? null : visuals.get(followed);
        double trackedX = tracked == null ? 0 : tracked.x;
        double trackedY = tracked == null ? 0 : tracked.y;
        moveCards(seconds);
        if (tracked != null && (tracked.x != trackedX || tracked.y != trackedY)) {
            camera.drag((trackedX - tracked.x) * camera.scale(), (trackedY - tracked.y) * camera.scale());
        }
        updateLevel();
        if (levelTransition < 1) {
            levelTransition = Math.min(1, levelTransition + seconds / LEVEL_TRANSITION_SECONDS);
            dirty = true;
        }
        updateFocus(seconds);
        renameIfStill(cameraMoved, seconds);
    }

    /** The card whose title opens for editing as soon as it and the camera stop moving. */
    private String renameWhenStill;
    private double renameWaited;

    /**
     * A new card: once it stands where it will stay, and the camera too, its title is edited in
     * place, all selected, as a new file in Windows.
     */
    public void renameWhenStill(String id) {
        renameWhenStill = id;
        renameWaited = 0;
    }

    private void renameIfStill(boolean cameraMoved, double seconds) {
        if (renameWhenStill == null) {
            return;
        }
        renameWaited += seconds;
        Visual v = visuals.get(renameWhenStill);
        boolean still = v != null && simulation == null && v.x == v.targetX && v.y == v.targetY && !cameraMoved;
        if (still || renameWaited > 2) {
            String id = renameWhenStill;
            renameWhenStill = null;
            if (v != null) {
                startRename(id);
            }
        }
    }

    private void moveCards(double seconds) {
        if (simulation != null) {
            boolean keepGoing = simulation.step();
            apply(simulation.positions());
            visuals.values().forEach(v -> {
                v.x = v.targetX;
                v.y = v.targetY;
            });
            dirty = true;
            if (!keepGoing) {
                simulation = null;
                if (frameWhenSettled) {
                    frameWhenSettled = false;
                    frameTargets();
                }
            }
        } else {
            double t = 1 - Math.exp(-seconds * CARD_SPEED);
            for (Visual v : visuals.values()) {
                double dx = v.targetX - v.x;
                double dy = v.targetY - v.y;
                if (dx != 0 || dy != 0) {
                    boolean arrived = Math.abs(dx) < 0.1 && Math.abs(dy) < 0.1;
                    v.x = arrived ? v.targetX : v.x + dx * t;
                    v.y = arrived ? v.targetY : v.y + dy * t;
                    dirty = true;
                }
            }
        }
    }

    /** Up close, the linked elements slide to the focused card; zooming out sends them back. */
    private void updateFocus(double seconds) {
        double change = seconds / FOCUS_SECONDS;
        if (level.compareTo(ZoomLevel.MEDIUM) >= 0) {
            String next = findFocus();
            if (!java.util.Objects.equals(next, focus)) {
                focus = next;
                focusProgress = 0;
                dirty = true;
            }
        }
        if (level == ZoomLevel.NEAR) {
            if (focusProgress < 1) {
                focusProgress = Math.min(1, focusProgress + change);
                dirty = true;
            }
        } else if (focusProgress > 0) {
            focusProgress = Math.max(0, focusProgress - change);
            dirty = true;
        }
    }

    /** The selected card if it is on screen; otherwise the card closest to where the zoom is aimed. */
    private String findFocus() {
        double width = getWidth();
        double height = getHeight();
        Visual chosen = selected == null ? null : visuals.get(selected);
        if (chosen != null) {
            double x = camera.screenX(chosen.x);
            double y = camera.screenY(chosen.y);
            if (x >= 0 && y >= 0 && x <= width && y <= height) {
                return selected;
            }
        }
        double anchorX = Double.isNaN(focusAnchorX) ? width / 2 : focusAnchorX;
        double anchorY = Double.isNaN(focusAnchorY) ? height / 2 : focusAnchorY;
        return closestTo(anchorX, anchorY);
    }

    private String closestTo(double anchorX, double anchorY) {
        String closest = null;
        double best = Double.MAX_VALUE;
        for (var entry : visuals.entrySet()) {
            double distance = Math.hypot(camera.screenX(entry.getValue().x) - anchorX,
                    camera.screenY(entry.getValue().y) - anchorY);
            if (distance < best) {
                best = distance;
                closest = entry.getKey();
            }
        }
        return closest;
    }

    private void updateLevel() {
        ZoomLevel next = ZoomLevel.forScale(camera.scale(), level, parameters.zoomThresholds);
        if (next != level) {
            previousLevel = level;
            level = next;
            if (level == ZoomLevel.FARTHEST) {
                expanded.clear();
            }
            // Fading draws every card twice, which is not worth it with this many on screen.
            levelTransition = drawn > MAX_CARDS_TO_FADE ? 1 : 0;
            dirty = true;
        }
    }

    private Map<String, Point> basePositions() {
        Map<String, Point> positions = new HashMap<>();
        visuals.forEach((id, v) -> positions.put(id, new Point(v.baseX, v.baseY)));
        return positions;
    }

    private void apply(Map<String, Point> positions) {
        setTargets(positions);
    }

    private void setTargets(Map<String, Point> positions) {
        withBeside(positions).forEach((id, p) -> {
            Visual v = visuals.computeIfAbsent(id, k -> new Visual(p));
            v.baseX = p.x();
            v.baseY = p.y();
        });
        makeRoom();
    }

    private final java.util.Set<String> roomFor = new java.util.HashSet<>();

    /**
     * An open Módulo grows in place, to the right and down (D-95): the cards to its right move
     * right, and the cards below it, in the columns it covers, move down. The arrows follow them.
     * Closing it brings everything back to where the layout put it.
     */
    void makeRoom() {
        roomFor.clear();
        roomFor.addAll(expanded);
        List<String> open = openModulos();
        for (var entry : visuals.entrySet()) {
            if (beside.containsKey(entry.getKey())) {
                continue;
            }
            Visual v = entry.getValue();
            double dy = 0;
            for (String id : open) {
                Visual m = visuals.get(id);
                double[] size = ExpandedForms.size(cards.get(id));
                double left = m.baseX - Node.WIDTH / 2;
                if (!id.equals(entry.getKey()) && !rightOf(v.baseX, m.baseX)
                        && v.baseX + Node.WIDTH / 2 > left && v.baseX - Node.WIDTH / 2 < left + size[0] && v.baseY > m.baseY) {
                    dy += size[1] - heightOf(id);
                }
            }
            v.targetX = v.baseX + roomBefore(v.baseX, entry.getKey(), open);
            v.targetY = v.baseY + dy;
        }
        // Each copy goes with its card, past the card's own width when it is an open Módulo.
        beside.forEach((copy, card) -> {
            Visual v = visuals.get(copy);
            Visual at = visuals.get(card);
            if (v != null && at != null) {
                double grown = open.contains(card)
                        ? ExpandedForms.size(cards.get(card))[0] - Node.WIDTH : 0;
                v.targetX = at.targetX + grown + besideOffset(copy);
                v.targetY = at.targetY;
            }
        });
        dirty = true;
    }

    /** The Módulos open in place now, which take room to their right and below. */
    private List<String> openModulos() {
        List<String> open = new ArrayList<>();
        if (level != ZoomLevel.FARTHEST) {
            for (String id : expanded) {
                CardData card = cards.get(id);
                if (card != null && visuals.containsKey(id) && ExpandedForms.applies(card)) {
                    open.add(id);
                }
            }
        }
        return open;
    }

    private static boolean rightOf(double x, double ofX) {
        return x - Node.WIDTH / 2 >= ofX + Node.WIDTH / 2 - 1;
    }

    /**
     * How much further right than the layout put it a card at that x is drawn: the room taken by the
     * open Módulos to its left, and by the copies a suggestion puts beside the cards to its left.
     *
     * @param self the card itself, whose own room does not push it, or null
     */
    private double roomBefore(double x, String self, List<String> open) {
        double dx = 0;
        for (String id : open) {
            if (!id.equals(self) && rightOf(x, visuals.get(id).baseX)) {
                dx += ExpandedForms.size(cards.get(id))[0] - Node.WIDTH;
            }
        }
        for (var anchor : visuals.entrySet()) {
            int copies = beside.containsKey(anchor.getKey()) ? 0 : copiesBeside(anchor.getKey());
            if (copies > 0 && !anchor.getKey().equals(self) && rightOf(x, anchor.getValue().baseX)) {
                dx += copies * (Node.WIDTH + BESIDE_GAP);
            }
        }
        return dx;
    }

    /** The column of the layout drawn under that x, with the room taken to the left of each one. */
    int columnUnder(double worldX, String self) {
        ColumnLayout columns = (ColumnLayout) layout;
        List<String> open = openModulos();
        double most = roomBefore(Double.MAX_VALUE, self, open);
        int best = columns.columnAt(worldX);
        double nearest = Double.MAX_VALUE;
        for (int column = columns.columnAt(worldX - most); column <= columns.columnAt(worldX); column++) {
            double x = columns.columnX(column);
            double distance = Math.abs(x + roomBefore(x, self, open) - worldX);
            if (distance < nearest) {
                nearest = distance;
                best = column;
            }
        }
        return best;
    }

    private void frameTargets() {
        if (visuals.isEmpty()) {
            camera.frame(-Node.WIDTH, -Node.HEIGHT, Node.WIDTH, Node.HEIGHT,
                    getWidth() > 0 ? getWidth() : 1200, getHeight() > 0 ? getHeight() : 800);
            return;
        }
        Map<String, Point> targets = new HashMap<>();
        visuals.forEach((id, v) -> targets.put(id, new Point(v.targetX, v.targetY)));
        double minX = targets.values().stream().mapToDouble(Point::x).min().orElse(0) - Node.WIDTH / 2;
        double maxX = targets.values().stream().mapToDouble(Point::x).max().orElse(0) + Node.WIDTH / 2;
        double minY = visuals.entrySet().stream().mapToDouble(en -> en.getValue().targetY - heightOf(en.getKey()) / 2).min().orElse(0);
        double maxY = visuals.entrySet().stream().mapToDouble(en -> en.getValue().targetY + heightOf(en.getKey()) / 2).max().orElse(0);
        double width = getWidth() > 0 ? getWidth() : 1200;
        double height = getHeight() > 0 ? getHeight() : 800;
        camera.frame(minX, minY, maxX, maxY, width, height);
    }

    /** The opened Módulo whose scroll bar is being dragged, or null. */
    private String thumbOf;

    /** The column of an opened Módulo under the screen point, or null. */
    private GraphRenderer.Control scrollArea(double screenX, double screenY) {
        List<GraphRenderer.Control> all = renderer.controls();
        for (int i = all.size() - 1; i >= 0; i--) {
            GraphRenderer.Control control = all.get(i);
            if ((control.kind() == GraphRenderer.Control.Kind.SCROLL || control.kind() == GraphRenderer.Control.Kind.SCROLL_BAR)
                    && control.contains(screenX, screenY)) {
                return control;
            }
        }
        return null;
    }

    private void onMouse(MouseEvent e) {
        mouseX = e.getX();
        mouseY = e.getY();
        if (e.getEventType() == MouseEvent.MOUSE_PRESSED) {
            onMousePressed(e);
        } else if (e.getEventType() == MouseEvent.MOUSE_RELEASED && thumbOf != null) {
            onMouseThumbReleased(e);
        } else if (e.getEventType() == MouseEvent.MOUSE_DRAGGED && thumbOf != null) {
            onMouseThumbDragged(e);
        } else if (e.getEventType() == MouseEvent.MOUSE_RELEASED) {
            onMouseReleased(e);
        } else if (e.getEventType() == MouseEvent.MOUSE_DRAGGED) {
            onMouseDragged(e);
        } else if (e.getEventType() == MouseEvent.MOUSE_MOVED) {
            onMouseMoved(e);
        } else if (e.getEventType() == MouseEvent.MOUSE_EXITED) {
            onMouseExited(e);
        } else if (e.getEventType() == MouseEvent.MOUSE_CLICKED
                && e.getButton() == MouseButton.PRIMARY && !dragged) {
            onMouseClicked(e);
        }
    }

    /** A button goes down: what the gesture will be, by what is under the mouse. */
    private void onMousePressed(MouseEvent e) {
        // The graph takes the keyboard: Enter opens the selected card, and a field being
        // edited elsewhere loses the focus and saves what was typed.
        requestFocus();
        pressX = lastX = e.getX();
        pressY = lastY = e.getY();
        dragged = false;
        moving = null;
        if (picker != null) {
            return;
        }
        connectingFrom = switch (e.getButton()) {
            case PRIMARY -> renderer.handleAt(this, camera, e.getX(), e.getY());
            case SECONDARY -> renderer.cardAt(this, camera, e.getX(), e.getY());
            default -> null;
        };
        GraphRenderer.Control bar = e.getButton() == MouseButton.PRIMARY ? renderer.controlAt(e.getX(), e.getY()) : null;
        thumbOf = bar != null && bar.kind() == GraphRenderer.Control.Kind.SCROLL_BAR ? bar.cardId() : null;
        if (thumbOf != null) {
            connectingFrom = null;
            return;
        }
        rightDrag = e.getButton() == MouseButton.SECONDARY;
        linking = connectingFrom != null && !rightDrag;
        linked = linking;
        moving = null;
        if (connectingFrom == null && e.getButton() == MouseButton.PRIMARY && layout instanceof ColumnLayout) {
            String card = renderer.cardAt(this, camera, e.getX(), e.getY());
            if (card != null && movable(card)) {
                Visual visual = visuals.get(card);
                moving = card;
                movingStartX = visual.baseX;
                movingGrab = visual.x - camera.worldX(e.getX());
            }
        }
    }

    /** The scroll bar of an open module is let go. */
    private void onMouseThumbReleased(MouseEvent e) {
        thumbOf = null;
    }

    /** The scroll bar of an open module is dragged. */
    private void onMouseThumbDragged(MouseEvent e) {
        dragged = true;
        io.github.luanfrombrazil.kvasir.graph.view.shape.ExpandedModule.dragThumb(thumbOf, e.getY() - lastY);
        lastY = e.getY();
        dirty = true;
    }

    /**
     * The arrow or the link drawn under a point of the view, as {"1" for an arrow or "0" for a link,
     * source, target}; null when none is drawn there.
     */
    String[] edgeAt(double x, double y) {
        return renderer.edgeAt(this, camera, x, y);
    }

    /** The chip of a linked element or a ghost drawn under a point of the view, or null. */
    GraphRenderer.Ghost ghostAt(double x, double y) {
        return renderer.ghostAt(x, y);
    }

    /** A button comes up: the end of a drag, a link or a move. */
    private void onMouseReleased(MouseEvent e) {
        // A right click on the empty space, without dragging, opens the menu to create a card there.
        if (picker == null && e.getButton() == MouseButton.SECONDARY && !dragged && connectingFrom == null
                && renderer.cardAt(this, camera, e.getX(), e.getY()) == null) {
            String[] edge = edgeAt(e.getX(), e.getY());
            if (edge == null || editor == null
                    || !editor.edgeMenu("1".equals(edge[0]), edge[1], edge[2], e.getScreenX(), e.getScreenY())) {
                showSpaceMenu(e.getX(), e.getY(), e.getScreenX(), e.getScreenY());
            }
        } else if (e.getButton() == MouseButton.SECONDARY && !linked && connectingFrom != null) {
            // A right click on a card, without dragging a connection out of it, opens its menu.
            showCardMenu(connectingFrom, e.getScreenX(), e.getScreenY());
            connectingFrom = null;
            dropTarget = null;
            dirty = true;
        }
        if (moving != null) {
            if (lifted != null) {
                dropInColumn(moving);
            }
            moving = null;
            lifted = null;
            dirty = true;
        }
        if (connectingFrom != null) {
            if (dropTarget != null && (graph.canConnect(connectingFrom, dropTarget)
                    || editor != null && graph.connected(connectingFrom, dropTarget))) {
                connectOrDelegate(connectingFrom, dropTarget);
            }
            connectingFrom = null;
            dropTarget = null;
            dirty = true;
        }
        linking = false;
        linked = false;
    }

    /** The mouse moves with a button down: the camera, a card, a link or a column. */
    private void onMouseDragged(MouseEvent e) {
        if (Math.hypot(e.getX() - pressX, e.getY() - pressY) > MIN_DRAG) {
            dragged = true;
            renameWait.stop();
        }
        if (connectingFrom != null) {
            if (rightDrag) {
                linking = !renderer.around(this, camera, connectingFrom, e.getX(), e.getY(), LINK_MARGIN);
                linked |= linking;
            }
            String under = renderer.cardAt(this, camera, e.getX(), e.getY());
            dropTarget = !linking || connectingFrom.equals(under) ? null : under;
            dirty = true;
        } else if (moving != null) {
            if (dragged) {
                followColumn(moving, camera.worldX(e.getX()) + movingGrab);
            }
        } else if (dragged) {
            focusAnchorX = Double.NaN;
            focusAnchorY = Double.NaN;
            followed = null;
            camera.drag(e.getX() - lastX, e.getY() - lastY);
            dirty = true;
        }
        lastX = e.getX();
        lastY = e.getY();
    }

    /** The mouse moves: what is under it lights. */
    private void onMouseMoved(MouseEvent e) {
        String handle = renderer.handleAt(this, camera, e.getX(), e.getY());
        String now = handle != null ? handle : renderer.cardAt(this, camera, e.getX(), e.getY());
        // Up close the card's buttons and checkboxes light under the mouse, so every move redraws.
        if (!java.util.Objects.equals(now, hovered)
                || (now != null && level != ZoomLevel.MEDIUM)) {
            hovered = now;
            dirty = true;
        }
    }

    /** The mouse leaves the graph. */
    private void onMouseExited(MouseEvent e) {
        hovered = null;
        dirty = true;
    }

    /** A click that was no drag: a card, a control, the empty space. */
    private void onMouseClicked(MouseEvent e) {
        if (picker != null) {
            String card = e.getClickCount() == 1 ? renderer.cardAt(this, camera, e.getX(), e.getY()) : null;
            if (card != null) {
                picker.accept(card);
            }
            return;
        }
        GraphRenderer.Control control = renderer.controlAt(e.getX(), e.getY());
        // The miniature of the inner graph: a double click opens that graph; one click selects the card.
        // The first click slides the card to the center, so the second is judged by where the first was.
        if (e.getClickCount() == 1) {
            firstClickMini = control != null && control.kind() == GraphRenderer.Control.Kind.MINIGRAPH
                    ? control.cardId() : null;
        }
        if (e.getClickCount() == 2 && firstClickMini != null && editor != null
                && Math.hypot(e.getX() - firstClickX, e.getY() - firstClickY) <= DOUBLE_CLICK_SLACK) {
            renameWait.stop();
            editor.openInnerGraph(firstClickMini);
            firstClickMini = null;
            dirty = true;
            return;
        }
        if (control != null && (control.kind() == GraphRenderer.Control.Kind.MINIGRAPH
                || control.kind() == GraphRenderer.Control.Kind.SCROLL
                || control.kind() == GraphRenderer.Control.Kind.SCROLL_BAR)) {
            control = null;
        }
        // The title is not a button: the click goes to the card, and a second slow one renames it.
        String onTitle = control != null && control.kind() == GraphRenderer.Control.Kind.TITLE ? control.cardId() : null;
        if (onTitle != null) {
            control = null;
        }
        if (control != null && control.kind() == GraphRenderer.Control.Kind.PLAY) {
            // The play button is in the middle of the card, where a double click to open it lands:
            // the video waits a little, and that double click opens the card instead.
            playWait.stop();
            if (e.getClickCount() == 1) {
                GraphRenderer.Control play = control;
                playWait.setOnFinished(f -> use(play));
                playWait.playFromStart();
                return;
            }
            control = null;
        }
        String under = e.getClickCount() == 1 ? renderer.cardAt(this, camera, e.getX(), e.getY()) : null;
        if (under != null && expanded.contains(under) && !under.equals(selected)
                && (control == null || control.kind() != GraphRenderer.Control.Kind.EXPAND)) {
            // The first click on an open card brings all of it to the middle; then its parts can be used.
            renameWait.stop();
            multiSelected.clear();
            selected = under;
            if (editor != null) {
                editor.cardSelected(under);
            }
            focusAnchorX = Double.NaN;
            focusAnchorY = Double.NaN;
            followed = under;
            centerOnOpen(under, 0.9);
            firstClickCard = under;
            firstClickX = e.getX();
            firstClickY = e.getY();
            dirty = true;
            return;
        }
        if (control != null) {
            use(control);
            dirty = true;
            return;
        }
        GraphRenderer.Ghost ghost = e.getClickCount() == 1 ? ghostAt(e.getX(), e.getY()) : null;
        if (ghost != null && editor != null) {
            if (ghost.elementId() != null) {
                editor.elementClicked(ghost.elementId());
            } else if (ghost.noteId() != null) {
                if (ghost.onClose(e.getX(), e.getY())) {
                    editor.noteGhostDismissed(ghost.cardId(), ghost.noteId());
                } else {
                    editor.noteGhostClicked(ghost.cardId(), ghost.noteId(), ghost.title(), e.getScreenX(), e.getScreenY());
                }
            } else if (ghost.onClose(e.getX(), e.getY())) {
                editor.ghostDismissed(ghost.cardId(), ghost.title());
            } else {
                editor.ghostClicked(ghost.cardId(), ghost.title(), e.getScreenX(), e.getScreenY());
            }
            dirty = true;
            return;
        }
        String clicked = renderer.cardAt(this, camera, e.getX(), e.getY());
        // The first click centers the card, so it slides from under the mouse before the second
        // click: a double click on a card is on the card the first click hit, never on the empty space.
        if (e.getClickCount() == 2 && clicked == null && firstClickCard != null
                && Math.hypot(e.getX() - firstClickX, e.getY() - firstClickY) <= DOUBLE_CLICK_SLACK) {
            clicked = firstClickCard;
        }
        if (e.getClickCount() == 1) {
            firstClickCard = clicked;
            firstClickX = e.getX();
            firstClickY = e.getY();
        }
        // A double click on the empty space does nothing: new cards come from the right click menu.
        if (e.getClickCount() == 2 && clicked == null) {
            dirty = true;
            return;
        } else if (e.getClickCount() == 2 && editor != null) {
            renameWait.stop();
            holdStill();
            editor.editCard(clicked);
        } else if (e.getClickCount() == 1) {
            if (e.isShortcutDown() && clicked != null) {
                toggleInSelection(clicked);
                dirty = true;
                return;
            }
            // A second, slow click on the card already selected renames it, as a folder in Windows:
            // it waits a little, and a double click in that time opens the card instead.
            boolean wasSelected = clicked != null && clicked.equals(selected) && multiSelected.isEmpty();
            renameWait.stop();
            if (wasSelected && editor != null && level != ZoomLevel.FARTHEST
                    && (!expanded.contains(clicked) || clicked.equals(onTitle))) {
                String id = clicked;
                renameWait.setOnFinished(f -> startRename(id));
                renameWait.playFromStart();
                dirty = true;
                return;
            }
            multiSelected.clear();
            selected = clicked;
            if (editor != null) {
                editor.cardSelected(clicked);
            }
            Visual visual = clicked == null ? null : visuals.get(clicked);
            if (visual != null) {
                focusAnchorX = Double.NaN;
                focusAnchorY = Double.NaN;
                followed = clicked;
                if (expanded.contains(clicked)) {
                    centerOnOpen(clicked, 0.9);
                } else {
                    camera.centerOn(visual.targetX, visual.targetY, getWidth(), getHeight());
                }
            }
        }
        dirty = true;
    }

    /** For tests: whether a second slow click is waiting to rename a card. */
    public boolean renameWaiting() {
        return renameWait.getStatus() == javafx.animation.Animation.Status.RUNNING;
    }

    /** How long a second click waits before it counts as "rename" rather than the start of a double click. */
    private final javafx.animation.PauseTransition renameWait = new javafx.animation.PauseTransition(javafx.util.Duration.millis(520));

    private final javafx.animation.PauseTransition playWait = new javafx.animation.PauseTransition(javafx.util.Duration.millis(350));

    /** The title of the card is edited where it is drawn. */
    private void startRename(String id) {
        Visual v = visuals.get(id);
        if (v == null || editor == null) {
            return;
        }
        // Where the renderer drew the title, open card or Módulo: the field takes its place and width.
        for (GraphRenderer.Control title : renderer.controls()) {
            if (title.kind() == GraphRenderer.Control.Kind.TITLE && id.equals(title.cardId())) {
                editor.renameCard(id, title.x() + 4, title.y() + title.height() / 2, title.width() - 4);
                return;
            }
        }
        double e = camera.scale();
        double left = camera.screenX(v.x - Node.WIDTH / 2) + 14 * e;
        double middle = camera.screenY(v.y - heightOf(id) / 2) + 28 * e;
        editor.renameCard(id, left, middle, Node.WIDTH * e - 28 * e);
    }

    private static final double DOUBLE_CLICK_SLACK = 12;
    private String firstClickCard;
    private String firstClickMini;
    private double firstClickX;
    private double firstClickY;

    /** Any card can change column, loose ones too; files placed on the graph cannot. */
    private boolean movable(String id) {
        Node node = graph.node(id);
        CardData card = cards.get(id);
        return node != null && card != null && !card.isFile() && visuals.containsKey(id);
    }

    /** While dragging, the card jumps to the column under most of it; its height stays. */
    private void followColumn(String id, double worldX) {
        Visual visual = visuals.get(id);
        if (visual == null || !(layout instanceof ColumnLayout columns)) {
            return;
        }
        lifted = id;
        visual.baseX = columns.columnX(columnUnder(worldX, id));
        visual.targetX = visual.baseX + roomBefore(visual.baseX, id, openModulos());
        dirty = true;
    }

    /**
     * Keeps the column if the card fits there, between its prerequisites and its dependents;
     * otherwise the card slides back and nothing else changes.
     */
    private void dropInColumn(String id) {
        Visual visual = visuals.get(id);
        if (visual == null || !(layout instanceof ColumnLayout columns)) {
            return;
        }
        int column = columns.columnAt(visual.baseX);
        Integer current = columns.columns(laidOut()).get(id);
        if ((current != null && current == column) || !columns.allows(laidOut(), id, column)) {
            visual.baseX = movingStartX;
            visual.targetX = movingStartX + roomBefore(movingStartX, id, openModulos());
            return;
        }
        if (editor == null) {
            graph = graph.withColumn(id, column);
            recompute();
        } else {
            editor.columnChosen(id, column);
        }
    }

    /** A click on a card's button or checkbox. */
    private void use(GraphRenderer.Control control) {
        String id = control.cardId();
        switch (control.kind()) {
            case ACCEPT, REFUSE -> {
                if (editor != null) {
                    List<String> changes = id.startsWith(Proposal.EDGE) ? List.of(id.substring(Proposal.EDGE.length()))
                            : answered(id);
                    if (!changes.isEmpty()) {
                        editor.proposalsAnswered(changes, control.kind() == GraphRenderer.Control.Kind.ACCEPT);
                    }
                }
            }
            case EXPAND -> setExpanded(id, !expanded.contains(id));
            case TASK -> {
                if (editor != null) {
                    editor.taskToggled(id, control.index());
                } else {
                    toggleTaskHere(id, control.index());
                }
            }
            case REVEAL -> {
                if (!revealed.remove(id)) {
                    revealed.add(id);
                }
            }
            case PLAY -> {
                if (editor != null && cards.get(id) != null
                        && cards.get(id).look() instanceof io.github.luanfrombrazil.kvasir.graph.view.data.Look.Video video) {
                    editor.cardUsed(id);
                    editor.openLink(video.link());
                } else if (editor != null && cards.get(id) != null
                        && cards.get(id).look() instanceof io.github.luanfrombrazil.kvasir.graph.view.data.Look.Project project
                        && project.url() != null) {
                    editor.openLink(project.url());
                }
            }
            case DONE -> {
                if (editor != null) {
                    editor.doneToggled(id);
                }
            }
            case LINK -> {
                CardData card = cards.get(id);
                if (editor != null && card != null && control.index() < card.details().size()
                        && card.details().get(control.index()).link() != null) {
                    String link = card.details().get(control.index()).link();
                    if (!link.startsWith(CARD_LINK)) {
                        editor.cardUsed(id);
                    }
                    goTo(link);
                }
            }
            case RELATED -> goTo(CARD_LINK + id);
            case OPEN -> {
                if (editor != null) {
                    editor.editCard(id);
                }
            }
            case ADD_TASK -> {
                if (editor != null) {
                    editor.addTaskAsked(id);
                }
            }
            case COLOR -> {
                if (editor != null) {
                    editor.noteColorChosen(id, control.index());
                }
            }
        }
    }

    /** The link of a card, as a related one gives it. */
    public static final String CARD_LINK = "card:";

    /** A related card of this graph is flown to here; anything else, a card elsewhere included, goes to the editor. */
    private void goTo(String link) {
        if (link.startsWith(CARD_LINK) && visuals.containsKey(link.substring(CARD_LINK.length()))) {
            focusCard(link.substring(CARD_LINK.length()));
        } else if (editor != null) {
            editor.openLink(link);
        }
    }

    /** Without an editor, as in the lab, the checkbox only changes what is drawn. */
    private void toggleTaskHere(String id, int index) {
        CardData card = cards.get(id);
        List<CardData.Task> tasks = new ArrayList<>(card.tasks());
        CardData.Task task = tasks.get(index);
        tasks.set(index, new CardData.Task(task.text(), !task.done()));
        long done = tasks.stream().filter(CardData.Task::done).count();
        cards.put(id, new CardData(id, card.title(), card.stateColor(), (double) done / tasks.size(), card.weight(),
                tasks, card.details(), card.hasInnerGraph(), card.showsProgress(), card.inError(), card.isFile(),
                card.look(), card.headline(), card.about()));
    }

    public CardData card(String id) {
        return cards.get(id);
    }

    public boolean isExpanded(String id) {
        return expanded.contains(id);
    }

    /** Expands the card and brings the camera up close to it, where the expanded card shows. */
    public void showExpanded(String id) {
        Visual visual = visuals.get(id);
        if (visual == null) {
            return;
        }
        // The same button again closes it, without moving the camera.
        if (expanded.contains(id)) {
            setExpanded(id, false);
            return;
        }
        expanded.add(id);
        focusCard(id);
        // Only as close as it takes to read it up close; never closer than the camera already is.
        double nearScale = parameters.zoomThresholds[2] * 1.02;
        if (camera.scale() < nearScale) {
            camera.zoomAtCursor(getWidth() / 2, getHeight() / 2, nearScale / camera.scale());
        }
        centerOnOpen(id, 0.55);
        // At once: on the way the card could be off the screen, and that closes it.
        camera.jumpToTarget();
        updateLevel();
        dirty = true;
    }

    /**
     * The camera on the whole open card: centered on it, and farther when it does not fit.
     *
     * @param share how much of the width the open card may take
     */
    private void centerOnOpen(String id, double share) {
        Visual visual = visuals.get(id);
        CardData card = cards.get(id);
        if (visual == null || card == null) {
            return;
        }
        double[] size = GraphRenderer.openSize(card);
        double fit = Math.min(getWidth() * share / size[0], getHeight() * 0.8 / size[1]);
        if (fit > 0 && fit < camera.scale() - 0.01) {
            camera.zoomAtCursor(getWidth() / 2, getHeight() / 2, fit / camera.scale());
        }
        camera.centerOn(visual.targetX - Node.WIDTH / 2 + size[0] / 2, visual.targetY - heightOf(id) / 2 + size[1] / 2,
                getWidth(), getHeight());
    }

    public void setExpanded(String id, boolean value) {
        if (value) {
            expanded.add(id);
        } else {
            expanded.remove(id);
        }
        dirty = true;
    }

    /** For tests: the clickable parts drawn in the last frame. */
    public List<GraphRenderer.Control> controls() {
        return renderer.controls();
    }

    List<Edge> connections() {
        return graph.connections();
    }
}
