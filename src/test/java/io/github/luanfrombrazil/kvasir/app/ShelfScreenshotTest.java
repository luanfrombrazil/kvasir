package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.library.LibraryItem;
import io.github.luanfrombrazil.kvasir.library.LibraryScanner;
import io.github.luanfrombrazil.kvasir.track.Track;
import io.github.luanfrombrazil.kvasir.vault.Vault;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Only runs with: mvn test -Dcapture=true -Dtest=ShelfScreenshotTest */
@EnabledIfSystemProperty(named = "capture", matches = "true")
class ShelfScreenshotTest {

    @TempDir
    Path root;

    @Test
    void shelfShowsTheBiblioteca() throws Exception {
        Path folder = Path.of("target", "captures");
        Files.createDirectories(folder);
        Path vaultFolder = Files.createDirectories(root.resolve("acervo"));
        Path library = Files.createDirectories(root.resolve("Biblioteca"));
        Path calculus = pdf(library.resolve("Calculo/stewart-calculo-vol1.pdf"), "Cálculo, vol. 1", "James Stewart", 540, null);
        pdf(library.resolve("Calculo/strang-algebra.pdf"), "Álgebra Linear e suas Aplicações", "Gilbert Strang", 444, null);
        pdf(library.resolve("Computacao/tanenbaum-so.pdf"), "Sistemas Operacionais Modernos", "Andrew Tanenbaum", 864, null);
        epub(library.resolve("Leituras/geb.epub"), "Gödel, Escher, Bach", "Douglas Hofstadter", "Basic Books", "1979");
        epub(library.resolve("Leituras/cien-anos.epub"), "Cien años de soledad", "G. García Márquez", "Sudamericana", "1967");
        pdf(library.resolve("Slides/regra-da-cadeia.pdf"), "Regra da cadeia", "Aula 7 · Cálculo II", 18, null);
        pdf(library.resolve("Artigos/attention.pdf"), "Attention Is All You Need", "Vaswani et al.", 15,
                "The dominant sequence transduction models are based on complex recurrent networks. doi:10.48550/arXiv.1706.03762");

        var scan = LibraryScanner.scan(library, Map.of());
        if (scan.items().size() != 7) {
            throw new AssertionError("Expected 7 documents, found " + scan.items().size());
        }
        LibraryItem geb = scan.items().stream().filter(i -> i.title().startsWith("Gödel")).findFirst().orElseThrow();
        if (!"Basic Books".equals(geb.publisher()) || geb.format() != LibraryItem.Format.EPUB) {
            throw new AssertionError("The EPUB data was not read: " + geb);
        }
        LibraryItem article = scan.items().stream().filter(i -> i.kind() == LibraryItem.Kind.ARTICLE).findFirst().orElseThrow();
        if (!"10.48550/arXiv.1706.03762".equals(article.doi())) {
            throw new AssertionError("The DOI was not found: " + article.doi());
        }

        try (Vault vault = Vault.open(vaultFolder)) {
            Track track = vault.createTrack("Engenharia de Computação");
            LevelEditor setup = new LevelEditor(vault, track);
            Card card = setup.createCard("Cálculo II", null);
            var element = vault.addFile(card, calculus, false);
            card.links().add(element.id());
            vault.saveCard(track, card, null);
            // The Biblioteca pointed at a folder outside the vault, as the settings allow (D-96).
            vault.saveSettings(Map.of(Vault.EXTERNAL_LIBRARY, library.toString()));
            vault.saveData("reading", Map.of(
                    "Calculo/stewart-calculo-vol1.pdf", Map.of("page", 182, "opened", 2L,
                            "marks", List.of(Map.of("at", 0.1, "color", "yellow"), Map.of("at", 0.5, "color", "pink"))),
                    "Leituras/geb.epub", Map.of("progress", 0.62, "opened", 1L)));

            CompletableFuture<Void> done = new CompletableFuture<>();
            Platform.startup(() -> {
                try {
                    MainView view = new MainView(vault);
                    Scene scene = new Scene(view, 1440, 900);
                    scene.getStylesheets().add(MainView.class.getResource("kvasir.css").toExternalForm());
                    view.showView("shelf");
                    waitFor(() -> view.library.shelfView().shownIds().size() == 7 && !view.library.libraryBusy(), () -> {
                        view.applyCss();
                        view.layout();
                        write(scene.snapshot(null), folder.resolve("shelf-all.png"));
                        view.library.shelfView().setKind(io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind.BOOK);
                        view.applyCss();
                        view.layout();
                        write(scene.snapshot(null), folder.resolve("shelf-books.png"));
                        view.library.shelfView().setKind(null);
                        view.library.shelfView().setCarousel(true);
                        view.applyCss();
                        view.layout();
                        // Without a window there is no pulse: the scroll pane would show its old picture.
                        write(view.lookup(".shelf-content").snapshot(null, null), folder.resolve("shelf-tracks.png"));
                        view.showView("graph");
                        view.setViewHidden("graph", true);
                        if (!view.centerShows().equals("home")) {
                            throw new AssertionError("Hiding the open module did not bring the start page");
                        }
                        view.applyCss();
                        view.layout();
                        write(scene.snapshot(null), folder.resolve("home-reading.png"));

                        // The reader: the EPUB, out of theater mode as it opens, set in the LaTeX page style, one page at a time.
                        view.library.openBook("Leituras/geb.epub");
                        if (!"book".equals(view.centerShows()) || view.library.reader("Leituras/geb.epub") == null) {
                            throw new AssertionError("Continuar leitura did not open the reader");
                        }
                        var reader = view.library.reader("Leituras/geb.epub");
                        view.applyCss();
                        view.layout();
                        String first = reader.where();
                        reader.next();
                        view.applyCss();
                        view.layout();
                        if (first.equals(reader.where())) {
                            throw new AssertionError("The arrow did not turn the page: " + first);
                        }
                        write(scene.snapshot(null), folder.resolve("reader.png"));
                        // Two pages side by side, with the explorer beside the reader: both stay inside it.
                        reader.use(io.github.luanfrombrazil.kvasir.reader.ReaderSettings.DEFAULT
                                .with(io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Mode.DOUBLE));
                        // The right page comes a moment after the left one.
                        waitFor(() -> reader.lookupAll(".reader-column").size() >= 2, () -> {
                        view.applyCss();
                        view.layout();
                        view.layout();
                        view.applyCss();
                        view.layout();
                        javafx.geometry.Bounds area = reader.localToScene(reader.getBoundsInLocal());
                        for (javafx.scene.Node column : reader.lookupAll(".reader-column")) {
                            javafx.geometry.Bounds box = column.localToScene(column.getBoundsInLocal());
                            if (box.getWidth() > 0 && (box.getMinX() < area.getMinX() - 1 || box.getMaxX() > area.getMaxX() + 1)) {
                                throw new AssertionError("A page leaves the reader: " + box + " outside " + area);
                            }
                        }
                        write(scene.snapshot(null), folder.resolve("reader-double.png"));
                        // Without the explorer, and then in theater mode: the pages still fit.
                        view.explorerPane.setExplorerCollapsed(true);
                        view.applyCss();
                        view.layout();
                        view.layout();
                        assertPagesInside(reader);
                        write(scene.snapshot(null), folder.resolve("reader-double-noexplorer.png"));
                        view.explorerPane.setExplorerCollapsed(false);
                        pressTheater(reader);
                        view.applyCss();
                        view.layout();
                        view.layout();
                        assertPagesInside(reader);
                        write(scene.snapshot(null), folder.resolve("reader-double-window.png"));
                        pressTheater(reader);
                        // Each page style of the screens, on the same page.
                        for (var style : io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style.values()) {
                            reader.use(io.github.luanfrombrazil.kvasir.reader.ReaderSettings.DEFAULT
                                    .with(io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Theme.SEPIA).with(style));
                            view.applyCss();
                            view.layout();
                            write(scene.snapshot(null), folder.resolve("reader-" + style.name().toLowerCase() + ".png"));
                        }
                        // With the controls up, the top bar keeps its own band: the first line stays below it.
                        for (var mode : new io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Mode[]{
                                io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Mode.SINGLE,
                                io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Mode.DOUBLE}) {
                            reader.use(io.github.luanfrombrazil.kvasir.reader.ReaderSettings.DEFAULT
                                    .with(io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Theme.SEPIA).with(mode));
                            reader.setControlsShown(true);
                            view.applyCss();
                            view.layout();
                            view.layout();
                            assertBelowTopBar(reader);
                            write(scene.snapshot(null), folder.resolve("reader-controls-" + mode.name().toLowerCase() + ".png"));
                        }
                        reader.setControlsShown(false);
                        reader.use(io.github.luanfrombrazil.kvasir.reader.ReaderSettings.DEFAULT);
                        reader.showAa();
                        waitFor(() -> true, () -> {
                            view.applyCss();
                            view.layout();
                            write(scene.snapshot(null), folder.resolve("reader-aa.png"));
                            view.library.openBook("Calculo/stewart-calculo-vol1.pdf");
                            var pdf = view.library.reader("Calculo/stewart-calculo-vol1.pdf");
                            if (!pdf.where().startsWith("182 ")) {
                                throw new AssertionError("The PDF did not open where the reading stopped: " + pdf.where());
                            }
                            waitFor(() -> view.lookupAll(".reader ImageView").size() > 0 || true, () -> {
                                view.applyCss();
                                view.layout();
                                write(scene.snapshot(null), folder.resolve("reader-pdf.png"));
                                // A file dropped on the shelf moves into the Biblioteca and shows up.
                                try {
                                    Path outside = pdf(root.resolve("fora/novo-livro.pdf"), "Livro novo", "Autor", 3, null);
                                    view.library.dropIntoLibrary(List.of(outside), null);
                                    if (Files.exists(outside) || !Files.exists(library.resolve("novo-livro.pdf"))) {
                                        throw new AssertionError("The dropped file was not moved into the Biblioteca");
                                    }
                                } catch (Exception failure) {
                                    done.completeExceptionally(failure);
                                    return;
                                }
                                waitFor(() -> view.library.shelfView().shownIds().size() == 8 && !view.library.libraryBusy(),
                                        () -> {
                                            captureThemes(view, scene, folder, pdf);
                                            done.complete(null);
                                        }, done);
                            }, done);
                        }, done);
                        }, done);
                    }, done);
                } catch (Throwable e) {
                    done.completeExceptionally(e);
                }
            });
            done.get(60, TimeUnit.SECONDS);
        }
    }

