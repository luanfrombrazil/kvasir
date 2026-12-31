package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.calendar.CalendarView;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.property.DateProperty;
import io.github.luanfrombrazil.kvasir.reader.ReaderSettings;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.ui.Hands;
import io.github.luanfrombrazil.kvasir.ui.Themes;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.Map;

/**
 * On screen, the fixes of the calendar and of the reader: the edge of a date over two days, and
 * two books open changing different options of the Aa panel. Only runs with:
 * mvn test -Dcapture=true -Dtest=MediumFixesScreenTest -DargLine=-Dglass.platform=Headless
 */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class MediumFixesScreenTest {

    private static final String CSS = "/io/github/luanfrombrazil/kvasir/app/kvasir.css";

    @TempDir
    Path root;

    @Test
    void theEdgeOfTheSecondDayEndsTheDateThatDay() throws Exception {
        LocalDate today = CalendarSettings.today();
        try (Vault vault = Vault.open(root)) {
            Track track = vault.createTrack("Cálculo");
            LevelEditor setup = new LevelEditor(vault, track);
            Card card = setup.createCard("Viagem", null);
            // From yesterday at 22:00 to today at 9:00.
            setup.addDate(card, DateProperty.at("Viagem", today.minusDays(1), LocalTime.of(22, 0))
                    .withEnd(1, LocalTime.of(9, 0)));
            MainView[] view = new MainView[1];
            Hands.play(() -> {
                view[0] = new MainView(vault);
                view[0].openTrack(track);
                view[0].showCalendar();
                view[0].calendarView().setMode(CalendarView.Mode.WEEK);
                return view[0];
            }, 1280, 800, CSS, hands -> {
                hands.pause(30);
                hands.capture("data-de-dois-dias-antes.png");
                hands.pause(60);
                // Today's block ends at 9:00, above the edge of yesterday's, which ends at midnight. The
                // headless mouse sends a drag to the node under it, not to the one pressed: the events
                // go to the edge itself, as the mouse of a desktop sends them.
                hands.then(() -> {
                    Node edge = todaysEdge(hands);
                    Point2D at = edge.localToScene(edge.getLayoutBounds().getCenterX(), edge.getLayoutBounds().getCenterY());
                    mouse(edge, MouseEvent.MOUSE_PRESSED, at);
                    mouse(edge, MouseEvent.MOUSE_DRAGGED, at.add(0, 44));
                    mouse(edge, MouseEvent.MOUSE_RELEASED, at.add(0, 44));
                });
                hands.pause(20);
                hands.capture("data-de-dois-dias-depois.png");
                hands.check(() -> date(view[0], card).end().equals(today.atTime(10, 0))
                                && date(view[0], card).start().equals(today.minusDays(1).atTime(22, 0)),
                        () -> "the date did not end today at 10:00: " + date(view[0], card));
            });
        }
    }

    private static void mouse(Node target, javafx.event.EventType<MouseEvent> type, Point2D at) {
        Event.fireEvent(target, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, false, null));
    }

    private static DateProperty date(MainView view, Card card) {
        return (DateProperty) view.locate(card.id()).orElseThrow().card().properties().stream()
                .filter(DateProperty.class::isInstance).findFirst().orElseThrow();
    }

    private static Node todaysEdge(Hands hands) {
        return hands.all(".calendar-block-edge").stream()
                .min(Comparator.comparingDouble(edge -> edge.localToScene(Point2D.ZERO).getY())).orElseThrow();
    }

    @Test
    void twoOpenBooksKeepWhatEachChose() throws Exception {
        Path library = Files.createDirectories(root.resolve("Biblioteca"));
        for (String name : new String[]{"a.pdf", "b.pdf", "c.pdf"}) {
            try (PDDocument document = new PDDocument()) {
                document.addPage(new PDPage());
                document.save(library.resolve(name).toFile());
            }
        }
        boolean warned = Themes.flashWarning();
        try (Vault vault = Vault.open(Files.createDirectories(root.resolve("acervo")))) {
            vault.saveSettings(Map.of(Vault.EXTERNAL_LIBRARY, library.toString()));
            MainView[] view = new MainView[1];
            Hands.play(() -> {
                Themes.setFlashWarning(false);
                view[0] = new MainView(vault);
                view[0].showView("shelf");
                return view[0];
            }, 1200, 800, CSS, hands -> {
                hands.pause(60);
                hands.then(() -> view[0].library.openBook("a.pdf"));
                hands.pause(30);
                hands.then(() -> view[0].library.openBook("b.pdf"));
                hands.pause(30);
                // The size in one book, the paper in the other.
                hands.then(() -> {
                    var a = view[0].library.reader("a.pdf");
                    a.use(a.settings().withSize(24));
                    var b = view[0].library.reader("b.pdf");
                    b.use(b.settings().with(ReaderSettings.Theme.SEPIA));
                });
                hands.pause(30);
                hands.check(() -> view[0].library.readerSettings.size() == 24
                                && view[0].library.readerSettings.theme() == ReaderSettings.Theme.SEPIA,
                        () -> "a change of one book undid the other's: " + view[0].library.readerSettings);
                // A third book opens with both.
                hands.then(() -> view[0].library.openBook("c.pdf"));
                hands.pause(40);
                hands.check(() -> view[0].library.reader("c.pdf").settings().size() == 24
                                && view[0].library.reader("c.pdf").settings().theme() == ReaderSettings.Theme.SEPIA,
                        () -> "the next book did not open with both choices");
                hands.capture("terceiro-livro-com-as-duas-opcoes.png");
            });
        } finally {
            Themes.setFlashWarning(warned);
        }
    }
}
