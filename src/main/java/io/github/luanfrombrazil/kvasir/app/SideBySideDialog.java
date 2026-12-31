package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.ui.AppDialog;
import io.github.luanfrombrazil.kvasir.versions.VaultVersions;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

import java.util.List;
import java.util.Optional;

/**
 * Lado a lado (G-1): the files of a card in conflict as this computer has them and as they came
 * from there, one column each, with Manter o meu and Manter o de lá.
 */
final class SideBySideDialog {

    private final AppDialog dialog;

    SideBySideDialog(Window owner, String name, List<VaultVersions.Sides> sides) {
        dialog = new AppDialog(owner, name);
        dialog.content(grid(sides));
        dialog.cancel();
        dialog.button(VaultVersions.Side.THEIRS.name(), "Manter o de lá", AppDialog.Kind.SECONDARY);
        dialog.button(VaultVersions.Side.MINE.name(), "Manter o meu", AppDialog.Kind.PRIMARY);
    }

    /** One row per file: the name over the two versions. */
    static GridPane grid(List<VaultVersions.Sides> sides) {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(6);
        grid.getStyleClass().add("side-by-side");
        ColumnConstraints half = new ColumnConstraints();
        half.setPercentWidth(50);
        half.setHgrow(Priority.ALWAYS);
        ColumnConstraints other = new ColumnConstraints();
        other.setPercentWidth(50);
        other.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(half, other);
        Label mine = new Label("Meu");
        Label theirs = new Label("De lá");
        mine.getStyleClass().add("versions-section");
        theirs.getStyleClass().add("versions-section");
        grid.add(mine, 0, 0);
        grid.add(theirs, 1, 0);
        int row = 1;
        for (VaultVersions.Sides side : sides) {
            Label file = new Label(side.path().startsWith(".properties/") ? "Propriedades" : "Nota");
            file.getStyleClass().add("home-meta");
            grid.add(file, 0, row++, 2, 1);
            grid.add(area(side.mine()), 0, row);
            grid.add(area(side.theirs()), 1, row++);
        }
        grid.setPrefWidth(860);
        return grid;
    }

    private static TextArea area(String text) {
        TextArea area = new TextArea(text == null ? "Apagado" : text);
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(14);
        area.getStyleClass().add("side-by-side-text");
        return area;
    }

    Optional<VaultVersions.Side> showAndWait() {
        return dialog.showAndWait().map(VaultVersions.Side::valueOf);
    }
}