    /** The shelf and the reader in each theme, plain and in high contrast. */
    private static void captureThemes(MainView view, Scene scene, Path folder,
                                      io.github.luanfrombrazil.kvasir.reader.ReaderView reader) throws Exception {
        var book = io.github.luanfrombrazil.kvasir.reader.ReaderSettings.DEFAULT;
        try {
            for (var theme : io.github.luanfrombrazil.kvasir.ui.Themes.Theme.values()) {
                for (boolean contrast : new boolean[]{false, true}) {
                    String name = theme.id + (contrast ? "-contrast" : "");
                    io.github.luanfrombrazil.kvasir.ui.Themes.use(theme, contrast);
                    view.showView("shelf");
                    io.github.luanfrombrazil.kvasir.ui.Themes.showPage(scene, null);
                    view.applyCss();
                    view.layout();
                    write(scene.snapshot(null), folder.resolve("theme-" + name + "-shelf.png"));
                    view.setViewHidden("graph", false);
                    view.showView("graph");
                    view.applyCss();
                    view.layout();
                    view.graphView().drawNow();
                    write(scene.snapshot(null), folder.resolve("theme-" + name + "-graph.png"));
                    view.library.openBook("Leituras/geb.epub");
                    var epub = view.library.reader("Leituras/geb.epub");
                    epub.use(book.with(io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Theme.valueOf(theme == io.github.luanfrombrazil.kvasir.ui.Themes.Theme.SEPIA ? "SEPIA" : theme.dark ? "DARK" : "LIGHT")));
                    epub.setControlsShown(true);
                    view.applyCss();
                    view.layout();
                    write(scene.snapshot(null), folder.resolve("theme-" + name + "-reader.png"));
                    if (!contrast) {
                        // Each page under this theme of the app: its paper, its ink and the window around it.
                        for (var page : io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Theme.values()) {
                            epub.use(book.with(page));
                            view.applyCss();
                            view.layout();
                            write(scene.snapshot(null), folder.resolve("theme-" + name + "-page-"
                                    + page.name().toLowerCase(java.util.Locale.ROOT) + ".png"));
                        }
                    }
                    epub.setControlsShown(false);
                }
            }
        } finally {
            io.github.luanfrombrazil.kvasir.ui.Themes.use(io.github.luanfrombrazil.kvasir.ui.Themes.Theme.DARK, false);
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    /** The Biblioteca is read in the background: waits for it on the FX thread, then goes on. */
    private static void waitFor(java.util.function.BooleanSupplier ready, Step then, CompletableFuture<Void> done) {
        javafx.animation.AnimationTimer timer = new javafx.animation.AnimationTimer() {
            private final long start = System.nanoTime();

            @Override
            public void handle(long now) {
                if (ready.getAsBoolean() || now - start > 20_000_000_000L) {
                    stop();
                    try {
                        if (!ready.getAsBoolean()) {
                            throw new AssertionError("The Biblioteca was not read in time");
                        }
                        then.run();
                    } catch (Throwable e) {
                        done.completeExceptionally(e);
                    }
                }
            }
        };
        timer.start();
    }

    static Path pdf(Path file, String title, String author, int pages, String subject) throws Exception {
        Files.createDirectories(file.getParent());
        try (PDDocument document = new PDDocument()) {
            for (int i = 0; i < pages; i++) {
                document.addPage(new PDPage());
            }
            // The books by Stewart and Strang get a printed cover; the others keep a blank first page.
            if (author.contains("Stewart") || author.contains("Strang")) {
                var page = document.getPage(0);
                try (var content = new org.apache.pdfbox.pdmodel.PDPageContentStream(document, page)) {
                    content.setNonStrokingColor(author.contains("Stewart") ? new java.awt.Color(196, 120, 30) : new java.awt.Color(40, 90, 160));
                    content.addRect(0, 0, page.getMediaBox().getWidth(), page.getMediaBox().getHeight());
                    content.fill();
                    content.setNonStrokingColor(java.awt.Color.WHITE);
                    content.addRect(60, 500, 300, 120);
                    content.fill();
                }
            }
            PDDocumentInformation info = document.getDocumentInformation();
            info.setTitle(title);
            info.setAuthor(author);
            if (subject != null) {
                info.setSubject(subject);
            }
            document.save(file.toFile());
        }
        return file;
    }

    static Path epub(Path file, String title, String author, String publisher, String year) throws Exception {
        Files.createDirectories(file.getParent());
        try (OutputStream out = Files.newOutputStream(file); ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "mimetype", "application/epub+zip");
            // A cover picture: a dark field with a band, so it is clearly not a drawn cover.
            BufferedImage cover = new BufferedImage(300, 450, BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = cover.createGraphics();
            g.setColor(new java.awt.Color(20, 24, 30));
            g.fillRect(0, 0, 300, 450);
            g.setColor(new java.awt.Color(220, 200, 120));
            g.fillRect(0, 180, 300, 60);
            g.dispose();
            java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
            ImageIO.write(cover, "png", png);
            zip.putNextEntry(new ZipEntry("OEBPS/images/cover.png"));
            zip.write(png.toByteArray());
            zip.closeEntry();
            put(zip, "META-INF/container.xml", """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                    </container>""");
            put(zip, "OEBPS/content.opf", """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>%s</dc:title><dc:creator>%s</dc:creator>
                        <dc:publisher>%s</dc:publisher><dc:date>%s-01-01</dc:date><dc:language>pt-BR</dc:language>
                      </metadata>
                      <manifest><item id="c1" href="c1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="cover" href="images/cover.png" media-type="image/png" properties="cover-image"/></manifest>
                      <spine><itemref idref="c1"/></spine>
                    </package>""".formatted(title, author, publisher, year));
            StringBuilder body = new StringBuilder("<h1>Introdução</h1>");
            for (int i = 1; i <= 14; i++) {
                body.append("<p>Parágrafo ").append(i).append(". Suponha que você precise derivar a função composta; as fórmulas ")
                        .append("de derivação que você aprendeu nas seções anteriores não permitem calcular a derivada ")
                        .append("diretamente, mas a regra da cadeia resolve: deriva-se a função de fora, avaliada na de ")
                        .append("dentro, e multiplica-se pela derivada da função de dentro.</p>");
                if (i == 7) {
                    body.append("<h2>A regra da cadeia</h2>");
                }
            }
            put(zip, "OEBPS/c1.xhtml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                    + "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>1</title></head><body>"
                    + body + "</body></html>");
        }
        return file;
    }

    private static void put(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void write(WritableImage image, Path file) throws java.io.IOException {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                output.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(output, "png", file.toFile());
    }

    private static void assertPagesInside(javafx.scene.Node reader) {
        javafx.geometry.Bounds area = reader.localToScene(reader.getBoundsInLocal());
        for (javafx.scene.Node column : reader.lookupAll(".reader-column")) {
            javafx.geometry.Bounds box = column.localToScene(column.getBoundsInLocal());
            if (box.getWidth() > 0 && (box.getMinX() < area.getMinX() - 1 || box.getMaxX() > area.getMaxX() + 1)) {
                throw new AssertionError("A page leaves the reader: " + box + " outside " + area);
            }
        }
    }

    private static void assertBelowTopBar(javafx.scene.Node reader) {
        javafx.scene.Node bar = reader.lookup(".reader-top");
        double barBottom = bar.localToScene(bar.getBoundsInLocal()).getMaxY();
        for (javafx.scene.Node column : reader.lookupAll(".reader-column")) {
            javafx.scene.Node page = column.getParent();
            javafx.scene.Node foot = reader.lookup(".reader-bottom");
            double footTop = foot.localToScene(foot.getBoundsInLocal()).getMinY();
            javafx.geometry.Bounds box = page.localToScene(page.getBoundsInLocal());
            if (column.isVisible() && box.getMaxY() > footTop + 0.5) {
                throw new AssertionError("The bottom bar covers the page: page ends at " + box.getMaxY() + ", bar at " + footTop);
            }
            // Nor do the arrows on the sides touch the text.
            for (javafx.scene.Node arrow : reader.lookupAll(".reader-arrow")) {
                javafx.geometry.Bounds a = arrow.localToScene(arrow.getBoundsInLocal());
                if (column.isVisible() && a.getMaxX() > box.getMinX() + 0.5 && a.getMinX() < box.getMaxX() - 0.5) {
                    throw new AssertionError("An arrow is over the text: " + a + " and " + box);
                }
            }
            double top = box.getMinY();
            if (column.isVisible() && top < barBottom - 0.5) {
                throw new AssertionError("The top bar covers the page: page at " + top + ", bar ends at " + barBottom);
            }
        }
    }

    private static void pressTheater(javafx.scene.Node reader) {
        for (javafx.scene.Node button : reader.lookupAll(".reader-icon")) {
            if ("Modo teatro".equals(button.getAccessibleText())) {
                ((javafx.scene.control.Button) button).fire();
            }
        }
    }
}
