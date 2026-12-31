package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Objects;

/** A seção Bibliografia do editor do card: as obras, a ★ da principal e o campo que busca na Biblioteca. */
final class BibliographySection implements PropertySection {

    private final CardEditorPane pane;

    BibliographySection(CardEditorPane pane) {
        this.pane = pane;
    }

    /**
     * The bibliography: works of the Biblioteca, each opening in the reader, the ★ marking the main
     * ones. A work whose file went away stays as a ghost. The field searches the Biblioteca.
     */
    @Override
    public String key() {
        return "bibliography";
    }

    @Override
    public PropertyKind<?> kind() {
        return PropertyKind.BIBLIOGRAPHY;
    }

    @Override
    public Node draw() {
        List<io.github.luanfrombrazil.kvasir.property.BibliographyProperty.Work> works = pane.card
                .property(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class)
                .map(io.github.luanfrombrazil.kvasir.property.BibliographyProperty::works).orElse(List.of());
        VBox section = pane.section("Bibliografia", works.isEmpty() ? "" : String.valueOf(works.size()));
        for (int i = 0; i < works.size(); i++) {
            int index = i;
            var work = works.get(i);
            boolean found = pane.host.workFound(work.key());
            Label title = new Label(work.title());
            title.getStyleClass().add("video-title");
            title.setWrapText(true);
            Label detail = new Label(work.author() == null ? "" : work.author());
            detail.getStyleClass().add("row-detail");
            detail.setWrapText(true);
            detail.setWrapText(true);
            VBox text = new VBox(2, title);
            if (work.author() != null) {
                text.getChildren().add(detail);
            }
            text.setMinWidth(0);
            HBox.setHgrow(text, Priority.ALWAYS);
            Button star = new Button();
            star.setGraphic(Icons.icon("star", 14, work.main() ? Palette.STAR : Palette.STAR_OFF));
            star.getStyleClass().addAll("icon-button", "work-star");
            star.setTooltip(new Tooltip(work.main() ? "Principal" : "Complementar"));
            star.setAccessibleText(work.main() ? "Principal" : "Complementar");
            star.setOnAction(e -> {
                pane.apply(() -> pane.editor.change(pane.card, PropertyKind.BIBLIOGRAPHY, p -> p.works().set(index, p.works().get(index).withMain(!work.main()))));
                e.consume();
            });
            HBox row = new HBox(10, Icons.icon("book", 16), text, star,
                    pane.removeButton(() -> pane.apply(() -> pane.editor.change(pane.card, PropertyKind.BIBLIOGRAPHY, p -> p.works().remove((int) index)))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().addAll("editor-row", "work-row");
            if (found) {
                row.setOnMouseClicked(e -> {
                    if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                        pane.host.cardUsed(pane.card);
                        pane.host.openWork(work.key());
                    }
                });
            } else {
                row.getStyleClass().add("work-ghost");
            }
            section.getChildren().add(row);
        }
        section.getChildren().add(workField());
        return section;
    }

    /** The field that searches the Biblioteca by title or author; a pick joins the bibliography. */
    private Node workField() {
        Node box = pane.addField("Adicionar da Biblioteca", text -> {
        });
        TextField field = (TextField) ((StackPane) box).getChildren().getFirst();
        field.setId("bibliography-field");
        ContextMenu matches = new ContextMenu();
        matches.getStyleClass().add("work-matches");
        Runnable show = () -> {
            var bibliography = pane.card.property(io.github.luanfrombrazil.kvasir.property.BibliographyProperty.class);
            String typed = field.getText().strip().toLowerCase(java.util.Locale.ROOT);
            matches.getItems().clear();
            for (var work : pane.host.libraryWorks()) {
                if (bibliography.map(b -> b.has(work.key())).orElse(false)) {
                    continue;
                }
                String about = (work.title() + " " + Objects.requireNonNullElse(work.author(), ""))
                        .toLowerCase(java.util.Locale.ROOT);
                if (!typed.isEmpty() && !about.contains(typed)) {
                    continue;
                }
                Label name = new Label(work.title());
                VBox lines = new VBox(1, name);
                if (work.author() != null) {
                    Label author = new Label(work.author());
                    author.getStyleClass().add("label-text");
                    lines.getChildren().add(author);
                }
                CustomMenuItem item = new CustomMenuItem(lines, true);
                item.setOnAction(e -> pane.apply(() -> pane.editor.add(pane.card, PropertyKind.BIBLIOGRAPHY, p -> p.add(work))));
                matches.getItems().add(item);
                if (matches.getItems().size() == 8) {
                    break;
                }
            }
            MenuItem search = new MenuItem("Buscar livro", Icons.icon("search", 14));
            search.setOnAction(e -> pane.host.searchLibrary(pane.card, field.getText().strip()));
            matches.getItems().add(search);
            if (!matches.isShowing() && field.getScene() != null) {
                matches.show(field, javafx.geometry.Side.BOTTOM, 0, 2);
            }
        };
        field.textProperty().addListener((o, was, now) -> show.run());
        field.focusedProperty().addListener((o, was, focused) -> {
            if (focused) {
                show.run();
            }
        });
        field.setOnAction(e -> {
            if (!matches.getItems().isEmpty()) {
                matches.getItems().getFirst().fire();
            }
        });
        return box;
    }
}
