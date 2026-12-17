package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.card.CardShape;
import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Novo: Card, Atividade, Módulo, Nota and Vídeo, each with its icon, then the types (D-111). */
class NewKindsTest {

    @TempDir
    Path root;

    @Test
    void novoListsTheShapesThenTheTypes() throws Exception {
        try {
            javafx.application.Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        javafx.application.Platform.setImplicitExit(false);
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            List<String> made = new ArrayList<>();
            List<MenuItem> items = ContextMenus.newKinds(track, true, made::add);
            List<String> names = items.stream().map(i -> i instanceof SeparatorMenuItem ? "—" : i.getText()).toList();
            assertEquals(List.of("Card", "Atividade", "Módulo", "Nota", "Vídeo", "Projeto"), names);
            items.stream().filter(i -> !(i instanceof SeparatorMenuItem)).forEach(i -> assertNotNull(i.getGraphic(), i.getText()));
            items.forEach(MenuItem::fire);
            assertEquals(java.util.Arrays.asList(null, "shape:task", "shape:container", "shape:note", "shape:video", "shape:project"), made);
            // Next to a card: no plain Card, the shapes after a line.
            List<MenuItem> beside = ContextMenus.newKinds(track, false, made::add);
            assertTrue(beside.getFirst() instanceof SeparatorMenuItem);
            assertEquals("Atividade", beside.get(1).getText());
        }
    }

    @Test
    void eachShapeMakesACardInThatShape() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            for (CardShape shape : List.of(CardShape.TASK, CardShape.CONTAINER, CardShape.NOTE, CardShape.VIDEO)) {
                Card card = editor.createCard("Novo card", null, LevelEditor.NEW_SHAPE + shape.key());
                assertEquals(shape, TrackGraphBridge.shape(track, card));
            }
        }
    }
}
