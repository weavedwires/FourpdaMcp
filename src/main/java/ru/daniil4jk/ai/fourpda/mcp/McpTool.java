package ru.daniil4jk.ai.fourpda.mcp;

import java.util.Map;

public interface McpTool {

    String name();

    String description();

    Map<String, Object> inputSchema();

    String call(Map<String, Object> arguments) throws Exception;
}
