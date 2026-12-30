package io.github.luanfrombrazil.kvasir.app;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A Estante e o leitor (D-85, D-96): a Biblioteca, as capas, a leitura e as abas do leitor. */
final class LibraryController {

    private final MainView main;

    LibraryController(MainView main) {
        this.main = main;
    }

    // The Estante (D-85): the Biblioteca is a folder outside the vault, chosen once.
    // The Biblioteca (D-96) is a fixed folder inside .kvasir/, ignored by git.
    static final String READING = "reading";
    private static final String LIBRARY_CACHE = "library-cache";
    java.nio.file.Path libraryFolder;
    List<io.github.luanfrombrazil.kvasir.library.LibraryItem> libraryItems = List.of();
    /** Where the reading stopped in each document, by its path inside the Biblioteca. */
    final Map<String, Object> reading = new HashMap<>();
    final io.github.luanfrombrazil.kvasir.shelf.ShelfView shelfView =
            new io.github.luanfrombrazil.kvasir.shelf.ShelfView(new io.github.luanfrombrazil.kvasir.shelf.ShelfView.Host() {
                @Override
                public void open(String id) {
                    openBook(id);
                }

                @Override
                public void openFolder() {
                    openLibraryFolder();
                }

                @Override
                public java.nio.file.Path file(String id) {
                    return libraryItem(id).map(io.github.luanfrombrazil.kvasir.library.LibraryItem::file).orElse(null);
                }

                @Override
                public void copy(String text) {
                    javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
                    content.putString(text);
                    javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
                }

                @Override
                public void classify(String id, io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind kind) {
                    kinds.put(id, ShelfBridge.kind(kind).name());
                    main.attempt(() -> main.vault.saveData(KINDS, kinds));
                    showShelf();
                }

                @Override
                public void filesDropped(List<java.nio.file.Path> files,
                                         io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind kind) {
                    dropIntoLibrary(files, kind);
                }

                @Override
                public void reveal(String id) {
                    libraryItem(id).ifPresent(item -> main.showInFolder(item.file()));
                }

                @Override
                public void openOutside(String id) {
                    libraryItem(id).ifPresent(item -> main.media.openOutside(item.file()));
                }
            });
    private boolean scanning;
    private boolean scanAgain;

    /**
     * Files dropped on the shelf move into the Biblioteca (D-96): into Slides or Artigos when that
     * kind is the one being looked at, so they are already sorted. A folder brings its documents.
     */
    void dropIntoLibrary(List<java.nio.file.Path> files, io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind kind) {
        if (libraryFolder == null) {
            return;
        }
        java.nio.file.Path target = kind == io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind.SLIDES
                ? libraryFolder.resolve("Slides")
                : kind == io.github.luanfrombrazil.kvasir.shelf.ShelfView.Kind.ARTICLE ? libraryFolder.resolve("Artigos") : libraryFolder;
        main.attempt(() -> {
            Files.createDirectories(target);
            for (java.nio.file.Path file : files) {
                java.nio.file.Path source = file.toAbsolutePath().normalize();
                if (source.startsWith(libraryFolder.toAbsolutePath().normalize())) {
                    continue;
                }
                String name = source.getFileName().toString();
                java.nio.file.Path destination = target.resolve(name);
                for (int i = 2; Files.exists(destination); i++) {
                    int dot = name.lastIndexOf('.');
                    destination = target.resolve(dot > 0 ? name.substring(0, dot) + "-" + i + name.substring(dot) : name + "-" + i);
                }
                Files.move(source, destination);
            }
        });
        scanLibrary();
    }
    /** The real cover of each document that has one, by its key; the others get a drawn cover. */
    Map<String, java.nio.file.Path> covers = Map.of();
    /** Livro, Slides or Artigo chosen on the shelf, by key; kept in .kvasir/library-kinds.yaml. */
    final Map<String, Object> kinds = new HashMap<>();
    static final String KINDS = "library-kinds";

