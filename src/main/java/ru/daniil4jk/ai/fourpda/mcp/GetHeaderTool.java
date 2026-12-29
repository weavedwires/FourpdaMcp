package ru.daniil4jk.ai.fourpda.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import ru.daniil4jk.ai.fourpda.domain.TopicId;
import ru.daniil4jk.ai.fourpda.service.TopicService;

import java.util.List;
import java.util.Map;

public class GetHeaderTool implements McpTool {

    private record Args(String topicId) {
    }

    private final TopicService service;
    private final ObjectMapper objectMapper;

    public GetHeaderTool(TopicService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "get_header";
    }

    @Override
    public String description() {
        return "Get the pinned header post of a 4PDA topic as markdown (same post format as get_topic).";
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
        return service.headerDocument(TopicId.parse(args.topicId()));
    }
}
