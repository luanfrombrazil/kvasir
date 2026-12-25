package io.github.luanfrombrazil.kvasir.app;

import io.github.luanfrombrazil.kvasir.card.Card;
import io.github.luanfrombrazil.kvasir.graph.view.data.Look;
import io.github.luanfrombrazil.kvasir.track.Track;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A forma do Vídeo no grafo (D-105): o primeiro vídeo do card, a miniatura do cache e a linha do canal e do dia. */
final class VideoLook {

    private VideoLook() {
    }

    /** The first video of the card; without one, only the card's title. */
    static Look.Video video(Track track, Card card, TrackGraphBridge.Context context) {
        boolean done = TrackGraphBridge.isDone(track, card);
        return card.property(io.github.luanfrombrazil.kvasir.property.VideosProperty.class)
                .flatMap(videos -> videos.videos().stream().findFirst())
                .map(video -> new Look.Video(video.title(), video.channel(), video.duration(), picture(video, context),
                        video.url(), done, day(video.published())))
                .orElse(new Look.Video(null, null, null, null, null, done));
    }

    private static final Map<String, javafx.scene.image.Image> PICTURES = new java.util.HashMap<>();
    /** The thumbnail in the cache, loaded once and in the background. */
    private static javafx.scene.image.Image picture(io.github.luanfrombrazil.kvasir.property.VideosProperty.Video video,
                                                    TrackGraphBridge.Context context) {
        String uri = thumbnailUri(video, context);
        return uri == null ? null : PICTURES.computeIfAbsent(uri, address -> {
            javafx.scene.image.Image image = new javafx.scene.image.Image(address, 480, 0, true, true, true);
            image.progressProperty().addListener((o, a, b) -> {
                if (b.doubleValue() >= 1) {
                    context.pictureReady().run();
                }
            });
            return image;
        });
    }

    static String thumbnailUri(io.github.luanfrombrazil.kvasir.property.VideosProperty.Video video,
                                       TrackGraphBridge.Context context) {
        if (context.thumbnails() == null || video.thumbnail() == null) {
            return null;
        }
        java.nio.file.Path file = context.thumbnails().resolve(video.thumbnail());
        return java.nio.file.Files.exists(file) ? file.toUri().toString() : null;
    }

    /** The day as dd/MM/yyyy, or as written when it is not a date. */
    private static String day(String published) {
        if (published == null) {
            return null;
        }
        try {
            return java.time.LocalDate.parse(published).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        } catch (java.time.format.DateTimeParseException e) {
            return published;
        }
    }

    /** "Canal · 12/03/2021": what is known of a video besides its title. */
    static String videoLine(io.github.luanfrombrazil.kvasir.property.VideosProperty.Video video) {
        List<String> parts = new ArrayList<>();
        if (video.channel() != null) {
            parts.add(video.channel());
        }
        if (video.published() != null) {
            parts.add(day(video.published()));
        }
        return parts.isEmpty() ? null : String.join(" · ", parts);
    }
}
