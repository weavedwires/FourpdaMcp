package ru.daniil4jk.ai.fourpda.fetch;

import java.util.Optional;

public interface PageFetcher {

    Optional<String> get(String url);
}
