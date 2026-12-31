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

/** 组装主应用工具集，并按配置接入独立的物流 MCP 服务。 */
@Configuration(proxyBeanMethods = false)
class McpConfiguration {
    /** 订单专家允许使用的物流工具名称，注册后也用它检查服务是否完整。 */
    private static final List<String> LOGISTICS = List.of("query_logistics", "query_delivery_time");

    /**
     * 注册本地查询与检索工具，开启物流联调时额外发现并验证远程工具。
     *
     * @param tools 本地业务查询工具
     * @param knowledge 退款规则检索工具
     * @param products 按商品向量寻找近邻的工具
     * @param enabled 是否在启动时连接物流 MCP 服务
     * @param url 物流 MCP 服务端点，关闭联调时忽略
     */
    @Bean
    Toolkit businessToolkit(BusinessTools tools, RefundKnowledge knowledge, MilvusProducts products,
            @Value("${mcp.logistics.enabled}") boolean enabled,
            @Value("${mcp.logistics.url}") String url) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(tools);
        toolkit.registerTool(knowledge);
        toolkit.registerTool(products);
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