    /** For tests: whether the Biblioteca or its covers are still being read. */
    boolean libraryBusy() {
        return scanning;
    }

    io.github.luanfrombrazil.kvasir.shelf.ShelfView shelfView() {
        return shelfView;
    }

    List<io.github.luanfrombrazil.kvasir.shelf.ShelfView.Book> shelfBooks() {
        if (libraryFolder == null) {
            return List.of();
        }
        return ShelfBridge.books(libraryFolder, libraryItems, covers, kinds, reading, main.vault.tracks(), main.vault.elements(), main.vault::location);
    }

    java.util.Optional<io.github.luanfrombrazil.kvasir.library.LibraryItem> libraryItem(String key) {
        var loose = looseBooks.get(key);
        if (loose != null) {
            return java.util.Optional.of(loose);
        }
        return libraryItems.stream().filter(item -> item.key(libraryFolder).equals(key)).findFirst();
    }

    /** Documents opened in the reader from outside the Biblioteca, such as a PDF placed on the graph. */
    private final Map<String, io.github.luanfrombrazil.kvasir.library.LibraryItem> looseBooks = new HashMap<>();

    /** Opens any PDF or EPUB in a tab of the reader: as the book of the Biblioteca it is, or on its own. */
    void openInReader(java.nio.file.Path file) {
        java.nio.file.Path absolute = file.toAbsolutePath().normalize();
        var format = io.github.luanfrombrazil.kvasir.library.LibraryItem.Format.of(absolute);
        if (format == null || !format.readHere()) {
            main.media.openOutside(file);
            return;
        }
        String key = libraryFolder == null ? null : libraryItems.stream()
                .filter(item -> item.file().toAbsolutePath().normalize().equals(absolute))
                .map(item -> item.key(libraryFolder)).findFirst().orElse(null);
        if (key == null) {
            key = "file:" + absolute;
            String name = absolute.getFileName().toString();
            looseBooks.putIfAbsent(key, new io.github.luanfrombrazil.kvasir.library.LibraryItem(absolute,
                    io.github.luanfrombrazil.kvasir.library.LibraryItem.Kind.BOOK, format,
                    name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name, null, null, null, 0, null, null));
        }
        openBook(key);
    }

    /** Reads the Biblioteca in the background: opening every PDF takes a while the first time. */
    void scanLibrary() {
        showShelf();
        if (libraryFolder == null) {
            return;
        }
        if (scanning) {
            // Files arrived while reading: read again once this pass ends.
            scanAgain = true;
            return;
        }
        scanning = true;
        java.nio.file.Path folder = libraryFolder;
        Thread worker = new Thread(() -> {
            try {
                var scan = io.github.luanfrombrazil.kvasir.library.LibraryScanner.scan(folder, main.vault.readData(LIBRARY_CACHE));
                main.vault.saveData(LIBRARY_CACHE, scan.cache());
                javafx.application.Platform.runLater(() -> {
                    if (folder.equals(libraryFolder)) {
                        libraryItems = scan.items();
                        showShelf();
                        if (main.workspace.getCenter() == main.homeView) {
                            main.refreshHome();
                        }
                    }
                });
                // Then the real covers, a few at a time; a document without one keeps the drawn cover.
                java.nio.file.Path cache = main.vault.cacheFolder("covers");
                Map<String, java.nio.file.Path> found = new HashMap<>();
                int count = 0;
                for (var item : scan.items()) {
                    java.nio.file.Path cover = io.github.luanfrombrazil.kvasir.library.Covers.cover(item, cache);
                    if (cover != null) {
                        found.put(item.key(folder), cover);
                    }
                    if (++count % 6 == 0 || count == scan.items().size()) {
                        Map<String, java.nio.file.Path> ready = Map.copyOf(found);
                        boolean last = count == scan.items().size();
                        javafx.application.Platform.runLater(() -> {
                            if (folder.equals(libraryFolder)) {
                                covers = ready;
                                showShelf();
                                if (main.workspace.getCenter() == main.homeView) {
                                    main.refreshHome();
                                }
                            }
                            if (last) {
                                scanning = false;
                                if (scanAgain) {
                                    scanAgain = false;
                                    scanLibrary();
                                }
                            }
                        });
                    }
                }
                if (scan.items().isEmpty()) {
                    javafx.application.Platform.runLater(() -> scanning = false);
                }
            } catch (IOException | RuntimeException e) {
                javafx.application.Platform.runLater(() -> {
                    scanning = false;
                    main.fail("Erro ao ler a Biblioteca: " + e.getMessage(), e);
                });
            }
        }, "library-scan");
        worker.setDaemon(true);
        worker.start();
    }

