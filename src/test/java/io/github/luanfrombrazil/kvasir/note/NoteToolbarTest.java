package io.github.luanfrombrazil.kvasir.note;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The toolbar of the note: headings, math, figure and citation write what Overleaf would, with
 * the cursor where the next word goes. Only runs with: mvn test -Dcapture=true -Dtest=NoteToolbarTest
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class NoteToolbarTest {

    @TempDir
    Path root;

    @Test
    void theToolbarWritesLikeOverleaf() throws Exception {
        Path tex = root.resolve("Regra da cadeia.tex");
        Files.writeString(tex, "\\begin{document}\nIntrodução\n\\end{document}");
        Path picture = root.resolve("fora").resolve("Gráfico 1.png");
        Files.createDirectories(picture.getParent());
        ImageIO.write(new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "png", picture.toFile());
        Path captures = Files.createDirectories(Path.of("target", "captures"));
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.runLater(() -> {
            try {
                NoteEditorPane pane = new NoteEditorPane(() -> tex, root.resolve("cache"),
                        () -> "\\documentclass{article}", () -> "Regra da cadeia", List::of, () -> {
                });
                pane.setImagePicker(() -> picture);
                pane.setCitations(() -> List.of(new NoteEditorPane.Citation("stewart2013", "Cálculo, vol. 1",
                        "James Stewart, 2013")));
                Scene scene = new Scene(pane, 1300, 700);
                scene.getStylesheets().add(getClass().getResource(
                        "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                Stage stage = new Stage();
                stage.setScene(scene);
                stage.show();
                pane.applyCss();
                pane.layout();

                // Section on the line of the cursor, the cursor inside the braces.
                int line = pane.text().indexOf("Introdução");
                pane.select(line + 3, line + 3);
                button(pane, "Títulos").fire();
                menuItem("Section").fire();
                expect(pane, "\\section{Introdução|}");
                // Inline math, then display math, then bold, each opening in the middle.
                button(pane, "Matemática no texto").fire();
                expect(pane, "\\section{Introdução$|$}");
                pane.select(pane.text().indexOf("\n\\end{document}"), pane.text().indexOf("\n\\end{document}"));
                button(pane, "Matemática em destaque").fire();
                expect(pane, "\\[\n  |\n\\]");
                button(pane, "Negrito").fire();
                expect(pane, "\\textbf{|}");
                // The figure: the picture copied next to the note, the cursor in the caption.
                int end = pane.text().indexOf("\\end{document}");
                pane.select(end, end);
                button(pane, "Inserir figura").fire();
                expect(pane, "\\includegraphics[width=0.8\\linewidth]{grafico-1.png}\n  \\caption{|}\n  \\label{fig:grafico-1}");
                if (!Files.exists(root.resolve("Regra da cadeia").resolve("grafico-1.png"))) {
                    throw new AssertionError("The picture was not copied into the card's folder");
                }
                // The citation, from the list.
                hideMenus();
                button(pane, "Inserir citação").fire();
                write(scene.snapshot(null), captures.resolve("note-toolbar.png"));
                write(shownMenu().getScene().snapshot(null), captures.resolve("note-cite.png"));
                menuItemWith("stewart2013").fire();
                expect(pane, "\\cite{stewart2013}|");
                button(pane, "Títulos").fire();
                write(shownMenu().getScene().snapshot(null), captures.resolve("note-headings.png"));
                hideMenus();
                stage.close();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(60, TimeUnit.SECONDS);
    }

    private static void expect(NoteEditorPane pane, String around) {
        String text = pane.text();
        int caret = pane.caret();
        String marked = text.substring(0, caret) + "|" + text.substring(caret);
        if (!marked.contains(around)) {
            throw new AssertionError("Expected " + around + " in:\n" + marked);
        }
    }

    private static Button button(NoteEditorPane pane, String tip) {
        for (Node node : pane.lookupAll(".button")) {
            if (node instanceof Button b && b.getTooltip() != null && tip.equals(b.getTooltip().getText())) {
                return b;
            }
        }
        throw new AssertionError("No button " + tip);
    }

    private static MenuItem menuItem(String label) {
        return menuItemWith(label);
    }

    private static MenuItem menuItemWith(String text) {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.isShowing()) {
                for (MenuItem item : menu.getItems()) {
                    if (item.getGraphic() != null) {
                        for (Node node : item.getGraphic() instanceof javafx.scene.Parent p
                                ? p.lookupAll(".label") : List.of(item.getGraphic())) {
                            if (node instanceof javafx.scene.control.Label l && l.getText().contains(text)) {
                                return item;
                            }
                        }
                    }
                }
            }
        }
        throw new AssertionError("No menu item " + text);
    }

    private static void hideMenus() {
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window instanceof ContextMenu menu) {
                menu.hide();
            }
        }
    }

    private static ContextMenu shownMenu() {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.isShowing()) {
                return menu;
            }
        }
        throw new AssertionError("No menu shown");
    }

    private static void write(javafx.scene.image.WritableImage image, Path file) throws Exception {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", file.toFile());
    }
}
