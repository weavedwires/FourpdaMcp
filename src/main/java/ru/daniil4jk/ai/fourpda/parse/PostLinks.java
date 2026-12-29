package ru.daniil4jk.ai.fourpda.parse;

import ru.daniil4jk.ai.fourpda.util.UrlQuery;

import java.net.URI;
import java.util.Map;
import java.util.OptionalLong;

public final class PostLinks {

    private PostLinks() {
    }

    /** Extracts the post id from hrefs like {@code ?act=findpost&pid=123} or {@code ?showtopic=1&view=findpost&p=123}. */
    public static OptionalLong pid(String href) {
        if (href == null || href.isBlank()) {
            return OptionalLong.empty();
        }
        URI uri;
        try {
            uri = URI.create(href.startsWith("//") ? "https:" + href : href);
        } catch (IllegalArgumentException e) {
            return OptionalLong.empty();
        }
        Map<String, String> query = UrlQuery.params(uri.getRawQuery());
        boolean findpost = "findpost".equals(query.get("act")) || "findpost".equals(query.get("view"));
        if (!findpost) {
            return OptionalLong.empty();
        }
        String pid = query.getOrDefault("pid", query.get("p"));
        if (pid == null || !pid.matches("\\d+")) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(Long.parseLong(pid));
    }
}
