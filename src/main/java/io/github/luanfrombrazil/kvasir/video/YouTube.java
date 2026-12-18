package io.github.luanfrombrazil.kvasir.video;

import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What the app knows of YouTube links and pages, without the network. */
public final class YouTube {

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Pattern LENGTH = Pattern.compile("\"lengthSeconds\"\\s*:\\s*\"([0-9]{1,7})\"");
    private static final Pattern PUBLISHED = Pattern.compile(
            "(?:\"(?:datePublished|uploadDate|publishDate)\"\\s*:\\s*\"|itemprop=\"(?:datePublished|uploadDate)\"\\s+content=\")"
                    + "(\\d{4}-\\d{2}-\\d{2})");

    private YouTube() {
    }

    /** The id of the video of a YouTube link: watch?v=, youtu.be/, shorts/, embed/ or live/. */
    public static Optional<String> videoId(String link) {
        if (link == null) {
            return Optional.empty();
        }
        try {
            URI uri = URI.create(link.strip());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
            String path = uri.getPath() == null ? "" : uri.getPath();
            String candidate = null;
            if (host.endsWith("youtu.be")) {
                candidate = path.replaceFirst("^/", "");
            } else if (host.endsWith("youtube.com") || host.endsWith("youtube-nocookie.com")) {
                if (path.equals("/watch") && uri.getRawQuery() != null) {
                    for (String part : uri.getRawQuery().split("&")) {
                        if (part.startsWith("v=")) {
                            candidate = part.substring(2);
                        }
                    }
                } else {
                    Matcher matcher = Pattern.compile("^/(?:shorts|embed|live|v)/([^/?#]+)").matcher(path);
                    if (matcher.find()) {
                        candidate = matcher.group(1);
                    }
                }
            }
            return candidate != null && ID.matcher(candidate).matches() ? Optional.of(candidate) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static boolean isVideo(String link) {
        return videoId(link).isPresent();
    }

    /** The address of the oEmbed answer for a link: title, channel and thumbnail. */
    public static String oEmbedUrl(String link) {
        return "https://www.youtube.com/oembed?format=json&url="
                + java.net.URLEncoder.encode("https://www.youtube.com/watch?v=" + videoId(link).orElseThrow(),
                java.nio.charset.StandardCharsets.UTF_8);
    }

    /** The watch page, where the date is. */
    public static String pageUrl(String link) {
        return "https://www.youtube.com/watch?v=" + videoId(link).orElseThrow();
    }

    /** Title, channel and thumbnail from the oEmbed answer. */
    public static VideoSource.Info fromOEmbed(String json, LocalDate published) {
        Object loaded = new Load(LoadSettings.builder().build()).loadFromString(json);
        if (!(loaded instanceof Map<?, ?> data) || data.get("title") == null) {
            throw new IllegalArgumentException("Not an oEmbed answer");
        }
        return new VideoSource.Info(data.get("title").toString(),
                data.get("author_name") == null ? null : data.get("author_name").toString(), published,
                data.get("thumbnail_url") == null ? null : data.get("thumbnail_url").toString());
    }

    /** How long the video of the watch page is, such as "3:33" or "1:02:05", or null (a live one has no length). */
    public static String durationIn(String page) {
        Matcher matcher = LENGTH.matcher(page);
        int seconds = matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
        if (seconds == 0) {
            return null;
        }
        return seconds < 3600 ? String.format("%d:%02d", seconds / 60, seconds % 60)
                : String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    /** The day of datePublished or uploadDate in the watch page, or null. */
    public static LocalDate publishedIn(String page) {
        Matcher matcher = PUBLISHED.matcher(page);
        if (!matcher.find()) {
            return null;
        }
        try {
            return LocalDate.parse(matcher.group(1));
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
