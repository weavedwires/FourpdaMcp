package ru.daniil4jk.ai.fourpda.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import ru.daniil4jk.ai.fourpda.domain.TopicId;
import ru.daniil4jk.ai.fourpda.service.TopicService;

import java.util.List;
import java.util.Map;

public class GetConversationTool implements McpTool {

    private record Args(String topicId, String postId) {
    }

    private final TopicService service;
    private final ObjectMapper objectMapper;

    public GetConversationTool(TopicService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "get_conversation";
    }

    @Override
    public String description() {
        return "Get the conversation around a post: the post itself plus every post that quotes or " +
                "links to it, recursively (answers to answers). Same post format as get_topic.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchemas.object(Map.of(
                "topicId", ToolSchemas.string("4PDA topic id or topic URL"),
                "postId", ToolSchemas.string("Post number from the markdown output, or 4pda post id (pid)")
        ), List.of("topicId", "postId"));
    }

    @Override
    public String call(Map<String, Object> arguments) {
        Args args = objectMapper.convertValue(arguments, Args.class);
        return service.conversationDocument(TopicId.parse(args.topicId()), args.postId());
    }
}
