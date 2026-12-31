package io.github.luanfrombrazil.kvasir.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FoldTest {

    @Test
    void plainHasNoAccentsAndNoCapitals() {
        assertEquals("calculo diferencial", Fold.plain("Cálculo Diferencial"));
        assertEquals("laboratorio", Fold.plain("LABORATÓRIO"));
    }

    @Test
    void accentsKeepTheCase() {
        assertEquals("Calculo II", Fold.accents("Cálculo II"));
        assertEquals("Sao Joao", Fold.accents("São João"));
    }
}
