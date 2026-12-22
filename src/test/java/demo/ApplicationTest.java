package demo;

import io.agentscope.harness.agent.HarnessAgent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "agentscope.workspace=target/test-workspace")
class ApplicationTest {
    @Test
    void searchesProducts(@Autowired BusinessTools tools) {
        assertEquals("无线机械键盘剩 6 件，无线鼠标剩 25 件", tools.searchProducts(" 无线 "));
        assertEquals("USB 数据线剩 32 件", tools.searchProducts("usb"));
        assertEquals("未找到匹配的商品。", tools.searchProducts("电视"));
        assertEquals("请提供商品名称关键词。", tools.searchProducts("  "));
        assertEquals("请提供商品名称关键词。", tools.searchProducts(null));
    }

    @Test
    void buildsAgent(@Autowired HarnessAgent.Builder builder, @Autowired BusinessTools tools) {
        assertTrue(tools.finance().contains("1700"));
        try (var agent = builder.build()) {
            assertNotNull(agent);
        }
    }
}
