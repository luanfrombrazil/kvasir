package io.github.luanfrombrazil.kvasir.dag;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DagTest {

    /** Cálculo III needs II, which needs I. */
    private final Map<String, List<String>> dependencies = Map.of(
            "I", List.of(), "II", List.of("I"), "III", List.of("II"), "loose", List.of());

    @Test
    void aConnectionThatClosesACycleIsRefused() {
        assertFalse(Dag.canConnect("III", "I", dependencies::get), "I would need III, which needs I");
        assertFalse(Dag.canConnect("I", "II", dependencies::get), "already there");
        assertFalse(Dag.canConnect("I", "I", dependencies::get), "onto itself");
        assertTrue(Dag.canConnect("I", "III", dependencies::get));
        assertTrue(Dag.canConnect("loose", "I", dependencies::get));
    }

    @Test
    void theDepthIsTheLongestChainBefore() {
        Map<String, Integer> known = new HashMap<>();
        assertEquals(2, Dag.depth("III", dependencies::get, known));
        assertEquals(0, Dag.depth("loose", dependencies::get, known));
        assertEquals(1, known.get("II"));
    }

    @Test
    void aLoopCountsOnce() {
        Map<String, List<String>> loop = Map.of("a", List.of("b"), "b", List.of("a"));
        assertEquals(2, Dag.depth("a", loop::get, new HashMap<>()));
    }
}
