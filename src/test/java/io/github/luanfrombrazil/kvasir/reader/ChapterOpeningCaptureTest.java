package io.github.luanfrombrazil.kvasir.reader;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The opening of a chapter and of a part of a real book, in each page style. Only runs with:
 * mvn test -Dtest=ChapterOpeningCaptureTest -Dbook=livro.epub -Dchapter=5 -Dpart=4
 */
@EnabledIfSystemProperty(named = "book", matches = ".+")
class ChapterOpeningCaptureTest {

    @Test
    void eachStyleOpensTheChapter() throws Exception {
        Path folder = Path.of("target", "screenshots");
        Files.createDirectories(folder);
        List<EpubBook.Chapter> chapters = EpubBook.read(Path.of(System.getProperty("book")));
        StringBuilder outline = new StringBuilder();
        for (int i = 0; i < chapters.size(); i++) {
            EpubBook.Chapter chapter = chapters.get(i);
            outline.append("== ").append(i).append(" [").append(chapter.number()).append("] ").append(chapter.title()).append('\n');
            chapter.blocks().stream().filter(b -> b.role() != EpubBook.Role.BODY).forEach(b -> outline.append("   ")
                    .append(b.role()).append(" «").append(b.label()).append("» ")
                    .append(b.title(), 0, Math.min(90, b.title().length())).append('\n'));
        }
        Files.writeString(folder.resolve("outline.txt"), outline);
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.startup(() -> {
            try {
                io.github.luanfrombrazil.kvasir.ui.Fonts.load();
                EpubPages pages = new EpubPages(chapters);
                javafx.scene.layout.StackPane root = new javafx.scene.layout.StackPane(pages.node());
                Scene scene = new Scene(root, 1180, 780);
                Stage stage = new Stage();
                stage.setScene(scene);
                stage.show();
                for (String place : List.of("chapter", "part")) {
                    for (ReaderSettings.Style style : ReaderSettings.Style.values()) {
                        ReaderSettings settings = ReaderSettings.DEFAULT.with(ReaderSettings.Theme.SEPIA).with(style)
                                .with(ReaderSettings.Mode.DOUBLE);
                        String color = settings.theme().paper().toString().substring(2, 8);
                        root.setStyle("-fx-background-color: #" + color + ";");
                        pages.apply(settings);
                        pages.go(new Pages.Position(Integer.getInteger(place, 0), 0));
                        capture(scene, pages, folder.resolve("opening-" + place + "-" + style.name().toLowerCase() + ".png"));
                        if (place.equals("chapter")) {
                            pages.next();
                            capture(scene, pages, folder.resolve("opening-" + style.name().toLowerCase() + "-next.png"));
                        }
                    }
                }
                // Every page with a piece of the first table of a chapter.
                int withTable = Integer.getInteger("table", -1);
                for (ReaderSettings.Style style : withTable < 0 ? List.<ReaderSettings.Style>of() : List.of(ReaderSettings.Style.values())) {
                    pages.apply(ReaderSettings.DEFAULT.with(ReaderSettings.Theme.SEPIA).with(style).with(ReaderSettings.Mode.DOUBLE));
                    EpubBook.Chapter chapter = chapters.get(withTable);
                    EpubTable table = chapter.tables().getFirst();
                    pages.go(new Pages.Position(withTable, 0));
                    pages.setRightNow();
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                    int shown = 0;
                    for (int turn = 0; turn < 200 && shown < Integer.getInteger("tablePages", 3); turn++) {
                        if (pages.showsBlock(table.first()) || shown > 0) {
                            capture(scene, pages, folder.resolve("table-" + style.name().toLowerCase() + "-" + ++shown + ".png"));
                        }
                        pages.next();
                        scene.getRoot().layout();
                    }
                }
                stage.close();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        done.get(120, TimeUnit.SECONDS);
    }

    private static void capture(Scene scene, EpubPages pages, Path file) throws IOException {
        // The page on the right is set a moment after the left one: here, at once.
        pages.setRightNow();
        for (int i = 0; i < 3; i++) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
        WritableImage image = scene.snapshot(null);
        BufferedImage output = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < output.getHeight(); y++) {
            for (int x = 0; x < output.getWidth(); x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", file.toFile());
    }
}
