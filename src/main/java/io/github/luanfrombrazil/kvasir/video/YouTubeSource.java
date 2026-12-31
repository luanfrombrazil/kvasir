package io.github.luanfrombrazil.kvasir.video;

import io.github.luanfrombrazil.kvasir.net.Http;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

/** The data of a YouTube video from the network: oEmbed for title, channel and thumbnail; the page for the date. */
public final class YouTubeSource implements VideoSource {

    @Override
    public Info fetch(String url) throws IOException {
        if (!YouTube.isVideo(url)) {
            throw new IOException("Not a YouTube video: " + url);
        }
        String json = new String(get(YouTube.oEmbedUrl(url)), StandardCharsets.UTF_8);
        String page = "";
        try {
            page = new String(get(YouTube.pageUrl(url)), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // the date and the length are a bonus: the video keeps its title and channel without them
        }
        // The page comes now and then without them (another variant of it): asked once more.
        if (YouTube.publishedIn(page) == null || YouTube.durationIn(page) == null) {
            try {
                String again = new String(get(YouTube.pageUrl(url)), StandardCharsets.UTF_8);
                if (YouTube.publishedIn(again) != null || YouTube.durationIn(again) != null) {
                    page = again;
                }
            } catch (IOException ignored) {
                // as it was
            }
        }
        try {
            Info info = YouTube.fromOEmbed(json, YouTube.publishedIn(page));
            return new Info(info.title(), info.channel(), info.published(), info.thumbnailUrl(), YouTube.durationIn(page));
        } catch (RuntimeException e) {
            throw new IOException("Unexpected answer for " + url, e);
        }
    }

    @Override
    public byte[] download(String url) throws IOException {
        return get(url);
    }

    private byte[] get(String url) throws IOException {
        return Http.ok(Http.request(url).header("Accept-Language", "pt-BR,pt;q=0.9").GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
    }
}
