package io.github.luanfrombrazil.secondbrain.app;

import io.github.luanfrombrazil.secondbrain.bibliography.BibFile;
import io.github.luanfrombrazil.secondbrain.card.Card;
import io.github.luanfrombrazil.secondbrain.graph.Graph;
import io.github.luanfrombrazil.secondbrain.graph.view.GraphView;
import io.github.luanfrombrazil.secondbrain.note.ComposePanel;
import io.github.luanfrombrazil.secondbrain.note.ComposedDocument;
import io.github.luanfrombrazil.secondbrain.note.NoteDocument;
import io.github.luanfrombrazil.secondbrain.note.SyncTex;
import io.github.luanfrombrazil.secondbrain.note.TectonicCompiler;
import io.github.luanfrombrazil.secondbrain.track.Track;
import io.github.luanfrombrazil.secondbrain.vault.Slug;
import io.github.luanfrombrazil.secondbrain.vault.Vault;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.layout.StackPane;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Compor documento (5.4): the cards are picked in the graph, in order, and their notes become one PDF.
 * Nothing of it stays in the vault (D-25): the files live in a temporary folder.
 */
final class Composer {

    /** What the composer asks of the screen it is in. */
    interface Host {

        /** Shows the document beside the graph. */
        void show(Path pdf, io.github.luanfrombrazil.secondbrain.note.PdfView.PointHandler point);

        /** A double click on the document: the note it came from, at that line. */
        void openNote(Card card, int line);

        /** The graph is free again. */
        void ended();
    }

    private final Vault vault;
    private final GraphView graph;
    private final StackPane area;
    private final BibliographyBridge bibliography;
    private final Host host;
    private final List<String> picked = new ArrayList<>();
    private Track track;
    private List<Card> level = List.of();
    private ComposePanel panel;
    private Path folder;

    Composer(Vault vault, GraphView graph, StackPane area, BibliographyBridge bibliography, Host host) {
        this.vault = vault;
        this.graph = graph;
        this.area = area;
        this.bibliography = bibliography;
        this.host = host;
    }

    boolean active() {
        return panel != null;
    }

