package ru.daniil4jk.ai.fourpda.domain;

import java.util.List;

public record TopicDump(TopicHeader header, List<Post> posts) {
}
