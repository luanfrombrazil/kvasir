package io.github.luanfrombrazil.kvasir.net;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * The one way the app goes to the network: a client shared by every source, the same timeouts,
 * and an answer that is not 2xx as an IOException. Depends on nothing.
 */
public final class Http {

    /** Following redirects, with eight seconds to connect. */
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static final Duration ANSWER = Duration.ofSeconds(15);

    private Http() {
    }

    /** A request to this address, with fifteen seconds for the answer. */
    public static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(ANSWER);
    }

    /** The answer, whatever its status; an interruption ends as an IOException. */
    public static <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> body) throws IOException {
        try {
            return CLIENT.send(request, body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }

    /** The body of a 2xx answer; any other status is "HTTP 404 for url". */
    public static <T> T ok(HttpRequest request, HttpResponse.BodyHandler<T> body) throws IOException {
        HttpResponse<T> response = send(request, body);
        if (response.statusCode() / 100 != 2) {
            throw new IOException("HTTP " + response.statusCode() + " for " + request.uri());
        }
        return response.body();
    }
}
