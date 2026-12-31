package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.calendar.CalendarSettings;
import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.card.CardTree;
import io.github.luanfrombrazil.kvasir.project.GitHubSource;
import io.github.luanfrombrazil.kvasir.project.RepositoryFetcher;
import io.github.luanfrombrazil.kvasir.project.RepositorySource;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.List;

/** Os vídeos e os repositórios (5.3, 5.4): o que falta num link colado é buscado longe da janela e guardado no card; e os links que abrem fora. */
final class MediaController {

    private final MainView main;

    MediaController(MainView main) {
        this.main = main;
    }

    // Vídeos: what a pasted link lacks is fetched away from the window and kept in the card.
    private static io.github.luanfrombrazil.kvasir.video.VideoSource videoSource =
            new io.github.luanfrombrazil.kvasir.video.YouTubeSource();
    io.github.luanfrombrazil.kvasir.video.VideoFetcher videoFetcher;
    private final javafx.animation.Timeline videoRetry = new javafx.animation.Timeline(
            new javafx.animation.KeyFrame(javafx.util.Duration.minutes(5), e -> fetchAllVideos()));

    /** For tests: where the data of the videos comes from, instead of the network. */
    static void useVideoSource(io.github.luanfrombrazil.kvasir.video.VideoSource source) {
        videoSource = source;
    }

    // Projetos: the repository's data is fetched away from the window and kept in the card, once a day.
    private static RepositorySource repositorySource =
            new GitHubSource();
    private final RepositoryFetcher repositoryFetcher =
            new RepositoryFetcher(repositorySource);

    private void fetchAllRepositories(List<Card> cards) {
        for (Card card : CardTree.all(cards)) {
            fetchRepository(card);
        }
    }

    /** Fetches the data of the card's repository when it has none, or none from today. */
    void fetchRepository(Card card) {
        var repository = card.property(io.github.luanfrombrazil.kvasir.property.RepositoryProperty.class)
                .map(io.github.luanfrombrazil.kvasir.property.RepositoryProperty::repository).orElse(null);
        LocalDate today = CalendarSettings.today();
        if (!RepositoryFetcher.due(repository, today)) {
            return;
        }
        repositoryFetcher.complete(repository.url(), today).thenAccept(found -> found.ifPresent(learned ->
                javafx.application.Platform.runLater(() -> learnRepository(card, learned))));
    }

    private void learnRepository(Card card, io.github.luanfrombrazil.kvasir.property.RepositoryProperty.Repository learned) {
        java.util.Optional<MainView.Located> found = main.locate(card.id());
        if (found.isEmpty()) {
            return;
        }
        main.attempt(() -> {
            LevelEditor owner = main.editor != null && main.editor.track() == found.get().track() ? main.editor
                    : new LevelEditor(main.vault, found.get().track());
            if (owner.learnRepository(found.get().card(), learned) && main.editor != null) {
                main.afterEdit();
            }
        });
    }

    /** The automatic Relacionados of every card, counted in the background. */
    private final RelatedIndex related = new RelatedIndex();

    /** A card or a note changed: the Relacionados are counted again, and the graph follows if they moved. */
    void scheduleRelated() {
        related.schedule(main.explorerPane.tracksAndInbox(), main.vault::notePath, () -> {
            if (main.editor != null) {
                main.showLevel(false);
            }
        });
    }

    /** What the graph is built with, once the vault is open; none before. */
    TrackGraphBridge.Context graphContext = TrackGraphBridge.Context.NONE;

    /** What the graph needs of the videos (their pictures, the fetcher), before anything is drawn. */
    void openVideos() {
        java.nio.file.Path thumbnails = main.vault.cacheFolder("videos");
        videoFetcher = new io.github.luanfrombrazil.kvasir.video.VideoFetcher(videoSource, thumbnails);
        graphContext = new TrackGraphBridge.Context(thumbnails, () -> main.graphView.markDirty(), main.notes::workFound,
                id -> related.current().getOrDefault(id, List.of()),
                id -> main.locate(id).map(found -> found.card().title()).orElse(null));
    }

    /** The videos still without their data are fetched now and tried again every few minutes. */
    void startVideos() {
        fetchAllVideos();
        videoRetry.setCycleCount(javafx.animation.Animation.INDEFINITE);
        videoRetry.play();
    }

    /** No more tries once the vault closes. */
    void stopVideos() {
        videoRetry.stop();
    }

    /** Every video still without its data, in every track: offline links are tried again here. */
    private void fetchAllVideos() {
        for (Track track : main.vault.tracks()) {
            fetchVideosIn(track.cards());
            fetchAllRepositories(track.cards());
        }
    }

    private void fetchVideosIn(List<Card> cards) {
        for (Card card : CardTree.all(cards)) {
            fetchVideos(card);
        }
    }

    /** Fetches what the card's videos lack; each one found is written in the card and shown. */
    void fetchVideos(Card card) {
        var videos = card.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class).orElse(null);
        if (videos == null || videoFetcher == null) {
            return;
        }
        for (var video : List.copyOf(videos.videos())) {
            boolean pictureMissing = video.thumbnail() == null
                    || !java.nio.file.Files.exists(videoFetcher.thumbnails().resolve(video.thumbnail()));
            if (video.known() && !pictureMissing) {
                continue;
            }
            videoFetcher.complete(video).thenAccept(found -> found.ifPresent(learned ->
                    javafx.application.Platform.runLater(() -> learnVideo(card, learned))));
        }
    }

    private void learnVideo(Card card, io.github.luanfrombrazil.kvasir.property.VideosProperty.Video learned) {
        java.util.Optional<MainView.Located> found = main.locate(card.id());
        if (found.isEmpty()) {
            return;
        }
        main.attempt(() -> {
            LevelEditor owner = main.editor != null && main.editor.track() == found.get().track() ? main.editor
                    : new LevelEditor(main.vault, found.get().track());
            boolean changed = owner.learnVideo(found.get().card(), learned);
            // A Vídeo made from a link takes the title of its video (D-111).
            if (learned.known() && main.titleFromVideo.remove(card.id())) {
                owner.setTitle(found.get().card(), learned.title());
                changed = true;
            }
            if (changed && main.editor != null) {
                main.afterEdit();
            }
        });
    }

    private static java.util.function.Consumer<String> browser;

    /** For tests: what gets the links instead of the browser of the system. */
    static void useBrowser(java.util.function.Consumer<String> opened) {
        browser = opened;
    }

    void openLink(String url) {
        if (url.startsWith(TrackGraphBridge.CARD_LINK)) {
            main.home.openCardInGraph(url.substring(TrackGraphBridge.CARD_LINK.length()));
            return;
        }
        if (browser != null) {
            browser.accept(url);
            return;
        }
        if (url.startsWith(TrackGraphBridge.WORK_LINK)) {
            main.notes.openWork(url.substring(TrackGraphBridge.WORK_LINK.length()));
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                io.github.luanfrombrazil.kvasir.system.OperatingSystem.current().browse(url);
            } catch (IOException | RuntimeException e) {
                javafx.application.Platform.runLater(() -> main.status.setText("Não foi possível abrir: " + e.getMessage()));
            }
        });
    }

    void openOutside(java.nio.file.Path file) {
        Thread.ofVirtual().start(() -> {
            try {
                io.github.luanfrombrazil.kvasir.system.OperatingSystem.current().open(file);
            } catch (IOException | RuntimeException e) {
                javafx.application.Platform.runLater(() -> main.status.setText("Não foi possível abrir: " + e.getMessage()));
            }
        });
    }
}
