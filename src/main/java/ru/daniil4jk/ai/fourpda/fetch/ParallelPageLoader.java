package ru.daniil4jk.ai.fourpda.fetch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Fixed pool of worker threads: every page request runs on the pool, the number
 * of threads is the only pacing knob — no sleeps anywhere. Pages that failed
 * (rate limit, IO error) are requested again in the next pass.
 */
public class ParallelPageLoader implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ParallelPageLoader.class);
    private static final int PASSES = 3;

    private final PageFetcher fetcher;
    private final ExecutorService executor;
    private final int threads;
    private final RetryGate gate;

    public ParallelPageLoader(PageFetcher fetcher, int threads, RetryGate gate) {
        this.fetcher = fetcher;
        this.threads = threads;
        this.gate = gate;
        this.executor = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "fourpda-fetch");
            thread.setDaemon(true);
            return thread;
        });
    }

    public int threads() {
        return threads;
    }

    public String rateLimitNote() {
        return gate.note();
    }

    public Optional<String> load(String url) {
        for (int pass = 0; pass < PASSES; pass++) {
            Optional<String> page = fetcher.get(url);
            if (page.isPresent()) {
                return page;
            }
        }
        return Optional.empty();
    }

    public List<Optional<String>> loadAll(List<String> urls) {
        List<Optional<String>> results = new ArrayList<>(urls.size());
        for (int i = 0; i < urls.size(); i++) {
            results.add(Optional.empty());
        }
        List<Integer> pending = new ArrayList<>();
        for (int i = 0; i < urls.size(); i++) {
            pending.add(i);
        }
        for (int pass = 0; pass < PASSES && !pending.isEmpty(); pass++) {
            if (pass > 0) {
                log.info("retrying {} pages (pass {}/{})", pending.size(), pass + 1, PASSES);
            }
            List<Future<Optional<String>>> futures = new ArrayList<>(pending.size());
            for (int index : pending) {
                String url = urls.get(index);
                futures.add(executor.submit(() -> fetcher.get(url)));
            }
            List<Integer> failed = new ArrayList<>();
            for (int i = 0; i < pending.size(); i++) {
                Optional<String> page = await(futures.get(i), urls.get(pending.get(i)));
                results.set(pending.get(i), page);
                if (page.isEmpty()) {
                    failed.add(pending.get(i));
                }
            }
            pending = failed;
        }
        return results;
    }

    private Optional<String> await(Future<Optional<String>> future, String url) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException e) {
            log.warn("failed to load {}: {}", url, e.getCause().toString());
            return Optional.empty();
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
