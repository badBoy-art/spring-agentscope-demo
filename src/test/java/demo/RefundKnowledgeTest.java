package demo;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import static org.junit.jupiter.api.Assertions.*;

/** 在无外部服务的环境中分别验证关键词检索和向量排名融合。 */
class RefundKnowledgeTest {
    /** 两种检索模式共同使用的退款规则样例，便于比较同一问题的结果。 */
    private final ClassPathResource file = new ClassPathResource("knowledge/refund.md");

    /** 验证仅用关键词时能找到未出库规则，并对无匹配的问题返回明确提示。 */
    @Test
    void offlineSearch() throws IOException {
        var rules = new RefundKnowledge(file, null);
        assertTrue(rules.search("已付款还没发货").startsWith("[refund.md#未出库退款]"));
        assertEquals("未找到相关退款条款", rules.search("发票抬头"));
        assertEquals("未找到相关退款条款", rules.search("包裹寄走了"));
    }

    /** 用可预测的二维向量验证无共同关键词时的召回，以及两路排名融合后的首条结果。 */
    @Test
    void semanticRecallAndRankFusion() throws IOException {
        var rules = new RefundKnowledge(file, text ->
                text.startsWith("[refund.md#已出库退款]") || !text.startsWith("[")
                        ? new double[]{1, 0} : new double[]{0, 1});
        assertTrue(rules.search("包裹寄走了").startsWith("[refund.md#已出库退款]"));
        assertTrue(rules.search("退款").startsWith("[refund.md#已出库退款]"));
    }
}
