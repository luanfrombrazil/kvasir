package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.deck.Deck;
import io.github.luanfrombrazil.kvasir.deck.DeckStore;
import io.github.luanfrombrazil.kvasir.deck.Flashcard;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;

/**
 * On screen: reviewing two decks, one is deleted; the review goes on with the other, and the
 * deck deleted does not come back. Only runs with:
 * mvn test -Dcapture=true -Dtest=DeckDeleteScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class DeckDeleteScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    private DeckController decks;

    @Test
    void theReviewGoesOnWithTheOtherDeck() throws Exception {
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            Hands.play(() -> {
                decks = new DeckController(vault, DeckControllerTest.host(vault, () -> track));
                return decks.area();
            }, 1200, 800, CSS, hands -> {
                hands.then(() -> disk(() -> {
                    Deck first = deck("Derivadas", "Derivada de sen(x)");
                    Deck second = deck("Integrais", "Integral de cos(x)");
                    decks.startStudy(List.of(first.id(), second.id()));
                    return null;
                }));
                hands.pause(20);
                hands.capture("estudo-antes-de-excluir.png");
                hands.then(() -> {
                    String shown = decks.all().stream().filter(d -> d.name().equals("Derivadas")).findFirst()
                            .orElseThrow().id();
                    decks.deleteDecks(List.of(shown));
                });
                hands.pause(20);
                hands.capture("estudo-depois-de-excluir.png");
                hands.check(() -> disk(() -> new DeckStore(root).load().stream().map(Deck::name).toList())
                        .equals(List.of("Integrais")), () -> "the deck deleted came back");
            });
        }
    }

    private Deck deck(String name, String front) throws IOException {
        decks.createDeck(name);
        Deck deck = decks.all().stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow();
        Flashcard flashcard = new Flashcard();
        flashcard.setFront(front);
        flashcard.setBack("resposta");
        deck.flashcards().add(flashcard);
        decks.save(deck);
        return deck;
    }

    private interface DiskStep<T> {
        T run() throws IOException;
    }

    private static <T> T disk(DiskStep<T> step) {
        try {
            return step.run();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
