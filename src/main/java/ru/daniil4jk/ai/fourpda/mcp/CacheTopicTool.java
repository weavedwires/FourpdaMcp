package ru.daniil4jk.ai.fourpda.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import ru.daniil4jk.ai.fourpda.domain.TopicId;
import ru.daniil4jk.ai.fourpda.service.TopicService;

import java.util.List;
import java.util.Map;

public class CacheTopicTool implements McpTool {

    private record Args(String topicId) {
    }

    private final TopicService service;
    private final ObjectMapper objectMapper;

    public CacheTopicTool(TopicService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "cache_topic";
    }

    @Override
    public String description() {
        return "Download the whole topic into the local cache (sqlite) without returning the markdown. " +
                "Call it if you plan many requests to this topic, and especially if you plan to explore " +
                "conversations: one full fetch makes get_post, get_topic and get_conversation answer from " +
                "the database with the reference graph already stored.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchemas.object(
                Map.of("topicId", ToolSchemas.string("4PDA topic id or topic URL")),
                List.of("topicId"));
    }

    @Override
    public String call(Map<String, Object> arguments) {
        Args args = objectMapper.convertValue(arguments, Args.class);
        return service.cacheTopic(TopicId.parse(args.topicId()));
    }
}
