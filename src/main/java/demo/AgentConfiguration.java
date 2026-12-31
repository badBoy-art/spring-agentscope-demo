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

/** 组装主协调员和三个业务专家，按会话分配提示词、工具、技能与状态目录。 */
@Configuration(proxyBeanMethods = false)
public class AgentConfiguration {
    /** 共享工具模板，每个会话复制后再给专家分配可用工具。 */
    private final Toolkit toolkit;

    /** 文件技能仓库，为订单分析和补货等任务提供操作步骤。 */
    private final AgentSkillRepository skills;

    /** 可选的技能库连接池，启用 MySQL 技能时用于创建租户专属仓库。 */
    private final Optional<HikariDataSource> database;

    /** 提示词加载器，创建主协调员和专家时合并适用的提示词。 */
    private final PromptLoader prompts;

    /** AgentScope 模型标识，主协调员发起推理时使用。 */
    private final String model;

    /** 应用工作目录，默认 Agent 的状态和工作文件存放在其子目录。 */
    private final Path workspace;

    /**
     * 保存构建不同会话所需的共享依赖，具体会话创建时再绑定租户。
     *
     * @param toolkit 已注册本地及可选 MCP 工具的模板
     * @param skills 本地文件技能仓库
     * @param prompts 分层提示词加载器
     * @param database 未启用 MySQL 技能时为空
     * @param model 聊天模型标识
     * @param workspace 应用工作目录
     */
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

    /** 提供默认作用域的构建器，供直接注入或测试时创建 Agent。 */
    @Bean
    HarnessAgent.Builder mainAgent() {
        return builder(new ChatScope(null, null, null), workspace.resolve("default-agent"));
    }

    /**
     * 为指定会话配置主协调员、专家和持久化状态，供聊天接口每轮调用。
     *
     * @param scope 决定提示词和技能范围的租户、用户与场景
     * @param directory 本次会话独占的目录，续聊时复用
     */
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
                .subagent(expert(scope, "inventory_agent", "相似商品、商品名称模糊搜索、库存预警与补货计划",
                        "inventory-restock", "query_inventory", "search_products", "similar_products"))
                .subagent(expert(scope, "finance_agent", "实收金额、退款分析与退款规则",
                        database.isPresent() ? "finance-analysis" : null, "query_finance", "search_refund_policy"));
        database.ifPresent(pool -> builder.skillRepository(
                new MysqlSkillRepository(pool, scope.tenantId())));
        return builder;
    }

    /**
     * 声明主协调员可以委派的专家，限制该专家能使用的技能和工具。
     *
     * @param scope 加载专家提示词时使用的会话范围
     * @param id 专家名称，同时用作提示词文件名
     * @param domain 主协调员选择专家时看到的职责说明
     * @param skill 允许使用的技能名，传入 null 时不分配技能
     * @param tools 专家可调用的工具名称列表
     */
    private SubagentDeclaration expert(ChatScope scope, String id, String domain, String skill, String... tools) {
        return SubagentDeclaration.builder().name(id).description(domain)
                .inlineAgentsBody(prompts.load(id, scope))
                .skills(skill == null ? List.of() : List.of(skill))
                .tools(List.of(tools)).build();
    }
}
