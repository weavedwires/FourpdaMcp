package ru.daniil4jk.ai.fourpda.collect;

import ru.daniil4jk.ai.fourpda.domain.TopicHeader;
import ru.daniil4jk.ai.fourpda.domain.TopicId;
import ru.daniil4jk.ai.fourpda.fetch.ParallelPageLoader;
import ru.daniil4jk.ai.fourpda.parse.PageViewMethod;
import ru.daniil4jk.ai.fourpda.parse.PrintViewMethod;
import ru.daniil4jk.ai.fourpda.parse.RawEntry;
import ru.daniil4jk.ai.fourpda.parse.TopicHeaderParser;

import java.util.List;
import java.util.Optional;

/** Fetches topic pages: header, whole topic (printer view, regular view as fallback) and single posts. */
public class TopicDownloader {

    private static final String FIND_POST = "https://4pda.to/forum/index.php?act=findpost&pid=";

    public record TopicStart(TopicHeader header, String html) {
    }

    private final ParallelPageLoader loader;
    private final TopicHeaderParser headerParser = new TopicHeaderParser();
    private final PrintViewMethod printMethod = new PrintViewMethod();
    private final PageViewMethod pageMethod = new PageViewMethod();
    private final TopicCollector collector;

    public TopicDownloader(ParallelPageLoader loader) {
        this.loader = loader;
        this.collector = new TopicCollector(loader);
    }

    public Optional<TopicStart> open(TopicId topicId) {
        return loader.load(pageMethod.url(0, topicId.value(), 0))
                .map(html -> new TopicStart(headerParser.parse(html), html));
    }

    public List<RawEntry> collectAll(TopicStart start, TopicId topicId) {
        List<RawEntry> entries = collector.collect(printMethod, start.header().forumId(), topicId.value());
        if (entries.isEmpty()) {
            entries = collector.collect(pageMethod, start.header().forumId(), topicId.value());
        }
        return entries;
    }

    public Optional<RawEntry> postByNumber(TopicId topicId, int number) {
        int offset = pageOffset(number);
        Optional<String> html = loader.load(pageMethod.url(0, topicId.value(), offset));
        if (html.isEmpty()) {
            return Optional.empty();
        }
        return pageMethod.parse(html.get()).stream()
                .filter(entry -> entry.number() == number)
                .findFirst();
    }

    public Optional<RawEntry> postByPid(TopicId topicId, long pid) {
        Optional<String> html = loader.load(FIND_POST + pid);
        if (html.isEmpty()) {
            return Optional.empty();
        }
        return pageMethod.parse(html.get()).stream()
                .filter(entry -> entry.pid() == pid)
                .findFirst();
    }

    private static int pageOffset(int number) {
        return number <= 1 ? 0 : PageViewMethod.STEP * ((number - 2) / PageViewMethod.STEP);
    }
}
