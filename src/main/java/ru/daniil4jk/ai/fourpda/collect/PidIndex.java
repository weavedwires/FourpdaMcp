package ru.daniil4jk.ai.fourpda.collect;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.daniil4jk.ai.fourpda.fetch.ParallelPageLoader;
import ru.daniil4jk.ai.fourpda.store.TopicStore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Post id <-> post number map of a single topic.
 *
 * The printer view has no post ids and the regular view has them only 20 posts
 * per page, so the map is filled the regular way:
 * {@code index ?showtopic=...&st=...} for every page, or
 * {@code index ?act=findpost&pid=...} for one unknown id (returns the page with
 * 20 pairs at once). The pinned first post is shown on every page under the
 * number of the page start, so its id is forced back to number 1. Pairs are
 * kept in the topic's sqlite cache, so a later run starts with the full map.
 */
public class PidIndex {

    private static final Logger log = LoggerFactory.getLogger(PidIndex.class);
    private static final String TOPIC_BASE = "https://4pda.to/forum/index.php?showtopic=";
    private static final String FIND_POST = "https://4pda.to/forum/index.php?act=findpost&pid=";
    private static final int PAGE_STEP = 20;

    private final ParallelPageLoader loader;
    private final int topicId;
    private final TopicStore store;
    private final Map<Long, Integer> byPid = new ConcurrentHashMap<>();
    private final Map<Integer, Long> byNumber = new ConcurrentHashMap<>();
    private final Set<Long> missing = ConcurrentHashMap.newKeySet();
    private volatile long pinnedPid = -1;
    private volatile boolean complete;

    public PidIndex(ParallelPageLoader loader, int topicId, TopicStore store) {
        this.loader = loader;
        this.topicId = topicId;
        this.store = store;
    }

    public boolean isComplete() {
        return complete;
    }

    public OptionalInt numberFor(long pid) {
        Integer number = byPid.get(pid);
        if (number != null) {
            return OptionalInt.of(number);
        }
        OptionalInt stored = store.numberByPid(pid);
        if (stored.isPresent()) {
            remember(pid, stored.getAsInt());
            return stored;
        }
        if (missing.contains(pid) || complete) {
            return OptionalInt.empty();
        }
        ensurePinned();
        Optional<String> html = loader.load(FIND_POST + pid);
        if (html.isEmpty()) {
            missing.add(pid);
            return OptionalInt.empty();
        }
        Map<Long, Integer> pairs = parsePairs(html.get());
        if (pairs.isEmpty()) {
            missing.add(pid);
            return OptionalInt.empty();
        }
        merge(pairs);
        number = byPid.get(pid);
        if (number == null) {
            missing.add(pid);
            return OptionalInt.empty();
        }
        return OptionalInt.of(number);
    }

    public OptionalLong pidForNumber(int number) {
        Long pid = byNumber.get(number);
        if (pid != null) {
            return OptionalLong.of(pid);
        }
        OptionalLong stored = store.pidByNumber(number);
        stored.ifPresent(value -> remember(value, number));
        return stored;
    }

    /** Number of a post that came from a regular page: displayed number except the pinned post, which is #1. */
    public int numberForEntry(long pid, int displayedNumber) {
        if (pid <= 0) {
            return displayedNumber;
        }
        if (pinnedPid <= 0) {
            ensurePinned();
        }
        return pid == pinnedPid ? 1 : displayedNumber;
    }

    public void fillFor(Collection<Long> pids) {
        if (complete) {
            return;
        }
        ensurePinned();
        List<Long> unknown = pids.stream()
                .filter(pid -> !byPid.containsKey(pid) && !missing.contains(pid))
                .distinct()
                .toList();
        if (unknown.isEmpty()) {
            return;
        }
        List<String> urls = unknown.stream().map(pid -> FIND_POST + pid).toList();
        List<Optional<String>> pages = loader.loadAll(urls);
        for (int i = 0; i < unknown.size(); i++) {
            if (pages.get(i).isEmpty()) {
                missing.add(unknown.get(i));
                continue;
            }
            Map<Long, Integer> pairs = parsePairs(pages.get(i).get());
            if (pairs.isEmpty()) {
                missing.add(unknown.get(i));
                continue;
            }
            merge(pairs);
            if (!byPid.containsKey(unknown.get(i))) {
                missing.add(unknown.get(i));
            }
        }
    }

    public void fillAll(int totalPosts) {
        if (store.idCount() >= totalPosts) {
            Map<Long, Integer> stored = store.ids();
            if (stored.size() >= totalPosts) {
                stored.forEach(this::remember);
                complete = true;
                log.info("pid index for topic {}: {} ids from cache", topicId, byPid.size());
                return;
            }
        }
        ensurePinned();
        List<String> urls = new ArrayList<>();
        for (int offset = PAGE_STEP; offset <= totalPosts; offset += PAGE_STEP) {
            urls.add(TOPIC_BASE + topicId + "&st=" + offset);
        }
        int loaded = 0;
        List<Optional<String>> pages = loader.loadAll(urls);
        for (Optional<String> page : pages) {
            if (page.isEmpty()) {
                continue;
            }
            loaded++;
            merge(parsePairs(page.get()));
        }
        if (loaded < pages.size()) {
            log.warn("pid index for topic {}: {} of {} pages loaded", topicId, loaded, pages.size());
        }
        complete = true;
        log.info("pid index for topic {}: {} ids from {} pages", topicId, byPid.size(), loaded);
    }

    private void ensurePinned() {
        if (pinnedPid > 0) {
            return;
        }
        synchronized (this) {
            if (pinnedPid > 0) {
                return;
            }
            OptionalLong stored = store.pidByNumber(1);
            if (stored.isPresent()) {
                pinnedPid = stored.getAsLong();
                remember(pinnedPid, 1);
                return;
            }
            loader.load(TOPIC_BASE + topicId).ifPresent(html -> merge(parsePairs(html)));
        }
    }

    private void merge(Map<Long, Integer> pairs) {
        if (pinnedPid < 0) {
            pairs.entrySet().stream()
                    .filter(entry -> entry.getValue() == 1)
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .ifPresent(pid -> pinnedPid = pid);
        }
        long pinned = pinnedPid;
        Map<Long, Integer> corrected = new HashMap<>();
        pairs.forEach((pid, number) -> corrected.put(pid, pid == pinned ? 1 : number));
        corrected.forEach(this::remember);
        store.saveIds(corrected);
    }

    private void remember(long pid, int number) {
        byPid.put(pid, number);
        byNumber.putIfAbsent(number, pid);
    }

    private static Map<Long, Integer> parsePairs(String html) {
        Document document = Jsoup.parse(html);
        Map<Long, Integer> pairs = new LinkedHashMap<>();
        for (Element block : document.select("div[data-post]")) {
            String rawPid = block.attr("data-post");
            if (!rawPid.matches("\\d+")) {
                continue;
            }
            Element dateEl = block.selectFirst("span.post_date");
            if (dateEl == null) {
                continue;
            }
            Element link = dateEl.selectFirst("a");
            if (link == null) {
                continue;
            }
            String rawNumber = link.text().replace("#", "").trim();
            if (!rawNumber.matches("\\d+")) {
                continue;
            }
            pairs.put(Long.parseLong(rawPid), Integer.parseInt(rawNumber));
        }
        return pairs;
    }
}
