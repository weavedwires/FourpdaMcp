package ru.daniil4jk.ai.fourpda;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

public record ServerConfig(int threads, Duration requestTimeout, Duration cacheTtl, Duration maxRateLimitWait,
                          String proxy, Path cacheDir) {

    public static final int DEFAULT_THREADS = 4;
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(45);
    public static final Duration DEFAULT_CACHE_TTL = Duration.ofMinutes(30);
    public static final Duration DEFAULT_MAX_RATE_LIMIT_WAIT = Duration.ofSeconds(300);
    public static final String DEFAULT_PROXY = "NO_PROXY";

    public static ServerConfig fromEnvironment() {
        return new ServerConfig(
                intSetting("FOURPDA_THREADS", "fourpda.threads", DEFAULT_THREADS),
                Duration.ofSeconds(intSetting("FOURPDA_TIMEOUT_SECONDS", "fourpda.timeoutSeconds",
                        (int) DEFAULT_TIMEOUT.toSeconds())),
                Duration.ofMinutes(intSetting("FOURPDA_CACHE_TTL_MINUTES", "fourpda.cacheTtlMinutes",
                        (int) DEFAULT_CACHE_TTL.toMinutes())),
                Duration.ofSeconds(intSetting("FOURPDA_MAX_WAIT_SECONDS", "fourpda.maxWaitSeconds",
                        (int) DEFAULT_MAX_RATE_LIMIT_WAIT.toSeconds())),
                stringSetting("FOURPDA_PROXY", "fourpda.proxy", DEFAULT_PROXY),
                Path.of(stringSetting("FOURPDA_CACHE_DIR", "fourpda.cacheDir",
                        Path.of(System.getProperty("user.home"), ".cache", "fourpda-mcp").toString()))
        );
    }

    public Optional<InetSocketAddress> proxyAddress() {
        String value = proxy == null ? "" : proxy.trim();
        if (value.isEmpty() || value.equalsIgnoreCase("NO_PROXY") || value.equalsIgnoreCase("none")) {
            return Optional.empty();
        }
        URI uri = URI.create(value.contains("://") ? value : "http://" + value);
        if (uri.getScheme() != null && !uri.getScheme().equalsIgnoreCase("http")) {
            throw new IllegalArgumentException("only http proxy is supported, got " + value);
        }
        if (uri.getHost() == null) {
            throw new IllegalArgumentException("no host in proxy " + value);
        }
        int port = uri.getPort() > 0 ? uri.getPort() : 8080;
        return Optional.of(new InetSocketAddress(uri.getHost(), port));
    }

    public ServerConfig {
        if (threads < 1) {
            throw new IllegalArgumentException("threads must be >= 1, got " + threads);
        }
    }

    private static int intSetting(String envName, String propertyName, int fallback) {
        String raw = stringSetting(envName, propertyName, null);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return Integer.parseInt(raw.trim());
    }

    private static String stringSetting(String envName, String propertyName, String fallback) {
        String raw = System.getenv(envName);
        if (raw == null || raw.isBlank()) {
            raw = System.getProperty(propertyName);
        }
        return raw == null || raw.isBlank() ? fallback : raw.trim();
    }
}
