package io.github.luanfrombrazil.kvasir.property;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The videos of a card: each a link, and what was found about it (title, channel, date and the
 * thumbnail in the cache). A link whose data was not fetched yet, offline, keeps only the link.
 */
public final class VideosProperty implements Property {

    public static final String KIND = "videos";

    /**
     * @param published the day it was published, as yyyy-MM-dd, or null
     * @param thumbnail the file of the thumbnail in the cache, or null
     * @param duration  how long it is, such as "12:34", or null
     * @param watched   marked as watched in the card: with every video watched, a card without tasks is done
     */
    public record Video(String url, String title, String channel, String published, String thumbnail, String duration,
                        boolean watched) {

        public Video(String url, String title, String channel, String published, String thumbnail, String duration) {
            this(url, title, channel, published, thumbnail, duration, false);
        }

        public Video(String url, String title, String channel, String published, String thumbnail) {
            this(url, title, channel, published, thumbnail, null);
        }

        public Video(String url) {
            this(url, null, null, null, null);
        }

        public Video withWatched(boolean value) {
            return new Video(url, title, channel, published, thumbnail, duration, value);
        }

        /** Whether its data was already fetched. */
        public boolean known() {
            return title != null;
        }
    }

    private final List<Video> videos = new ArrayList<>();

    @SuppressWarnings("unchecked")
    static VideosProperty fromData(Map<String, Object> data) {
        VideosProperty property = new VideosProperty();
        for (Map<String, Object> item : (List<Map<String, Object>>) data.getOrDefault("items", List.of())) {
            Object url = item.get("url");
            if (url == null) {
                continue;
            }
            property.videos.add(new Video(url.toString(), text(item.get("title")), text(item.get("channel")),
                    text(item.get("published")), text(item.get("thumbnail")),
                    text(item.get("duration")), Boolean.TRUE.equals(item.get("watched"))));
        }
        return property;
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    public List<Video> videos() {
        return videos;
    }

    public void setWatched(int index, boolean watched) {
        videos.set(index, videos.get(index).withWatched(watched));
    }

    /** Whether there are videos and every one is watched. */
    public boolean allWatched() {
        return !videos.isEmpty() && videos.stream().allMatch(Video::watched);
    }

    /** A pasted link; the data comes later. */
    public void add(String url) {
        videos.add(new Video(url.strip()));
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public Map<String, Object> toData() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Video video : videos) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("url", video.url());
            put(item, "title", video.title());
            put(item, "channel", video.channel());
            put(item, "published", video.published());
            put(item, "thumbnail", video.thumbnail());
            put(item, "duration", video.duration());
            if (video.watched()) {
                item.put("watched", true);
            }
            items.add(item);
        }
        return Map.of("items", items);
    }

    private static void put(Map<String, Object> item, String key, String value) {
        if (value != null) {
            item.put(key, value);
        }
    }
}
