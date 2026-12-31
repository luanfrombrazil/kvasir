package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.card.NoteColor;
import io.github.luanfrombrazil.kvasir.graph.layout.Layout;
import io.github.luanfrombrazil.kvasir.kanban.KanbanColumn;
import io.github.luanfrombrazil.kvasir.property.StateProperty;
import io.github.luanfrombrazil.kvasir.shell.Shortcuts;
import io.github.luanfrombrazil.kvasir.track.StateOption;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Menus;
import io.github.luanfrombrazil.kvasir.vault.FileElement;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The right-click menus of the cards, in the graph, the explorer, the kanban and the list
 * (docs/interno/menus-de-contexto.md). The same action is the same item everywhere, with the
 * same shortcut; Excluir always comes last.
 */
final class ContextMenus {

    /** The states under Exibir in the menu of a track, in the order a card goes through them. */
    private static final java.util.Map<StateOption.Category, String> CATEGORY_NAMES = new java.util.LinkedHashMap<>();

    static {
        CATEGORY_NAMES.put(StateOption.Category.AVAILABLE, "Disponíveis");
        CATEGORY_NAMES.put(StateOption.Category.IN_PROGRESS, "Em andamento");
        CATEGORY_NAMES.put(StateOption.Category.DONE, "Concluídos");
        CATEGORY_NAMES.put(StateOption.Category.BLOCKED, "Bloqueados");
    }

    private static final List<String> NOTE_COLOR_NAMES = List.of("Amarelo", "Rosa", "Verde", "Azul", "Lilás");

    private final MainView main;
    /** The cards cut with Recortar, waiting for Colar; empty when none. */
    private final List<String> cut = new ArrayList<>();
    private ContextMenu open;

    ContextMenus(MainView main) {
        this.main = main;
    }

    boolean hasCut() {
        return !cut.isEmpty();
    }

    // Graph

    /** 1.1, 1.2: a card, several cards, or a file of the graph. */
    void graphCard(String id, Set<String> selection, Node owner, double screenX, double screenY) {
        List<MenuItem> items = graphCardItems(id, selection);
        if (!items.isEmpty()) {
            show(items, owner, screenX, screenY);
        }
    }

    private List<MenuItem> graphCardItems(String id, Set<String> selection) {
        List<String> ids = selection.contains(id) ? List.copyOf(selection) : List.of(id);
        var proposals = main.graphView().proposals();
        if (proposals.containsKey(id) && proposals.get(id).ghost()) {
            // A ghost of the AI (M-16): accept, edit or refuse it, or every selected one (M-20).
            List<String> changes = ids.stream().filter(proposals::containsKey)
                    .map(node -> proposals.get(node).changeId()).distinct().toList();
            String change = proposals.get(id).changeId();
            return List.of(
                    Menus.item("Aceitar", () -> main.proposalsAnswered(changes, true)),
                    Menus.item("Editar", () -> main.ai().edit(change)),
                    Menus.item("Recusar", () -> main.proposalsAnswered(changes, false)));
        }
        if (id.startsWith(TrackGraphBridge.DECK_NODE)) {
            String deckId = id.substring(TrackGraphBridge.DECK_NODE.length());
            return deckItems(List.of(deckId), true);
        }
        if (main.vault().elements().containsKey(id) && ids.size() == 1) {
            return fileItems(id);
        }
        List<Card> cards = cards(ids);
        if (cards.isEmpty()) {
            return List.of();
        }
        return ids.size() > 1 ? manyItems(cards) : graphCardItems(cards.getFirst());
    }

