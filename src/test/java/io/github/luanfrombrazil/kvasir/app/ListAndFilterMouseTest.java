package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.list.ListRow;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.property.PropertyKind;
import io.github.luanfrombrazil.kvasir.track.Selection;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

/**
 * The list, its columns, the filter and the saved views, used with the mouse. Only runs with:
 * mvn test -Dcapture=true -Dtest=ListAndFilterMouseTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ListAndFilterMouseTest {

    @TempDir
    Path root;

    private MainView view;

    @Test
    void theListIsArrangedFilteredAndSaved() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Engenharia de Computação");
            LevelEditor setup = new LevelEditor(vault, track);
            String module = "task";
            String book = "note";
            Selection term = setup.createSelection("Semestre", List.of("2026/2", "2027/1"));
            String done = track.firstOption(StateOption.Category.DONE).orElseThrow().id();
            String doing = track.firstOption(StateOption.Category.IN_PROGRESS).orElseThrow().id();
            Card calculus = setup.createCard("Cálculo com Funções de Várias Variáveis I", null, LevelEditor.NEW_SHAPE + module);
            Card mechanics = setup.createCard("Fundamentos de Mecânica", null, LevelEditor.NEW_SHAPE + module);
            Card easy = setup.createCard("Calculus Made Easy", null, LevelEditor.NEW_SHAPE + book);
            Card algebra = setup.createCard("Álgebra Linear", null, LevelEditor.NEW_SHAPE + module);
            setup.setState(calculus, doing);
            setup.setState(algebra, done);
            setup.setSelection(calculus, term.id(), term.options().get(0).id());
            setup.setSelection(mechanics, term.id(), term.options().get(1).id());
            for (Card card : List.of(calculus, mechanics)) {
                setup.addTask(card, "Lista 1");
                setup.addTask(card, "Lista 2");
            }
            setup.change(calculus, PropertyKind.TASKS, p -> p.setDone(0, true));
            setup.addDate(calculus, DateProperty.onDay("Prova 1", LocalDate.now()));
            setup.addDate(algebra, DateProperty.onDay("Revisão", LocalDate.now()));
            Track other = vault.createTrack("Idiomas");
            LevelEditor second = new LevelEditor(vault, other);
            Card spoken = second.createCard("Conversação", null);
            second.addDate(spoken, DateProperty.onDay("Aula", LocalDate.now()));
            Card finished = second.createCard("Leitura", null);
            second.setState(finished, other.firstOption(StateOption.Category.DONE).orElseThrow().id());
            second.addDate(finished, DateProperty.onDay("Entrega", LocalDate.now()));

            Hands.play(() -> view = new MainView(vault), 1440, 900, "/io/github/luanfrombrazil/kvasir/app/kvasir.css",
                    hands -> script(hands, track));
        }
    }

    private void script(Hands hands, Track track) {
        hands.then(() -> view.showView("list"));
        hands.pause(20);
        hands.click(() -> hands.find("Título"));
        hands.check(() -> titles().getFirst().equals("Álgebra Linear"), () -> "sorted " + titles());
        // Colunas: Semestre is shown, then dragged to come after Estado; Próxima data is hidden.
        hands.click(() -> hands.find("Colunas"));
        hands.click(() -> row(hands, "Semestre"));
        hands.check(() -> view.views.listView().shownColumns().size() == 5, () -> "columns " + view.views.listView().shownColumns());
        hands.drag(() -> Hands.middle(row(hands, "Semestre")), () -> Hands.middle(row(hands, "Progresso")));
        hands.check(() -> view.views.listView().shownColumns().get(2).startsWith("selection:"),
                () -> "columns " + view.views.listView().shownColumns());
        hands.capture("fase6-lista-colunas.png");
        hands.key(KeyCode.ESCAPE);
        hands.capture("fase6-lista.png");
        // Filtro: Estado não é Concluído.
        hands.click(() -> hands.find("Filtro"));
        hands.click(() -> hands.find("Adicionar regra"));
        hands.then(() -> choose(hands, 1, "não é"));
        hands.pause(5);
        hands.then(() -> choose(hands, 2, "Concluído"));
        hands.pause(10);
        hands.check(() -> titles().size() == 3, () -> "filtered " + titles());
        hands.capture("fase6-filtro.png");
        hands.then(() -> view.views.nameView("list", null));
        hands.type("Em curso");
        hands.key(KeyCode.ENTER);
        // The bar no longer shows the name of the view: it is saved beside the first one.
        hands.check(() -> SavedViews.of(track, "list", "Lista").all().size() == 2, () -> "views");
        hands.click(() -> hands.find("Novo card"));
        hands.check(() -> hands.shows(".editor-header"), () -> "Novo card did not open the editor");
        // The calendar, with the same rule, hides what is done in every track.
        hands.then(() -> view.showView("calendar"));
        hands.pause(20);
        hands.check(() -> hands.all(".calendar-entry").size() == 4, () -> "entries " + hands.all(".calendar-entry").size());
        hands.click(() -> hands.find("Filtro"));
        hands.click(() -> hands.find("Adicionar regra"));
        hands.then(() -> choose(hands, 1, "não é"));
        hands.pause(5);
        hands.then(() -> choose(hands, 2, "Concluído"));
        hands.pause(10);
        hands.check(() -> hands.all(".calendar-entry").size() == 2, () -> "entries " + hands.all(".calendar-entry").size());
        hands.capture("fase6-calendario.png");
        hands.key(KeyCode.ESCAPE);
        hands.check(() -> view.views.filterPanel() == null, () -> "Esc left the filter open");
        hands.then(() -> view.showView("graph"));
        hands.pause(30);
        hands.click(() -> hands.find("Filtro"));
        hands.click(() -> hands.find("Adicionar regra"));
        hands.then(() -> choose(hands, 2, "Concluído"));
        hands.pause(20);
        hands.capture("fase6-grafo.png");
        // Two saved views of the graph, each with its own layout.
        hands.then(view.views::toggleFilter);
        hands.pause(10);
        String[] first = new String[1];
        hands.then(() -> first[0] = view.graphView().currentLayout().name());
        hands.then(() -> view.views.nameView("graph", null));
        hands.type("Outra");
        hands.key(KeyCode.ENTER);
        hands.then(() -> view.views.chooseLayout(view.layoutsForTest().stream()
                .filter(l -> !l.name().equals(first[0])).toList().getLast()));
        hands.pause(20);
        hands.then(() -> paletteView("Grafo"));
        hands.check(() -> view.graphView().currentLayout().name().equals(first[0]),
                () -> "layout " + view.graphView().currentLayout().name());
        hands.then(() -> paletteView("Outra"));
        hands.check(() -> !view.graphView().currentLayout().name().equals(first[0]), () -> "the layout did not come back");
    }

    /** Abrir visualização › name, from the palette (D-112). */
    private void paletteView(String name) {
        List<javafx.scene.control.MenuItem> items = new java.util.ArrayList<>();
        ContextMenus.flatten(view.views.viewItems(), "", items);
        items.stream().filter(i -> i.getText().equals("Abrir visualização › " + name)).findFirst()
                .orElseThrow(() -> new AssertionError("no view " + name)).fire();
    }

    private static Node row(Hands hands, String name) {
        return hands.all(".columns-row").stream().filter(r -> r.lookupAll(".label").stream()
                .anyMatch(l -> l instanceof javafx.scene.control.Label label && name.equals(label.getText()))).findFirst()
                .orElseThrow(() -> new AssertionError("no column " + name));
    }

    /** Picks an item of the last rule's field (0), operator (1) or value (2). */
    @SuppressWarnings("unchecked")
    private static void choose(Hands hands, int place, String name) {
        Node rule = hands.all(".filter-rule").getLast();
        ComboBox<Object> box = (ComboBox<Object>) ((javafx.scene.layout.HBox) rule).getChildren().get(place);
        Object item = box.getItems().stream().filter(i -> i instanceof io.github.luanfrombrazil.kvasir.filter.Field.Option o
                ? o.name().equals(name) : i instanceof io.github.luanfrombrazil.kvasir.filter.Filter.Operator op
                && op.label().equals(name)).findFirst().orElseThrow(() -> new AssertionError("no " + name));
        box.setValue(item);
    }

    private List<String> titles() {
        return view.views.listView().shownRows().stream().map(ListRow::title).toList();
    }
}
