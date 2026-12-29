package demo;

import io.agentscope.core.tool.Toolkit;
import io.agentscope.harness.agent.tools.McpServerConfig;
import io.agentscope.harness.agent.tools.McpServerRegistrar;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class McpConfiguration {
    private static final List<String> LOGISTICS = List.of("query_logistics", "query_delivery_time");

    @Bean
    Toolkit businessToolkit(BusinessTools tools,
            @Value("${mcp.logistics.enabled}") boolean enabled,
            @Value("${mcp.logistics.url}") String url) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(tools);
        if (enabled) {
            McpServerConfig server = new McpServerConfig();
            server.setTransport("http");
            server.setUrl(url);
            server.setEnableTools(LOGISTICS);
            server.setInitializationTimeout(Duration.ofSeconds(10));
            server.setTimeout(Duration.ofSeconds(30));
            // 先发现工具，再让各会话和子 Agent 复制并按白名单筛选。
            McpServerRegistrar.register(toolkit, Map.of("logistics", server));
            if (!toolkit.getToolNames().containsAll(LOGISTICS)) {
                throw new IllegalStateException("物流 MCP 注册不完整，请检查服务状态和 LOGISTICS_MCP_URL");
            }
        }
        return toolkit;
    }
}
