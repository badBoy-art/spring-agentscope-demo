package demo;

import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.state.JsonFileAgentStateStore;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.subagent.SubagentDeclaration;
import java.nio.file.Path;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AgentConfiguration {
    private final BusinessTools tools;
    private final PromptLoader prompts;
    private final String model;
    private final Path workspace;

    AgentConfiguration(BusinessTools tools, PromptLoader prompts,
            @Value("${agentscope.model}") String model,
            @Value("${agentscope.workspace}") Path workspace) {
        this.tools = tools;
        this.prompts = prompts;
        this.model = model;
        this.workspace = workspace;
    }

    @Bean
    HarnessAgent.Builder mainAgent() {
        return builder(new ChatScope(null, null, null), workspace.resolve("default-agent"));
    }

    HarnessAgent.Builder builder(ChatScope scope, Path directory) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(tools);
        return HarnessAgent.builder().name("main_agent").agentId("main_agent")
                .model(model).workspace(directory.resolve("workspace")).toolkit(toolkit)
                .stateStore(new JsonFileAgentStateStore(directory.resolve("state")))
                .disableFilesystemTools().disableShellTool()
                .sysPrompt(prompts.load("main_agent", scope))
                .subagent(expert(scope, "order_agent", "订单数量与商品销量", "query_orders"))
                .subagent(expert(scope, "inventory_agent", "商品名称模糊搜索、库存及缺货预警",
                        "query_inventory", "search_products"))
                .subagent(expert(scope, "finance_agent", "实收金额与退款分析", "query_finance"));
    }

    private SubagentDeclaration expert(ChatScope scope, String id, String domain, String... tools) {
        return SubagentDeclaration.builder().name(id).description(domain)
                .inlineAgentsBody(prompts.load(id, scope))
                .tools(List.of(tools)).build();
    }
}
