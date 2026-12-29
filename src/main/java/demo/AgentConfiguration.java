package demo;

import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.state.JsonFileAgentStateStore;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.subagent.SubagentDeclaration;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AgentConfiguration {
    private final Toolkit toolkit;
    private final AgentSkillRepository skills;
    private final Optional<HikariDataSource> database;
    private final PromptLoader prompts;
    private final String model;
    private final Path workspace;

    AgentConfiguration(Toolkit toolkit, AgentSkillRepository skills, PromptLoader prompts,
            Optional<HikariDataSource> database,
            @Value("${agentscope.model}") String model,
            @Value("${agentscope.workspace}") Path workspace) {
        this.toolkit = toolkit;
        this.skills = skills;
        this.database = database;
        this.prompts = prompts;
        this.model = model;
        this.workspace = workspace;
    }

    @Bean
    HarnessAgent.Builder mainAgent() {
        return builder(new ChatScope(null, null, null), workspace.resolve("default-agent"));
    }

    HarnessAgent.Builder builder(ChatScope scope, Path directory) {
        // 连接池共享，仓库绑定本次会话的租户，避免在单例上切换租户。
        var builder = HarnessAgent.builder().name("main_agent").agentId("main_agent")
                .model(model).workspace(directory.resolve("workspace")).toolkit(toolkit.copy())
                .skillRepository(skills)
                .stateStore(new JsonFileAgentStateStore(directory.resolve("state")))
                .disableFilesystemTools().disableShellTool()
                .sysPrompt(prompts.load("main_agent", scope))
                .subagent(expert(scope, "order_agent", "订单数量、商品销量与物流查询",
                        "order-logistics-analysis", "query_orders", "query_logistics", "query_delivery_time"))
                .subagent(expert(scope, "inventory_agent", "商品名称模糊搜索、库存预警与补货计划",
                        "inventory-restock", "query_inventory", "search_products"))
                .subagent(expert(scope, "finance_agent", "实收金额与退款分析",
                        database.isPresent() ? "finance-analysis" : null, "query_finance"));
        database.ifPresent(pool -> builder.skillRepository(
                new MysqlSkillRepository(pool, scope.tenantId())));
        return builder;
    }

    private SubagentDeclaration expert(ChatScope scope, String id, String domain, String skill, String... tools) {
        return SubagentDeclaration.builder().name(id).description(domain)
                .inlineAgentsBody(prompts.load(id, scope))
                .skills(skill == null ? List.of() : List.of(skill))
                .tools(List.of(tools)).build();
    }
}
