package io.github.luanfrombrazil.kvasir.filter;

import io.github.luanfrombrazil.kvasir.ui.Icons;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The screen of a filter (2.3.1): its rules, each a field, an operator and a value, joined by E or
 * OU, and groups of rules inside it. Every change is handed on at once; it holds no cards.
 */
public final class FilterPanel extends VBox {

    /** The tree being edited: plain, so a value can change while its field keeps the focus. */
    private static final class EditedGroup {
        Filter.Join join;
        boolean negated;
        final List<Object> items = new ArrayList<>();
    }

    private static final class EditedRule {
        String field;
        Filter.Operator operator;
        final List<String> values = new ArrayList<>();
    }

    private final List<Field> fields;
    private final Consumer<Filter.Group> changed;
    private final Runnable saveAsView;
    private final EditedGroup root;

    /** @param saveAsView keeps the rules as a view of their own; null shows no button for it */
    public FilterPanel(List<Field> fields, Filter.Group filter, Consumer<Filter.Group> changed, Runnable saveAsView) {
        this.saveAsView = saveAsView;
        this.fields = List.copyOf(fields);
        this.changed = changed;
        this.root = edited(filter);
        getStyleClass().add("filter-panel");
        setSpacing(8);
        draw();
    }

    /** For tests: the filter as it stands. */
    public Filter.Group filter() {
        return group(root);
    }

    private void draw() {
        Label title = new Label("Filtros");
        title.getStyleClass().add("filter-title");
        HBox head = new HBox(title, space());
        head.setAlignment(Pos.CENTER_LEFT);
        if (!root.items.isEmpty()) {
            Button clear = new Button("Limpar");
            clear.getStyleClass().add("filter-clear");
            clear.setFocusTraversable(false);
            clear.setOnAction(e -> {
                root.items.clear();
                root.join = Filter.Join.ALL;
                draw();
                emit();
            });
            head.getChildren().add(clear);
        }
        getChildren().setAll(head, groupBox(root, null));
        if (saveAsView != null) {
            Button save = new Button("Salvar como visualização");
            save.setOnAction(e -> saveAsView.run());
            HBox foot = new HBox(space(), save);
            foot.getStyleClass().add("filter-foot");
            getChildren().add(foot);
        }
        // The panel is as wide as its rules ask for.
        if (getScene() != null && getScene().getWindow() != null) {
            getScene().getWindow().sizeToScene();
        }
    }

