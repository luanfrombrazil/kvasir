package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.bibliography.Reference;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.note.NoteDocument;
import io.github.luanfrombrazil.kvasir.property.BibliographyProperty;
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
import java.util.ArrayList;
import java.util.List;

/**
 * A book searched by ISBN joins a card, its citation gets into the .bib, and a path of the graph becomes
 * one PDF. Only runs with: mvn test -Dcapture=true -Dtest=ComposeMouseTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ComposeMouseTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private MainView view;
    private final List<Card> cards = new ArrayList<>();

    @Test
    void aBookIsFoundAndThePathBecomesADocument() throws Exception {
        HomeController.useBookSource(query -> List.of(new Reference("isbn-9788522112586", "Cálculo, vol. 1", "James Stewart",
                "Cengage", "2013", "9788522112586", null, false, false)));
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            for (String title : List.of("Limites", "Derivadas", "Integrais", "Séries", "Geometria")) {
                Card card = setup.createCard(title, null);
                cards.add(card);
                String note = "\\begin{document}\n\\maketitle\n\n\\section{Ideia de " + title + "}\nTexto sobre " + title
                        + (title.equals("Derivadas") ? ", como em \\cite{stewart2013}" : "") + ".\n\\end{document}";
                Files.writeString(vault.notePath(card), NoteDocument.compose(track.preamble(), title, note));
            }
            for (int i = 1; i < 4; i++) {
                setup.connect(cards.get(i - 1).id(), cards.get(i).id());
            }
            Hands.play(() -> view = new MainView(vault), 1440, 900, CSS, hands -> script(hands, vault, track));
            String bib = Files.readString(vault.bibFile(track));
            if (!bib.contains("@book{stewart2013,")) {
                throw new AssertionError(bib);
            }
        }
    }

    private void script(Hands hands, Vault vault, Track track) {
        Card derivatives = cards.get(1);
        hands.then(() -> view.showView("graph"));
        hands.pause(40);
        hands.then(() -> view.openCard(derivatives.id()));
        hands.pause(20);
        hands.then(() -> view.lookupAll(".add-field").stream().filter(n -> "Adicionar da Biblioteca"
                .equals(((javafx.scene.control.TextField) n).getPromptText())).findFirst().orElseThrow().requestFocus());
        hands.type("978-85-221-1258-6");
        hands.then(() -> {
            var field = (javafx.scene.control.TextField) hands.scene().getFocusOwner();
            field.fireEvent(new javafx.event.ActionEvent());
        });
        hands.pause(90);
        hands.capture("fase9-biblioteca.png");
        hands.click(() -> hands.find("Adicionar"));
        hands.check(() -> derivatives.property(BibliographyProperty.class).map(b -> b.has("isbn-9788522112586")).orElse(false),
                () -> "the book is not in the card");
        hands.check(() -> hands.shows("usado em 1 card"), () -> "the book is not in the list");
        hands.capture("fase9-biblioteca-adicionado.png");
        hands.click(() -> hands.find("Fechar"));
        hands.pause(10);
        hands.then(() -> view.home.composeDocument());
        hands.pause(60);
        // The first card and the last one bring the two in between.
        hands.clickAt(() -> card(0), 1, MouseButton.PRIMARY);
        hands.clickAt(() -> card(3), 1, MouseButton.PRIMARY);
        hands.check(() -> view.graphView().picked().size() == 4 || view.graphView().picked().size() == 3,
                () -> "picked " + view.graphView().picked());
        hands.capture("fase9-compor.png");
        hands.check(() -> view.graphView().picked().equals(cards.subList(0, 4).stream().map(Card::id).toList()),
                () -> "picked " + view.graphView().picked());
        // The first note goes to the third place; the last one leaves.
        hands.drag(() -> row(hands, 0), () -> row(hands, 2));
        hands.check(() -> view.graphView().picked().get(2).equals(cards.get(0).id()), () -> "the order is the same");
        hands.click(() -> hands.find("Tirar Séries"));
        hands.check(() -> view.graphView().picked().size() == 3, () -> "the note did not leave");
        hands.click(() -> hands.find("Gerar PDF"));
        hands.pause(900);
        hands.check(() -> hands.shows(".pdf-sheet"), () -> "no document");
        hands.capture("fase9-documento.png");
        hands.clickAt(() -> {
            Node sheet = hands.find(".pdf-sheet");
            return sheet.localToScreen(sheet.getLayoutBounds().getWidth() * 0.3, sheet.getLayoutBounds().getHeight() * 0.39);
        }, 2, MouseButton.PRIMARY);
        hands.pause(60);
        hands.check(() -> hands.shows(".tex-code"), () -> "the note did not open");
        hands.check(() -> ((CodeArea) hands.find(".tex-code")).getCurrentParagraph() > 0, () -> "the cursor stayed at the start");
        hands.capture("fase9-nota.png");
    }

    private Point2D card(int index) {
        Point2D at = view.graphView().cardOnScreen(cards.get(index).id());
        return view.graphView().localToScreen(at);
    }

    private static Point2D row(Hands hands, int index) {
        return Hands.middle(hands.all(".compose-row").stream()
                .sorted(java.util.Comparator.comparingDouble(n -> n.localToScene(0, 0).getY())).toList().get(index));
    }
}
