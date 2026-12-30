package io.github.luanfrombrazil.kvasir.note;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * The keys of the .tex editor, pressed on the editor itself. Only runs with:
 * mvn test -Dcapture=true -Dtest=NoteEditorKeysTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class NoteEditorKeysTest {

    private static final String LONG = "Uma linha bem longa que não cabe na largura do editor e por isso continua embaixo, "
            + "quebrada só na tela, sem nenhuma quebra de verdade no texto da nota, que segue igual. "
            // Long enough to break even when the window manager gives the window the whole screen.
            + "E segue mais um tanto, para que nem uma janela da largura de um monitor grande a mostre numa vez só, "
            + "o que deixaria o teste sem nada a ver; a quebra continua sendo só da tela, nunca do texto.";

    @TempDir
    Path root;

    @Test
    void aLongLineGoesOnBelowWithoutBreakingTheText() throws Exception {
        // The note gets \begin{document} and \end{document} around it: the long line is the second.
        run(LONG + "\nsegunda", pane -> {
            CodeArea code = pane.area();
            check(code.isWrapText(), "the editor does not wrap");
            check(code.getParagraphLinesCount(1) > 1, "the long line is not seen in pieces");
            check(code.getParagraphs().size() == 4, "the text changed");
            // Home and End: first the piece seen, then the real line.
            code.moveTo(1, LONG.length() - 3);
            press(code, KeyCode.HOME, false);
            int pieceStart = code.getCaretColumn();
            check(pieceStart > 0 && code.getCurrentParagraph() == 1, "Home did not stop at the piece: " + pieceStart);
            press(code, KeyCode.HOME, false);
            check(code.getCaretColumn() == 0, "Home again did not go to the start of the line");
            press(code, KeyCode.END, false);
            int pieceEnd = code.getCaretColumn();
            check(pieceEnd < LONG.length(), "End went past the piece: " + pieceEnd);
            press(code, KeyCode.END, false);
            check(code.getCaretColumn() == LONG.length() && code.getCurrentParagraph() == 1,
                    "End again did not go to the end of the line: " + code.getCaretColumn());
            // The arrows walk the lines that are seen.
            code.moveTo(1, 0);
            press(code, KeyCode.DOWN, false);
            check(code.getCurrentParagraph() == 1 && code.getCaretColumn() > 0, "Down left the long line at once");
            press(code, KeyCode.HOME, true);
            check(code.getSelectedText().length() > 0, "Shift Home did not select");
        });
    }

    @Test
    void theIndentFollowsTheEnvironments() throws Exception {
        run("texto", pane -> {
            CodeArea code = pane.area();
            code.replaceText("\\begin{document}\ntexto\n\\end{itemize}\n\\end{document}");
            code.moveTo(1, 5);
            press(code, KeyCode.ENTER, false);
            type(code, "\\begin{itemize}");
            press(code, KeyCode.ENTER, false);
            type(code, "\\item um");
            press(code, KeyCode.ENTER, false);
            check(code.getText(code.getCurrentParagraph()).equals("  \\item "), "the item is not nested: "
                    + code.getText(code.getCurrentParagraph()));
            press(code, KeyCode.ENTER, false);
            check(code.getText().contains("  \\item um\n\\end{itemize}\n"), "the empty item did not leave the list:\n"
                    + code.getText());
            // An \end typed deeper than its \begin goes back under it.
            code.replaceText("\\begin{document}\n\\begin{itemize}\n  \\item a\n  \n\\end{document}");
            code.moveTo(3, 2);
            type(code, "\\end{itemize}");
            waitForLater();
            check(code.getText(3).equals("\\end{itemize}"), "the \\end did not go under its \\begin: " + code.getText(3));
            // Tab and Shift Tab on the selected lines, each one step of undo.
            code.selectRange(code.getAbsolutePosition(1, 0), code.getAbsolutePosition(3, 3));
            press(code, KeyCode.TAB, false);
            check(code.getText(1).equals("  \\begin{itemize}") && code.getText(2).equals("    \\item a"),
                    "Tab did not move the lines in:\n" + code.getText());
            press(code, KeyCode.TAB, true);
            check(code.getText(1).equals("\\begin{itemize}") && code.getText(2).equals("  \\item a"),
                    "Shift Tab did not move the lines out:\n" + code.getText());
            code.undo();
            check(code.getText(1).equals("  \\begin{itemize}"), "the undo of Shift Tab is not one step");
            // Ctrl Shift F nests the whole note.
            code.replaceText("\\begin{document}\n\\begin{itemize}\n\\item a\n      \\end{itemize}\n\\end{document}");
            press(code, KeyCode.F, true, true);
            check(code.getText().equals("\\begin{document}\n\\begin{itemize}\n  \\item a\n\\end{itemize}\n\\end{document}"),
                    "Ctrl Shift F did not nest the note:\n" + code.getText());
        });
    }

    @Test
    void theListCompletesWhatIsTyped() throws Exception {
        run("texto", pane -> {
            CodeArea code = pane.area();
            TexCompleter completer = pane.completer();
            code.replaceText("\\begin{document}\n\\label{eq:um}\n\n\\end{document}");
            code.moveTo(2, 0);
            code.requestFocus();
            type(code, "$\\fra");
            waitForLater();
            check(completer.showing(), "the list did not open");
            check(completer.entries().getFirst().name().equals("\\frac"), "\\frac is not first: " + completer.entries());
            press(code, KeyCode.ENTER, false);
            check(!completer.showing(), "the list stayed open");
            type(code, "1");
            press(code, KeyCode.TAB, false);
            type(code, "2");
            check(code.getText(2).equals("$\\frac{1}{2}"), "the fields were not filled: " + code.getText(2));
            code.undo();
            code.undo();
            code.undo();
            // Escape closes; a space closes too.
            type(code, " \\sec");
            waitForLater();
            check(completer.showing(), "the list did not open again");
            press(code, KeyCode.ESCAPE, false);
            check(!completer.showing(), "Esc did not close the list");
            type(code, "t");
            waitForLater();
            check(completer.showing(), "typing did not open the list again");
            type(code, " ");
            waitForLater();
            check(!completer.showing(), "a space did not close the list");
            // An environment, complete, and a label of the note.
            code.replaceText(code.getAbsolutePosition(2, 0), code.getAbsolutePosition(2, code.getParagraph(2).length()), "");
            code.moveTo(2, 0);
            type(code, "\\begin{enu");
            waitForLater();
            press(code, KeyCode.TAB, false);
            check(code.getText().contains("\\begin{enumerate}\n  \\item \n\\end{enumerate}")
                    && code.getText(code.getCurrentParagraph()).equals("  \\item "), "the environment is not whole:\n"
                    + code.getText());
            type(code, "ver \\ref{");
            waitForLater();
            check(completer.showing() && completer.entries().getFirst().name().equals("eq:um"), "no label to pick");
            press(code, KeyCode.ENTER, false);
            check(code.getText(code.getCurrentParagraph()).equals("  \\item ver \\ref{eq:um}"), "the label was not written: "
                    + code.getText(code.getCurrentParagraph()));
        });
    }

    @Test
    void theDropBarStandsAtTheCharacterUnderTheMouse() throws Exception {
        StringBuilder text = new StringBuilder(LONG + "\n");
        for (int i = 1; i <= 240; i++) {
            text.append("linha ").append(i).append('\n');
        }
        run(text.toString(), pane -> {
            CodeArea code = pane.area();
            javafx.scene.layout.Region bar = pane.dropBar();
            check(!bar.isVisible(), "the bar shows before any drag");
            // On the second piece of the long line, seen broken by the wrap.
            int index = code.getAbsolutePosition(1, LONG.length() - 10);
            javafx.geometry.Bounds character = code.getCharacterBoundsOnScreen(index, index + 1).orElseThrow();
            javafx.geometry.Point2D mouse = code.screenToLocal(character.getMinX() + 1, character.getCenterY());
            pane.dragOverAt(mouse.getX(), mouse.getY());
            check(bar.isVisible(), "the bar does not show");
            checkBar(pane, character, "on the wrapped line");
            check(bar.getWidth() == 2, "the bar is not 2 px wide: " + bar.getWidth());
            try {
                javafx.scene.image.WritableImage image = pane.getScene().snapshot(null);
                java.awt.image.BufferedImage output = new java.awt.image.BufferedImage((int) image.getWidth(),
                        (int) image.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < output.getHeight(); y++) {
                    for (int x = 0; x < output.getWidth(); x++) {
                        output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                    }
                }
                javax.imageio.ImageIO.write(output, "png", Files.createDirectories(Path.of("target", "captures"))
                        .resolve("drop-indicador.png").toFile());
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            // Scrolled down, the bar follows the line seen under the mouse.
            code.scrollYBy(400);
            code.layout();
            javafx.geometry.Point2D middle = new javafx.geometry.Point2D(60, code.getHeight() / 2);
            int under = code.hit(middle.getX(), middle.getY()).getInsertionIndex();
            pane.dragOverAt(middle.getX(), middle.getY());
            javafx.geometry.Bounds scrolled = code.getCharacterBoundsOnScreen(Math.max(0, under - 1), under).orElseThrow();
            javafx.geometry.Bounds barOnScreen = bar.localToScreen(bar.getBoundsInLocal());
            check(Math.abs(barOnScreen.getCenterY() - scrolled.getCenterY()) < scrolled.getHeight(),
                    "the bar is not on the line under the mouse after scrolling");
            // Near the bottom edge, the text scrolls by itself.
            double before = code.getEstimatedScrollY();
            pane.dragOverAt(60, code.getHeight() - 5);
            check(code.getEstimatedScrollY() > before, "the bottom edge did not scroll");
            double down = code.getEstimatedScrollY();
            pane.dragOverAt(60, 5);
            check(code.getEstimatedScrollY() < down, "the top edge did not scroll");
            // Leaving the text, the bar goes.
            javafx.event.Event.fireEvent(code, new javafx.scene.input.DragEvent(javafx.scene.input.DragEvent.DRAG_EXITED,
                    null, 0, 0, 0, 0, null, null, null, null));
            check(!bar.isVisible(), "the bar stayed after the drag left");
        });
    }

    private static void checkBar(NoteEditorPane pane, javafx.geometry.Bounds character, String where) {
        javafx.scene.layout.Region bar = pane.dropBar();
        javafx.geometry.Bounds onScreen = bar.localToScreen(bar.getBoundsInLocal());
        check(Math.abs(onScreen.getMinX() - character.getMinX()) <= 1.5,
                "the bar is not at the character " + where + ": " + onScreen.getMinX() + " vs " + character.getMinX());
        check(Math.abs(onScreen.getCenterY() - character.getCenterY()) <= character.getHeight() / 2,
                "the bar is not on the line " + where);
    }

    @Test
    void droppedPicturesBecomeFigures() throws Exception {
        Path outside = Files.createDirectories(root.resolve("fora"));
        Path picture = outside.resolve("Gráfico 1.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(20, 10, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "png", picture.toFile());
        Files.createDirectories(root.resolve("Nota"));
        Files.writeString(root.resolve("Nota").resolve("grafico-1.png"), "já existe", java.nio.charset.StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE);
        run("um texto\nfim", pane -> {
            CodeArea code = pane.area();
            String before = code.getText();
            pane.dropPictures(List.of(picture), code.getAbsolutePosition(1, 3));
            check(code.getText(1).equals("um texto") && code.getText(2).equals("\\begin{figure}[h]"),
                    "the figure is not under the line:\n" + code.getText());
            check(code.getText().contains("{grafico-1-2.png}"), "the name taken did not get a number:\n" + code.getText());
            check(Files.exists(root.resolve("Nota").resolve("grafico-1-2.png")), "the picture was not copied");
            check(code.getText(code.getCurrentParagraph()).substring(0, code.getCaretColumn()).equals("  \\caption{"),
                    "the cursor is not in the caption");
            type(code, "Curva");
            press(code, KeyCode.TAB, false);
            check(code.getText(code.getCurrentParagraph()).substring(0, code.getCaretColumn())
                    .equals("  \\label{fig:grafico-1-2"), "Tab did not go to the label");
            code.undo();
            code.undo();
            check(code.getText().equals(before), "the drop is not one step of undo:\n" + code.getText());
        });
    }

    @Test
    void whatIsWrittenInACellTakesThePlaceOfThePlaceholder() throws Exception {
        run("texto", pane -> {
            CodeArea code = pane.area();
            code.replaceText("\\begin{document}\n\n\\end{document}");
            code.moveTo(1, 0);
            pane.insertTable(2, 3);
            // Typed with the caret after the dot, as a click or the arrows leave it.
            press(code, KeyCode.RIGHT, false);
            type(code, "A");
            check(code.getText().contains("    A & · & · \\\\"), "typing kept the dot:\n" + code.getText());
            // Before the dot, as Shift Tab and End leave it.
            int second = code.getText().indexOf("& ·") + 2;
            code.moveTo(second);
            type(code, "B");
            check(code.getText().contains("    A & B & · \\\\"), "typing before the dot kept it:\n" + code.getText());
            // Pasted or completed: any replace at the caret.
            int third = code.getText().indexOf("·", second) + 1;
            code.moveTo(third);
            code.replaceText(third, third, "\\alpha");
            check(code.getText().contains("    A & B & \\alpha \\\\"), "the completion kept the dot:\n" + code.getText());
            check(code.getCaretPosition() == code.getText().indexOf("\\alpha") + "\\alpha".length(), "the caret is not after it");
            // A space keeps the placeholder; a cell with text is left as it is.
            int next = code.getText().indexOf("·");
            code.moveTo(next + 1);
            type(code, " ");
            check(code.getText().indexOf("·") == next, "a space took the dot away");
            code.moveTo(code.getText().indexOf("A") + 1);
            type(code, "x");
            check(code.getText().contains("    Ax & B"), "a written cell changed:\n" + code.getText());
            // Outside a table, a dot is only a dot.
            code.appendText("\n· fora");
            code.moveTo(code.getLength());
            type(code, "!");
            check(code.getText().endsWith("· fora!"), "the dot outside a table went");
        });
    }

    @Test
    void tabAndEnterWalkTheCellsOfATable() throws Exception {
        run("texto", pane -> {
            CodeArea code = pane.area();
            code.replaceText("\\begin{document}\n\n\\end{document}");
            code.moveTo(1, 0);
            pane.insertTable(2, 2);
            check(code.getSelectedText().equals(TexTable.PLACEHOLDER), "the first cell is not selected");
            type(code, "Nome");
            press(code, KeyCode.TAB, false);
            check(code.getSelectedText().equals(TexTable.PLACEHOLDER), "Tab did not select the next cell");
            type(code, "Idade");
            press(code, KeyCode.ENTER, false);
            type(code, "30");
            press(code, KeyCode.TAB, true);
            type(code, "Ana");
            check(code.getText().contains("    Nome & Idade \\\\\n    \\hline\n    Ana"),
                    "the cells are not filled:\n" + code.getText());
            press(code, KeyCode.TAB, false);
            press(code, KeyCode.TAB, false);
            check(code.getText().contains("    Ana  & 30    \\\\\n    \\hline\n    ·    & ·     \\\\\n    \\hline"),
                    "Tab in the last cell did not make a row:\n" + code.getText());
            int lines = code.getParagraphs().size();
            press(code, KeyCode.ENTER, true);
            check(code.getParagraphs().size() == lines + 1, "Shift Enter did not break the line");
            code.undo();
            try {
                java.lang.reflect.Method picker = NoteEditorPane.class.getDeclaredMethod("showTablePicker",
                        javafx.scene.Node.class);
                picker.setAccessible(true);
                picker.invoke(pane, code);
                for (javafx.stage.Window window : List.copyOf(javafx.stage.Window.getWindows())) {
                    if (window instanceof javafx.stage.Popup popup && popup.isShowing()
                            && !popup.getScene().getRoot().lookupAll(".table-square").isEmpty()) {
                        javafx.scene.Node square = new java.util.ArrayList<>(popup.getScene().getRoot()
                                .lookupAll(".table-square")).get(22);
                        Event.fireEvent(square, new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_ENTERED,
                                0, 0, 0, 0, javafx.scene.input.MouseButton.NONE, 0, false, false, false, false,
                                false, false, false, false, false, false, null));
                        javafx.scene.image.WritableImage image = popup.getScene().getRoot().snapshot(null, null);
                        Path captures = Files.createDirectories(Path.of("target", "captures"));
                        java.awt.image.BufferedImage out = new java.awt.image.BufferedImage((int) image.getWidth(),
                                (int) image.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                        for (int y = 0; y < out.getHeight(); y++) {
                            for (int x = 0; x < out.getWidth(); x++) {
                                out.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                            }
                        }
                        javax.imageio.ImageIO.write(out, "png", captures.resolve("table-picker.png").toFile());
                        popup.hide();
                    }
                }
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    @Test
    void theAppsOwnSaveIsNotAChangeFromOutside() throws Exception {
        run("texto", pane -> {
            CodeArea code = pane.area();
            code.appendText(" salvo");
            pane.saveNow();
            // Typed after the save, before the watcher tells of it.
            code.appendText(" e mais");
            pane.externalChange();
            check(pane.conflict() == null, "the app's own save was taken for a change from outside");
        });
    }

    @Test
    void aChangeFromOutsideAsksOnceWithoutBlockingTheAnimation() throws Exception {
        run("texto", pane -> {
            try {
                Path tex = pane.texFile();
                Files.writeString(tex, Files.readString(tex).replace("texto", "mudado por fora"));
                // As the folder watcher does: from the end of an animation, twice in a row.
                Throwable[] failed = new Throwable[1];
                Object key = new Object();
                javafx.animation.PauseTransition pause = new javafx.animation.PauseTransition(javafx.util.Duration.millis(1));
                pause.setOnFinished(e -> {
                    try {
                        pane.externalChange();
                        pane.externalChange();
                    } catch (Throwable t) {
                        failed[0] = t;
                    }
                    Platform.runLater(() -> Platform.exitNestedEventLoop(key, null));
                });
                pause.play();
                Platform.enterNestedEventLoop(key);
                check(failed[0] == null, "the change from outside failed in the animation: " + failed[0]);
                io.github.luanfrombrazil.kvasir.ui.AppDialog asked = pane.conflict();
                check(asked != null, "the change from outside was not asked about");
                waitForLater();
                check(asked.isShowing(), "the question did not show");
                pane.externalChange();
                check(pane.conflict() == asked, "a second question opened for the same note");
                check(asked.stage().getStyle() == javafx.stage.StageStyle.TRANSPARENT, "the question has the frame of the system");
                asked.answer("keep");
                check(pane.conflict() == null, "the question stayed after the answer");
                check(Files.readString(tex).contains("texto") && !Files.readString(tex).contains("mudado"),
                        "keeping my version did not write it");
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
        });
    }

    /** Lets what the editor left for later run. */
    static void waitForLater() {
        Object key = new Object();
        Platform.runLater(() -> Platform.exitNestedEventLoop(key, null));
        Platform.enterNestedEventLoop(key);
    }

    void run(String text, Consumer<NoteEditorPane> script) throws Exception {
        Path tex = root.resolve("Nota.tex");
        Files.writeString(tex, text);
        CompletableFuture<Void> done = new CompletableFuture<>();
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException alreadyStarted) {
            // started by another test
        }
        Platform.setImplicitExit(false);
        Platform.runLater(() -> {
            Stage stage = new Stage();
            try {
                NoteEditorPane pane = new NoteEditorPane(() -> tex, root.resolve("cache"),
                        () -> "\\documentclass{article}", () -> "Nota", List::of, () -> {
                });
                Scene scene = new Scene(pane, 1000, 600);
                scene.getStylesheets().add(getClass().getResource(
                        "/io/github/luanfrombrazil/kvasir/app/kvasir.css").toExternalForm());
                stage.setScene(scene);
                stage.show();
                pane.applyCss();
                pane.layout();
                javafx.animation.PauseTransition wait = new javafx.animation.PauseTransition(javafx.util.Duration.millis(300));
                wait.setOnFinished(f -> Platform.runLater(() -> {
                    try {
                        script.accept(pane);
                        done.complete(null);
                    } catch (Throwable e) {
                        done.completeExceptionally(e);
                    } finally {
                        stage.close();
                    }
                }));
                wait.play();
            } catch (Throwable e) {
                done.completeExceptionally(e);
                stage.close();
            }
        });
        done.get(60, TimeUnit.SECONDS);
    }

    static void press(CodeArea code, KeyCode key, boolean shift) {
        press(code, key, shift, false);
    }

    static void press(CodeArea code, KeyCode key, boolean shift, boolean shortcut) {
        Event.fireEvent(code, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, shift, shortcut, false, false));
        code.layout();
    }

    static void type(CodeArea code, String text) {
        for (char c : text.toCharArray()) {
            String s = String.valueOf(c);
            Event.fireEvent(code, new KeyEvent(KeyEvent.KEY_TYPED, s, "", KeyCode.UNDEFINED, false, false, false, false));
        }
        code.layout();
    }

    static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
