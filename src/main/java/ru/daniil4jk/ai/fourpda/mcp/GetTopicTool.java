package ru.daniil4jk.ai.fourpda.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import ru.daniil4jk.ai.fourpda.domain.TopicId;
import ru.daniil4jk.ai.fourpda.service.TopicService;

import java.util.List;
import java.util.Map;

public class GetTopicTool implements McpTool {

    private record Args(String topicId) {
    }

    private final TopicService service;
    private final ObjectMapper objectMapper;

    public GetTopicTool(TopicService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "get_topic";
    }

    @Override
    public String description() {
        return "Get a whole 4PDA topic as one markdown document: every post as " +
                "`N. **author** hh:mm yyyy.MMM.dd` plus text, with links to other posts replaced by #N.";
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
        return service.topicDocument(TopicId.parse(args.topicId()));
    }
}
