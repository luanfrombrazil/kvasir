package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** A seção Repositório do editor do card (D-109): o dono e o nome no GitHub, e o campo que recebe o link. */
final class RepositorySection implements PropertySection {

    private final CardEditorPane pane;

    RepositorySection(CardEditorPane pane) {
        this.pane = pane;
    }

    /**
     * The repository of the card on GitHub (D-109): its owner and name, a click opening it in the
     * browser; a link of GitHub pasted in the field becomes it, and the card may then be a Projeto.
     */
    @Override
    public String key() {
        return "repository";
    }

    @Override
    public PropertyKind<?> kind() {
        return PropertyKind.REPOSITORY;
    }

    @Override
    public Node draw() {
        var repository = pane.card.property(io.github.luanfrombrazil.kvasir.property.RepositoryProperty.class)
                .map(io.github.luanfrombrazil.kvasir.property.RepositoryProperty::repository).orElse(null);
        VBox section = pane.section("Repositório", "");
        if (repository != null) {
            String[] named = io.github.luanfrombrazil.kvasir.project.GitHub.repository(repository.url())
                    .orElse(new String[]{repository.owner(), repository.name()});
            Label title = new Label(repository.name() != null ? repository.name() : named[1]);
            title.getStyleClass().add("video-title");
            Label detail = new Label(repository.owner() != null ? repository.owner() : named[0] == null ? "" : named[0]);
            detail.getStyleClass().add("row-detail");
            VBox text = new VBox(2, title, detail);
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            HBox row = new HBox(10, io.github.luanfrombrazil.kvasir.ui.Icons.icon("git-branch", 16), text,
                    pane.removeButton(() -> pane.apply(() -> pane.editor.removeAll(pane.card, PropertyKind.REPOSITORY))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            row.setOnMouseClicked(e -> {
                if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                    pane.host.openLink(repository.url());
                }
            });
            Tooltip.install(row, new Tooltip(repository.url()));
            section.getChildren().add(row);
        } else {
            section.getChildren().add(pane.withId("repository-field", pane.addField("Colar link do GitHub", text -> {
                if (io.github.luanfrombrazil.kvasir.project.GitHub.isRepository(text)) {
                    pane.apply(() -> pane.editor.put(pane.card, PropertyKind.REPOSITORY, new io.github.luanfrombrazil.kvasir.property.RepositoryProperty(new io.github.luanfrombrazil.kvasir.property.RepositoryProperty.Repository(io.github.luanfrombrazil.kvasir.project.GitHub.canonical(text.strip())))));
                    pane.host.fetchRepository(pane.card);
                }
            })));
        }
        return section;
    }
}
