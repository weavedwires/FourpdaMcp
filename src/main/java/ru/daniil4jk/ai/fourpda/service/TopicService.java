package ru.daniil4jk.ai.fourpda.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.daniil4jk.ai.fourpda.collect.PidIndex;
import ru.daniil4jk.ai.fourpda.collect.TopicDownloader;
import ru.daniil4jk.ai.fourpda.domain.Post;
import ru.daniil4jk.ai.fourpda.domain.TopicDump;
import ru.daniil4jk.ai.fourpda.domain.TopicId;
import ru.daniil4jk.ai.fourpda.fetch.ParallelPageLoader;
import ru.daniil4jk.ai.fourpda.parse.HtmlToMarkdown;
import ru.daniil4jk.ai.fourpda.parse.PageViewMethod;
import ru.daniil4jk.ai.fourpda.parse.RawEntry;
import ru.daniil4jk.ai.fourpda.render.TopicMarkdownRenderer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Four tools of the server: header, single post, whole topic, conversation around a post. */
public class TopicService {

    private static final Logger log = LoggerFactory.getLogger(TopicService.class);

    private record CacheEntry(TopicDump dump, long createdAt) {
    }

    private final ParallelPageLoader loader;
    private final TopicDownloader downloader;
    private final TopicMarkdownRenderer renderer = new TopicMarkdownRenderer();
    private final PageViewMethod pageMethod = new PageViewMethod();
    private final Map<Integer, PidIndex> indexes = new ConcurrentHashMap<>();
    private final Map<Integer, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Duration cacheTtl;

    public TopicService(ParallelPageLoader loader, Duration cacheTtl) {
        this.loader = loader;
        this.downloader = new TopicDownloader(loader);
        this.cacheTtl = cacheTtl;
    }

    public String headerDocument(TopicId topicId) {
        TopicDownloader.TopicStart start = downloader.open(topicId)
                .orElseThrow(() -> unavailable(topicId));
        RawEntry header = pageMethod.parse(start.html()).stream()
                .filter(entry -> entry.number() == 1)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("header post not found in topic " + topicId.value()));
        Post post = toPost(header, 1, index(topicId));
        return renderer.renderDocument(start.header().title(), List.of(post));
    }

    public String postDocument(TopicId topicId, String postRef) {
        long value = parsePostRef(postRef);
        PidIndex index = index(topicId);
        if (value >= 1 && value <= Integer.MAX_VALUE) {
            Optional<RawEntry> byNumber = downloader.postByNumber(topicId, (int) value);
            if (byNumber.isPresent()) {
                return renderer.renderPost(toPost(byNumber.get(), (int) value, index));
            }
        }
        RawEntry byPid = downloader.postByPid(topicId, value)
                .orElseThrow(() -> new IllegalArgumentException(
                        "post " + postRef + " not found in topic " + topicId.value()));
        int number = index.numberFor(value)
                .orElseThrow(() -> new IllegalStateException("cannot resolve number of post id " + value));
        return renderer.renderPost(toPost(byPid, number, index));
    }

    public String topicDocument(TopicId topicId) {
        TopicDump dump = dump(topicId);
        return renderer.renderDocument(dump.header().title(), dump.posts());
    }

    public String conversationDocument(TopicId topicId, String postRef) {
        TopicDump dump = dump(topicId);
        int target = resolveNumber(dump, topicId, postRef);
        List<Post> posts = ConversationSolver.collect(dump.posts(), target);
        return renderer.renderDocument(dump.header().title(), posts);
    }

    private synchronized TopicDump dump(TopicId topicId) {
        CacheEntry entry = cache.get(topicId.value());
        if (entry != null && System.currentTimeMillis() - entry.createdAt() < cacheTtl.toMillis()) {
            return entry.dump();
        }
        long started = System.currentTimeMillis();
        TopicDownloader.TopicStart start = downloader.open(topicId)
                .orElseThrow(() -> unavailable(topicId));
        List<RawEntry> entries = downloader.collectAll(start, topicId);
        if (entries.isEmpty()) {
            throw new IllegalStateException("nothing parsed in topic " + topicId.value());
        }
        PidIndex index = index(topicId);
        index.fillAll(entries.size());
        List<Post> posts = new ArrayList<>(entries.size());
        for (RawEntry raw : entries) {
            posts.add(toPost(raw, raw.number(), index));
        }
        TopicDump dump = new TopicDump(start.header(), posts);
        cache.put(topicId.value(), new CacheEntry(dump, System.currentTimeMillis()));
        log.info("topic {} loaded: {} posts in {} ms", topicId.value(), posts.size(),
                System.currentTimeMillis() - started);
        return dump;
    }

    private int resolveNumber(TopicDump dump, TopicId topicId, String postRef) {
        long value = parsePostRef(postRef);
        if (value >= 1 && value <= dump.posts().size()) {
            return (int) value;
        }
        return index(topicId).numberFor(value)
                .orElseThrow(() -> new IllegalArgumentException(
                        "post " + postRef + " not found in topic " + topicId.value()));
    }

    private IllegalStateException unavailable(TopicId topicId) {
        String note = loader.rateLimitNote();
        String message = "topic " + topicId.value() + " is not available";
        return new IllegalStateException(note.isEmpty() ? message : message + " (" + note + ")");
    }

    private Post toPost(RawEntry raw, int number, PidIndex index) {
        index.fillFor(raw.references());
        HtmlToMarkdown markdown = new HtmlToMarkdown(index::numberFor);
        String text = markdown.render(raw.body());
        Set<Integer> references = new LinkedHashSet<>();
        for (long pid : raw.references()) {
            OptionalInt resolved = index.numberFor(pid);
            if (resolved.isPresent()) {
                references.add(resolved.getAsInt());
            }
        }
        return new Post(number, raw.author(), raw.date(), text, references);
    }

    private PidIndex index(TopicId topicId) {
        return indexes.computeIfAbsent(topicId.value(), value -> new PidIndex(loader, value));
    }

    private static long parsePostRef(String postRef) {
        if (postRef == null || postRef.isBlank()) {
            throw new IllegalArgumentException("postId is empty");
        }
        String text = postRef.trim();
        if (text.startsWith("#")) {
            text = text.substring(1);
        }
        if (!text.matches("\\d+")) {
            throw new IllegalArgumentException("postId must be a post number or a post id, got " + postRef);
        }
        return Long.parseLong(text);
    }
}
