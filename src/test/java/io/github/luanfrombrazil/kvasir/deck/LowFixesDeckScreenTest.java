package io.github.luanfrombrazil.kvasir.deck;

import io.github.luanfrombrazil.kvasir.flashcard.Answer;
import io.github.luanfrombrazil.kvasir.flashcard.FlashcardType;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * On screen, the fixes of the flashcards: the answer of a Lacuna shows the Verso after the text, and
 * a region picked on the picture of an Oclusão goes away with Delete. Only runs with:
 * mvn test -Dcapture=true -Dtest=LowFixesDeckScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class LowFixesDeckScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";
    private static final Map<Answer, String> WAITS = new EnumMap<>(Map.of(Answer.AGAIN, "< 1 min",
            Answer.HARD, "6 min", Answer.GOOD, "10 min", Answer.EASY, "4 d"));

    @Test
    void theAnswerOfALacunaShowsTheVerso() throws Exception {
        StudyView[] view = new StudyView[1];
        Hands.play(() -> {
            view[0] = new StudyView();
            view[0].setActions(new StudyView.Actions() {
                @Override
                public void answer(Answer answer) {
                }

                @Override
                public void bury() {
                }

                @Override
                public void edit() {
                }

                @Override
                public void end() {
                }
            });
            Flashcard cloze = new Flashcard();
            cloze.setType(FlashcardType.CLOZE);
            cloze.setFront("A derivada de {x²} é 2x.");
            cloze.setBack("Pela regra da potência.");
            view[0].show(StudyPrompts.prompt("Cálculo", cloze, cloze.keys().getFirst(), "1 de 1 hoje", WAITS, p -> null));
            return view[0];
        }, 900, 640, CSS, hands -> {
            hands.pause(20);
            hands.capture("lacuna-1-pergunta.png");
            hands.then(() -> view[0].reveal());
            hands.pause(20);
            hands.check(() -> view[0].lookupAll("*").stream().anyMatch(n -> n instanceof javafx.scene.text.Text t
                            && t.getText() != null && t.getText().contains("regra da potência")),
                    () -> "the Verso is not in the answer");
            hands.capture("lacuna-2-resposta-com-verso.png");
        });
    }

    @Test
    void aRegionPickedOnTheOcclusionGoesWithDelete() throws Exception {
        FlashcardEditor[] editor = new FlashcardEditor[1];
        Flashcard flashcard = new Flashcard();
        Hands.play(() -> {
            editor[0] = new FlashcardEditor(pictures(), null);
            flashcard.setType(FlashcardType.OCCLUSION);
            flashcard.setImage("mapa.png");
            flashcard.regions().add(new Flashcard.Region(0.1, 0.1, 0.3, 0.3, Flashcard.Cover.OUTLINE));
            flashcard.regions().add(new Flashcard.Region(0.5, 0.5, 0.3, 0.3, Flashcard.Cover.HATCH));
            editor[0].edit(flashcard);
            StackPane root = new StackPane(editor[0]);
            root.setStyle("-fx-padding: 20;");
            return root;
        }, 560, 680, CSS, hands -> {
            hands.pause(20);
            hands.capture("oclusao-1-duas-areas.png");
            hands.click(() -> List.copyOf(editor[0].lookupAll(".flashcard-region")).get(1));
            hands.capture("oclusao-2-area-escolhida.png");
            hands.key(KeyCode.DELETE);
            hands.check(() -> flashcard.regions().size() == 1 && flashcard.regions().getFirst().cover() == Flashcard.Cover.OUTLINE,
                    () -> "the regions after Delete: " + flashcard.regions());
            hands.capture("oclusao-3-apagada.png");
        });
    }

    private static FlashcardEditor.Pictures pictures() {
        return new FlashcardEditor.Pictures() {
            @Override
            public String store(Image image) {
                return "colada.png";
            }

            @Override
            public String choose() {
                return "escolhida.png";
            }

            @Override
            public Image load(String path) {
                WritableImage image = new WritableImage(300, 180);
                for (int y = 0; y < 180; y++) {
                    for (int x = 0; x < 300; x++) {
                        image.getPixelWriter().setColor(x, y, Color.hsb(x * 1.2, 0.35, 0.45));
                    }
                }
                return image;
            }
        };
    }
}
