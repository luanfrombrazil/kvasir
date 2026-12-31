package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.property.TasksProperty;
import io.github.luanfrombrazil.kvasir.ui.Icons;
import io.github.luanfrombrazil.kvasir.ui.Palette;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;

/** A seção Tarefas do editor do card: a lista com a barra de progresso e o campo que adiciona uma tarefa. */
final class TasksSection implements PropertySection {

    private final CardEditorPane pane;

    TasksSection(CardEditorPane pane) {
        this.pane = pane;
    }

    @Override
    public String key() {
        return "tasks";
    }

    @Override
    public PropertyKind<?> kind() {
        return PropertyKind.TASKS;
    }

    @Override
    public Node draw() {
        List<TasksProperty.Task> tasks = pane.card.property(TasksProperty.class).map(TasksProperty::tasks).orElse(List.of());
        long done = tasks.stream().filter(TasksProperty.Task::done).count();
        VBox section = pane.section("Tarefas", tasks.isEmpty() ? "" : done + "/" + tasks.size());
        if (!tasks.isEmpty()) {
            // The bar of the header, as in the screens.
            HBox head = (HBox) section.getChildren().getFirst();
            head.getChildren().add(pane.progressBar((double) done / tasks.size()));
        }
        for (int i = 0; i < tasks.size(); i++) {
            int index = i;
            CheckBox task = new CheckBox(tasks.get(i).text());
            task.setSelected(tasks.get(i).done());
            if (tasks.get(i).done()) {
                task.getStyleClass().add("task-done");
            }
            task.setOnAction(e -> pane.apply(() -> pane.editor.change(pane.card, PropertyKind.TASKS, p -> p.setDone(index, task.isSelected()))));
            task.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(task, Priority.ALWAYS);
            HBox row = new HBox(8, Icons.icon("handle", 14, Palette.TEXT_3), task,
                    pane.removeButton(() -> pane.apply(() -> pane.editor.change(pane.card, PropertyKind.TASKS, p -> p.tasks().remove((int) index)))));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("editor-row");
            section.getChildren().add(row);
        }
        section.getChildren().add(pane.withId("tasks-field", pane.addField("Adicionar tarefa", text -> pane.apply(() -> pane.editor.addTask(pane.card, text)))));
        return section;
    }
}
