package io.github.luanfrombrazil.kvasir.video;

import io.github.luanfrombrazil.kvasir.property.VideosProperty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * Fills in what a pasted link lacks: title, channel, date, and the thumbnail kept in the cache.
 * Away from the window's thread; offline, the link stays as it is and is tried again later.
 */
public final class VideoFetcher {

    private final VideoSource source;
    private final Path thumbnails;
    private final Executor background;
    private final Set<String> pending = ConcurrentHashMap.newKeySet();

    /** @param thumbnails the folder of the cache where the thumbnails go */
    public VideoFetcher(VideoSource source, Path thumbnails, Executor background) {
        this.source = source;
        this.thumbnails = thumbnails;
        this.background = background;
    }

    public VideoFetcher(VideoSource source, Path thumbnails) {
        this(source, thumbnails, command -> Thread.ofVirtual().start(command));
    }

    public Path thumbnails() {
        return thumbnails;
    }

    /**
     * The video with its data, or empty when it could not be had now (offline, not a video) or
     * is already being fetched.
     */
    public CompletableFuture<Optional<VideosProperty.Video>> complete(VideosProperty.Video video) {
        if (!pending.add(video.url())) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        CompletableFuture<Optional<VideosProperty.Video>> result = new CompletableFuture<>();
        background.execute(() -> {
            try {
                result.complete(Optional.of(fetch(video)));
            } catch (IOException | RuntimeException e) {
                result.complete(Optional.empty());
            } finally {
                pending.remove(video.url());
            }
        });
        return result;
    }

    private VideosProperty.Video fetch(VideosProperty.Video video) throws IOException {
        VideoSource.Info info = source.fetch(video.url());
        String thumbnail = null;
        if (info.thumbnailUrl() != null) {
            String id = YouTube.videoId(video.url()).orElse(Integer.toHexString(video.url().hashCode()));
            String name = id + extension(info.thumbnailUrl());
            Path file = thumbnails.resolve(name);
            try {
                if (!Files.exists(file)) {
                    Files.createDirectories(thumbnails);
                    Path partial = thumbnails.resolve(name + ".part");
                    Files.write(partial, source.download(info.thumbnailUrl()));
                    Files.move(partial, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                thumbnail = name;
            } catch (IOException e) {
                // without its picture the video still has its title; the picture comes another time
            }
        }
        // The page does not always say everything (the date and the length come from scraping it): what it
        // leaves out stays as the video had it, as when a cloned track fetches again for its thumbnails.
        return new VideosProperty.Video(video.url(), or(info.title(), video.title()), or(info.channel(), video.channel()),
                info.published() == null ? video.published() : info.published().toString(),
                or(thumbnail, video.thumbnail()), or(info.duration(), video.duration()), video.watched());
    }

    private static String or(String found, String before) {
        return found != null ? found : before;
    }

    private static String extension(String url) {
        String path = url.replaceFirst("[?#].*$", "");
        int dot = path.lastIndexOf('.');
        String extension = dot >= 0 && path.length() - dot <= 5 ? path.substring(dot) : ".jpg";
        return extension.matches("\\.[A-Za-z0-9]+") ? extension : ".jpg";
    }
}
