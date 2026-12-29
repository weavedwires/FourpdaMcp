package ru.daniil4jk.ai.fourpda.collect;

import org.jsoup.Jsoup;
import ru.daniil4jk.ai.fourpda.fetch.ParallelPageLoader;
import ru.daniil4jk.ai.fourpda.parse.RawEntry;
import ru.daniil4jk.ai.fourpda.parse.ViewParsingMethod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Walks every page of one parsing method and returns posts in forum order with
 * sequential numbers. The pinned first post is repeated at the top of each page
 * and dropped by the author/date/text key.
 */
public class TopicCollector {

    private final ParallelPageLoader loader;

    public TopicCollector(ParallelPageLoader loader) {
        this.loader = loader;
    }

    public List<RawEntry> collect(ViewParsingMethod method, int forumId, int topicId) {
        Optional<String> firstPage = loader.load(method.url(forumId, topicId, 0));
        if (firstPage.isEmpty()) {
            return List.of();
        }
        int lastOffset = method.lastOffset(Jsoup.parse(firstPage.get()));
        List<String> urls = new ArrayList<>();
        for (int offset = method.step(); offset <= lastOffset; offset += method.step()) {
            urls.add(method.url(forumId, topicId, offset));
        }
        List<String> pages = new ArrayList<>(urls.size() + 1);
        pages.add(firstPage.get());
        List<Optional<String>> rest = loader.loadAll(urls);
        for (int i = 0; i < rest.size(); i++) {
            if (rest.get(i).isEmpty()) {
                throw new IllegalStateException("failed to load " + urls.get(i));
            }
            pages.add(rest.get(i).get());
        }
        return toPosts(method, pages);
    }

    private List<RawEntry> toPosts(ViewParsingMethod method, List<String> pages) {
        List<RawEntry> posts = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String html : pages) {
            for (RawEntry raw : method.parse(html)) {
                String key = raw.author() + "|" + raw.date() + "|" + textPrefix(raw);
                if (!seen.add(key)) {
                    continue;
                }
                posts.add(new RawEntry(posts.size() + 1, raw.pid(), raw.author(), raw.date(),
                        raw.body(), raw.references()));
            }
        }
        return posts;
    }

    private static String textPrefix(RawEntry raw) {
        String text = raw.body().text();
        return text.length() <= 200 ? text : text.substring(0, 200);
    }
}
