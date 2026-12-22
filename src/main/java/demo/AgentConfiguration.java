package demo;

import io.agentscope.core.tool.Toolkit;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.subagent.SubagentDeclaration;
import java.nio.file.Path;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentConfiguration {
    @Bean
    HarnessAgent.Builder mainAgent(BusinessTools tools,
            @Value("${agentscope.model}") String model,
            @Value("${agentscope.workspace}") Path workspace) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(tools);
        return HarnessAgent.builder().name("main_agent").agentId("main_agent")
                .model(model).workspace(workspace).toolkit(toolkit)
                .disableFilesystemTools().disableShellTool()
                .sysPrompt("""
                    你是业务协调员。必须通过 agent_spawn 将问题分派给对应专家，
                    跨领域时分别委派，等待结果后用中文汇总，注明是演示数据。
                    不要自行调用查询工具或猜测数据。若查询失败，请明确说明。
                    """)
                .subagent(expert("order_agent", "订单数量与商品销量", "query_orders"))
                .subagent(expert("inventory_agent", "商品名称模糊搜索、库存及缺货预警",
                        "query_inventory", "search_products"))
                .subagent(expert("finance_agent", "实收金额与退款分析", "query_finance"));
    }

    private SubagentDeclaration expert(String id, String domain, String... tools) {
        return SubagentDeclaration.builder().name(id).description(domain)
                .inlineAgentsBody("你负责" + domain + "。按需求选择工具：" + String.join("、", tools) + "，缺少必要参数时请追问，仅依据返回的数据回答。")
                .tools(List.of(tools)).build();
    }
}