    /** @param selected the cards already selected in the graph, which come in the order of their connections */
    void start(Track track, List<Card> level, String title, Collection<String> selected) {
        stop();
        this.track = track;
        this.level = List.copyOf(level);
        panel = new ComposePanel(new ComposePanel.Host() {
            @Override
            public void reordered(List<String> ids) {
                picked.clear();
                picked.addAll(ids);
                refresh();
            }

            @Override
            public void generate() {
                Composer.this.generate();
            }

            @Override
            public void close() {
                stop();
            }
        });
        panel.setTitle(title);
        panel.setDocumentClass(ComposedDocument.documentClass(track.preamble()));
        StackPane.setAlignment(panel, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(panel, new Insets(0, 20, 24, 0));
        area.getChildren().add(panel);
        Graph connections = graph.graph();
        selected.stream().filter(id -> card(id).isPresent())
                .sorted(Comparator.comparingInt(connections::layer)).forEach(picked::add);
        graph.pickCards(this::pick);
        refresh();
    }

    void stop() {
        if (panel == null) {
            return;
        }
        area.getChildren().remove(panel);
        panel = null;
        picked.clear();
        graph.pickCards(null);
        host.ended();
    }

    /** Forgets the last document. */
    void close() {
        deleteFolder(folder);
        folder = null;
    }

    /** A Módulo does not go into a document: only the cards with notes of their own do. */
    private Optional<Card> card(String id) {
        return level.stream().filter(c -> c.id().equals(id)).filter(c -> !module(c)).findFirst();
    }

    static boolean module(Card card) {
        return card.shape() == io.github.luanfrombrazil.secondbrain.card.CardShape.CONTAINER || !card.innerCards().isEmpty();
    }

    /**
     * A card connected to the ones picked brings the cards in between; one picked already leaves the
     * document.
     */
    private void pick(String id) {
        if (card(id).isEmpty()) {
            return;
        }
        if (!picked.remove(id)) {
            List<String> after = picked.isEmpty() ? List.of() : graph.graph().path(picked.getLast(), id);
            List<String> before = picked.isEmpty() || !after.isEmpty() ? List.of() : graph.graph().path(id, picked.getFirst());
            int at = before.isEmpty() ? picked.size() : 0;
            for (String next : !after.isEmpty() ? after : !before.isEmpty() ? before : List.of(id)) {
                if (!picked.contains(next) && card(next).isPresent()) {
                    picked.add(at++, next);
                }
            }
        }
        refresh();
    }

    private void refresh() {
        panel.show(picked.stream().flatMap(id -> card(id).stream())
                .map(card -> new ComposePanel.Item(card.id(), markdown(card)
                        ? card.title() + "  (.md, fica de fora)" : card.title())).toList());
        panel.setStatus("", false);
        graph.showPicked(picked);
        fade();
    }

    /** Only the cards of the document keep their color; before the first one, all do. */
    void fade() {
        graph.setFaded(picked.isEmpty() ? Set.of()
                : graph.graph().nodes().stream().map(n -> n.id()).filter(id -> !picked.contains(id)).collect(Collectors.toSet()));
    }

    /** One step of the work: the .tex of a document, and where its PDF goes. */
    private record Job(ComposedDocument document, Path tex) {
    }

    private void generate() {
        Optional<TectonicCompiler> compiler = TectonicCompiler.find();
        if (compiler.isEmpty()) {
            panel.setStatus("O Tectonic não foi encontrado.", false);
            return;
        }
        ComposePanel shown = panel;
        List<ComposedDocument.Part> parts = new ArrayList<>();
        Map<String, Card> cards = new java.util.HashMap<>();
        picked.forEach(id -> card(id).ifPresent(card -> collect(card, parts, cards)));
        String title = panel.title().isBlank() ? track.name() : panel.title();
        ComposedDocument.Options options = panel.options();
        Path old = folder;
        try {
            folder = Files.createTempDirectory("secondbrain-");
            Set<String> cited = new HashSet<>();
            parts.forEach(part -> cited.addAll(NoteDocument.cited(part.source())));
            BibFile bib = bibliography.write(track, cited);
            List<Job> jobs = new ArrayList<>();
            if (options.unified()) {
                jobs.add(job(title, parts, options, bib));
            } else {
                // Each note as it is compiled alone, and the PDFs one after the other.
                for (ComposedDocument.Part part : parts) {
                    jobs.add(job(part.title(), List.of(part), options, bib));
                }
            }
            Path merged = folder.resolve(Slug.of(title) + ".pdf");
            shown.setStatus("Compilando…", true);
            Path out = folder;
            Thread.ofVirtual().start(() -> {
                List<Path> pdfs = new ArrayList<>();
                List<Integer> pages = new ArrayList<>();
                String problem = null;
                for (Job job : jobs) {
                    TectonicCompiler.Result result;
                    try {
                        result = compiler.get().compile(job.tex(), job.document().text(), out);
                    } catch (IOException | InterruptedException e) {
                        result = new TectonicCompiler.Result(null, List.of(new TectonicCompiler.Problem(0, e.getMessage())), "");
                    }
                    if (!result.succeeded()) {
                        problem = problem(result, job.document(), cards);
                        break;
                    }
                    pdfs.add(result.pdf());
                }
                Path pdf = null;
                if (problem == null) {
                    try {
                        pdf = jobs.size() == 1 ? pdfs.getFirst() : PdfJoin.join(pdfs, merged, pages);
                    } catch (IOException e) {
                        problem = "Erro: " + e.getMessage();
                    }
                }
                String failed = problem;
                Path done = pdf;
                Platform.runLater(() -> {
                    if (failed != null) {
                        shown.setStatus(failed, false);
                    } else {
                        finish(shown, done, jobs, pdfs, pages, cards);
                    }
                    deleteFolder(old);
                });
            });
        } catch (IOException e) {
            shown.setStatus("Erro: " + e.getMessage(), false);
        }
    }

    private Job job(String title, List<ComposedDocument.Part> parts, ComposedDocument.Options options, BibFile bib)
            throws IOException {
        ComposedDocument document = new ComposedDocument(track.preamble(), title, parts, options, folder,
                (keys, prefix) -> BibliographyBridge.list(bib, keys, prefix));
        bibliography.prepare(track, document.text(), folder);
        String name = Slug.of(title);
        return new Job(document, folder.resolve((parts.size() == 1 && !options.unified() ? "nota-" + parts.getFirst().id() : name) + ".tex"));
    }

    /**
     * A .md note stays out of the document until there is a translator from Markdown to LaTeX
     * (D-26); the panel marks it.
     */
    private static boolean markdown(Card card) {
        return io.github.luanfrombrazil.secondbrain.note.NoteFormat.of(card.notePath())
                == io.github.luanfrombrazil.secondbrain.note.NoteFormat.MD;
    }

    private void collect(Card card, List<ComposedDocument.Part> parts, Map<String, Card> cards) {
        if (markdown(card)) {
            return;
        }
        Path note = vault.notePath(card);
        String source;
        try {
            source = NoteDocument.source(Files.readString(note));
        } catch (IOException noNote) {
            source = NoteDocument.EMPTY_SOURCE;
        }
        parts.add(new ComposedDocument.Part(card.id(), card.title(), source, note, 0));
        cards.put(card.id(), card);
    }

    /**
     * Shows the document; a double click leads back to the note. When the PDFs were joined, the
     * page says which one it came from, and the map beside that one says the line.
     */
    private void finish(ComposePanel shown, Path pdf, List<Job> jobs, List<Path> pdfs, List<Integer> pages,
                        Map<String, Card> cards) {
        shown.setStatus("", false);
        List<SyncTex> maps = pdfs.stream().map(file -> SyncTex.beside(file).orElse(null)).toList();
        host.show(pdf, (page, x, y) -> {
            int index = 0;
            int first = page;
            if (jobs.size() > 1) {
                index = PdfJoin.which(pages, page);
                first = index < 0 ? page : page - PdfJoin.before(pages, index);
            }
            if (index < 0 || maps.get(index) == null) {
                return;
            }
            ComposedDocument document = jobs.get(index).document();
            maps.get(index).source(first, x, y).map(source -> document.place(source.line()))
                    .ifPresent(at -> host.openNote(cards.get(at.id()), at.line()));
        });
    }

    /** The problem, with the note and the line it is in. */
    private static String problem(TectonicCompiler.Result result, ComposedDocument document, Map<String, Card> cards) {
        if (result.problems().isEmpty()) {
            return "Erro na compilação.";
        }
        TectonicCompiler.Problem first = result.problems().getFirst();
        ComposedDocument.Place place = document.place(first.line());
        return (place == null ? "Erro: " : cards.get(place.id()).title() + ", linha " + place.line() + ": ") + first.message();
    }

    private static void deleteFolder(Path folder) {
        if (folder == null) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
        } catch (IOException | java.io.UncheckedIOException inUse) {
            // a temporary folder: the system clears it
        }
    }
}
