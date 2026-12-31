package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.note.TectonicCompiler;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.geometry.Point2D;
import javafx.scene.Node;

import javafx.scene.input.MouseButton;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * From the paper to the line of the note and back. Only runs with:
 * mvn test -Dcapture=true -Dtest=SyncTexMouseTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class SyncTexMouseTest {

    private static final String NOTE = """
            \\begin{document}
            \\maketitle

            \\section{Ideia}
            Numa função de várias variáveis, derivamos em relação a
            uma delas e tratamos as outras como constantes.

            \\begin{equation}
              f(x,y) = x^2 y + 3y
            \\end{equation}

            \\section{Derivação implícita}
            Se $F(x,y) = 0$ define $y$ em função de $x$, então
            \\[ \\frac{dy}{dx} = -\\frac{F_x}{F_y} \\]
            Ver também a regra da cadeia.
            \\end{document}""";

    @TempDir
    Path root;

    private MainView view;

    @Test
    void aDoubleClickOnThePaperOpensTheNoteThere() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Card card = new LevelEditor(vault, track).createCard("Derivadas parciais", null);
            vault.fillIfEmpty(track, card);
            Path tex = vault.notePath(card);
            Files.writeString(tex, io.github.luanfrombrazil.kvasir.note.NoteDocument.compose(track.preamble(), card.title(), NOTE));
            TectonicCompiler.Result compiled = TectonicCompiler.find().orElseThrow().compile(tex, vault.cacheFolder(card));
            if (!compiled.succeeded()) {
                throw new AssertionError(compiled.log());
            }
            Hands.play(() -> view = new MainView(vault), 1440, 900, "/io/github/luanfrombrazil/kvasir/app/kvasir.css",
                    hands -> script(hands, card));
        }
    }

    private void script(Hands hands, Card card) {
        hands.then(() -> view.showView("graph"));
        hands.pause(40);
        // The paper peeking beside the graph.
        hands.then(() -> view.cardSelected(card.id()));
        hands.pause(60);
        hands.click(() -> hands.find("<"));
        hands.pause(40);
        hands.capture("fase10-papel.png");
        hands.clickAt(() -> onSheet(hands, 0.5, 0.21), 2, MouseButton.PRIMARY);
        hands.pause(60);
        hands.check(() -> hands.shows(".tex-code"), () -> "the note did not open");
        hands.pause(60);
        // The title's area is line 2; what matters is that a line was chosen.
        hands.check(() -> code(hands).isLineHighlighterOn(), () -> "no line is marked");
        // In the note: a double click on the paper moves the cursor.
        hands.then(() -> code(hands).moveTo(0));
        hands.clickAt(() -> onSheet(hands, 0.5, 0.2), 2, MouseButton.PRIMARY);
        hands.pause(10);
        hands.check(() -> code(hands).getCurrentParagraph() > 0, () -> "the cursor stayed at the start");
        // Ctrl and a click on the last line marks it on the paper.
        hands.then(() -> {
            code(hands).moveTo(14, 4);
            code(hands).showParagraphAtCenter(14);
        });
        hands.pause(10);
        hands.holdControl(true);
        hands.clickAt(() -> {
            var box = code(hands).getCaretBounds().orElseThrow();
            return new Point2D(box.getCenterX() + 2, box.getCenterY());
        }, 1, MouseButton.PRIMARY);
        hands.holdControl(false);
        hands.pause(20);
        hands.check(() -> hands.shows(".pdf-mark"), () -> "the line is not marked on the paper");
        hands.capture("fase10-synctex.png");
        hands.then(() -> code(hands).moveTo(0));
        hands.clickAt(() -> Hands.middle(hands.find(".pdf-mark")).subtract(40, 0), 2, MouseButton.PRIMARY);
        hands.check(() -> code(hands).getCurrentParagraph() == 14, () -> "line " + (code(hands).getCurrentParagraph() + 1));
    }

    private static CodeArea code(Hands hands) {
        return (CodeArea) hands.find(".tex-code");
    }

    private static Point2D onSheet(Hands hands, double x, double y) {
        Node sheet = hands.find(".pdf-sheet");
        return sheet.localToScreen(sheet.getLayoutBounds().getWidth() * x, sheet.getLayoutBounds().getHeight() * y);
    }
}
