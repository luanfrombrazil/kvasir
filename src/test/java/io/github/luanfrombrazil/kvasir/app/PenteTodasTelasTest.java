package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardShape;
import io.github.luanfrombrazil.kvasir.mcp.Draft;
import io.github.luanfrombrazil.kvasir.mcp.VaultAccess;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Shape;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Pente fino dos temas: cada módulo e cada página das Configurações em cada tema e alto contraste.
 * Para cada um compara a tela trocada ao vivo com a tela aberta já no tema, e procura cores que
 * pertencem a outro tema (ícones, textos, fundos) e textos de pouco contraste.
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class PenteTodasTelasTest {

    @TempDir
    Path root;

    private final List<String> report = new ArrayList<>();
    private final Path out = Path.of("target", "pente-todas-telas");

    private static final List<String> MODULES = List.of("graph", "kanban", "list", "calendar", "explorer", "shelf", "deck", "versions");

    @Test
    void everyScreenDialogAndMenuInEveryTheme() throws Exception {
        Files.createDirectories(out);
        Path acervo = Files.createDirectories(root.resolve("acervo"));
        try (Vault vault = Vault.open(acervo)) {
            Path library = Files.createDirectories(root.resolve("Biblioteca"));
            Files.copy(Path.of("/tmp/claude-1000/s/044485149695/scratchpad/livros/Admirável Mundo Novo.epub"), library.resolve("livro.epub"));
            Files.copy(Path.of("/tmp/claude-1000/s/044485149695/scratchpad/livros-pdf/Livro-teste.pdf"), library.resolve("livro.pdf"));
            vault.saveSettings(Map.of(Vault.EXTERNAL_LIBRARY, library.toString()));
            Track track = vault.createTrack("Cálculo");
            LevelEditor ed = new LevelEditor(vault, track);
            Card limits = ed.createCard("Limites", null);
            Card derivs = ed.createCard("Derivadas", null);
            Card lista = ed.createCard("Lista 1", io.github.luanfrombrazil.kvasir.note.NoteFormat.TEX, CardShape.TASK);
            Card modulo = ed.createCard("Integrais", io.github.luanfrombrazil.kvasir.note.NoteFormat.TEX, CardShape.CONTAINER);
            Card nota = ed.createCard("Ideia", io.github.luanfrombrazil.kvasir.note.NoteFormat.TEX, CardShape.NOTE);
            ed.connect(limits.id(), derivs.id());
            ed.connect(derivs.id(), lista.id());
            ed.connect(derivs.id(), modulo.id());
            ed.addTask(limits, "Épsilon-delta");
            ed.addTask(limits, "Limites laterais");
            ed.addTask(lista, "Exercícios 1 a 10");
            ed.addDate(lista, DateProperty.onDay("Entrega", LocalDate.now().minusDays(2)));
            ed.addDate(derivs, DateProperty.onDay("Prova", LocalDate.now().plusDays(3)));
            ed.createInnerCard(modulo, "Substituição");
            ed.createInnerCard(modulo, "Por partes");
            // A proposal of the AI (teal) and one of the author (orange).
            Draft draft = new Draft();
            draft.add(Draft.Change.of(Draft.Kind.CREATE_CARD, track.id(), new LinkedHashMap<>(Map.of("title", "Séries (IA)",
                    "dependencies", List.of(derivs.id())))));
            vault.saveData(VaultAccess.DRAFT_DATA, draft.toData());
            new AuthorSuggestions(acervo.resolve(".kvasir").resolve("author")).add(track.id(), List.of(
                    new io.github.luanfrombrazil.kvasir.versions.VaultVersions.Suggestion(limits.id(), limits.id(), "Limites (autor)",
                            Map.of("x.md", "y"))));

            try {
                Platform.startup(() -> {
                });
            } catch (IllegalStateException started) {
                // already
            }
            Platform.setImplicitExit(false);
            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    io.github.luanfrombrazil.kvasir.ui.Fonts.load();
                    Themes.install();
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1500, 900);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    Stage stage = new Stage();
                    stage.setScene(scene);
                    stage.show();
                    Deque<Runnable> steps = new ArrayDeque<>();
                    List<Themes.Theme> themes = Arrays.stream(Themes.Theme.values()).filter(t -> t != Themes.Theme.CUSTOM).toList();
                    // Every screen: how it is put on screen. Shown in the theme before, then the theme changes under it.
                    Map<String, Runnable> screens = new LinkedHashMap<>();
                    screens.put("inicio", view::openHome);
                    for (String module : MODULES) {
                        screens.put(module, () -> {
                            view.showView(module);
                            if (module.equals("graph")) {
                                view.graphView().settle();
                            }
                        });
                    }
                    screens.put("calendario-semana", () -> {
                        view.showView("calendar");
                        view.calendarView().setMode(io.github.luanfrombrazil.kvasir.calendar.CalendarView.Mode.WEEK);
                    });
                    screens.put("editor-do-card-atrasado", () -> {
                        view.showView("graph");
                        view.openCard(lista.id());
                    });
                    screens.put("editor-do-card-assunto", () -> {
                        view.showView("kanban");
                        view.openCard(limits.id());
                    });
                    screens.put("nota", () -> view.home.openCardNote(nota.id()));
                    screens.put("livro-epub", () -> view.library.openBook("livro.epub"));
                    screens.put("livro-pdf", () -> view.library.openBook("livro.pdf"));
                    Map<String, WritableImage> live = new HashMap<>();
                    for (Themes.Theme theme : themes) {
                        for (boolean contrast : new boolean[]{false, true}) {
                            String tag = theme.id + (contrast ? "-contraste" : "");
                            for (var screen : screens.entrySet()) {
                                String name = screen.getKey();
                                steps.add(() -> {
                                    view.calendarView().setMode(io.github.luanfrombrazil.kvasir.calendar.CalendarView.Mode.MONTH);
                                    screen.getValue().run();
                                });
                                steps.add(() -> settle(view));
                                steps.add(() -> {
                                    Themes.use(theme, contrast);
                                    settle(view);
                                });
                                steps.add(() -> {
                                    settle(view);
                                    live.put(name, scene.snapshot(null));
                                    audit(tag, name, view, theme, contrast);
                                });
                                // Fresh: away and back, so the screen is made in the theme.
                                steps.add(() -> view.showView(name.equals("explorer") ? "graph" : "explorer"));
                                steps.add(() -> {
                                    view.calendarView().setMode(io.github.luanfrombrazil.kvasir.calendar.CalendarView.Mode.MONTH);
                                    screen.getValue().run();
                                });
                                steps.add(() -> settle(view));
                                steps.add(() -> {
                                    settle(view);
                                    WritableImage fresh = scene.snapshot(null);
                                    double diff = diff(live.get(name), fresh);
                                    if (diff > 0.0005) {
                                        report.add(String.format("AO VIVO≠NOVO %s %s: %.3f%% dos pixels", tag, name, diff * 100));
                                        write(live.get(name), out.resolve(tag + "-" + name + "-aovivo.png"));
                                        write(fresh, out.resolve(tag + "-" + name + "-novo.png"));
                                    }
                                    write(fresh, out.resolve("telas").resolve(tag + "-" + name + ".png"));
                                });
                            }
                            // Menus of the graph and of the explorer, and a dialog, made in this theme.
                            Map<String, Runnable> popups = new LinkedHashMap<>();
                            popups.put("menu-card", () -> view.contextMenus().graphCard(derivs.id(), Set.of(derivs.id()), view.graphView(), 300, 300));
                            popups.put("menu-varios", () -> view.contextMenus().graphCard(derivs.id(), Set.of(limits.id(), derivs.id()), view.graphView(), 300, 300));
                            popups.put("menu-espaco", () -> view.contextMenus().graphSpace(0, 0, 300, 300, view.graphView(), 300, 300));
                            popups.put("menu-seta", () -> view.contextMenus().graphEdge(true, limits.id(), derivs.id(), view.graphView(), 300, 300));
                            popups.put("menu-explorador", () -> view.contextMenus().explorerSpace(view.graphView(), 300, 300));
                            for (var popup : popups.entrySet()) {
                                steps.add(() -> view.showView("graph"));
                                steps.add(() -> settle(view));
                                steps.add(() -> popup.getValue().run());
                                steps.add(() -> {
                                    var menu = view.contextMenus().shown();
                                    Scene s = menu.getScene();
                                    s.getRoot().applyCss();
                                    s.getRoot().layout();
                                    audit(tag, popup.getKey(), s.getRoot(), theme, contrast);
                                    write(s.snapshot(null), out.resolve("telas").resolve(tag + "-" + popup.getKey() + ".png"));
                                    menu.hide();
                                });
                            }
                            steps.add(() -> {
                                io.github.luanfrombrazil.kvasir.ui.AppDialog dialog = view.tracks.trackNameDialog(track);
                                dialog.show(answer -> {
                                });
                                Scene s = dialog.stage().getScene();
                                s.getRoot().applyCss();
                                s.getRoot().layout();
                                audit(tag, "dialogo-apagar-trilha", s.getRoot(), theme, contrast);
                                write(s.snapshot(null), out.resolve("telas").resolve(tag + "-dialogo.png"));
                                dialog.stage().hide();
                            });
                            // Settings pages in this theme.
                            for (String category : SettingsWindow.CATEGORIES) {
                                steps.add(() -> view.openSettings(category, track));
                                steps.add(() -> {
                                    Scene settings = view.settingsWindow().scene();
                                    settings.getRoot().applyCss();
                                    settings.getRoot().layout();
                                    audit(tag, "Configurações › " + category, settings.getRoot(), theme, contrast);
                                    write(settings.snapshot(null), out.resolve("telas").resolve(tag + "-config-"
                                            + category.replaceAll("[^A-Za-z]", "") + ".png"));
                                });
                            }
                            steps.add(() -> {
                                try {
                                    view.settingsWindow().scene().getWindow().hide();
                                } catch (RuntimeException ignored) {
                                    // none
                                }
                            });
                        }
                    }
                    steps.add(() -> {
                        try {
                            view.settingsWindow().scene().getWindow().hide();
                        } catch (RuntimeException ignored) {
                            // none
                        }
                        stage.close();
                        done.complete(null);
                    });
                    run(steps, done);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            try {
                done.get(5400, TimeUnit.SECONDS);
            } finally {
                Files.write(out.resolve("relatorio.txt"), report);
            }
        }
    }

    private static void settle(MainView view) {
        view.applyCss();
        view.layout();
        view.graphView().drawNow();
    }

    private void run(Deque<Runnable> steps, CompletableFuture<Void> done) {
        if (steps.isEmpty() || done.isDone()) {
            return;
        }
        Runnable step = steps.poll();
        try {
            step.run();
        } catch (Throwable e) {
            report.add("PROBLEMA passo lançou " + e);
            StringBuilder trace = new StringBuilder();
            for (StackTraceElement el : e.getStackTrace()) {
                if (el.getClassName().contains("luanfrombrazil")) {
                    trace.append("   at ").append(el).append('\n');
                }
            }
            report.add(trace.toString());
        }
        PauseTransition pause = new PauseTransition(Duration.millis(40));
        pause.setOnFinished(e -> run(steps, done));
        pause.play();
    }

    /** Colors on screen that belong to another theme and not to this one, and texts hard to read. */
    private final Set<String> seen = new HashSet<>();

    private void audit(String tag, String where, Node rootNode, Themes.Theme theme, boolean contrast) {
        Map<String, Color> mine = Themes.colors(theme, contrast);
        Set<Color> mineSet = new HashSet<>();
        mine.values().forEach(c -> mineSet.add(opaque(c)));
        Set<Color> others = new HashSet<>();
        for (Themes.Theme other : Themes.Theme.values()) {
            if (other == Themes.Theme.CUSTOM || other == theme) {
                continue;
            }
            for (boolean c : new boolean[]{false, true}) {
                Themes.colors(other, c).values().forEach(col -> others.add(opaque(col)));
            }
        }
        Deque<Node> stack = new ArrayDeque<>(List.of(rootNode));
        while (!stack.isEmpty()) {
            Node node = stack.pop();
            if (!node.isVisible()) {
                continue;
            }
            if (node instanceof Parent p) {
                stack.addAll(p.getChildrenUnmodifiable());
            }
            List<Paint> paints = new ArrayList<>();
            String kind;
            if (node instanceof Shape s) {
                paints.add(s.getStroke());
                paints.add(s.getFill());
                kind = node instanceof Text ? "texto" : inIcon(node) ? "ícone" : "forma";
            } else if (node instanceof Labeled l) {
                paints.add(l.getTextFill());
                kind = "rótulo";
            } else if (node instanceof Region r && r.getBackground() != null) {
                r.getBackground().getFills().forEach(f -> paints.add(f.getFill()));
                kind = "fundo";
            } else {
                continue;
            }
            for (Paint paint : paints) {
                if (paint instanceof Color c && c.getOpacity() > 0.05) {
                    Color o = opaque(c);
                    if (!mineSet.contains(o) && others.contains(o)) {
                        String key = tag + where + kind + o + describe(node);
                        if (seen.add(key)) {
                            report.add(String.format("COR DE OUTRO TEMA %s | %s | %s %s | %s", tag, where, kind, hex(o), describe(node)));
                        }
                    }
                }
            }
            if (node instanceof Text text && text.getFill() instanceof Color ink && !text.getText().isBlank()) {
                Color back = background(node);
                if (back != null) {
                    double ratio = ratio(ink, back);
                    if (ratio < 3.0) {
                        String key = tag + where + "contraste" + describe(node);
                        if (seen.add(key)) {
                            report.add(String.format("POUCO CONTRASTE %.2f %s | %s | texto %s sobre %s | %s \"%s\"", ratio, tag, where,
                                    hex(ink), hex(back), describe(node), abbreviate(text.getText())));
                        }
                    }
                }
            }
        }
    }

    private static boolean inIcon(Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n.getStyleClass().contains("icon")) {
                return true;
            }
        }
        return false;
    }

    private static Color background(Node node) {
        for (Node n = node.getParent(); n != null; n = n.getParent()) {
            if (n instanceof Region r && r.getBackground() != null) {
                for (int i = r.getBackground().getFills().size() - 1; i >= 0; i--) {
                    if (r.getBackground().getFills().get(i).getFill() instanceof Color c && c.getOpacity() > 0.9) {
                        return c;
                    }
                }
            }
        }
        return null;
    }

    private static String describe(Node node) {
        List<String> path = new ArrayList<>();
        for (Node n = node; n != null && path.size() < 4; n = n.getParent()) {
            String cls = n.getStyleClass().isEmpty() ? n.getClass().getSimpleName() : String.join(".", n.getStyleClass());
            path.add(cls);
        }
        return String.join(" < ", path);
    }

    private static String abbreviate(String s) {
        return s.length() > 30 ? s.substring(0, 30) + "…" : s;
    }

    private static Color opaque(Color c) {
        return Color.color(Math.round(c.getRed() * 255) / 255.0, Math.round(c.getGreen() * 255) / 255.0,
                Math.round(c.getBlue() * 255) / 255.0);
    }

    private static String hex(Color c) {
        return String.format("#%02x%02x%02x", (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }

    private static double lum(Color c) {
        double[] v = {c.getRed(), c.getGreen(), c.getBlue()};
        for (int i = 0; i < 3; i++) {
            v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    private static double ratio(Color ink, Color back) {
        Color mixed = ink.getOpacity() < 1 ? back.interpolate(Color.color(ink.getRed(), ink.getGreen(), ink.getBlue()), ink.getOpacity()) : ink;
        double a = lum(mixed) + 0.05;
        double b = lum(back) + 0.05;
        return Math.max(a, b) / Math.min(a, b);
    }

    private static double diff(WritableImage a, WritableImage b) {
        if (a == null || b == null || a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
            return 1;
        }
        PixelReader ra = a.getPixelReader();
        PixelReader rb = b.getPixelReader();
        long differ = 0;
        int w = (int) a.getWidth();
        int h = (int) a.getHeight();
        for (int y = 0; y < h; y += 2) {
            for (int x = 0; x < w; x += 2) {
                int p = ra.getArgb(x, y);
                int q = rb.getArgb(x, y);
                int d = Math.max(Math.abs(((p >> 16) & 255) - ((q >> 16) & 255)),
                        Math.max(Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)), Math.abs((p & 255) - (q & 255))));
                if (d > 30) {
                    differ++;
                }
            }
        }
        return differ / (double) ((w / 2) * (h / 2));
    }

    static void write(WritableImage image, Path file) {
        try {
            Files.createDirectories(file.getParent());
            int w = (int) image.getWidth();
            int h = (int) image.getHeight();
            BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            PixelReader reader = image.getPixelReader();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    output.setRGB(x, y, reader.getArgb(x, y));
                }
            }
            ImageIO.write(output, "png", file.toFile());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