    private List<MenuItem> graphCardItems(Card card) {
        String id = card.id();
        LevelEditor editor = main.levelEditor();
        Track track = editor.track();
        CardShape shape = TrackGraphBridge.shape(track, card);
        boolean inner = !card.innerCards().isEmpty();
        List<MenuItem> items = new ArrayList<>();
        items.add(Menus.main("Abrir", Shortcuts.OPEN_CARD, () -> main.editCard(id)));
        items.add(Menus.item("Abrir nota", Shortcuts.OPEN_NOTE, () -> main.home.openCardNote(id)));
        items.add(Menus.item(inner ? "Abrir grafo interno" : "Criar grafo interno", () -> main.openInnerGraph(id)));
        items.add(Menus.line());
        List<MenuItem> fresh = new ArrayList<>();
        fresh.add(Menus.withIcon(Menus.item("Card dependente", () -> createConnected(card, null, true)), "card"));
        fresh.add(Menus.withIcon(Menus.item("Card pré-requisito", () -> createConnected(card, null, false)), "card"));
        fresh.addAll(newKinds(track, false, kind -> createConnected(card, kind, true)));
        items.add(Menus.sub("Novo", fresh));
        items.add(Menus.line());
        items.add(stateMenu(List.of(card)));
        addTypeMenu(items, List.of(card));
        if (shape == CardShape.NOTE) {
            items.add(noteColorMenu(card));
        }
        items.add(Menus.sub("Adicionar", List.of(
                Menus.item("Tarefa", () -> main.addToCard(id, "tasks")),
                Menus.item("Data", () -> main.addToCard(id, "dates")),
                Menus.item("Bibliografia", () -> main.addToCard(id, "bibliography")),
                Menus.item("Vídeo", () -> main.addToCard(id, "videos")))));
        items.add(Menus.line());
        items.add(Menus.disabled(Menus.item("Recortar", Shortcuts.CUT, () -> cut(List.of(id))), inner));
        items.add(Menus.item("Renomear", Shortcuts.RENAME, () -> main.graphView().rename(id)));
        items.add(Menus.disabled(Menus.item("Duplicar", Shortcuts.DUPLICATE, () -> duplicate(List.of(id))), inner));
        items.add(Menus.item("Copiar referência", () -> MainView.copyText(reference(card))));
        items.add(Menus.item("Exportar card", () -> exportCards(List.of(card))));
        items.add(Menus.line());
        items.add(Menus.sub("Selecionar", List.of(
                Menus.item("Pré-requisitos", () -> select(prerequisites(card, false))),
                Menus.item("Dependentes", () -> select(dependents(card, false))),
                Menus.item("Cadeia inteira", () -> {
                    Set<String> chain = new LinkedHashSet<>(prerequisites(card, true));
                    chain.add(id);
                    chain.addAll(dependents(card, true));
                    select(chain);
                }))));
        MenuItem release = Menus.item("Devolver à disposição", () -> main.edit(() -> editor.release(card)));
        release.setVisible(card.fixedPoint() != null || card.column() != null);
        items.add(release);
        items.add(Menus.line());
        items.addAll(placeItems(card));
        items.add(Menus.line());
        items.add(Menus.item("Excluir", Shortcuts.DELETE, () -> main.deleteSelected(List.of(id))));
        return items;
    }

    /** Several cards picked together: what can be done to all of them at once. */
    private List<MenuItem> manyItems(List<Card> cards) {
        List<String> ids = cards.stream().map(Card::id).toList();
        List<MenuItem> items = new ArrayList<>();
        items.add(stateMenu(cards));
        addTypeMenu(items, cards);
        items.add(Menus.line());
        items.add(Menus.item("Agrupar num Módulo novo", () -> group(cards)));
        items.add(Menus.item("Recortar", Shortcuts.CUT, () -> cut(ids)));
        items.add(Menus.item("Duplicar", Shortcuts.DUPLICATE, () -> duplicate(ids)));
        items.add(Menus.item("Exportar " + cards.size() + " cards", () -> exportCards(cards)));
        items.add(Menus.line());
        items.add(Menus.item("Excluir " + cards.size() + " cards", Shortcuts.DELETE, () -> main.deleteSelected(ids)));
        return items;
    }

    /** 1.2: a PDF, a picture or another file placed in the graph. */
    private List<MenuItem> fileItems(String id) {
        FileElement element = main.vault().elements().get(id);
        Path file = main.vault().location(element);
        boolean there = java.nio.file.Files.exists(file);
        List<MenuItem> items = new ArrayList<>();
        items.add(Menus.disabled(Menus.main("Abrir", Shortcuts.OPEN_CARD, () -> main.elementClicked(id)), !there));
        items.add(Menus.disabled(Menus.item("Abrir com o programa padrão", () -> main.media.openOutside(file)), !there));
        items.add(Menus.line());
        items.add(Menus.disabled(Menus.item(MainView.SHOW_IN_FOLDER, Shortcuts.SHOW_IN_FOLDER,
                () -> main.showInFolder(file)), !there));
        items.add(Menus.item("Copiar caminho", Shortcuts.COPY_PATH, () -> MainView.copyText(file.toString())));
        items.add(Menus.line());
        items.add(Menus.item("Tirar do grafo", Shortcuts.DELETE, () -> main.deleteSelected(List.of(id))));
        return items;
    }

    /** 1.3: an arrow between two cards, or a dashed link. */
    void graphEdge(boolean connection, String source, String target, Node owner, double screenX, double screenY) {
        LevelEditor editor = main.levelEditor();
        if (editor == null) {
            return;
        }
        List<MenuItem> items = new ArrayList<>();
        items.add(Menus.item("Ir para a origem", () -> goTo(source)));
        items.add(Menus.item("Ir para o destino", () -> goTo(target)));
        items.add(Menus.line());
        if (connection) {
            items.add(Menus.disabled(Menus.item("Inverter direção", () -> main.edit(() -> editor.reverse(source, target))),
                    !editor.canReverse(source, target)));
            items.add(Menus.line());
            items.add(Menus.item("Excluir conexão", Shortcuts.DELETE, () -> main.edit(() -> editor.disconnect(source, target))));
        } else {
            Card from = cards(List.of(source)).stream().findFirst().orElse(null);
            Card to = cards(List.of(target)).stream().findFirst().orElse(null);
            int line = from == null || to == null ? -1 : lineNaming(from, to);
            items.add(Menus.disabled(Menus.item("Mostrar onde está na nota", () -> main.openNoteAt(from, line)), line < 0));
            items.add(Menus.line());
            items.add(Menus.disabled(Menus.item("Remover link", () -> main.edit(() -> editor.unlink(source, target))),
                    !editor.linkedByHand(source, target)));
        }
        show(items, owner, screenX, screenY);
    }

