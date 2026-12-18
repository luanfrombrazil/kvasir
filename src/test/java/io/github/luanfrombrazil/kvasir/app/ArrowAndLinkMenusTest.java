package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Inverter direção, Remover link and Devolver à disposição, from the menus of the graph (D-107). */
class ArrowAndLinkMenusTest {

    @TempDir
    Path root;

    @Test
    void anArrowTurnsAroundUnlessItWouldCloseACycle() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card a = editor.createCard("A", null);
            Card b = editor.createCard("B", null);
            Card c = editor.createCard("C", null);
            editor.connect(a.id(), b.id());
            editor.connect(b.id(), c.id());
            editor.connect(a.id(), c.id());
            // C after A by two ways: turning A → C around would make A depend on C, a cycle.
            assertFalse(editor.canReverse(a.id(), c.id()));
            assertFalse(editor.reverse(a.id(), c.id()));
            assertEquals(Set.of(b.id(), a.id()), c.dependencies());
            // B → C turned around leaves A → C → B and A → B: no cycle.
            assertTrue(editor.canReverse(b.id(), c.id()));
            editor.disconnect(a.id(), c.id());
            assertTrue(editor.canReverse(b.id(), c.id()));
            assertTrue(editor.reverse(b.id(), c.id()));
            assertEquals(Set.of(a.id(), c.id()), b.dependencies());
            assertTrue(c.dependencies().isEmpty());
            editor.undo();
            assertEquals(Set.of(b.id()), c.dependencies());
            assertEquals(Set.of(a.id()), b.dependencies());
        }
    }

    @Test
    void onlyALinkMadeByHandIsRemoved() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card a = editor.createCard("A", null);
            Card b = editor.createCard("B", null);
            Card c = editor.createCard("C", null);
            editor.link(a, b.id());
            assertTrue(editor.linkedByHand(b.id(), a.id()));
            assertFalse(editor.linkedByHand(a.id(), c.id()));
            assertFalse(editor.unlink(a.id(), c.id()));
            assertTrue(editor.unlink(b.id(), a.id()));
            assertTrue(a.links().isEmpty());
            editor.undo();
            assertEquals(Set.of(b.id()), a.links());
        }
    }

    @Test
    void aCardPutInAPlaceGoesBackToTheLayout() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor editor = new LevelEditor(vault, track);
            Card loose = editor.createCard("Solto", new double[]{120, 80});
            editor.release(loose);
            assertNull(loose.fixedPoint());
            assertNull(loose.column());
            editor.undo();
            assertArrayEquals(new double[]{120, 80}, loose.fixedPoint());
        }
    }
}