    private void showShelf() {
        shelfView.show(shelfBooks(), libraryFolder != null);
    }

    /** A folder outside the vault chosen in the settings for the Biblioteca, or null for the default (D-96). */
    java.nio.file.Path externalLibrary;

    /**
     * Configurações › Biblioteca: by default the folder inside .kvasir/; the user may point
     * it at a folder outside the vault, and come back to the default.
     */
    javafx.scene.Node libraryOption() {
        Label title = new Label("Biblioteca");
        title.getStyleClass().add("label-text");
        Label where = new Label();
        where.setWrapText(true);
        Runnable refresh = () -> where.setText(externalLibrary == null
                ? "Pasta do acervo" : externalLibrary.toString());
        refresh.run();
        Button choose = new Button("Usar uma pasta externa…");
        choose.setOnAction(e -> {
            javafx.stage.DirectoryChooser chooser = new javafx.stage.DirectoryChooser();
            chooser.setTitle("Pasta externa da Biblioteca");
            java.io.File folder = chooser.showDialog(choose.getScene().getWindow());
            if (folder != null) {
                changeLibrary(folder.toPath());
                refresh.run();
            }
        });
        Button reset = new Button("Voltar à pasta do acervo");
        reset.setOnAction(e -> {
            changeLibrary(null);
            refresh.run();
        });
        return new VBox(6, title, where, new HBox(8, choose, reset));
    }

    /** Points the Biblioteca at another folder; nothing is moved, the shelf only reads the new one. */
    private void changeLibrary(java.nio.file.Path external) {
        externalLibrary = external;
        main.saveSettings();
        main.attempt(() -> libraryFolder = main.vault.libraryFolder());
        libraryItems = List.of();
        readers.values().forEach(io.github.luanfrombrazil.kvasir.reader.ReaderView::close);
        readers.clear();
        main.docs.removeIf(MainView.Doc::reading);
        if (main.activeDoc != null && main.activeDoc.reading()) {
            main.activeDoc = null;
            main.showCenter(main.viewArea());
        }
        scanLibrary();
    }

    /** The Biblioteca is a fixed folder of the vault (D-96): this opens it so files can be put there. */
    private void openLibraryFolder() {
        if (libraryFolder != null) {
            main.media.openOutside(libraryFolder);
        }
    }

    /** Continuar leitura: the document opens in the reader (D-86), in a tab of its own, where it stopped. */
    void openBook(String id) {
        var item = libraryItem(id).orElse(null);
        if (item == null) {
            return;
        }
        // A DjVu opens in the program of the system: the reader does not read it.
        if (!item.format().readHere()) {
            main.media.openOutside(item.file());
            return;
        }
        String key = "book:" + id;
        showBook(id, key);
    }

    private void showBook(String id, String key) {
        MainView.Doc doc = main.docs.stream().filter(d -> d.key().equals(key)).findFirst().orElseGet(() -> {
            MainView.Doc created = new MainView.Doc(key, null, id);
            int at = main.activeDoc == null ? main.docs.size() : main.docs.indexOf(main.activeDoc) + 1;
            main.docs.add(at, created);
            return created;
        });
        main.showDoc(doc);
    }

