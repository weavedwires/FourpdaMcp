package ru.daniil4jk.ai.fourpda.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import ru.daniil4jk.ai.fourpda.domain.TopicId;
import ru.daniil4jk.ai.fourpda.service.TopicService;

import java.util.List;
import java.util.Map;

public class GetPostTool implements McpTool {

    private record Args(String topicId, List<String> postIds) {
    }

    private final TopicService service;
    private final ObjectMapper objectMapper;

    public GetPostTool(TopicService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "get_post";
    }

    @Override
    public String description() {
        return "Get one or more posts of a 4PDA topic as markdown. postIds is an array of post numbers " +
                "shown in the get_topic/get_post output (e.g. [\"502\", \"503\"]); 4pda post ids (pid from " +
                "findpost links) are accepted too. Posts that cannot be found are listed at the end.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchemas.object(Map.of(
                "topicId", ToolSchemas.string("4PDA topic id or topic URL"),
                "postIds", ToolSchemas.stringArray("Post numbers from the markdown output, or 4pda post ids (pid)")
        ), List.of("topicId", "postIds"));
    }

    @Override
    public String call(Map<String, Object> arguments) {
        Args args = objectMapper.convertValue(arguments, Args.class);
        return service.postDocument(TopicId.parse(args.topicId()), args.postIds());
    }
}
