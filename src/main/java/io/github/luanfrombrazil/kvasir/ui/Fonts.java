package io.github.luanfrombrazil.kvasir.ui;

import io.github.luanfrombrazil.kvasir.log.Log;
import javafx.scene.text.Font;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Roboto, JetBrains Mono and the fonts of the reader travel inside the app (under the Apache,
 * the SIL Open Font and the GUST Font licenses, next to the files), so they look the same on any machine.
 */
public final class Fonts {

    private static final List<String> FILES = List.of("Roboto-Regular.ttf", "Roboto-Medium.ttf", "Roboto-Bold.ttf",
            "Roboto-Italic.ttf", "JetBrainsMono-Regular.ttf", "JetBrainsMono-Bold.ttf",
            // The page styles of the reader (D-86): Latin Modern, the OpenType Computer Modern of LaTeX,
            // under the GUST Font License; EB Garamond, Literata, Source Serif 4 and Cinzel (the titles of
            // the Simples) under the OFL.
            "lmroman10-regular.otf", "lmroman10-bold.otf", "lmroman10-italic.otf",
            "EBGaramond-Regular.ttf", "EBGaramond-Bold.ttf", "EBGaramond-Italic.ttf",
            "Literata-Regular.ttf", "Literata-Bold.ttf", "Literata-Italic.ttf",
            "SourceSerif4-Regular.ttf", "SourceSerif4-Bold.ttf", "SourceSerif4-It.ttf",
            "Cinzel-Regular.ttf");
    private static boolean loaded;

    private Fonts() {
    }

    /** Registers the fonts once, before any style sheet asks for them. */
    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        for (String file : FILES) {
            try (InputStream in = Fonts.class.getResourceAsStream("/io/github/luanfrombrazil/kvasir/fonts/" + file)) {
                if (in != null) {
                    Font.loadFont(in, 13);
                }
            } catch (IOException e) {
                // the system font takes its place
                Log.error("Font not loaded: " + file, e);
            }
        }
    }
}
