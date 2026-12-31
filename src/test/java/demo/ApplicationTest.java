package demo;

import io.agentscope.harness.agent.HarnessAgent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

/** 验证应用上下文可以装配业务工具并创建主 Agent。 */
@SpringBootTest(properties = "agentscope.workspace=target/test-workspace")
class ApplicationTest {
    /**
     * 覆盖关键词去空白、忽略大小写、无匹配和缺少输入等商品查询场景。
     *
     * @param tools 从应用上下文注入的业务工具
     */
    @Test
    void searchesProducts(@Autowired BusinessTools tools) {
        assertEquals("无线机械键盘剩 6 件，无线鼠标剩 25 件", tools.searchProducts(" 无线 "));
        assertEquals("USB 数据线剩 32 件", tools.searchProducts("usb"));
        assertEquals("未找到匹配的商品。", tools.searchProducts("电视"));
        assertEquals("请提供商品名称关键词。", tools.searchProducts("  "));
        assertEquals("请提供商品名称关键词。", tools.searchProducts(null));
    }

    /**
     * 检查演示财务数据及主 Agent 构建流程，无需请求真实聊天模型。
     *
     * @param builder 默认作用域的主 Agent 构建器
     * @param tools 用于核对演示数据的业务工具
     */
    @Test
    void buildsAgent(@Autowired HarnessAgent.Builder builder, @Autowired BusinessTools tools) {
        assertTrue(tools.finance().contains("1700"));
        try (var agent = builder.build()) {
            assertNotNull(agent);
        }
    }
}