    final Map<String, io.github.luanfrombrazil.kvasir.reader.ReaderView> readers = new HashMap<>();
    static final String READER_SETTINGS = "reader";
    static final String ARTICLE_STYLE = "reader-article-style";
    /** The articles have a page style of their own; the other choices are the same for every document. */
    io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style articleStyle =
            io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Style.LATEX;
    io.github.luanfrombrazil.kvasir.reader.ReaderSettings readerSettings =
            io.github.luanfrombrazil.kvasir.reader.ReaderSettings.DEFAULT;
    final javafx.animation.PauseTransition readingPause = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(1));

    /** For tests: the reader of an open document. */
    io.github.luanfrombrazil.kvasir.reader.ReaderView reader(String id) {
        return readers.get(id);
    }

    private boolean isArticle(String id) {
        if (kinds.get(id) instanceof String chosen) {
            return chosen.equals(io.github.luanfrombrazil.kvasir.library.LibraryItem.Kind.ARTICLE.name());
        }
        return libraryItem(id).map(i -> i.kind() == io.github.luanfrombrazil.kvasir.library.LibraryItem.Kind.ARTICLE).orElse(false);
    }

    void showReader(MainView.Doc doc) {
        var item = libraryItem(doc.book()).orElse(null);
        if (item == null) {
            main.fail("O livro não está mais na Biblioteca", null);
            letGo(doc);
            return;
        }
        var reader = readers.get(doc.book());
        if (reader == null) {
            Map<String, Object> entry = readingEntry(doc.book());
            int chapter = entry.get("chapter") instanceof Number n ? n.intValue() : 0;
            double fraction = entry.get("fraction") instanceof Number f ? f.doubleValue()
                    : entry.get("page") instanceof Number p && item.format() == io.github.luanfrombrazil.kvasir.library.LibraryItem.Format.PDF
                    ? Math.max(0, p.intValue() - 1) : 0;
            try {
                reader = io.github.luanfrombrazil.kvasir.reader.ReaderView.open(item.file(), item.title(),
                        isArticle(doc.book()) ? readerSettings.with(articleStyle) : readerSettings,
                        chapter, fraction, readerHost(doc.book()));
            } catch (IOException | RuntimeException e) {
                main.fail("Erro ao abrir o livro: " + e.getMessage(), e);
                main.media.openOutside(item.file());
                letGo(doc);
                return;
            }
            readers.put(doc.book(), reader);
            reader.setMarks(savedMarks(doc.book(), "marks"));
            reader.setBookmarks(savedMarks(doc.book(), "bookmarks"));
            reader.setView(new io.github.luanfrombrazil.kvasir.reader.Pages.View(
                    "height".equals(entry.get("fit")) ? io.github.luanfrombrazil.kvasir.reader.Pages.Fit.HEIGHT
                            : "width".equals(entry.get("fit")) ? io.github.luanfrombrazil.kvasir.reader.Pages.Fit.WIDTH : null,
                    entry.get("turns") instanceof Number turns ? turns.intValue() : 0));
        }
        main.notes.leaveNote();
        main.activeDoc = doc;
        Map<String, Object> entry = readingEntry(doc.book());
        entry.put("opened", System.currentTimeMillis());
        reading.put(doc.book(), entry);
        saveReading();
        main.showCenter(reader);
        reader.requestFocus();
    }

    /** A book that did not open: its tab goes, so the Estante does not keep trying it. */
    private void letGo(MainView.Doc doc) {
        if (main.lastReading == doc) {
            main.lastReading = null;
        }
        if (main.docs.contains(doc)) {
            main.closeDoc(doc);
        }
        if (main.activeDoc == null && main.SHELF.equals(main.openView)) {
            main.showView(main.SHELF);
        }
    }

    private io.github.luanfrombrazil.kvasir.reader.ReaderView.Host readerHost(String id) {
        return new io.github.luanfrombrazil.kvasir.reader.ReaderView.Host() {
            @Override
            public void back() {
                main.lastReading = null;
                main.showView(main.SHELF);
            }

            @Override
            public void moved(int chapter, double fraction, int page, int pages, double progress) {
                Map<String, Object> entry = readingEntry(id);
                entry.put("chapter", chapter);
                entry.put("fraction", fraction);
                entry.put("progress", progress);
                if (page > 0) {
                    entry.put("page", page);
                    entry.put("pages", pages);
                }
                boolean finished = progress >= 0.999 && !Boolean.TRUE.equals(entry.get("done"));
                if (progress >= 0.999) {
                    entry.put("done", true);
                }
                reading.put(id, entry);
                if (finished) {
                    main.bookFinished(id);
                }
                readingPause.setOnFinished(e -> saveReading());
                readingPause.playFromStart();
            }

            @Override
            public void settingsChanged(io.github.luanfrombrazil.kvasir.reader.ReaderSettings settings) {
                if (isArticle(id)) {
                    articleStyle = settings.style();
                    readerSettings = settings.with(readerSettings.style());
                } else {
                    readerSettings = settings;
                }
                main.saveSettings();
                var reader = readers.get(id);
                if (reader != null && main.workspaceCenter() == reader) {
                    // Chosen in the Aa panel by the user: never asked about, now or when shown again.
                    flashAllowed.add(reader);
                    showPage(reader, false);
                }
            }

            @Override
            public void marksChanged(List<io.github.luanfrombrazil.kvasir.reader.Pages.Mark> marks) {
                Map<String, Object> entry = readingEntry(id);
                var reader = readers.get(id);
                int chapters = reader == null ? 1 : Math.max(1, reader.chapterCount());
                List<Map<String, Object>> kept = new ArrayList<>();
                for (var mark : marks) {
                    Map<String, Object> data = new HashMap<>();
                    data.put("chapter", mark.chapter());
                    data.put("block", mark.block());
                    data.put("start", mark.start());
                    data.put("end", mark.end());
                    data.put("color", mark.color());
                    data.put("text", mark.text());
                    if (mark.note() != null) {
                        data.put("note", mark.note());
                    }
                    if (mark.id() != null) {
                        data.put("id", mark.id());
                    }
                    // Where it is in the book, from 0 to 1, for the little tab on the cover in the Estante.
                    data.put("at", Math.min(1, (mark.chapter() + 0.5) / chapters));
                    kept.add(data);
                }
                entry.put("marks", kept);
                reading.put(id, entry);
                saveReading();
            }

            @Override
            public List<io.github.luanfrombrazil.kvasir.reader.ReaderView.NoteTrack> noteTracks() {
                return LibraryController.this.noteTracks();
            }

            @Override
            public void noteInTrack(io.github.luanfrombrazil.kvasir.reader.Pages.Mark mark, String track, String module) {
                LibraryController.this.noteInTrack(id, mark, track, module);
            }

            @Override
            public void bookmarksChanged(List<io.github.luanfrombrazil.kvasir.reader.Pages.Mark> bookmarks) {
                Map<String, Object> entry = readingEntry(id);
                List<Map<String, Object>> kept = new ArrayList<>();
                for (var bookmark : bookmarks) {
                    Map<String, Object> saved = new HashMap<>(Map.of("chapter", bookmark.chapter(), "block", bookmark.block(),
                            "start", bookmark.start(), "end", bookmark.end()));
                    if (bookmark.note() != null) {
                        saved.put("note", bookmark.note());
                    }
                    kept.add(saved);
                }
                entry.put("bookmarks", kept);
                reading.put(id, entry);
                saveReading();
            }

            @Override
            public void viewChanged(io.github.luanfrombrazil.kvasir.reader.Pages.View view) {
                Map<String, Object> entry = readingEntry(id);
                if (view.fit() == null) {
                    entry.remove("fit");
                } else {
                    entry.put("fit", view.fit().name().toLowerCase(java.util.Locale.ROOT));
                }
                entry.put("turns", view.turns());
                reading.put(id, entry);
                saveReading();
            }

            @Override
            public void fullScreen() {
                toggleReaderFullScreen();
            }
        };
    }

    /** The reader the Flashbang! is asking about now, or null. */
    private io.github.luanfrombrazil.kvasir.reader.ReaderView warning;

    /** The readers whose light page the user chose to see in a dark window: not asked again. */
    private final java.util.Set<io.github.luanfrombrazil.kvasir.reader.ReaderView> flashAllowed =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** Whether the Flashbang! asks: only for a book being put on screen, light in a dark window, not let yet. */
    static boolean warns(boolean shown, boolean flashes, boolean allowed) {
        return shown && flashes && !allowed;
    }

    /**
     * Whether the reader would show a light page all at once in a dark window: the transition
     * off and the user asked to be warned in Aparência.
     */
    private boolean flashes(io.github.luanfrombrazil.kvasir.reader.ReaderView reader) {
        var scene = main.getScene();
        if (scene == null || io.github.luanfrombrazil.kvasir.ui.Themes.fading()
                || !io.github.luanfrombrazil.kvasir.ui.Themes.flashWarning()) {
            return false;
        }
        var page = io.github.luanfrombrazil.kvasir.ui.Themes.forPage(reader.pageTheme());
        return io.github.luanfrombrazil.kvasir.ui.Themes.shown(scene).isDark() && !page.isDark();
    }

    /**
     * Flashbang!: the page stays covered in the color of the window while the user chooses to
     * open it so, or with the page in a dark one (the App page when the app is dark).
     */
    private void warnFlash(io.github.luanfrombrazil.kvasir.reader.ReaderView reader) {
        if (warning != null) {
            // One Flashbang! at a time: the book shown when it is answered asks in its turn.
            return;
        }
        warning = reader;
        var scene = main.getScene();
        javafx.scene.Node cover = reader.cover(io.github.luanfrombrazil.kvasir.ui.Themes.colors(
                io.github.luanfrombrazil.kvasir.ui.Themes.shown(scene),
                io.github.luanfrombrazil.kvasir.ui.Themes.contrast()).get("-sb-app"));
        io.github.luanfrombrazil.kvasir.ui.AppDialog dialog = new io.github.luanfrombrazil.kvasir.ui.AppDialog(
                scene.getWindow(), "Flashbang!");
        dialog.text("Esse livro está com tema claro. Deseja abrir assim mesmo?");
        dialog.button("light", "Abrir", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.SECONDARY);
        dialog.button("dark", "Modo Escuro", io.github.luanfrombrazil.kvasir.ui.AppDialog.Kind.PRIMARY);
        dialog.show(answer -> {
            warning = null;
            reader.uncover(cover);
            if ("light".equals(answer)) {
                flashAllowed.add(reader);
            } else {
                // Modo Escuro, and also Esc or the x, which must never give the flash the warning avoids.
                // The page of the app when the app is dark, the dark page when it is not; for this book only.
                var dark = io.github.luanfrombrazil.kvasir.ui.Themes.theme().isDark()
                        ? io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Theme.APP
                        : io.github.luanfrombrazil.kvasir.reader.ReaderSettings.Theme.DARK;
                reader.useThemeHere(dark);
            }
            if (main.workspaceCenter() == reader) {
                showPage(reader, false);
            } else if (main.workspaceCenter() instanceof io.github.luanfrombrazil.kvasir.reader.ReaderView shownNow) {
                showPage(shownNow, true);
            }
        });
    }

    /**
     * While a book is shown the window takes the theme of its page (the app's own, Escuro, Claro or
     * Sépia), so nothing changes color under the mouse; without a reader, the app's theme comes back.
     * A book being shown (opened, its tab chosen, the Estante
     * come back to it) may first ask the Flashbang!. A change of the page in the Aa panel, or of
     * the app's theme, never asks.
     *
     * @param shown whether the reader is being put on screen now
     */
    /** The app changed its theme: the book shown, on the App page, follows it at once and never asks. */
    void followAppTheme() {
        var reader = main.workspaceCenter() instanceof io.github.luanfrombrazil.kvasir.reader.ReaderView shown ? shown : null;
        io.github.luanfrombrazil.kvasir.ui.Themes.showPageAtOnce(main.getScene(), reader == null
                ? null : io.github.luanfrombrazil.kvasir.ui.Themes.forPage(reader.pageTheme()));
    }

    void showPage(io.github.luanfrombrazil.kvasir.reader.ReaderView reader, boolean shown) {
        if (reader != null && warns(shown, flashes(reader), flashAllowed.contains(reader))) {
            warnFlash(reader);
            return;
        }
        javafx.scene.paint.Color was = io.github.luanfrombrazil.kvasir.ui.Themes.showPage(main.getScene(), reader == null
                ? null : io.github.luanfrombrazil.kvasir.ui.Themes.forPage(reader.pageTheme()));
        // The page comes in with the window, not at once in full brightness.
        if (was != null && reader != null) {
            reader.veil(was);
        }
    }
    boolean readerFullScreen;
    javafx.scene.Node fullScreenReader;
    javafx.scene.Node topBarNode;

    /**
     * The corners of the reader: the book alone on the whole screen, with no bar, explorer or tabs;
     * the same button, or Esc, brings everything back.
     */
    void toggleReaderFullScreen() {
        if (!(main.getScene() != null && main.getScene().getWindow() instanceof Stage stage)) {
            return;
        }
        if (!readerFullScreen) {
            readerFullScreen = true;
            fullScreenReader = main.workspace.getCenter();
            main.setLeft(null);
            main.setRight(null);
            main.workspace.setTop(null);
            stage.setFullScreenExitHint("");
            stage.fullScreenProperty().addListener(new javafx.beans.value.ChangeListener<>() {
                @Override
                public void changed(javafx.beans.value.ObservableValue<? extends Boolean> o, Boolean was, Boolean now) {
                    if (!now) {
                        stage.fullScreenProperty().removeListener(this);
                        leaveReaderFullScreen();
                    }
                }
            });
            stage.setFullScreen(true);
        } else {
            stage.setFullScreen(false);
            leaveReaderFullScreen();
        }
    }

    void exitReaderFullScreen() {
        if (main.getScene() != null && main.getScene().getWindow() instanceof Stage stage && stage.isFullScreen()) {
            stage.setFullScreen(false);
        }
        leaveReaderFullScreen();
    }

    private void leaveReaderFullScreen() {
        if (!readerFullScreen) {
            return;
        }
        readerFullScreen = false;
        fullScreenReader = null;
        main.workspace.setTop(topBarNode);
        main.arrangeSides();
    }

    /** Whether the book was read to the end in the reader. */
    boolean isRead(String id) {
        return Boolean.TRUE.equals(readingEntry(id).get("done"));
    }

    private Map<String, Object> readingEntry(String id) {
        Map<String, Object> entry = new HashMap<>();
        if (reading.get(id) instanceof Map<?, ?> old) {
            old.forEach((k, v) -> entry.put(String.valueOf(k), v));
        }
        return entry;
    }

    /** The marks or the bookmarks kept for a book in reading.yaml, as the reader takes them. */
    private List<io.github.luanfrombrazil.kvasir.reader.Pages.Mark> savedMarks(String id, String list) {
        List<io.github.luanfrombrazil.kvasir.reader.Pages.Mark> marks = new ArrayList<>();
        if (readingEntry(id).get(list) instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> m && m.get("chapter") instanceof Number chapter
                        && m.get("block") instanceof Number block && m.get("start") instanceof Number start
                        && m.get("end") instanceof Number end) {
                    String color = m.get("color") instanceof String c && c.startsWith("#") ? c
                            : io.github.luanfrombrazil.kvasir.card.NoteColor.YELLOW.hex();
                    marks.add(new io.github.luanfrombrazil.kvasir.reader.Pages.Mark(chapter.intValue(),
                            block.intValue(), start.intValue(), end.intValue(), color,
                            m.get("note") instanceof String note ? note : null,
                            m.get("text") instanceof String text ? text : "",
                            "marks".equals(list) ? noteId(id, m) : null));
                }
            }
        }
        return marks;
    }

    void saveReading() {
        main.attempt(() -> main.vault.saveData(READING, reading));
    }

    /** A note made in the reader, which \nota{…} names by its id, wherever it was made. */
    record BookNote(String id, String note, String quote, String work) {
    }

    /** The name of a mark with a note: the one it was given, or for an older mark one taken from where it is. */
    private static String noteId(String book, Map<?, ?> mark) {
        if (!(mark.get("note") instanceof String)) {
            return null;
        }
        if (mark.get("id") instanceof String given && !given.isBlank()) {
            return given;
        }
        String place = book + "|" + mark.get("chapter") + "|" + mark.get("block") + "|" + mark.get("start");
        return "nota-" + Integer.toString(place.hashCode() & 0x7fffffff, 36);
    }

    /** Every note made in the reader, in every book, one for each mark however many parts it has. */
    List<BookNote> bookNotes() {
        Map<String, BookNote> notes = new java.util.LinkedHashMap<>();
        reading.forEach((book, value) -> {
            if (value instanceof Map<?, ?> entry && entry.get("marks") instanceof List<?> marks) {
                String work = libraryItem(book).map(item -> item.title())
                        .orElse(book.substring(book.lastIndexOf('/') + 1));
                for (Object item : marks) {
                    if (item instanceof Map<?, ?> m && noteId(book, m) instanceof String noteId) {
                        notes.putIfAbsent(noteId, new BookNote(noteId, (String) m.get("note"),
                                m.get("text") instanceof String text ? text : "", work));
                    }
                }
            }
        });
        return List.copyOf(notes.values());
    }

    java.util.Optional<BookNote> bookNote(String id) {
        return bookNotes().stream().filter(note -> note.id().equals(id)).findFirst();
    }

    /** The trilhas of the vault with their Módulos at any depth, each named by its path. */
    private List<io.github.luanfrombrazil.kvasir.reader.ReaderView.NoteTrack> noteTracks() {
        List<io.github.luanfrombrazil.kvasir.reader.ReaderView.NoteTrack> tracks = new ArrayList<>();
        for (var track : main.vault.tracks()) {
            List<io.github.luanfrombrazil.kvasir.reader.ReaderView.NoteModule> modules = new ArrayList<>();
            addModules(track.cards(), "", modules);
            tracks.add(new io.github.luanfrombrazil.kvasir.reader.ReaderView.NoteTrack(track.id(), track.name(), modules));
        }
        return tracks;
    }

    private static void addModules(List<io.github.luanfrombrazil.kvasir.card.Card> level, String path,
                                   List<io.github.luanfrombrazil.kvasir.reader.ReaderView.NoteModule> modules) {
        for (var card : level) {
            if (card.shape() == io.github.luanfrombrazil.kvasir.card.CardShape.CONTAINER) {
                String name = path + card.title();
                modules.add(new io.github.luanfrombrazil.kvasir.reader.ReaderView.NoteModule(card.id(), name));
                addModules(card.innerCards(), name + " › ", modules);
            } else {
                addModules(card.innerCards(), path + card.title() + " › ", modules);
            }
        }
    }

    /** A note of the reader with a trilha chosen: a Nota in that trilha, in the Módulo chosen or at its root. */
    private void noteInTrack(String book, io.github.luanfrombrazil.kvasir.reader.Pages.Mark mark, String trackId, String moduleId) {
        var track = main.vault.tracks().stream().filter(t -> t.id().equals(trackId)).findFirst().orElse(null);
        if (track == null || mark.id() == null) {
            return;
        }
        var module = moduleId == null ? null : io.github.luanfrombrazil.kvasir.card.CardTree.find(track.cards(), moduleId)
                .map(found -> found.card()).orElse(null);
        String work = libraryItem(book).map(item -> item.title()).orElse(book.substring(book.lastIndexOf('/') + 1));
        main.attempt(() -> {
            main.vault.createBookNote(track, module, mark.id(), mark.note(), mark.text(), work);
            main.bookNoteAdded(track);
        });
    }
}
