package io.github.luanfrombrazil.kvasir.video;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;

/** The data of a YouTube video from the network: oEmbed for title, channel and thumbnail; the page for the date. */
public final class YouTubeSource implements VideoSource {

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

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
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("Accept-Language", "pt-BR,pt;q=0.9")
                .GET().build();
        try {
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() / 100 != 2) {
                throw new IOException("HTTP " + response.statusCode() + " for " + url);
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }
}
