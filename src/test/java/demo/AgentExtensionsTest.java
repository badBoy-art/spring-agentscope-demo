package demo;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.skill.repository.FileSystemSkillRepository;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.harness.agent.HarnessAgent;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

/** 验证专家可用的技能和工具范围，直接调用工具以隔离聊天模型的影响。 */
@SpringBootTest(properties = "agentscope.workspace=target/test-workspace")
class AgentExtensionsTest {
    /** Spring 提供的 Agent 构建器，用来提取真实的专家声明与工厂。 */
    @Autowired HarnessAgent.Builder builder;

    /** 测试期间隔离子 Agent 文件和状态的临时目录。 */
    @TempDir Path workspace;

    /**
     * 验证本地技能可发现，且库存专家能查询库存但无法调用物流工具。
     *
     * @param repository 启动时注册的文件技能仓库
     */
    @Test
    void loadsBusinessSkills(@Autowired FileSystemSkillRepository repository) {
        assertTrue(repository.getAllSkillNames().containsAll(
                List.of("inventory-restock", "order-logistics-analysis")));
        var inventory = builder.buildSubagentEntries(workspace).stream()
                .filter(entry -> entry.name().equals("inventory_agent")).findFirst().orElseThrow();
        assertEquals(List.of("inventory-restock"), inventory.declaration().getSkills());
        try (var agent = (HarnessAgent) inventory.factory().create(context())) {
            assertNotNull(agent.getToolkit().getTool("load_skill_through_path"));
            assertNotNull(agent.getToolkit().getTool("query_inventory"));
            assertNull(agent.getToolkit().getTool("query_logistics"));
        }
    }

    /** 开启 MCP 联调时验证订单专家能查询运输中、已签收及不存在的订单。 */
    @Test
    @EnabledIfSystemProperty(named = "mcp.logistics.enabled", matches = "true")
    void orderExpertCallsLogistics() {
        var order = builder.buildSubagentEntries(workspace).stream()
                .filter(entry -> entry.name().equals("order_agent")).findFirst().orElseThrow();
        assertEquals(List.of("order-logistics-analysis"), order.declaration().getSkills());
        try (var agent = (HarnessAgent) order.factory().create(context())) {
            assertTrue(call(agent, "query_logistics", "10001").contains("上海转运中心"));
            assertTrue(call(agent, "query_delivery_time", "10001").contains("预计明日下午"));
            assertTrue(call(agent, "query_logistics", "10002").contains("已签收"));
            assertTrue(call(agent, "query_logistics", "99999").contains("未找到"));
        }
    }

    /** 直接调用财务专家的退款工具，检查错误码命中条款且保留出处。 */
    @Test
    void financeRetrievesRefundRules() {
        var finance = builder.buildSubagentEntries(workspace).stream()
                .filter(entry -> entry.name().equals("finance_agent")).findFirst().orElseThrow();
        try (var agent = (HarnessAgent) finance.factory().create(context())) {
            var tool = agent.getToolkit().getTool("search_refund_policy");
            var param = ToolCallParam.builder().input(Map.of("question", "RF_409")).build();
            var result = tool.callAsync(param).block(Duration.ofSeconds(5));
            assertTrue(((TextBlock) result.getOutput().getFirst()).getText().contains("[refund.md#重复申请]"));
        }
    }

    /** 创建测试用户的固定会话上下文，供各专家工厂实例化 Agent。 */
    private RuntimeContext context() {
        return RuntimeContext.builder().sessionId("demo-test").userId("tester").build();
    }

    /**
     * 给物流工具传入订单编号并在超时前提取首个文本结果。
     *
     * @param agent 持有物流工具的订单专家
     * @param name 要执行的工具名称
     * @param orderNo 用于验证物流状态的样例订单编号
     */
    private String call(HarnessAgent agent, String name, String orderNo) {
        var param = ToolCallParam.builder().input(Map.of("orderNo", orderNo)).build();
        var result = agent.getToolkit().getTool(name).callAsync(param).block(Duration.ofSeconds(10));
        assertNotNull(result);
        return ((TextBlock) result.getOutput().getFirst()).getText();
    }
}
