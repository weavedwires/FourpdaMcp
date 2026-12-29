package ru.daniil4jk.ai.fourpda.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import ru.daniil4jk.ai.fourpda.service.TopicService;

import java.time.Duration;
import java.util.List;
import java.util.Map;

public class FourpdaMcpServer {

    private static final Duration TOOL_TIMEOUT = Duration.ofSeconds(900);

    private final TopicService service;
    private final ObjectMapper objectMapper;
    private final McpJsonMapper jsonMapper;

    public FourpdaMcpServer(TopicService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
        this.jsonMapper = new JacksonMcpJsonMapper(objectMapper);
    }

    public McpSyncServer create() {
        var transport = new StdioServerTransportProvider(jsonMapper);
        List<McpTool> tools = List.of(
                new GetHeaderTool(service, objectMapper),
                new GetPostTool(service, objectMapper),
                new GetTopicTool(service, objectMapper),
                new GetConversationTool(service, objectMapper),
                new CacheTopicTool(service, objectMapper)
        );
        return McpServer.sync(transport)
                .serverInfo("fourpda-mcp", "1.0.0")
                .capabilities(McpSchema.ServerCapabilities.builder()
                        .tools(false)
                        .build())
                .requestTimeout(TOOL_TIMEOUT)
                .tools(tools.stream().map(this::specification).toArray(McpServerFeatures.SyncToolSpecification[]::new))
                .build();
    }

    private McpServerFeatures.SyncToolSpecification specification(McpTool tool) {
        var definition = McpSchema.Tool.builder()
                .name(tool.name())
                .description(tool.description())
                .inputSchema(tool.inputSchema())
                .build();
        return new McpServerFeatures.SyncToolSpecification(definition, (exchange, request) -> {
            Map<String, Object> arguments = request.arguments() == null ? Map.of() : request.arguments();
            try {
                return text(tool.call(arguments), false);
            } catch (Exception e) {
                return text("Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), true);
            }
        });
    }

    private McpSchema.CallToolResult text(String text, boolean isError) {
        return McpSchema.CallToolResult.builder()
                .addTextContent(text)
                .isError(isError)
                .build();
    }
}
