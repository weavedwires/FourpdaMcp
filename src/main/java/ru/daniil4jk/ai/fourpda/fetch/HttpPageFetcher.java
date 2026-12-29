package ru.daniil4jk.ai.fourpda.fetch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.time.Duration;
import java.util.Optional;

/**
 * Single HTTP/2 request, no pauses of its own: Cloudflare on 4pda.to lets the
 * request through when it looks like Chrome, while curl on HTTP/1.1 gets 403.
 * Pacing is the thread pool of {@link ParallelPageLoader}; the only wait is the
 * Retry-After deadline of the shared {@link RetryGate}.
 */
public class HttpPageFetcher implements PageFetcher {

    private static final Logger log = LoggerFactory.getLogger(HttpPageFetcher.class);
    private static final Charset WINDOWS_1251 = Charset.forName("windows-1251");
    private static final String USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36";
    private static final long DEFAULT_RETRY_AFTER_SECONDS = 30;

    private final HttpClient client;
    private final Duration timeout;
    private final RetryGate gate;

    public HttpPageFetcher(Duration timeout, RetryGate gate, InetSocketAddress proxy) {
        this.timeout = timeout;
        this.gate = gate;
        HttpClient.Builder builder = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(timeout);
        if (proxy != null) {
            builder.proxy(ProxySelector.of(proxy));
        }
        this.client = builder.build();
    }

    @Override
    public Optional<String> get(String url) {
        if (!gate.awaitPass()) {
            return Optional.empty();
        }
        try {
            HttpResponse<byte[]> response = client.send(request(url), HttpResponse.BodyHandlers.ofByteArray());
            int status = response.statusCode();
            if (status == 200) {
                return Optional.of(new String(response.body(), WINDOWS_1251));
            }
            if (status == 404 || status == 410) {
                return Optional.empty();
            }
            if (status == 429) {
                long retryAfter = retryAfterSeconds(response);
                gate.blockFor(retryAfter, "429 retry-after " + retryAfter + " s");
                log.warn("HTTP 429 for {}, retry-after {} s", url, retryAfter);
            } else {
                log.warn("HTTP {} for {}", status, url);
            }
            return Optional.empty();
        } catch (IOException e) {
            log.warn("IO error for {}: {}", url, e.toString());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    private static long retryAfterSeconds(HttpResponse<?> response) {
        return response.headers().firstValue("retry-after")
                .map(value -> {
                    try {
                        return Long.parseLong(value.trim());
                    } catch (NumberFormatException e) {
                        return DEFAULT_RETRY_AFTER_SECONDS;
                    }
                })
                .orElse(DEFAULT_RETRY_AFTER_SECONDS);
    }

    private HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Upgrade-Insecure-Requests", "1")
                .timeout(timeout)
                .GET()
                .build();
    }
}
