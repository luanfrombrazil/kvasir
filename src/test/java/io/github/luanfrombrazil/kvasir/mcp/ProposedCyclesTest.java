package io.github.luanfrombrazil.kvasir.mcp;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.library.LibraryItem;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A proposal that would close a dependency cycle is refused when the AI makes it, drafts included. */
class ProposedCyclesTest {

    @TempDir
    Path root;

    private Vault vault;
    private Track track;
    private Card limits;
    private Card derivatives;
    private Card integrals;
    private McpTools tools;

    @BeforeEach
    void open() throws Exception {
        vault = Vault.open(root);
        track = vault.createTrack("Cálculo");
        track.setAiVisible(true);
        vault.saveTrack(track);
        limits = vault.createCard(track, null, "Limites");
        derivatives = vault.createCard(track, null, "Derivadas");
        integrals = vault.createCard(track, null, "Integrais");
        // Derivadas depende de Limites.
        derivatives.dependencies().add(limits.id());
        vault.saveCard(track, derivatives, null);
        VaultAccess access = new VaultAccess(vault, new VaultAccess.Host() {
            @Override
            public List<Deck> decks() {
                return List.of();
            }

            @Override
            public Path libraryFolder() {
                return null;
            }

            @Override
            public List<LibraryItem> libraryItems() {
                return List.of();
            }

            @Override
            public Map<String, Object> reading() {
                return Map.of();
            }

            @Override
            public void draftChanged() {
            }
        }, Runnable::run);
        tools = new McpTools(access);
    }

    @AfterEach
    void close() throws Exception {
        vault.close();
    }

    private McpTools.Result change(Card card, List<String> add) {
        return tools.call("propose_card_change", Map.of("card_id", card.id(), "add_dependencies", add));
    }

    private static String text(McpTools.Result result) {
        return String.valueOf(result.content().getFirst().get("text"));
    }

    @Test
    void aCycleBetweenCardsIsRefused() {
        McpTools.Result result = change(limits, List.of(derivatives.id()));
        assertTrue(result.error(), text(result));
        assertTrue(text(result).contains("ciclo"), text(result));
    }

    @Test
    void aCardCannotDependOnItself() {
        McpTools.Result result = change(limits, List.of(limits.id()));
        assertTrue(result.error());
        assertTrue(text(result).contains("si mesmo"), text(result));
    }

    @Test
    void aDependencyWithNoCycleIsTaken() {
        McpTools.Result result = change(integrals, List.of(derivatives.id()));
        assertFalse(result.error(), text(result));
    }

    @Test
    void aDependencyAlreadyProposedCounts() {
        assertFalse(change(integrals, List.of(derivatives.id())).error());
        McpTools.Result result = change(limits, List.of(integrals.id()));
        assertTrue(result.error(), "Limites → Integrais → Derivadas → Limites: " + text(result));
    }

    @Test
    void aCycleThroughAProposedCardIsRefused() {
        McpTools.Result proposed = tools.call("propose_topic", Map.of("track_id", track.id(), "title", "Séries",
                "dependencies", List.of(derivatives.id())));
        assertFalse(proposed.error(), text(proposed));
        String reference = String.valueOf(((Map<?, ?>) proposed.structured()).get("reference"));
        McpTools.Result result = change(limits, List.of(reference));
        assertTrue(result.error(), "Limites → Séries (proposto) → Derivadas → Limites: " + text(result));
        assertTrue(text(result).contains("Séries"), text(result));
    }

    @Test
    void aProposedRemovalOpensTheWay() {
        assertFalse(tools.call("propose_card_change", Map.of("card_id", derivatives.id(),
                "remove_dependencies", List.of(limits.id()))).error());
        McpTools.Result result = change(limits, List.of(derivatives.id()));
        assertFalse(result.error(), text(result));
    }

    @Test
    void aLongNameInsideADateIsRefusedAsAtTheTop() {
        McpTools.Result result = tools.call("propose_topic", Map.of("track_id", track.id(), "title", "Séries",
                "dates", List.of(Map.of("name", "a".repeat(McpTools.MAX_TITLE + 1), "day", "2027-01-08"))));
        assertTrue(result.error(), "a date name past the limit was taken: " + text(result));
    }

    @Test
    void allGivenAsTextWithdrawsTheDraft() {
        McpTools.Result result = tools.call("withdraw_proposal", Map.of("all", "true"));
        assertFalse(result.error(), text(result));
    }
}
