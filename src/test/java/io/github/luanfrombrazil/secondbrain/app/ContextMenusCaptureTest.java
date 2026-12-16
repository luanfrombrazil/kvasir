package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The right-click menus of a card, of several cards and of the empty space, captured off the
 * screen; their keys are only written, never registered in the window, and Ctrl D duplicates.
 * Only runs with: mvn test -Dcapture=true -Dtest=ContextMenusCaptureTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ContextMenusCaptureTest {

    @TempDir
    Path root;

    @Test
    void theMenusOfTheGraph() throws Exception {
        Path folder = Files.createDirectories(Path.of("target", "captures"));
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card limits = setup.createCard("Limites", null);
            Card derivatives = setup.createCard("Derivadas", null);
            setup.connect(limits.id(), derivatives.id());
            setup.createType("Aula");
            CompletableFuture<Void> done = new CompletableFuture<>();
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1200, 800);
                    scene.getStylesheets().add(MainView.class.getResource("secondbrain.css").toExternalForm());
                    javafx.stage.Stage stage = new javafx.stage.Stage();
                    stage.setScene(scene);
                    stage.show();
                    view.showView("graph");
                    view.applyCss();
                    view.layout();
                    ContextMenus menus = view.contextMenus();

                    menus.graphCard(derivatives.id(), Set.of(derivatives.id()), view.graphView(), 100, 100);
                    List<String> card = names(menus.shown());
                    expect(card.getFirst().equals("Abrir") && card.getLast().equals("Excluir"), "card menu: " + card);
                    expect(card.containsAll(List.of("Abrir nota", "Novo", "Estado", "Tipo", "Forma", "Renomear",
                            "Duplicar", "Copiar referência", "Selecionar", "Mostrar na pasta")), "card menu: " + card);
                    expect(menus.shown().getItems().getFirst().getStyleClass().contains("menu-main"), "Abrir is not bold");
                    expect(scene.getAccelerators().isEmpty(), "keys registered: " + scene.getAccelerators().keySet());
                    capture(menus.shown(), folder.resolve("menu-card.png"));
                    expect(menus.reference(derivatives).equals("\\nota{derivadas}{Derivadas}"), menus.reference(derivatives));

                    menus.graphCard(derivatives.id(), Set.of(limits.id(), derivatives.id()), view.graphView(), 100, 100);
                    List<String> many = names(menus.shown());
                    expect(many.contains("Agrupar num Módulo novo") && many.getLast().equals("Excluir 2 cards"), "many: " + many);
                    capture(menus.shown(), folder.resolve("menu-many.png"));

                    menus.graphSpace(0, 0, 300, 300, view.graphView(), 100, 100);
                    List<String> space = names(menus.shown());
                    expect(space.containsAll(List.of("Novo", "Colar", "Disposição", "Exibição", "Ajustar à tela",
                            "Selecionar tudo", "Preâmbulo da trilha")) && !space.contains("Voltar ao nível de cima"), "space: " + space);
                    capture(menus.shown(), folder.resolve("menu-space.png"));
                    menus.shown().hide();

                    menus.graphEdge(true, limits.id(), derivatives.id(), view.graphView(), 100, 100);
                    List<String> arrow = names(menus.shown());
                    expect(arrow.equals(List.of("Ir para a origem", "Ir para o destino", "Inverter direção", "Excluir conexão")),
                            "arrow: " + arrow);
                    capture(menus.shown(), folder.resolve("menu-arrow.png"));
                    menus.graphEdge(false, limits.id(), derivatives.id(), view.graphView(), 100, 100);
                    List<String> link = names(menus.shown());
                    expect(link.contains("Mostrar onde está na nota") && link.contains("Remover link"), "link: " + link);
                    expect(menus.shown().getItems().stream().filter(i -> "Remover link".equals(i.getText()))
                            .allMatch(MenuItem::isDisable), "a link of no hand is removable");
                    menus.shown().hide();

                    menus.explorerSpace(view.graphView(), 100, 100);
                    expect(names(menus.shown()).equals(List.of("Nova trilha", "Recolher tudo", "Abrir a pasta do acervo")),
                            "explorer: " + names(menus.shown()));
                    menus.shown().hide();

                    view.graphView().setSelection(List.of(derivatives.id()));
                    List<String> palette = view.paletteActions().stream().map(MenuItem::getText).toList();
                    expect(palette.containsAll(List.of("Abrir nota", "Renomear", "Duplicar", "Estado › Em andamento",
                            "Selecionar › Pré-requisitos", "Ajustar à tela", "Recolher tudo no explorador")), "palette: " + palette);

                    ContextMenu system = io.github.luanfrombrazil.secondbrain.ui.WindowFrame.systemMenu(stage);
                    expect(names(system).equals(List.of("Restaurar", "Minimizar", "Maximizar", "Fechar")), "title bar: " + names(system));
                    expect(system.getItems().getFirst().isDisable(), "Restaurar works on a window not maximized");

                    view.graphView().setSelection(List.of(limits.id()));
                    Event.fireEvent(view.graphView(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.D,
                            false, true, false, false));
                    expect(track.cards().stream().anyMatch(c -> c.title().equals("Limites (cópia)")), "Ctrl D did not duplicate");

                    view.showView("kanban");
                    view.applyCss();
                    view.layout();
                    menus.kanbanCard(limits.id(), view.kanbanView(), 100, 100);
                    List<String> kanban = names(menus.shown());
                    expect(kanban.contains("Mover para") && !kanban.contains("Estado"), "kanban: " + kanban);
                    capture(menus.shown(), folder.resolve("menu-kanban.png"));
                    menus.shown().hide();
                    stage.close();
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static List<String> names(ContextMenu menu) {
        return menu.getItems().stream().map(MenuItem::getText).filter(t -> t != null).toList();
    }

    private static void expect(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    private static void capture(ContextMenu menu, Path file) throws java.io.IOException {
        menu.getScene().getRoot().applyCss();
        menu.getScene().getRoot().layout();
        WritableImage image = menu.getScene().getRoot().snapshot(null, null);
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        java.awt.image.BufferedImage output = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", file.toFile());
    }
}
