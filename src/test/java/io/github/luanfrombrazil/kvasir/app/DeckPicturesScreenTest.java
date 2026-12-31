package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.DeckExport;
import io.github.luanfrombrazil.kvasir.deck.DeckStore;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * On screen: a deck with a picture exported from one vault and imported in a track of another
 * name shows the picture in the review, and still shows it after the deck moves to another
 * track. Only runs with:
 * mvn test -Dcapture=true -Dtest=DeckPicturesScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class DeckPicturesScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path temp;

    private MainView view;

    @Test
    void theImportedDeckShowsItsPictureInAnyTrack() throws Exception {
        Path file = temp.resolve("Derivadas" + DeckExport.EXTENSION);
        try (Vault mine = Vault.open(temp.resolve("mine"))) {
            mine.createTrack("Cálculo");
            DeckStore store = new DeckStore(mine.root());
            Deck deck = new Deck(mine.tracks().getFirst().id(), "Derivadas");
            Path picture = store.pictures().newFile(deck, "parabola.png");
            ImageIO.write(parabola(), "png", picture.toFile());
            Flashcard flashcard = new Flashcard();
            flashcard.setFront("Que curva é esta?");
            flashcard.setBack("y = x²");
            flashcard.frontImages().add(picture.getFileName().toString());
            deck.flashcards().add(flashcard);
            store.save(deck);
            DeckExport.write(deck, file, store.pictures());
        }
        try (Vault theirs = Vault.open(temp.resolve("theirs"))) {
            Track analysis = theirs.createTrack("Análise");
            Track physics = theirs.createTrack("Física");
            Hands.play(() -> view = new MainView(theirs), 1440, 900, CSS, hands -> {
                hands.then(() -> {
                    DeckController decks = view.deckController();
                    decks.importDeck(file, analysis);
                    decks.startStudy(List.of(decks.all().getFirst().id()));
                });
                hands.pause(40);
                hands.capture("baralho-importado-com-imagem.png");
                hands.check(() -> !Files.exists(theirs.root().resolve("Cálculo")),
                        () -> "the import made the other vault's track folder");
                hands.then(() -> {
                    DeckController decks = view.deckController();
                    decks.moveDeck(decks.all().getFirst().id(), physics.id());
                    decks.startStudy(List.of(decks.all().getFirst().id()));
                });
                hands.pause(40);
                hands.capture("baralho-movido-com-imagem.png");
                hands.check(() -> disk(() -> Files.list(theirs.root().resolve(physics.folder())
                                .resolve(Vault.PROPERTIES).resolve("flashcards")).count() == 1),
                        () -> "the picture did not go with the deck");
            });
        }
    }

    private static BufferedImage parabola() {
        BufferedImage image = new BufferedImage(320, 200, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xf5f5f0));
        g.fillRect(0, 0, 320, 200);
        g.setColor(new Color(0x9ca3af));
        g.drawLine(20, 180, 300, 180);
        g.drawLine(160, 10, 160, 190);
        g.setColor(new Color(0x3574f0));
        g.setStroke(new BasicStroke(3));
        int lastX = 20;
        int lastY = 0;
        for (int x = 20; x <= 300; x += 4) {
            double u = (x - 160) / 140.0;
            int y = (int) (180 - 160 * u * u);
            if (x > 20) {
                g.drawLine(lastX, lastY, x, y);
            }
            lastX = x;
            lastY = y;
        }
        g.dispose();
        return image;
    }

    private interface DiskCheck {
        boolean run() throws IOException;
    }

    private static boolean disk(DiskCheck check) {
        try {
            return check.run();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