    private static Pane space() {
        Pane space = new Pane();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    private void emit() {
        changed.accept(group(root));
    }

    /** A group: the E/OU between its rules, each rule or inner group, and the buttons that add. */
    private Node groupBox(EditedGroup group, EditedGroup parent) {
        VBox box = new VBox(6);
        box.getStyleClass().add(parent == null ? "filter-root" : "filter-group");
        if (parent != null || group.items.size() > 1) {
            HBox head = new HBox(6);
            head.setAlignment(Pos.CENTER_LEFT);
            ToggleButton join = new ToggleButton(group.join.label());
            join.getStyleClass().add("filter-join");
            join.setTooltip(new Tooltip(group.join == Filter.Join.ALL ? "Todas" : "Qualquer uma"));
            join.setOnAction(e -> {
                group.join = group.join == Filter.Join.ALL ? Filter.Join.ANY : Filter.Join.ALL;
                draw();
                emit();
            });
            head.getChildren().add(join);
            if (parent != null) {
                ToggleButton not = new ToggleButton("Não");
                not.getStyleClass().add("filter-join");
                not.setSelected(group.negated);
                not.setOnAction(e -> {
                    group.negated = not.isSelected();
                    emit();
                });
                head.getChildren().addAll(not, space(), remove(() -> {
                    parent.items.remove(group);
                    draw();
                    emit();
                }));
            }
            box.getChildren().add(head);
        }
        for (Object item : group.items) {
            box.getChildren().add(item instanceof EditedGroup inner ? groupBox(inner, group) : ruleRow((EditedRule) item, group));
        }
        Button addRule = add("Adicionar regra");
        addRule.setOnAction(e -> {
            group.items.add(newRule());
            draw();
            emit();
        });
        HBox adds = new HBox(4, addRule);
        if (parent == null) {
            Button addGroup = add("Adicionar grupo");
            addGroup.setOnAction(e -> {
                EditedGroup inner = new EditedGroup();
                inner.join = Filter.Join.ANY;
                inner.items.add(newRule());
                group.items.add(inner);
                draw();
                emit();
            });
            adds.getChildren().add(addGroup);
        }
        adds.setAlignment(Pos.CENTER_LEFT);
        box.getChildren().add(adds);
        return box;
    }

    private EditedRule newRule() {
        EditedRule rule = new EditedRule();
        Field first = fields.stream().filter(f -> f.kind() == Filter.Kind.SELECTION).findFirst().orElse(fields.getFirst());
        rule.field = first.key();
        rule.operator = Filter.Operator.of(first.kind()).getFirst();
        return rule;
    }

    /** A rule: the field, its operator, the value as the operator asks for it, and the ×. */
    private Node ruleRow(EditedRule rule, EditedGroup group) {
        Field field = field(rule.field);
        ComboBox<Field> fieldChoice = new ComboBox<>();
        fieldChoice.getItems().setAll(fields);
        fieldChoice.setValue(field);
        fieldChoice.setCellFactory(list -> named());
        fieldChoice.setButtonCell(named());
        fieldChoice.getStyleClass().add("filter-field");
        fieldChoice.setOnAction(e -> {
            Field chosen = fieldChoice.getValue();
            if (chosen != null && !chosen.key().equals(rule.field)) {
                boolean sameKind = field != null && field.kind() == chosen.kind();
                rule.field = chosen.key();
                if (!sameKind) {
                    rule.operator = Filter.Operator.of(chosen.kind()).getFirst();
                }
                rule.values.clear();
                draw();
                emit();
            }
        });
        ComboBox<Filter.Operator> operator = new ComboBox<>();
        Filter.Kind kind = field == null ? Filter.Kind.TEXT : field.kind();
        operator.getItems().setAll(Filter.Operator.of(kind));
        operator.setValue(rule.operator);
        operator.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(Filter.Operator op) {
                return op == null ? "" : op.label();
            }

            @Override
            public Filter.Operator fromString(String text) {
                return null;
            }
        });
        operator.getStyleClass().add("filter-operator");
        operator.setOnAction(e -> {
            if (operator.getValue() != null && operator.getValue() != rule.operator) {
                rule.operator = operator.getValue();
                // The values that still fit the new operator are kept; the rest go.
                if (rule.operator.arity() >= 0 && rule.values.size() > rule.operator.arity()) {
                    rule.values.subList(rule.operator.arity(), rule.values.size()).clear();
                }
                draw();
                emit();
            }
        });
        HBox row = new HBox(6, fieldChoice, operator);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("filter-rule");
        Node value = valueEditor(rule, field);
        if (value != null) {
            HBox.setHgrow(value, Priority.ALWAYS);
            row.getChildren().add(value);
        } else {
            row.getChildren().add(space());
        }
        row.getChildren().add(remove(() -> {
            group.items.remove(rule);
            draw();
            emit();
        }));
        return row;
    }

    private Node valueEditor(EditedRule rule, Field field) {
        int arity = rule.operator.arity();
        if (arity == 0 || field == null) {
            return null;
        }
        return switch (field.kind()) {
            case SELECTION -> arity == -1 ? options(rule, field) : option(rule, field);
            case TEXT -> text(rule, 0, "");
            case NUMBER -> arity == 2 ? pair(text(rule, 0, ""), text(rule, 1, "")) : text(rule, 0, "");
            case DATE -> switch (rule.operator) {
                case NEXT_DAYS -> {
                    HBox box = new HBox(6, text(rule, 0, "7"), new Label("dias"));
                    box.setAlignment(Pos.CENTER_LEFT);
                    yield box;
                }
                case BETWEEN -> pair(day(rule, 0), day(rule, 1));
                default -> day(rule, 0);
            };
        };
    }

    private Node option(EditedRule rule, Field field) {
        ComboBox<Field.Option> choice = new ComboBox<>();
        choice.getItems().setAll(field.options());
        choice.setCellFactory(list -> optionCell());
        choice.setButtonCell(optionCell());
        choice.setValue(field.options().stream().filter(o -> !rule.values.isEmpty() && o.id().equals(rule.values.getFirst()))
                .findFirst().orElse(null));
        choice.setMaxWidth(Double.MAX_VALUE);
        choice.setOnAction(e -> {
            set(rule, 0, choice.getValue() == null ? null : choice.getValue().id());
            emit();
        });
        return choice;
    }

    /** "é um de": a box per option, the chosen ones named on the button. */
    private Node options(EditedRule rule, Field field) {
        MenuButton button = new MenuButton();
        button.getStyleClass().add("filter-options");
        button.setMaxWidth(Double.MAX_VALUE);
        Runnable name = () -> button.setText(rule.values.isEmpty() ? "—"
                : String.join(", ", rule.values.stream().map(field::optionName).toList()));
        for (Field.Option option : field.options()) {
            CheckMenuItem item = new CheckMenuItem(option.name());
            item.setSelected(rule.values.contains(option.id()));
            item.setOnAction(e -> {
                if (item.isSelected()) {
                    rule.values.add(option.id());
                } else {
                    rule.values.remove(option.id());
                }
                name.run();
                emit();
            });
            button.getItems().add(item);
        }
        name.run();
        return button;
    }

    private TextField text(EditedRule rule, int index, String prompt) {
        TextField field = new TextField(rule.values.size() > index ? rule.values.get(index) : "");
        field.setPromptText(prompt);
        field.getStyleClass().add("filter-value");
        field.setPrefColumnCount(6);
        field.textProperty().addListener((o, was, now) -> {
            set(rule, index, now);
            emit();
        });
        return field;
    }

    private DatePicker day(EditedRule rule, int index) {
        DatePicker picker = new DatePicker();
        if (rule.values.size() > index) {
            try {
                picker.setValue(LocalDate.parse(rule.values.get(index)));
            } catch (java.time.format.DateTimeParseException ignored) {
                // left empty
            }
        }
        picker.setPrefWidth(130);
        picker.valueProperty().addListener((o, was, now) -> {
            set(rule, index, now == null ? null : now.toString());
            emit();
        });
        return picker;
    }

    private static Node pair(Node first, Node second) {
        HBox box = new HBox(6, first, new Label("e"), second);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private static void set(EditedRule rule, int index, String value) {
        while (rule.values.size() <= index) {
            rule.values.add("");
        }
        rule.values.set(index, value == null ? "" : value);
    }

    private Field field(String key) {
        return fields.stream().filter(f -> f.key().equals(key)).findFirst().orElse(null);
    }

    private static Button remove(Runnable action) {
        Button button = new Button();
        button.setGraphic(Icons.icon("close", 12));
        button.getStyleClass().addAll("icon-button", "row-remove");
        button.setTooltip(new Tooltip("Remover"));
        button.setOnAction(e -> action.run());
        return button;
    }

    private static Button add(String text) {
        Button button = new Button(text, Icons.icon("plus", 14));
        button.getStyleClass().add("add-button");
        return button;
    }

    private static ListCell<Field> named() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Field item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.name());
            }
        };
    }

    private static ListCell<Field.Option> optionCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Field.Option item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.name());
                setGraphic(empty || item == null || item.color() == null ? null : new Circle(4, Color.web(item.color())));
            }
        };
    }

    private static EditedGroup edited(Filter.Group group) {
        EditedGroup edited = new EditedGroup();
        edited.join = group.join();
        edited.negated = group.negated();
        for (Filter.Condition condition : group.conditions()) {
            switch (condition) {
                case Filter.Group inner -> edited.items.add(edited(inner));
                case Filter.Rule rule -> {
                    EditedRule copy = new EditedRule();
                    copy.field = rule.field();
                    copy.operator = rule.operator();
                    copy.values.addAll(rule.values());
                    edited.items.add(copy);
                }
            }
        }
        return edited;
    }

    private static Filter.Group group(EditedGroup edited) {
        List<Filter.Condition> conditions = new ArrayList<>();
        for (Object item : edited.items) {
            if (item instanceof EditedGroup inner) {
                conditions.add(group(inner));
            } else if (item instanceof EditedRule rule) {
                List<String> values = rule.values.stream().filter(Objects::nonNull).toList();
                // A rule still without its value lets everything through while it is being written.
                if (rule.operator.arity() != 0 && values.stream().allMatch(String::isBlank)) {
                    continue;
                }
                conditions.add(new Filter.Rule(rule.field, rule.operator, values));
            }
        }
        return new Filter.Group(edited.join, edited.negated, conditions);
    }
}
