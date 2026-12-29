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

@SpringBootTest(properties = "agentscope.workspace=target/test-workspace")
class AgentExtensionsTest {
    @Autowired HarnessAgent.Builder builder;
    @TempDir Path workspace;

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

    private RuntimeContext context() {
        return RuntimeContext.builder().sessionId("demo-test").userId("tester").build();
    }

    private String call(HarnessAgent agent, String name, String orderNo) {
        var param = ToolCallParam.builder().input(Map.of("orderNo", orderNo)).build();
        var result = agent.getToolkit().getTool(name).callAsync(param).block(Duration.ofSeconds(10));
        assertNotNull(result);
        return ((TextBlock) result.getOutput().getFirst()).getText();
    }
}
