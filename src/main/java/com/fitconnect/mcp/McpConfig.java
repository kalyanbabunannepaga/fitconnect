package com.fitconnect.mcp;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Publishes the gym tools on the MCP endpoint, /mcp. */
@Configuration
public class McpConfig {

    @Bean
    ToolCallbackProvider gymTools(GymMcpTools tools) {
        return MethodToolCallbackProvider.builder().toolObjects(tools).build();
    }
}
