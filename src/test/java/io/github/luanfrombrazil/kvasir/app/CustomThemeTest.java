package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.ui.Palette;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The model of the Customizado gives back the colors of the theme it was made from. Without a window. */
class CustomThemeTest {

    @Test
    void theTemplateIsTheThemeInUse() {
        try {
            Themes.use(Themes.Theme.GRUVBOX_LIGHT, false);
            var expected = Themes.colors(Themes.Theme.GRUVBOX_LIGHT, false);
            Themes.useCustom(CustomTheme.template());
            var custom = Themes.colors(Themes.Theme.CUSTOM, false);
            expected.forEach((name, color) -> assertEquals(Palette.hex(color), Palette.hex(custom.get(name)), name));
        } finally {
            Themes.useCustom("");
            Themes.use(Themes.Theme.DARK, false);
        }
    }
}
