package ru.daniil4jk.ai.fourpda.domain;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record TopicId(int value) {

    private static final Pattern HTML_TOPIC = Pattern.compile("[?&]t(\\d+)\\.html");

    public static TopicId parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("topic id is empty");
        }
        String text = raw.trim();
        if (text.matches("\\d+")) {
            return new TopicId(Integer.parseInt(text));
        }
        URI uri = URI.create(text.startsWith("http") ? text : "https://" + text);
        String showtopic = queryParam(uri.getRawQuery(), "showtopic");
        if (showtopic != null && showtopic.matches("\\d+")) {
            return new TopicId(Integer.parseInt(showtopic));
        }
        Matcher matcher = HTML_TOPIC.matcher(uri.toString());
        if (matcher.find()) {
            return new TopicId(Integer.parseInt(matcher.group(1)));
        }
        throw new IllegalArgumentException("no topic id in " + raw);
    }

    private static String queryParam(String rawQuery, String name) {
        if (rawQuery == null) {
            return null;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String key = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
            if (!key.equals(name)) {
                continue;
            }
            return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
        }
        return null;
    }
}