    /** The line (from 1) of the note of one card that names the other, or -1. */
    private int lineNaming(Card from, Card to) {
        String text;
        try {
            text = io.github.luanfrombrazil.kvasir.note.NoteDocument.source(
                    java.nio.file.Files.readString(main.vault().notePath(from)));
        } catch (java.io.IOException e) {
            return -1;
        }
        String path = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(to.notePath());
        List<String> names = List.of("{" + path + "}", "{" + fileName(to) + "}");
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            for (String name : names) {
                if (lines[i].contains(name)) {
                    return i + 1;
                }
            }
        }
        return -1;
    }

    private void goTo(String id) {
        main.graphView().focusCard(id);
        main.selectionChanged(Set.of(id));
    }

    /**
     * What the menus offer where the user is, for the Ctrl P palette (rule 7): the selected cards,
     * then the graph. A submenu becomes its path, as "Estado › Feito"; grey and hidden items stay out.
     */
    List<MenuItem> paletteItems() {
        List<MenuItem> found = new ArrayList<>();
        if (main.levelEditor() == null || main.graphView() == null) {
            return found;
        }
        List<String> selected = main.selectedCards();
        if (!selected.isEmpty()) {
            flatten(graphCardItems(selected.getFirst(), Set.copyOf(selected)), "", found);
        }
        // Novo needs a place in the graph; the palette has Nova nota for that.
        List<MenuItem> space = new ArrayList<>(spaceItems(0, 0, 0, 0));
        space.removeIf(item -> "Novo".equals(item.getText()));
        flatten(space, "", found);
        return found;
    }

    static void flatten(List<MenuItem> items, String path, List<MenuItem> into) {
        for (MenuItem item : items) {
            if (item == null || !item.isVisible() || item.isDisable() || item instanceof javafx.scene.control.SeparatorMenuItem) {
                continue;
            }
            if (item instanceof javafx.scene.control.Menu menu) {
                flatten(menu.getItems(), path + menu.getText() + " › ", into);
            } else {
                MenuItem copy = new MenuItem(path + item.getText());
                copy.setAccelerator(item.getAccelerator());
                copy.setOnAction(e -> item.fire());
                into.add(copy);
            }
        }
    }

    /** 1.4: the empty space of the graph. */
    void graphSpace(double worldX, double worldY, double x, double y, Node owner, double screenX, double screenY) {
        if (main.levelEditor() != null) {
            show(spaceItems(worldX, worldY, x, y), owner, screenX, screenY);
        }
    }

    private List<MenuItem> spaceItems(double worldX, double worldY, double x, double y) {
        LevelEditor editor = main.levelEditor();
        Track track = editor.track();
        List<MenuItem> fresh = new ArrayList<>();
        fresh.addAll(newKinds(track, true, kind -> main.createCardAt(worldX, worldY, x, y, kind)));
        List<MenuItem> layouts = new ArrayList<>();
        Layout current = main.graphView().currentLayout();
        for (Layout layout : main.layouts()) {
            layouts.add(Menus.choice(layout.name(), layout == current, () -> main.views.chooseLayout(layout)));
        }
        List<MenuItem> decks = new ArrayList<>();
        for (var deck : main.decksOf(track)) {
            decks.add(Menus.withIcon(Menus.item(deck.name(), () -> main.placeDeck(deck.id(), worldX, worldY)), "layers"));
        }
        Menu deckMenu = Menus.sub("Baralho", decks);
        deckMenu.setDisable(decks.isEmpty());
        List<MenuItem> items = new ArrayList<>();
        items.add(Menus.sub("Novo", fresh));
        items.add(Menus.sub("Adicionar", List.of(deckMenu)));
        items.add(Menus.disabled(Menus.item("Colar", Shortcuts.PASTE, this::paste), cut.isEmpty()));
        items.add(Menus.item("Importar cards", this::importCards));
        items.add(Menus.line());
        items.add(Menus.sub("Disposição", layouts));
        items.add(Menus.sub("Exibição", List.of(
                Menus.choice("Conexões", main.showsConnections(), () -> main.setShowsConnections(!main.showsConnections())),
                Menus.choice("Links", main.showsLinks(), () -> main.setShowsLinks(!main.showsLinks())))));
        items.add(Menus.item("Ajustar à tela", Shortcuts.FIT, () -> main.graphView().fit()));
        items.add(Menus.item("Selecionar tudo", Shortcuts.SELECT_ALL, () -> main.graphView().selectAll()));
        if (!main.ai().draft().isEmpty()) {
            items.add(Menus.line());
            items.add(Menus.item("Aceitar todas as propostas", () -> main.ai().acceptAll()));
            items.add(Menus.item("Recusar todas", () -> main.ai().refuseAll()));
        }
        items.add(Menus.line());
        MenuItem up = Menus.item("Voltar ao nível de cima", Shortcuts.LEVEL_UP, main::levelUp);
        up.setVisible(editor.parent() != null);
        items.add(up);
        items.add(Menus.item("Preâmbulo da trilha", () -> main.editPreamble(track)));
        return items;
    }

    // Explorer

    /** 2.2: a card in the explorer; its level opens before anything changes it. */
    void explorerCard(String id, Node owner, double screenX, double screenY) {
        if (!main.goToLevelOf(id)) {
            return;
        }
        Card card = cards(List.of(id)).stream().findFirst().orElse(null);
        if (card == null) {
            return;
        }
        boolean inner = !card.innerCards().isEmpty();
        Track track = main.levelEditor().track();
        List<MenuItem> fresh = new ArrayList<>();
        fresh.add(Menus.withIcon(Menus.item("Card dependente", () -> createConnected(card, null, true)), "card"));
        fresh.addAll(newKinds(track, false, kind -> createConnected(card, kind, true)));
        List<MenuItem> items = new ArrayList<>();
        items.add(Menus.main("Abrir", Shortcuts.OPEN_CARD, () -> main.editCard(id)));
        items.add(Menus.item("Abrir nota", Shortcuts.OPEN_NOTE, () -> main.home.openCardNote(id)));
        items.add(Menus.item("Mostrar no grafo", () -> showInGraph(id)));
        items.add(Menus.line());
        items.add(Menus.sub("Novo", fresh));
        items.add(Menus.line());
        items.add(Menus.disabled(Menus.item("Recortar", Shortcuts.CUT, () -> cut(List.of(id))), inner));
        items.add(Menus.item("Renomear", Shortcuts.RENAME, () -> main.showNewCard(card, MainView.NewCardPlace.EXPLORER)));
        items.add(Menus.disabled(Menus.item("Duplicar", Shortcuts.DUPLICATE, () -> duplicate(List.of(id))), inner));
        items.add(stateMenu(List.of(card)));
        items.add(Menus.line());
        items.addAll(placeItems(card));
        items.add(Menus.line());
        items.add(Menus.item("Excluir", Shortcuts.DELETE, () -> main.deleteSelected(List.of(id))));
        show(items, owner, screenX, screenY);
    }

    /** 2.4: the explorer below its rows. */
    void explorerSpace(Node owner, double screenX, double screenY) {
        show(List.of(
                Menus.item("Nova trilha", Shortcuts.NEW_TRACK, main.tracks::createTrack),
                Menus.item("Importar trilha…", main.tracks::importTrack),
                Menus.item("Recolher tudo", main.explorerPane::collapseExplorer),
                Menus.line(),
                Menus.item("Abrir a pasta do acervo", () -> main.media.openOutside(main.vault().root()))), owner, screenX, screenY);
    }

    /** 2.1: a track in the explorer. */
    void explorerTrack(Track track, Node owner, double screenX, double screenY) {
        List<MenuItem> fresh = new ArrayList<>();
        fresh.addAll(newKinds(track, true, kind -> main.createCardInTrack(track, kind)));
        List<MenuItem> views = new ArrayList<>();
        for (String[] view : List.of(new String[]{"graph", "Grafo"}, new String[]{"kanban", "Kanban"},
                new String[]{"list", "Lista"}, new String[]{"calendar", "Calendário"})) {
            views.add(Menus.item(view[1], () -> {
                main.run(() -> {
                    if (main.levelEditor() == null || main.levelEditor().track() != track) {
                        main.openTrack(track);
                    }
                });
                main.showView(view[0]);
            }));
        }
        Path folder = main.vault().root().resolve(track.folder());
        List<MenuItem> items = new ArrayList<>();
        items.add(Menus.sub("Novo", fresh));
        items.add(Menus.sub("Abrir em", views));
        items.add(Menus.line());
        items.add(Menus.disabled(Menus.item("Colar", Shortcuts.PASTE, () -> {
            main.run(() -> {
                if (main.levelEditor() == null || main.levelEditor().track() != track) {
                    main.openTrack(track);
                }
                main.levelEditor().open(null);
                main.showLevel(true);
            });
            paste();
        }), cut.isEmpty()));
        items.add(Menus.item("Preâmbulo da trilha", () -> main.editPreamble(track)));
        items.add(Menus.item("Estados da trilha…", () -> main.openSettings(SettingsWindow.STATES, track)));
        items.add(Menus.line());
        ExplorerOrder.Sort sort = ExplorerOrder.sort(track);
        List<MenuItem> sorts = new ArrayList<>();
        for (ExplorerOrder.Sort option : ExplorerOrder.Sort.values()) {
            // The order chosen again goes back to none.
            sorts.add(Menus.choice(option.toString(), option == sort,
                    () -> main.changeExplorerOrder(track, t -> ExplorerOrder.setSort(t, option == sort ? null : option))));
        }
        items.add(Menus.sub("Ordenar", sorts));
        java.util.Set<StateOption.Category> hidden = ExplorerOrder.hidden(track);
        List<MenuItem> shown = new ArrayList<>();
        for (StateOption.Category category : CATEGORY_NAMES.keySet()) {
            shown.add(Menus.choice(CATEGORY_NAMES.get(category), !hidden.contains(category),
                    () -> main.changeExplorerOrder(track, t -> ExplorerOrder.setHidden(t, category, !hidden.contains(category)))));
        }
        items.add(Menus.sub("Exibir", shown));
        items.add(Menus.item("Recolher tudo", main.explorerPane::collapseExplorer));
        items.add(Menus.item(MainView.SHOW_IN_FOLDER, () -> main.showInFolder(folder)));
        items.add(Menus.item("Copiar caminho", () -> MainView.copyText(folder.toString())));
        items.add(Menus.choice("Disponível para agentes", track.aiVisible(), () -> main.setAiVisible(track, !track.aiVisible())));
        items.add(Menus.line());
        items.add(Menus.item("Exportar trilha…", () -> main.tracks.exportTrack(track)));
        items.add(Menus.line());
        items.add(Menus.item("Excluir trilha…", () -> main.tracks.deleteTrack(track)));
        show(items, owner, screenX, screenY);
    }

    // Kanban and list

    /** 5.1: a card of the kanban. */
    void kanbanCard(String id, Node owner, double screenX, double screenY) {
        Card card = cards(List.of(id)).stream().findFirst().orElse(null);
        if (card == null) {
            return;
        }
        List<MenuItem> columns = new ArrayList<>();
        for (KanbanColumn column : main.kanbanView().columns()) {
            boolean here = column.cards().stream().anyMatch(c -> c.id().equals(id));
            columns.add(Menus.choice(column.name(), here, () -> main.moveCard(id, column.id())));
        }
        KanbanBridge.Grouping grouping = main.kanbanGrouping();
        List<MenuItem> items = new ArrayList<>(openItems(id));
        items.add(Menus.line());
        items.add(Menus.sub("Mover para", columns));
        if (grouping == null || grouping.kind() != KanbanBridge.Grouping.Kind.STATE) {
            items.add(stateMenu(List.of(card)));
        }
        if (grouping == null || grouping.kind() != KanbanBridge.Grouping.Kind.TYPE) {
            addTypeMenu(items, List.of(card));
        }
        items.add(Menus.line());
        items.add(Menus.item("Renomear", Shortcuts.RENAME, () -> main.showNewCard(card, MainView.NewCardPlace.KANBAN)));
        items.add(Menus.disabled(Menus.item("Duplicar", Shortcuts.DUPLICATE, () -> duplicate(List.of(id))),
                !card.innerCards().isEmpty()));
        items.add(Menus.line());
        items.add(Menus.item("Excluir", Shortcuts.DELETE, () -> main.deleteSelected(List.of(id))));
        show(items, owner, screenX, screenY);
    }

    /** 6: a row of the list, as a card of the kanban. */
    void listCard(String id, Node owner, double screenX, double screenY) {
        Card card = cards(List.of(id)).stream().findFirst().orElse(null);
        if (card == null) {
            return;
        }
        List<MenuItem> items = new ArrayList<>(openItems(id));
        items.add(Menus.line());
        items.add(stateMenu(List.of(card)));
        addTypeMenu(items, List.of(card));
        items.add(Menus.line());
        items.add(Menus.item("Renomear", Shortcuts.RENAME, () -> main.openCard(id)));
        items.add(Menus.disabled(Menus.item("Duplicar", Shortcuts.DUPLICATE, () -> duplicate(List.of(id))),
                !card.innerCards().isEmpty()));
        items.add(Menus.line());
        items.add(Menus.item("Excluir", Shortcuts.DELETE, () -> main.deleteSelected(List.of(id))));
        show(items, owner, screenX, screenY);
    }

    private List<MenuItem> openItems(String id) {
        return List.of(Menus.main("Abrir", Shortcuts.OPEN_CARD, () -> main.editCard(id)),
                Menus.item("Abrir nota", Shortcuts.OPEN_NOTE, () -> main.home.openCardNote(id)),
                Menus.item("Mostrar no grafo", () -> showInGraph(id)));
    }

    // The parts every card menu shares

    private MenuItem stateMenu(List<Card> cards) {
        LevelEditor editor = main.levelEditor();
        List<MenuItem> states = new ArrayList<>();
        for (StateOption option : editor.track().states()) {
            boolean all = cards.stream().allMatch(c -> c.property(StateProperty.class)
                    .map(StateProperty::optionId).filter(option.id()::equals).isPresent());
            states.add(Menus.colored(option.name(), option.color(), all, () -> main.edit(() -> {
                for (Card card : cards) {
                    editor.setState(card, option.id());
                }
            })));
        }
        return Menus.sub("Estado", states);
    }

    /** A Módulo with its inner graph is only a Módulo: no Tipo to choose (D-111), alone or with others. */
    private void addTypeMenu(List<MenuItem> items, List<Card> cards) {
        if (cards.stream().allMatch(c -> c.innerCards().isEmpty())) {
            items.add(typeMenu(cards));
        }
    }

    /**
     * Only the types every card picked can have are offered (D-111): a card with an inner graph
     * stays a Módulo, and Vídeo needs a video; the others are grey.
     */
    private MenuItem typeMenu(List<Card> cards) {
        LevelEditor editor = main.levelEditor();
        List<MenuItem> shapes = new ArrayList<>();
        for (int i = 0; i < MainView.TYPE_SHAPES.size(); i++) {
            CardShape shape = MainView.TYPE_SHAPES.get(i);
            boolean all = cards.stream().allMatch(c -> TrackGraphBridge.shape(editor.track(), c) == shape);
            shapes.add(Menus.withIcon(Menus.disabled(Menus.choice(MainView.TYPE_SHAPE_NAMES.get(i), all, () -> main.edit(() -> {
                for (Card card : cards) {
                    editor.setShape(card, shape);
                }
            })), !ShapeRules.allowed(cards, shape)), shape.icon()));
        }
        return Menus.sub("Tipo", shapes);
    }

    private MenuItem noteColorMenu(Card card) {
        List<MenuItem> colors = new ArrayList<>();
        NoteColor[] all = NoteColor.values();
        for (int i = 0; i < all.length; i++) {
            NoteColor color = all[i];
            colors.add(Menus.colored(NOTE_COLOR_NAMES.get(i), color.hex(), card.noteColor() == color,
                    () -> main.edit(() -> main.levelEditor().setNoteColor(card, color))));
        }
        return Menus.sub("Cor da nota", colors);
    }

    /** Mostrar no explorador, na pasta and Copiar caminho, of the card's note. */
    private List<MenuItem> placeItems(Card card) {
        Path note = main.vault().notePath(card);
        return List.of(
                Menus.item("Mostrar no explorador", () -> main.revealInExplorer(card.id())),
                Menus.item(MainView.SHOW_IN_FOLDER, Shortcuts.SHOW_IN_FOLDER, () -> main.showInFolder(note)),
                Menus.item("Copiar caminho", Shortcuts.COPY_PATH, () -> MainView.copyText(note.toString())));
    }

    // Actions, also run by their keys

    /** Duplicar: each card gets a copy beside it, which is selected. */
    void duplicate(Collection<String> ids) {
        LevelEditor editor = main.levelEditor();
        if (editor == null) {
            return;
        }
        List<String> copies = new ArrayList<>();
        main.edit(() -> {
            for (Card card : cards(ids)) {
                Card copy = editor.duplicate(card);
                if (copy != null) {
                    copies.add(copy.id());
                }
            }
        });
        if (!copies.isEmpty()) {
            main.graphView().setSelection(copies);
        }
    }

    /** Exportar cards (G-6): the cards, a Módulo with its inner graph, in a .zip for another person. */
    void exportCards(List<Card> cards) {
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        String name = cards.size() == 1 ? cards.getFirst().title() : cards.size() + " cards";
        chooser.setInitialFileName(io.github.luanfrombrazil.kvasir.vault.Slug.of(name)
                + io.github.luanfrombrazil.kvasir.vault.CardPackage.EXTENSION);
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Cards", "*.zip"));
        java.io.File file = chooser.showSaveDialog(main.window());
        if (file != null) {
            main.attempt(() -> io.github.luanfrombrazil.kvasir.vault.CardPackage.export(main.vault, cards, file.toPath()));
        }
    }

    /** Importar cards: the cards of a .zip of Exportar cards come into the level open now. */
    void importCards() {
        LevelEditor editor = main.levelEditor();
        if (editor == null) {
            return;
        }
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Cards", "*.zip"));
        java.io.File file = chooser.showOpenDialog(main.window());
        if (file == null) {
            return;
        }
        List<String> made = new ArrayList<>();
        main.edit(() -> editor.importCards(io.github.luanfrombrazil.kvasir.vault.CardPackage.read(file.toPath()))
                .forEach(card -> made.add(card.id())));
        if (!made.isEmpty()) {
            main.explorerPane.rebuildExplorer();
            main.graphView().setSelection(made);
        }
    }

    /** Recortar: the cards wait for Colar in another level or track. */
    void cut(Collection<String> ids) {
        cut.clear();
        cards(ids).stream().filter(c -> c.innerCards().isEmpty()).map(Card::id).forEach(cut::add);
        if (!cut.isEmpty()) {
            main.tell(cut.size() == 1 ? "Recortado. Ctrl V cola em outro nível." : cut.size() + " cards recortados. Ctrl V cola em outro nível.");
        }
    }

    /**
     * Colar: the cards cut go to the level that is open, inside the same track, or to the root of
     * another track.
     */
    void paste() {
        LevelEditor editor = main.levelEditor();
        if (editor == null || cut.isEmpty()) {
            return;
        }
        List<String> moving = List.copyOf(cut);
        cut.clear();
        Track here = editor.track();
        Card target = editor.parent();
        main.edit(() -> {
            for (String id : moving) {
                var found = main.locate(id);
                if (found.isEmpty()) {
                    continue;
                }
                MainView.Located where = found.get();
                if (where.track() == here) {
                    if (where.parent() != target) {
                        editor.open(where.parent());
                        editor.moveToLevel(where.card(), target);
                    }
                } else if (target == null) {
                    LevelEditor from = main.editorFor(where.track());
                    from.open(where.parent());
                    from.moveToTrack(where.parent(), where.card(), here);
                }
            }
            editor.open(target);
        });
    }

    /** Agrupar num Módulo novo: the cards go inside a new Módulo, whose name opens for typing. */
    private void group(List<Card> cards) {
        LevelEditor editor = main.levelEditor();
        Card[] module = new Card[1];
        main.edit(() -> module[0] = editor.groupIntoModule(cards));
        if (module[0] != null) {
            main.showNewCard(module[0], MainView.NewCardPlace.GRAPH);
        }
    }

    /** Novo › Card dependente or pré-requisito: born connected to the card, its name open for typing. */
    /**
     * The rows of Novo, each with its icon as IntelliJ's New: Card (when asked), Atividade,
     * Módulo, Nota and Vídeo, then a line and the types of the track.
     */
    static List<MenuItem> newKinds(Track track, boolean withCard, java.util.function.Consumer<String> create) {
        List<MenuItem> items = new ArrayList<>();
        if (!withCard) {
            items.add(Menus.line());
        }
        for (var head : MainView.NEW_HEADS) {
            if (head.id() != null || withCard) {
                items.add(Menus.withIcon(Menus.item(head.name(), () -> create.accept(head.id())), head.icon()));
            }
        }
        return items;
    }

    private void createConnected(Card card, String typeId, boolean dependent) {
        LevelEditor editor = main.levelEditor();
        Card[] created = new Card[1];
        main.edit(() -> {
            created[0] = editor.createCard("Novo card", null, typeId);
            if (dependent) {
                editor.connect(card.id(), created[0].id());
            } else {
                editor.connect(created[0].id(), card.id());
            }
        });
        if (created[0] != null) {
            main.showNewCard(created[0], MainView.NewCardPlace.GRAPH);
        }
    }

    private void showInGraph(String id) {
        main.showView("graph");
        main.home.openCardInGraph(id);
    }

    private void select(Collection<String> ids) {
        main.graphView().setSelection(ids);
        main.selectionChanged(Set.copyOf(ids));
    }

    /** What a note writes to link to this card: the command that becomes a link (D-50). */
    String reference(Card card) {
        List<Card> level = main.levelEditor().level();
        String base = fileName(card);
        boolean repeated = level.stream().filter(c -> c != card).anyMatch(c -> fileName(c).equals(base));
        String name = repeated ? io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath()) : base;
        return "\\nota{" + name + "}{" + card.title() + "}";
    }

    private static String fileName(Card card) {
        String path = io.github.luanfrombrazil.kvasir.note.NoteFormat.stem(card.notePath());
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** The cards it depends on; all the way back when deep. */
    private List<String> prerequisites(Card card, boolean deep) {
        List<Card> level = main.levelEditor().level();
        Set<String> found = new LinkedHashSet<>();
        ArrayDeque<Card> pending = new ArrayDeque<>(List.of(card));
        while (!pending.isEmpty()) {
            Card next = pending.pop();
            for (String dependency : next.dependencies()) {
                Card before = level.stream().filter(c -> c.id().equals(dependency)).findFirst().orElse(null);
                if (before != null && found.add(before.id()) && deep) {
                    pending.add(before);
                }
            }
        }
        return List.copyOf(found);
    }

    /** The cards that depend on it; all the way forward when deep. */
    private List<String> dependents(Card card, boolean deep) {
        List<Card> level = main.levelEditor().level();
        Set<String> found = new LinkedHashSet<>();
        ArrayDeque<Card> pending = new ArrayDeque<>(List.of(card));
        while (!pending.isEmpty()) {
            Card next = pending.pop();
            for (Card after : level) {
                if (after.dependencies().contains(next.id()) && found.add(after.id()) && deep) {
                    pending.add(after);
                }
            }
        }
        return List.copyOf(found);
    }

    /** The cards of the open level with these ids, in that order. */
    private List<Card> cards(Collection<String> ids) {
        LevelEditor editor = main.levelEditor();
        if (editor == null) {
            return List.of();
        }
        return ids.stream().map(id -> editor.level().stream().filter(c -> c.id().equals(id)).findFirst().orElse(null))
                .filter(Objects::nonNull).toList();
    }

    private void show(List<MenuItem> items, Node owner, double screenX, double screenY) {
        if (open != null) {
            open.hide();
        }
        open = Menus.menu(items);
        open.show(owner, screenX, screenY);
    }

    // Flashcards (5.11): the menus of the decks, of the flashcards and of the empty space.

    /** The right click on decks of the list or the covers, or on its empty space when there are none. */
    void deckMenu(List<String> deckIds, Node owner, double screenX, double screenY) {
        show(deckMenuItems(deckIds), owner, screenX, screenY);
    }

    List<MenuItem> deckMenuItems(List<String> deckIds) {
        return deckIds.isEmpty() ? deckSpaceItems() : deckItems(deckIds, false);
    }

    List<MenuItem> flashcardMenuItems(List<String> flashcardIds) {
        return flashcardIds.isEmpty() ? flashcardSpaceItems() : flashcardItems(flashcardIds);
    }

    /** The right click on flashcards of the page, or on its empty space when there are none. */
    void flashcardMenu(List<String> flashcardIds, Node owner, double screenX, double screenY) {
        show(flashcardMenuItems(flashcardIds), owner, screenX, screenY);
    }

    private List<MenuItem> deckItems(List<String> ids, boolean inGraph) {
        List<MenuItem> items = new ArrayList<>();
        String id = ids.getFirst();
        items.add(Menus.disabled(Menus.main("Estudar", Shortcuts.OPEN_CARD, () -> main.deckController().startStudy(ids)),
                !main.deckController().anyDue(ids)));
        if (ids.size() == 1) {
            items.add(Menus.item("Novo flashcard", Shortcuts.NEW_NOTE, () -> main.deckController().newFlashcard(id)));
            items.add(Menus.item("Abrir", () -> main.deckController().openDeck(id)));
            items.add(Menus.item("Renomear", Shortcuts.RENAME, () -> main.deckController().renameDeck(id)));
        }
        items.add(Menus.item("Copiar", Shortcuts.COPY, () -> main.deckController().copyDecks(ids)));
        if (ids.size() == 1) {
            if (inGraph) {
                items.add(Menus.item("Tirar do grafo", () -> main.unplaceDeck(id)));
            } else if (main.deckController().deckPlaced(id)) {
                items.add(Menus.item("Mostrar no grafo", () -> main.showDeckInGraph(id)));
            } else {
                items.add(Menus.item("Ligar a card", () -> main.showDeckInGraph(id)));
            }
            List<MenuItem> tracks = new ArrayList<>();
            for (Track track : main.vault().tracks()) {
                if (!track.id().equals(main.deckController().deckTrack(id))) {
                    tracks.add(Menus.item(track.name(), () -> main.deckController().moveDeck(id, track.id())));
                }
            }
            if (!tracks.isEmpty()) {
                items.add(Menus.sub("Mover", tracks));
            }
            items.add(Menus.item("Exportar", () -> main.deckController().exportDeck(id)));
        }
        items.add(Menus.line());
        items.add(Menus.item("Excluir", Shortcuts.DELETE, () -> main.deckController().deleteDecks(ids)));
        return items;
    }

    private List<MenuItem> deckSpaceItems() {
        List<MenuItem> items = new ArrayList<>();
        items.add(Menus.item("Novo baralho", main.deckController()::startNamingDeck));
        items.add(Menus.item("Importar", main.deckController()::importDeck));
        items.add(Menus.disabled(Menus.item("Colar", Shortcuts.PASTE, main.deckController()::pasteDecks), !main.deckController().hasCopiedDecks()));
        items.add(Menus.item("Selecionar tudo", Shortcuts.SELECT_ALL, main.deckController()::selectAllDecks));
        return items;
    }

    private List<MenuItem> flashcardItems(List<String> ids) {
        List<MenuItem> items = new ArrayList<>();
        String id = ids.getFirst();
        if (ids.size() == 1) {
            items.add(Menus.main("Editar", Shortcuts.OPEN_CARD, () -> main.deckController().editFlashcard(id)));
        }
        items.add(Menus.sub("Marcar como", List.of(Menus.item("Estudado", () -> main.deckController().markStudied(ids, true)),
                Menus.item("Não estudado", () -> main.deckController().markStudied(ids, false)))));
        boolean anyActive = main.deckController().anyActive(ids);
        items.add(Menus.item(anyActive ? "Suspender" : "Reativar", () -> main.deckController().suspend(ids, anyActive)));
        items.add(Menus.item("Copiar", Shortcuts.COPY, () -> main.deckController().copyFlashcards(ids)));
        List<MenuItem> decks = new ArrayList<>();
        for (var deck : main.deckController().all()) {
            if (!deck.id().equals(main.deckController().openDeckId())) {
                decks.add(Menus.item(deck.name(), () -> main.deckController().moveFlashcards(ids, deck.id())));
            }
        }
        if (!decks.isEmpty()) {
            items.add(Menus.sub("Mover", decks));
        }
        if (ids.size() == 1) {
            items.add(Menus.item("Histórico", () -> main.deckController().flashcardHistory(id)));
        }
        items.add(Menus.item("Reiniciar", () -> main.deckController().resetFlashcards(ids)));
        items.add(Menus.line());
        items.add(Menus.item("Excluir", Shortcuts.DELETE, () -> main.deckController().deleteFlashcards(ids)));
        return items;
    }

    private List<MenuItem> flashcardSpaceItems() {
        List<MenuItem> items = new ArrayList<>();
        items.add(Menus.item("Novo flashcard", Shortcuts.NEW_NOTE, main.deckController()::addFlashcards));
        items.add(Menus.disabled(Menus.item("Colar", Shortcuts.PASTE, main.deckController()::pasteFlashcards),
                !main.deckController().hasCopiedFlashcards()));
        items.add(Menus.item("Selecionar tudo", Shortcuts.SELECT_ALL, main.deckController()::selectAllFlashcards));
        return items;
    }

    /** For tests: the menu shown last. */
    ContextMenu shown() {
        return open;
    }
}
