package ru.daniil4jk.ai.fourpda.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.daniil4jk.ai.fourpda.collect.PidIndex;
import ru.daniil4jk.ai.fourpda.collect.TopicDownloader;
import ru.daniil4jk.ai.fourpda.domain.Post;
import ru.daniil4jk.ai.fourpda.domain.TopicDump;
import ru.daniil4jk.ai.fourpda.domain.TopicHeader;
import ru.daniil4jk.ai.fourpda.domain.TopicId;
import ru.daniil4jk.ai.fourpda.fetch.ParallelPageLoader;
import ru.daniil4jk.ai.fourpda.parse.HtmlToMarkdown;
import ru.daniil4jk.ai.fourpda.parse.PageViewMethod;
import ru.daniil4jk.ai.fourpda.parse.RawEntry;
import ru.daniil4jk.ai.fourpda.render.TopicMarkdownRenderer;
import ru.daniil4jk.ai.fourpda.store.TopicStore;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Four tools of the server: header, single post, whole topic, conversation
 * around a post. Every post fetched on the way is written into the topic's
 * sqlite cache, and the cache is consulted before the network.
 */
public class TopicService {

    private static final Logger log = LoggerFactory.getLogger(TopicService.class);

    private record CacheEntry(TopicDump dump, long createdAt) {
    }

    private final ParallelPageLoader loader;
    private final TopicDownloader downloader;
    private final TopicMarkdownRenderer renderer = new TopicMarkdownRenderer();
    private final PageViewMethod pageMethod = new PageViewMethod();
    private final Path cacheDir;
    private final Map<Integer, TopicStore> stores = new ConcurrentHashMap<>();
    private final Map<Integer, PidIndex> indexes = new ConcurrentHashMap<>();
    private final Map<Integer, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Duration cacheTtl;

    public TopicService(ParallelPageLoader loader, Duration cacheTtl, Path cacheDir) {
        this.loader = loader;
        this.downloader = new TopicDownloader(loader);
        this.cacheTtl = cacheTtl;
        this.cacheDir = cacheDir;
    }

    public String headerDocument(TopicId topicId) {
        TopicStore store = store(topicId);
        Optional<String> title = store.meta("title");
        if (title.isPresent()) {
            Optional<TopicStore.PostRecord> cached = store.byNumber(1);
            if (cached.isPresent()) {
                return renderer.renderDocument(title.get(), List.of(fromStore(cached.get())));
            }
        }
        TopicDownloader.TopicStart start = downloader.open(topicId)
                .orElseThrow(() -> unavailable(topicId));
        List<RawEntry> entries = pageMethod.parse(start.html());
        List<Post> posts = recordPage(entries, index(topicId), store);
        Post header = findNumber(posts, 1)
                .orElseThrow(() -> new IllegalStateException("header post not found in topic " + topicId.value()));
        store.setMeta("title", start.header().title());
        store.setMeta("forum", String.valueOf(start.header().forumId()));
        return renderer.renderDocument(start.header().title(), List.of(header));
    }

