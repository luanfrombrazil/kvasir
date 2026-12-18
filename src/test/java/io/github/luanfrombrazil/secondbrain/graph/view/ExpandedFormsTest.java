package io.github.luanfrombrazil.secondbrain.graph.view;

import io.github.luanfrombrazil.secondbrain.graph.Edge;
import io.github.luanfrombrazil.secondbrain.graph.Graph;
import io.github.luanfrombrazil.secondbrain.graph.Node;
import io.github.luanfrombrazil.secondbrain.graph.layout.dependency.DependencyLayout;
import io.github.luanfrombrazil.secondbrain.graph.view.data.About;
import io.github.luanfrombrazil.secondbrain.graph.view.data.CardData;
import io.github.luanfrombrazil.secondbrain.graph.view.data.Look;
import io.github.luanfrombrazil.secondbrain.graph.view.shape.ExpandedForms;
import io.github.luanfrombrazil.secondbrain.graph.view.shape.ExpandedActivityAccess;
import io.github.luanfrombrazil.secondbrain.ui.Fonts;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The expanded forms of D-106: Vídeo V2, Atividade A1 and, once done, A3, and Nota N1. The sizes
 * run anywhere; the captures only with: mvn test -Dcapture=true -Dtest=ExpandedFormsTest
 */
class ExpandedFormsTest {

    private static final int WIDTH = 1500;
    private static final int HEIGHT = 900;
    private static final Color BLUE = Color.web("#3574f0");

    @Test
    void videoActivityAndNoteHaveFormsOfTheirOwn() {
        assertTrue(ExpandedForms.applies(video()));
        assertTrue(ExpandedForms.applies(activity(false)));
        assertTrue(ExpandedForms.applies(note()));
        assertFalse(ExpandedForms.applies(plain("x", "Plain")), "the plain card keeps its panel");
        assertEquals(360, ExpandedForms.size(video())[0], 0.01);
        assertEquals(660, ExpandedForms.size(activity(false))[0], 0.01);
        assertEquals(600, ExpandedForms.size(activity(true))[0], 0.01);
        assertEquals(460, ExpandedForms.size(note())[0], 0.01);
        assertEquals(600, ExpandedForms.size(overdue())[0], 0.01, "past its deadline, the stub comes loose as in A3");
        assertTrue(ExpandedForms.applies(project()));
        assertEquals(380, ExpandedForms.size(project())[0], 0.01);
    }

    @Test
    void anActivityPastItsDeadlineIsOverdue() {
        assertEquals("venceu há 2 dias", ExpandedActivityAccess.lateFor(LocalDate.of(2026, 12, 2),
                LocalDate.of(2026, 12, 4)));
        assertEquals("venceu ontem", ExpandedActivityAccess.lateFor(LocalDate.of(2026, 12, 3),
                LocalDate.of(2026, 12, 4)));
        assertTrue(ExpandedActivityAccess.overdue((Look.Task) overdue().look()));
        assertFalse(ExpandedActivityAccess.overdue((Look.Task) activity(false).look()), "the deadline has not passed");
        assertFalse(ExpandedActivityAccess.overdue(new Look.Task(LocalDate.now().minusDays(2), true)),
                "done in time or late, it was delivered");
    }

    @Test
    void theFormsGrowWithWhatTheyHold() {
        CardData few = video();
        CardData more = new CardData(few.id(), few.title(), few.stateColor(), 0, 0.5, few.tasks(),
                withMore(few.details()), false, true, false, false, few.look(), null, few.about());
        assertTrue(ExpandedForms.size(more)[1] > ExpandedForms.size(few)[1]);
        double openHeight = ExpandedForms.size(activity(false))[1];
        assertTrue(openHeight >= 330, "A1 is at least as tall as its stub needs: " + openHeight);
        double doneHeight = ExpandedForms.size(activity(true))[1];
        assertTrue(doneHeight < openHeight, "A3 is shorter: four subtasks and the rest counted");
        double[] noteSize = ExpandedForms.size(note());
        assertTrue(noteSize[1] > 300 && noteSize[1] <= 640, "N1 follows its text: " + noteSize[1]);
    }

