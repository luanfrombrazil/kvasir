package io.github.luanfrombrazil.kvasir.ui;

import javafx.application.Platform;
import javafx.css.CssParser;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The palette is read from kvasir.css: Java and the style sheet must see the same colors. Without a window. */
class PaletteTest {

    @Test
    void eachVariableIsTheColorJavaFxGivesIt() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        CompletableFuture<Map<String, Object>> seen = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                Pane pane = new Pane();
                Map<String, Region> regions = new LinkedHashMap<>();
                for (String variable : Palette.colors().keySet()) {
                    Region region = new Region();
                    region.setStyle("-fx-background-color: " + variable + ";");
                    regions.put(variable, region);
                    pane.getChildren().add(region);
                }
                Scene scene = new Scene(pane, 100, 100);
                scene.getStylesheets().add(Palette.class.getResource(Palette.STYLESHEET).toExternalForm());
                pane.applyCss();
                Map<String, Object> fills = new LinkedHashMap<>();
                regions.forEach((variable, region) -> fills.put(variable, region.getBackground() == null
                        ? "none" : region.getBackground().getFills().getFirst().getFill()));
                seen.complete(fills);
            } catch (Throwable e) {
                seen.completeExceptionally(e);
            }
        });
        Map<String, Object> fills = seen.get(20, TimeUnit.SECONDS);
        assertFalse(fills.isEmpty());
        fills.forEach((variable, fill) -> assertEquals(Palette.color(variable), fill, variable));
    }

    @Test
    void eachThemeIsTheColorsJavaFxGivesItsRoot() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        for (Themes.Theme theme : Themes.Theme.values()) {
            for (boolean contrast : new boolean[]{false, true}) {
                var classes = Themes.classes(theme, contrast);
                Map<String, Color> expected = Palette.parse(Palette.stylesheet(), classes);
                CompletableFuture<Map<String, Object>> seen = new CompletableFuture<>();
                Platform.runLater(() -> {
                    try {
                        Pane pane = new Pane();
                        pane.getStyleClass().addAll(classes);
                        Map<String, Region> regions = new LinkedHashMap<>();
                        for (String variable : expected.keySet()) {
                            Region region = new Region();
                            region.setStyle("-fx-background-color: " + variable + ";");
                            regions.put(variable, region);
                            pane.getChildren().add(region);
                        }
                        Scene scene = new Scene(pane, 100, 100);
                        scene.getStylesheets().add(Palette.class.getResource(Palette.STYLESHEET).toExternalForm());
                        pane.applyCss();
                        Map<String, Object> fills = new LinkedHashMap<>();
                        regions.forEach((variable, region) -> fills.put(variable, region.getBackground() == null
                                ? "none" : region.getBackground().getFills().getFirst().getFill()));
                        seen.complete(fills);
                    } catch (Throwable e) {
                        seen.completeExceptionally(e);
                    }
                });
                Map<String, Object> fills = seen.get(20, TimeUnit.SECONDS);
                fills.forEach((variable, fill) -> assertEquals(expected.get(variable), fill, classes + " " + variable));
            }
        }
        // Using a theme changes the constants, and the dark one gives them back.
        Palette.use(Themes.classes(Themes.Theme.LIGHT, true));
        assertEquals(Color.web("#000000"), Palette.TEXT);
        Palette.use(java.util.Set.of());
        assertEquals(Palette.color("-sb-text"), Palette.TEXT);
    }

    @Test
    void theCustomThemeIsTheUsersStyleSheetForJavaAndForJavaFx() throws Exception {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        assertThrows(IllegalArgumentException.class, () -> Themes.useCustom(".root { -sb-accent: derive(red, 20%); }"));
        try {
            Themes.useCustom(".root { -sb-accent: #ff0000; -sb-app: #fafafa; }");
            Themes.use(Themes.Theme.CUSTOM, false);
            assertEquals(Color.web("#ff0000"), Palette.ACCENT);
            assertEquals(Color.web("#fafafa"), Palette.APP);
            assertFalse(Themes.Theme.CUSTOM.isDark());
            CompletableFuture<Object> seen = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    Region region = new Region();
                    region.setStyle("-fx-background-color: -sb-accent;");
                    Pane pane = new Pane(region);
                    Scene scene = new Scene(pane, 100, 100);
                    scene.getStylesheets().add(Palette.class.getResource(Palette.STYLESHEET).toExternalForm());
                    Themes.apply(scene);
                    pane.applyCss();
                    seen.complete(region.getBackground().getFills().getFirst().getFill());
                } catch (Throwable e) {
                    seen.completeExceptionally(e);
                }
            });
            assertEquals(Color.web("#ff0000"), seen.get(20, TimeUnit.SECONDS));
        } finally {
            Themes.useCustom("");
            Themes.use(Themes.Theme.DARK, false);
        }
        assertEquals(Palette.color("-sb-accent"), Palette.ACCENT);
    }

    @Test
    void aparenciaShowsEachThemeOnceTheLightOnTheLeft() {
        List<Themes.Theme> seen = new ArrayList<>();
        for (Themes.Theme[] pair : Themes.pairs()) {
            if (pair[0] != null) {
                assertFalse(pair[0].isDark(), pair[0].label);
                seen.add(pair[0]);
            }
            if (pair[1] != null) {
                assertTrue(pair[1].isDark(), pair[1].label);
                seen.add(pair[1]);
            }
        }
        seen.add(Themes.Theme.CUSTOM);
        assertEquals(new TreeSet<>(List.of(Themes.Theme.values())), new TreeSet<>(seen));
        assertEquals(Themes.Theme.values().length, seen.size());
    }

    @Test
    void eachConstantIsTheVariableOfItsName() throws Exception {
        int constants = 0;
        for (Field field : Palette.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == Color.class) {
                String variable = "-sb-" + field.getName().toLowerCase(Locale.ROOT).replace('_', '-');
                assertTrue(Palette.colors().containsKey(variable), field.getName() + " has no " + variable);
                assertEquals(Palette.color(variable), field.get(null), field.getName());
                constants++;
            }
        }
        assertTrue(constants > 0);
    }

    @Test
    void theStyleSheetUsesOnlyTheVariablesItDefines() throws Exception {
        Matcher used = Pattern.compile("-sb-[a-z0-9-]+").matcher(withoutComments(stylesheet()));
        TreeSet<String> missing = new TreeSet<>();
        while (used.find()) {
            if (!Palette.colors().containsKey(used.group())) {
                missing.add(used.group());
            }
        }
        assertEquals(new TreeSet<>(), missing, "used in kvasir.css but not defined in .root");
    }

    @Test
    void theStyleSheetParsesWithoutErrors() throws Exception {
        CssParser.errorsProperty().clear();
        new CssParser().parse(Palette.class.getResource(Palette.STYLESHEET));
        List<String> errors = new ArrayList<>();
        CssParser.errorsProperty().forEach(error -> errors.add(error.getMessage()));
        assertEquals(List.of(), errors);
    }

    @Test
    void aVariableMayNameAnotherAndALaterRootWins() {
        Map<String, Color> colors = Palette.parse("""
                /* -sb-commented: #ffffff; */
                .root {
                    -sb-a: #3574f0;
                    -sb-b: -sb-a;
                    -sb-c: rgba(0, 0, 0, 0.45);
                    -fx-base: -sb-a;
                }
                .button { -sb-d: #000000; }
                .root { -sb-a: white; }
                """);
        assertEquals(List.of("-sb-a", "-sb-b", "-sb-c"), List.copyOf(colors.keySet()));
        assertEquals(Color.WHITE, colors.get("-sb-a"));
        assertEquals(Color.WHITE, colors.get("-sb-b"));
        assertEquals(Color.web("#000000", 0.45), colors.get("-sb-c"));
        assertThrows(IllegalStateException.class, () -> Palette.parse(".root { -sb-a: -sb-b; -sb-b: -sb-a; }"));
        assertThrows(IllegalArgumentException.class, () -> Palette.color("-sb-nothing"));
    }

    @Test
    void hexAndAlphaKeepTheColorExactly() {
        assertEquals("#9da0a8", Palette.hex(Palette.TEXT_2));
        assertEquals("#3574f0", Palette.hex(Palette.ACCENT));
        assertEquals(Color.web("#3574f0", 0.32), Palette.alpha(Palette.ACCENT, 0.32));
        assertEquals("rgba(53,116,240,0.32)", Palette.rgba(Palette.TEXT_SELECTION));
        assertEquals("rgba(58,143,92,1.00)", Palette.rgba(Palette.DONE));
        assertEquals("rgba(58,143,92,0.40)", Palette.rgba(Palette.DONE, 0.4));
    }

    private static String stylesheet() throws Exception {
        try (InputStream in = Palette.class.getResourceAsStream(Palette.STYLESHEET)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String withoutComments(String css) {
        return Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL).matcher(css).replaceAll(" ");
    }
}
