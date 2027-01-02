package io.github.luanfrombrazil.kvasir.video;

import io.github.luanfrombrazil.kvasir.property.Properties;
import io.github.luanfrombrazil.kvasir.property.VideosProperty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoTest {

    @TempDir
    Path cache;

    @Test
    void theIdComesFromEveryKindOfLink() {
        assertEquals(Optional.of("dQw4w9WgXcQ"), YouTube.videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s"));
        assertEquals(Optional.of("dQw4w9WgXcQ"), YouTube.videoId("https://youtu.be/dQw4w9WgXcQ?si=abc"));
        assertEquals(Optional.of("dQw4w9WgXcQ"), YouTube.videoId("https://youtube.com/shorts/dQw4w9WgXcQ"));
        assertEquals(Optional.of("dQw4w9WgXcQ"), YouTube.videoId("https://m.youtube.com/embed/dQw4w9WgXcQ"));
        assertFalse(YouTube.isVideo("https://vimeo.com/123"));
        assertFalse(YouTube.isVideo("não é um link"));
        assertFalse(YouTube.isVideo("https://www.youtube.com/watch?v=curto"));
    }

    @Test
    void theDataComesFromOEmbedAndThePage() {
        VideoSource.Info info = YouTube.fromOEmbed("""
                {"title":"Regra da cadeia | Cálculo","author_name":"Canal de Matemática",
                 "thumbnail_url":"https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg","type":"video"}""",
                LocalDate.of(2021, 3, 12));
        assertEquals("Regra da cadeia | Cálculo", info.title());
        assertEquals("Canal de Matemática", info.channel());
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", info.thumbnailUrl());
        assertEquals(LocalDate.of(2021, 3, 12),
                YouTube.publishedIn("<meta itemprop=\"datePublished\" content=\"2021-03-12T08:00:00-08:00\">"));
        assertEquals(LocalDate.of(2020, 1, 2), YouTube.publishedIn("...\"uploadDate\":\"2020-01-02T00:00:00\"..."));
        assertNull(YouTube.publishedIn("<html></html>"));
    }

    @Test
    void theVideosSurviveTheCardFile() {
        VideosProperty videos = new VideosProperty();
        videos.videos().add(new VideosProperty.Video("https://youtu.be/dQw4w9WgXcQ"));
        videos.videos().add(new VideosProperty.Video("https://youtu.be/aaaaaaaaaaa", "Título", "Canal", "2021-03-12",
                "aaaaaaaaaaa.jpg"));
        videos.setWatched(1, true);
        VideosProperty read = (VideosProperty) Properties.fromData(videos.kind(), videos.toData()).orElseThrow();
        assertEquals(videos.videos(), read.videos());
        assertFalse(read.videos().getFirst().known());
    }

    @Test
    void theFetcherKeepsTheThumbnailAndWaitsWhenOffline() throws Exception {
        byte[] picture = {1, 2, 3};
        boolean[] online = {true};
        VideoSource fake = new VideoSource() {
            @Override
            public Info fetch(String url) throws IOException {
                if (!online[0]) {
                    throw new IOException("offline");
                }
                return new Info("Regra da cadeia", "Canal", LocalDate.of(2021, 3, 12),
                        "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg");
            }

            @Override
            public byte[] download(String url) {
                return picture;
            }
        };
        VideoFetcher fetcher = new VideoFetcher(fake, cache, Runnable::run);
        assertEquals("3:33", YouTube.durationIn("{\"lengthSeconds\":\"213\"}"));
        assertEquals("1:02:05", YouTube.durationIn("\"lengthSeconds\":\"3725\""));
        assertEquals(null, YouTube.durationIn("\"lengthSeconds\":\"0\""));
        VideosProperty.Video link = new VideosProperty.Video("https://youtu.be/dQw4w9WgXcQ");
        online[0] = false;
        assertTrue(fetcher.complete(link).get(5, TimeUnit.SECONDS).isEmpty());
        online[0] = true;
        VideosProperty.Video found = fetcher.complete(link).get(5, TimeUnit.SECONDS).orElseThrow();
        assertEquals(new VideosProperty.Video(link.url(), "Regra da cadeia", "Canal", "2021-03-12", "dQw4w9WgXcQ.jpg"), found);
        assertArrayEquals(picture, Files.readAllBytes(cache.resolve("dQw4w9WgXcQ.jpg")));
    }

    /**
     * A track cloned to another computer has no thumbnails in its cache, so its videos are fetched again;
     * what the page does not say this time (date, length) stays as the card had it.
     */
    @Test
    void fetchingAgainKeepsWhatThePageDoesNotSay() throws Exception {
        VideoSource pageWithoutDetails = new VideoSource() {
            @Override
            public Info fetch(String url) {
                return new Info("Regra da cadeia", "Canal", null, "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg");
            }

            @Override
            public byte[] download(String url) {
                return new byte[]{1};
            }
        };
        VideoFetcher fetcher = new VideoFetcher(pageWithoutDetails, cache, Runnable::run);
        VideosProperty.Video known = new VideosProperty.Video("https://youtu.be/dQw4w9WgXcQ", "Regra da cadeia",
                "Canal", "2016-10-17", "dQw4w9WgXcQ.jpg", "24:47", true);
        VideosProperty.Video found = fetcher.complete(known).get(5, TimeUnit.SECONDS).orElseThrow();
        assertEquals(known, found);
    }
}