    private static List<CardData.Detail> withMore(List<CardData.Detail> details) {
        List<CardData.Detail> more = new ArrayList<>(details);
        more.add(new CardData.Detail("Cálculo", "Stewart", "Bibliografia", "book", null, "work:stewart"));
        more.add(new CardData.Detail("Integrais", "termos em comum", "Relacionados", "link", null, "card:i"));
        return more;
    }

    @Test
    void capture() throws Exception {
        if (!"true".equals(System.getProperty("capture"))) {
            return;
        }
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        CountDownLatch end = new CountDownLatch(1);
        Throwable[] failure = new Throwable[1];
        Runnable work = () -> {
            try {
                Fonts.load();
                for (var entry : Map.of("video", video(), "activity", activity(false), "activity-done",
                        activity(true), "activity-overdue", overdue(), "project", project(), "note", note()).entrySet()) {
                    ImageIO.write(toBuffered(render(entry.getValue())), "png",
                            folder.resolve("expanded-" + entry.getKey() + ".png").toFile());
                }
                ImageIO.write(toBuffered(renderClosed(project())), "png", folder.resolve("closed-project.png").toFile());
                ImageIO.write(toBuffered(renderClosed(video())), "png", folder.resolve("closed-video.png").toFile());
                ImageIO.write(toBuffered(render(module())), "png", folder.resolve("expanded-module.png").toFile());
                io.github.luanfrombrazil.secondbrain.graph.view.shape.ExpandedModule.scroll("module", 400);
                ImageIO.write(toBuffered(render(module())), "png", folder.resolve("expanded-module-scrolled.png").toFile());
            } catch (Throwable e) {
                failure[0] = e;
            } finally {
                end.countDown();
            }
        };
        try {
            Platform.startup(work);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(work);
        }
        assertTrue(end.await(120, TimeUnit.SECONDS));
        if (failure[0] != null) {
            throw new AssertionError(failure[0]);
        }
    }

