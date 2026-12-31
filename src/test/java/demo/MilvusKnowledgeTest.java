package demo;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.core.io.ClassPathResource;
import static org.junit.jupiter.api.Assertions.*;

/** 使用本地 BGE 和真实 Milvus 验证退款规则入库及检索。 */
class MilvusKnowledgeTest {
    /** 检查编码维度、口语提问的已出库条款排序和重复申请错误码的检索结果。 */
    @Test
    @EnabledIfSystemProperty(named = "knowledge.integration", matches = "true")
    void retrievesRules() throws Exception {
        try (var model = new BgeEmbedding(Path.of("models/bge"))) {
            assertEquals(512, model.encode("退款").length);
            var store = new MilvusKnowledge("http://localhost:19530", model);
            var rules = new RefundKnowledge(new ClassPathResource("knowledge/refund.md"), null, store);
            String question = "货物已经寄出，怎样把钱拿回来？";
            var hits = store.search(RefundKnowledge.expand(question), "source == \"refund.md\"");
            assertTrue(rules.search(question).startsWith("[refund.md#已出库退款]"));
            assertTrue(hits.keySet().stream().anyMatch(s -> s.contains("#已出库退款")));
            assertTrue(rules.search("RF_409").startsWith("[refund.md#重复申请]"));
        }
    }
}
