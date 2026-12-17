package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.card.CardShape;
import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The double click follows Configurações › Ações, with no window shown.
 * Only runs with: mvn test -Dcapture=true -Dtest=CardActionsInViewTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class CardActionsInViewTest {

    @TempDir
    Path root;

    @AfterEach
    void reset() {
        CardActions.load(null);
    }

    @Test
    void theDoubleClickDoesWhatWasChosenForTheType() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card task = setup.createCard("Lista 1", null, LevelEditor.NEW_SHAPE + "task");
            Card topic = setup.createCard("Limites", null);
            Card module = setup.createCard("Derivadas", null, LevelEditor.NEW_SHAPE + "container");
            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException alreadyStarted) {
                // started by another test
            }
            Platform.setImplicitExit(false);
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    MainView view = new MainView(vault);
                    new Scene(view, 1200, 800);
                    view.openTrack(track);
                    view.showView("graph");
                    CardActions.set(CardActions.Target.TASK, CardActions.Action.MARK_DONE);
                    CardActions.set(CardActions.Target.TOPIC, CardActions.Action.EXPAND);
                    CardActions.set(CardActions.Target.CONTAINER, CardActions.Action.OPEN_INNER);
                    view.editCard(task.id());
                    check(TrackGraphBridge.isDone(track, task), "Marcar como feita did not mark it");
                    view.editCard(task.id());
                    check(!TrackGraphBridge.isDone(track, task), "a second time did not undo it");
                    view.editCard(topic.id());
                    check(view.graphView().isExpanded(topic.id()), "Expandir did not expand");
                    check(view.cardEditor() == null, "Expandir opened the card");
                    view.editCard(topic.id());
                    check(!view.graphView().isExpanded(topic.id()), "Expandir again did not close it");
                    view.editCard(module.id());
                    check(view.levelEditor().parent() == module, "Abrir grafo interno did not open it");
                    check(TrackGraphBridge.shape(track, module) == CardShape.CONTAINER, "the Módulo changed type");
                    view.levelEditor().open(null);
                    // + Nova subtarefa: the editor of the card, its Adicionar tarefa field there (with no
                    // window nothing holds the keyboard, so only the field is checked).
                    view.addTaskAsked(task.id());
                    check(view.cardEditor() != null && view.cardEditor().card() == task, "the card editor did not open");
                    view.applyCss();
                    view.layout();
                    check(view.cardEditor().lookup("#tasks-field") != null, "no Adicionar tarefa field");
                    done.complete(null);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
