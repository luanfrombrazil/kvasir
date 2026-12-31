package io.github.luanfrombrazil.kvasir.mcp;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The user's own texts take the place of the defaults until restored (M-37). */
class McpTextsTest {

    @Test
    void theUsersTextsReplaceTheDefaultsUntilRestored() {
        McpTexts texts = McpTexts.defaults();
        assertEquals(McpTexts.INSTRUCTIONS, texts.instructions());
        texts.setInstructions("Só Matemática.");
        assertEquals("Só Matemática.", texts.instructions());
        assertTrue(texts.instructionsChanged());
        texts.setInstructions(null);
        assertEquals(McpTexts.INSTRUCTIONS, texts.instructions());

        texts.setTool("propose_topic", "Um tópico.");
        assertEquals("Um tópico.", texts.tool("propose_topic"));
        assertEquals(McpTexts.TOOLS.get("propose_video"), texts.tool("propose_video"));
        texts.setTool("propose_topic", McpTexts.TOOLS.get("propose_topic"));
        assertFalse(texts.toolChanged("propose_topic"));

        texts.setRecipes(List.of(new McpTexts.Recipe("revisar", "Revisar", "Revisa um card.", "Revise {card}.")));
        assertEquals(List.of("revisar"), texts.recipes().stream().map(McpTexts.Recipe::name).toList());
        texts.setRecipes(null);
        assertEquals(McpTexts.RECIPES, texts.recipes());
    }

    @Test
    void anOptionalArgumentLeftOutTakesItsLine() {
        McpTexts.Recipe recipe = new McpTexts.Recipe("r", "R", "", "Estude {assunto}.\nLivro: {livro?}\nFim.");
        assertEquals(Map.of("assunto", true, "livro", false), recipe.arguments());
        assertEquals("Estude Limites.\nFim.", McpTexts.fill(recipe, Map.of("assunto", "Limites")));
        assertEquals("Estude Limites.\nLivro: Stewart\nFim.", McpTexts.fill(recipe, Map.of("assunto", "Limites", "livro", "Stewart")));
        assertThrows(McpException.class, () -> McpTexts.fill(recipe, Map.of()));
    }
}
