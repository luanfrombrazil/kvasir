package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.track.Track;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The notice floating over a graph with proposals (M-24): how many there are, and Aceitar tudo and
 * Recusar tudo, for this graph or for the whole track.
 */
final class ProposalsToast {

    interface Actions {
        void accept(List<String> changeIds);

        void refuse(List<String> changeIds);
    }

    private final StackPane area;
    private final Actions actions;
    private final HBox toast = new HBox(8);
    private final Label count = new Label();
    private final ToggleButton graph = new ToggleButton("Este grafo");
    private final ToggleButton track = new ToggleButton("Trilha");
    private List<String> inGraph = List.of();
    private List<String> inTrack = List.of();

    ProposalsToast(StackPane area, Actions actions) {
        this.area = area;
        this.actions = actions;
        ToggleGroup scope = new ToggleGroup();
        graph.setToggleGroup(scope);
        track.setToggleGroup(scope);
        graph.setSelected(true);
        scope.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                was.setSelected(true);
            }
            showCount();
        });
        graph.getStyleClass().add("proposals-scope");
        track.getStyleClass().add("proposals-scope");
        Button accept = new Button("Aceitar tudo");
        accept.getStyleClass().add("proposal-accept");
        accept.setOnAction(e -> actions.accept(chosen()));
        Button refuse = new Button("Recusar tudo");
        refuse.getStyleClass().add("proposal-refuse");
        refuse.setOnAction(e -> actions.refuse(chosen()));
        count.getStyleClass().add("proposals-count");
        toast.getChildren().addAll(count, graph, track, accept, refuse);
        toast.setAlignment(Pos.CENTER_LEFT);
        toast.getStyleClass().addAll("deck-toast", "proposals-toast");
        toast.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(toast, Pos.TOP_CENTER);
        StackPane.setMargin(toast, new Insets(16, 0, 0, 0));
    }

    /**
     * @param here the proposals drawn in the open graph
     * @param open the track of the open graph
     */
    void show(Collection<String> here, Track open, Draft draft) {
        Set<String> graphIds = new LinkedHashSet<>(here);
        List<String> trackIds = new ArrayList<>();
        for (Draft.Change change : draft.changes()) {
            if (open != null && Objects.equals(open.id(), change.trackId())) {
                trackIds.add(change.id());
            }
        }
        inGraph = draft.changes().stream().map(Draft.Change::id).filter(graphIds::contains).toList();
        inTrack = trackIds;
        boolean any = !inGraph.isEmpty();
        // The choice of scope only when the track has proposals outside this graph.
        boolean both = any && inTrack.size() > inGraph.size();
        graph.setVisible(both);
        graph.setManaged(both);
        track.setVisible(both);
        track.setManaged(both);
        if (!both) {
            graph.setSelected(true);
        }
        showCount();
        if (any && !area.getChildren().contains(toast)) {
            area.getChildren().add(toast);
        } else if (!any) {
            area.getChildren().remove(toast);
        }
    }

    void hide() {
        area.getChildren().remove(toast);
    }

    private List<String> chosen() {
        return track.isSelected() ? inTrack : inGraph;
    }

    private void showCount() {
        int n = chosen().size();
        count.setText(n == 1 ? "1 proposta" : n + " propostas");
    }

    /** For tests. */
    boolean shown() {
        return area.getChildren().contains(toast);
    }

    /** For tests. */
    String countText() {
        return count.getText();
    }

    /** For tests: the scope Trilha. */
    void chooseTrack() {
        track.setSelected(true);
    }
}