    public String postDocument(TopicId topicId, List<String> postRefs) {
        List<String> blocks = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String postRef : postRefs) {
            Optional<Post> post = findPost(topicId, postRef);
            if (post.isPresent()) {
                blocks.add(renderer.renderPost(post.get()));
            } else {
                missing.add(postRef);
            }
        }
        if (blocks.isEmpty()) {
            throw new IllegalArgumentException("posts " + postRefs + " not found in topic " + topicId.value());
        }
        String document = String.join("\n\n", blocks);
        if (!missing.isEmpty()) {
            document += "\n\n(not found: " + String.join(", ", missing) + ")";
        }
        return document;
    }

    private Optional<Post> findPost(TopicId topicId, String postRef) {
        long value = parsePostRef(postRef);
        TopicStore store = store(topicId);
        if (value >= 1 && value <= Integer.MAX_VALUE) {
            Optional<TopicStore.PostRecord> cached = store.byNumber((int) value);
            if (cached.isPresent()) {
                return Optional.of(fromStore(cached.get()));
            }
        }
        Optional<TopicStore.PostRecord> cachedByPid = store.byPid(value);
        if (cachedByPid.isPresent()) {
            return Optional.of(fromStore(cachedByPid.get()));
        }
        PidIndex index = index(topicId);
        if (value >= 1 && value <= Integer.MAX_VALUE) {
            Optional<List<RawEntry>> entries = downloader.pageByNumber(topicId, (int) value);
            if (entries.isPresent()) {
                List<Post> posts = recordPage(entries.get(), index, store);
                Optional<Post> post = findNumber(posts, (int) value);
                if (post.isPresent()) {
                    return post;
                }
            }
        }
        Optional<List<RawEntry>> entries = downloader.pageByPid(topicId, value);
        if (entries.isEmpty()) {
            return Optional.empty();
        }
        List<Post> posts = recordPage(entries.get(), index, store);
        for (int i = 0; i < entries.get().size(); i++) {
            if (entries.get().get(i).pid() == value) {
                return Optional.of(posts.get(i));
            }
        }
        return Optional.empty();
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

    public String cacheTopic(TopicId topicId) {
        long started = System.currentTimeMillis();
        TopicDump dump = downloadFresh(topicId);
        TopicStore store = store(topicId);
        return "Cached topic " + topicId.value() + " \"" + dump.header().title() + "\": "
                + dump.posts().size() + " posts, " + store.idCount() + " ids, " + store.linkCount()
                + " links in " + (System.currentTimeMillis() - started) / 1000 + " s";
    }

    private synchronized TopicDump dump(TopicId topicId) {
        CacheEntry entry = cache.get(topicId.value());
        if (entry != null && System.currentTimeMillis() - entry.createdAt() < cacheTtl.toMillis()) {
            return entry.dump();
        }
        TopicStore store = store(topicId);
        Optional<TopicDump> stored = fromStore(store);
        if (stored.isPresent()) {
            cache.put(topicId.value(), new CacheEntry(stored.get(), System.currentTimeMillis()));
            log.info("topic {} loaded from cache: {} posts", topicId.value(), stored.get().posts().size());
            return stored.get();
        }
        return downloadFresh(topicId);
    }

    private synchronized TopicDump downloadFresh(TopicId topicId) {
        TopicStore store = store(topicId);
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
        List<TopicStore.PostRecord> records = new ArrayList<>(posts.size());
        for (Post post : posts) {
            OptionalLong pid = index.pidForNumber(post.number());
            if (pid.isPresent()) {
                records.add(toRecord(pid.getAsLong(), post));
            }
        }
        store.savePosts(records);
        if (records.size() == posts.size()) {
            store.setMeta("title", start.header().title());
            store.setMeta("forum", String.valueOf(start.header().forumId()));
            store.setMeta("total", String.valueOf(posts.size()));
            store.setMeta("saved_at", String.valueOf(System.currentTimeMillis()));
        } else {
            log.warn("topic {}: {} of {} posts have an id, cache snapshot not marked complete",
                    topicId.value(), records.size(), posts.size());
        }
        TopicDump dump = new TopicDump(start.header(), posts);
        cache.put(topicId.value(), new CacheEntry(dump, System.currentTimeMillis()));
        log.info("topic {} loaded: {} posts in {} ms", topicId.value(), posts.size(),
                System.currentTimeMillis() - started);
        return dump;
    }

    private Optional<TopicDump> fromStore(TopicStore store) {
        Optional<String> title = store.meta("title");
        Optional<String> forum = store.meta("forum");
        Optional<String> total = store.meta("total");
        Optional<String> savedAt = store.meta("saved_at");
        if (title.isEmpty() || forum.isEmpty() || total.isEmpty() || savedAt.isEmpty()) {
            return Optional.empty();
        }
        if (System.currentTimeMillis() - Long.parseLong(savedAt.get()) > cacheTtl.toMillis()) {
            return Optional.empty();
        }
        int expected = Integer.parseInt(total.get());
        List<TopicStore.PostRecord> records = store.all();
        if (records.size() != expected) {
            return Optional.empty();
        }
        List<Post> posts = new ArrayList<>(records.size());
        for (int i = 0; i < records.size(); i++) {
            TopicStore.PostRecord record = records.get(i);
            if (record.number() != i + 1) {
                return Optional.empty();
            }
            posts.add(fromStore(record));
        }
        return Optional.of(new TopicDump(new TopicHeader(title.get(), Integer.parseInt(forum.get())), posts));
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

    private List<Post> recordPage(List<RawEntry> entries, PidIndex index, TopicStore store) {
        List<Post> posts = new ArrayList<>(entries.size());
        List<TopicStore.PostRecord> records = new ArrayList<>(entries.size());
        for (RawEntry raw : entries) {
            int number = index.numberForEntry(raw.pid(), raw.number());
            Post post = toPost(raw, number, index);
            posts.add(post);
            if (raw.pid() > 0) {
                records.add(toRecord(raw.pid(), post));
            }
        }
        store.savePosts(records);
        return posts;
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

    private static Optional<Post> findNumber(List<Post> posts, int number) {
        return posts.stream().filter(post -> post.number() == number).findFirst();
    }

    private static TopicStore.PostRecord toRecord(long pid, Post post) {
        return new TopicStore.PostRecord(pid, post.number(), post.author(), post.date(), post.markdown(),
                post.references());
    }

    private static Post fromStore(TopicStore.PostRecord record) {
        return new Post(record.number(), record.author(), record.date(), record.text(), record.references());
    }

    private TopicStore store(TopicId topicId) {
        return stores.computeIfAbsent(topicId.value(), value -> TopicStore.open(cacheDir, value));
    }

    private PidIndex index(TopicId topicId) {
        return indexes.computeIfAbsent(topicId.value(), value -> new PidIndex(loader, value, store(topicId)));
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