    /** The card opened between its neighbours: the one on its right and the one below make room. */
    private static WritableImage render(CardData open) {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, WIDTH, HEIGHT);
        view.resize(WIDTH, HEIGHT);
        view.layout();
        Map<String, CardData> cards = new LinkedHashMap<>();
        cards.put("before", plain("before", "Limites"));
        cards.put(open.id(), open);
        cards.put("below", plain("below", "Continuidade"));
        cards.put("after", plain("after", "Prova 1"));
        Graph graph = new Graph(cards.keySet().stream().map(id -> new Node(id, null, null)).toList(),
                List.of(new Edge("before", open.id()), new Edge("before", "below"), new Edge(open.id(), "after"),
                        new Edge("below", "after")), List.of());
        view.show(graph, cards, List.of());
        view.settle();
        view.frameImmediately();
        view.camera().zoomAtCursor(WIDTH / 2.0, HEIGHT / 2.0, 1.0 / view.camera().scale());
        double afterX = view.visuals.get("after").x;
        view.setExpanded(open.id(), true);
        view.makeRoom();
        view.settle();
        double[] size = ExpandedForms.size(open);
        assertEquals(afterX + size[0] - Node.WIDTH, view.visuals.get("after").x, 0.5, "the card on the right makes room");
        GraphView.Visual at = view.visuals.get(open.id());
        view.camera().centerOn(at.x - Node.WIDTH / 2 + size[0] / 2, at.y - view.heightOf(open.id()) / 2 + size[1] / 2,
                WIDTH, HEIGHT);
        view.camera().jumpToTarget();
        view.drawNow();
        return view.canvas().snapshot(null, null);
    }

    /** The card closed, at the near level, between the same neighbours. */
    private static WritableImage renderClosed(CardData card) {
        GraphView view = new GraphView(new ViewParameters(), new DependencyLayout());
        view.stopAnimation();
        new Scene(view, 900, 500);
        view.resize(900, 500);
        view.layout();
        Map<String, CardData> cards = new LinkedHashMap<>();
        cards.put("before", plain("before", "Limites"));
        cards.put(card.id(), card);
        cards.put("after", plain("after", "Prova 1"));
        Graph graph = new Graph(cards.keySet().stream().map(id -> new Node(id, null, null)).toList(),
                List.of(new Edge("before", card.id()), new Edge(card.id(), "after")), List.of());
        view.show(graph, cards, List.of());
        view.settle();
        view.frameImmediately();
        view.camera().zoomAtCursor(450, 250, 1.4 / view.camera().scale());
        GraphView.Visual at = view.visuals.get(card.id());
        view.camera().centerOn(at.x, at.y, 900, 500);
        view.camera().jumpToTarget();
        view.drawNow();
        return view.canvas().snapshot(null, null);
    }

    static CardData project() {
        List<CardData.Task> tasks = new ArrayList<>();
        String[] names = {"Grafo com física", "Estante e leitor", "Colunas de encaixe", "Formas dos cards",
                "Menus de contexto", "Modo Vim"};
        for (int i = 0; i < names.length; i++) {
            tasks.add(new CardData.Task(names[i], i < 4));
        }
        String readme = """
                # SecondBrain

                [![build](https://img.shields.io/badge/build-ok-green)](https://example.com)

                Aplicativo de estudo em que notas, livros e tarefas viram **cards** num grafo de dependências.

                ## Recursos

                - Grafo com layout automático e zoom semântico
                - Notas em LaTeX com compilador embutido
                - Estante e leitor de EPUB e PDF
                - Calendário e kanban
                """;
        return new CardData("open", "secondbrain", BLUE, 0.66, 0.6, tasks,
                List.of(new CardData.Detail("Arquitetura", "link entre as notas", "Relacionados", "link", null, "card:a")),
                false, true, false, false,
                new Look.Project("luanfrombrazil", "secondbrain", "ajusta física do grafo", "a3f9c12", "visual", "há 2 h",
                        3, 4, 1, List.of(new Look.Language("Java", 0.91, Color.web("#b07219")),
                        new Look.Language("CSS", 0.07, Color.web("#663399")),
                        new Look.Language("Shell", 0.02, Color.web("#89e051"))),
                        "Notas em grafo, estante e leitor, LaTeX embutido.", List.of("javafx", "latex", "notas"), readme,
                        "https://github.com/luanfrombrazil/secondbrain"),
                null, new About("Projeto", "Em andamento", "Cálculo II", null, List.of(), List.of(), List.of()));
    }

    private static About about(String type, String state) {
        return new About(type, state, "Cálculo II", null, List.of(), List.of(), List.of());
    }

    static CardData video() {
        return new CardData("open", "Essência do cálculo", BLUE, 0.33, 0.6,
                List.of(new CardData.Task("Assistir até 10:00", true), new CardData.Task("Refazer o exemplo", false),
                        new CardData.Task("Anotar a regra da cadeia", false)),
                List.of(new CardData.Detail("Sessão de estudo", "qui, 4 dez · 19:00", "Datas", "calendar"),
                        new CardData.Detail("Essência do cálculo", "3Blue1Brown", "Vídeos", "video", null,
                                "https://youtu.be/WUvTyaaNkzM"),
                        new CardData.Detail("Cálculo, volume 1", "Stewart · cap. 2", "Bibliografia", "book", null,
                                "work:stewart"),
                        new CardData.Detail("Regra da cadeia", "link entre as notas", "Relacionados", "link", null,
                                "card:chain"),
                        new CardData.Detail("Derivadas", "2 obras em comum", "Relacionados", "link", null, "card:d")),
                false, true, false, false,
                new Look.Video("Essência do cálculo, capítulo 1", "3Blue1Brown", "16:52", null,
                        "https://youtu.be/WUvTyaaNkzM", false, "03/05/2017"),
                null, about("Aula", "Em andamento"));
    }

    static CardData activity(boolean done) {
        List<CardData.Task> tasks = new ArrayList<>();
        String[] names = {"Ler o enunciado", "Questões 1 a 3", "Questões 4 a 6", "Revisar as contas",
                "Passar a limpo", "Enviar o PDF"};
        for (int i = 0; i < names.length; i++) {
            tasks.add(new CardData.Task(names[i], done || i < 3));
        }
        return new CardData("open", "Lista 4 — Integrais", done ? Color.web("#3a8f5c") : BLUE, done ? 1 : 0.5, 0.6,
                tasks,
                List.of(new CardData.Detail("Entrega", "02/12/2026 23:59", "Datas", "calendar"),
                        new CardData.Detail("Cálculo, volume 1", "Stewart · cap. 5", "Bibliografia", "book", null,
                                "work:stewart"),
                        new CardData.Detail("Integração por partes", "termos em comum: integral, partes",
                                "Relacionados", "link", null, "card:p")),
                false, true, false, false, new Look.Task(LocalDate.now().plusDays(3), done, done ? LocalDate.now().minusDays(1) : null), null,
                new About("Lista", done ? "Concluído" : "Em andamento", "Cálculo II", "ter · 23:59",
                        List.of("1 dia antes", "1 h antes"), List.of("Lista 3 — Derivadas"), List.of()));
    }

    static CardData overdue() {
        CardData open = activity(false);
        return new CardData(open.id(), "Lista 2", BLUE, 0.33, 0.6, open.tasks(), open.details(), false, true, false,
                false, new Look.Task(LocalDate.now().minusDays(2), false), null,
                new About("Lista", "Em andamento", "Cálculo II", "23:59", List.of(), List.of(), List.of()));
    }

    static CardData note() {
        List<About.Block> body = List.of(
                new About.Block(About.Kind.PARAGRAPH, "A regra da cadeia deriva a composta de duas funções: "
                        + "a derivada de fora, calculada no ponto de dentro, vezes a derivada de dentro."),
                new About.Block(About.Kind.FORMULA, "(f ∘ g)'(x) = f'(g(x)) · g'(x)"),
                new About.Block(About.Kind.HEADING, "Exemplo"),
                new About.Block(About.Kind.PARAGRAPH, "Para h(x) = sen(x²), a função de fora é o seno e a de dentro é x²."),
                new About.Block(About.Kind.BULLET, "f(u) = sen u, então f'(u) = cos u"),
                new About.Block(About.Kind.BULLET, "g(x) = x², então g'(x) = 2x"),
                new About.Block(About.Kind.BULLET, "h'(x) = cos(x²) · 2x"));
        return new CardData("open", "Regra da cadeia", Color.web("#9da0a8"), 0, 0.6, List.of(),
                List.of(new CardData.Detail("Regra da cadeia", "05:40", "Vídeos", "video", null, "https://youtu.be/x"),
                        new CardData.Detail("Derivadas", "link entre as notas", "Relacionados", "link", null, "card:d")),
                false, false, false, false, new Look.Note(Color.web("#F2D16B"), Look.Tape.CENTER, -2), null,
                new About("Nota", null, "Cálculo II", null, List.of(), List.of(), body));
    }

    /** A Módulo with more than its column holds and an inner graph wider than its plate, the work at the ninth card. */
    private static CardData module() {
        List<Look.Dot> dots = new ArrayList<>();
        List<Look.Link> links = new ArrayList<>();
        List<Look.Section> sections = new ArrayList<>();
        sections.add(new Look.Section(null, null, List.of(
                new Look.Item("module", -1, "Período", "16/01 – 25/01/2027", false, "calendar"))));
        for (int i = 0; i < 14; i++) {
            Color color = i < 8 ? Color.web("#3a8f5c") : i == 8 ? BLUE : Color.web("#e5484d");
            dots.add(new Look.Dot(color, i, "Tópico " + (i + 1), i == 8));
            if (i > 0) {
                links.add(new Look.Link(i - 1, i));
            }
            sections.add(new Look.Section("Tópico " + (i + 1), color, List.of(
                    new Look.Item("t" + i, 0, "Ler a seção no livro-texto", null, i < 8, null),
                    new Look.Item("t" + i, 1, "Assistir à aula", null, i < 8, null))));
        }
        return new CardData("module", "Cálculo com Funções de Várias Variáveis", Color.web("#e5484d"), 0, 0.6,
                List.of(), List.of(), true, false, false, false,
                new Look.Container(dots, 8, 14, links, "Período · 16/01", sections), null, null);
    }

    private static CardData plain(String id, String title) {
        return new CardData(id, title, BLUE, 0, 0.6, List.of(), List.of(), false, false, false, false);
    }

    private static BufferedImage toBuffered(WritableImage image) {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        return output;
    }
}
