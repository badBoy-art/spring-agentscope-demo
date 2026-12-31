package demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

/** 验证来源策略分发、引用保留以及数据库配置的启用状态过滤。 */
class KnowledgeCatalogTest {
    /** 构造模拟的 Markdown 与 FAQ 配置，并解析真实配置库中的 JSON。 */
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * 创建只注册本地文档和内嵌问答策略的测试目录。
     *
     * @param mysql 为 true 时读取本机 test 库，否则使用内置文档
     */
    private KnowledgeCatalog catalog(boolean mysql) {
        return new KnowledgeCatalog(List.of(new MarkdownReader(), new FaqReader()), mapper,
                mysql, "jdbc:mysql://localhost:3306/test", "root", System.getenv("RAG_DB_PASSWORD"));
    }

    /** 验证合并不同来源后，按关键词检索仍能追溯到正确的问题和来源。 */
    @Test
    void combinesSourcesAndPreservesReferences() throws Exception {
        var docs = catalog(false).read(List.of(
                new KnowledgeSource("refund.md", "MARKDOWN", mapper.readTree("{\"file\":\"refund.md\"}")),
                new KnowledgeSource("faq", "FAQ", mapper.readTree("""
                        {"rows":[{"question":"进度查询","answer":"查看原订单售后记录"}]}
                        """))));
        assertEquals(4, docs.size());
        assertEquals("[faq#进度查询] 查看原订单售后记录", docs.getLast().text());
        assertTrue(new RefundKnowledge(docs, null, null).search("进度查询").contains("[faq#进度查询]"));
    }

    /** 检查未知策略和越出知识目录的文件名会被拒绝。 */
    @Test
    void rejectsUnknownOrUnsafeSource() {
        for (String type : List.of("EXCEL", "MARKDOWN")) {
            var source = new KnowledgeSource("demo", type, mapper.createObjectNode().put("file", "../other.md"));
            assertThrows(IllegalArgumentException.class, () -> catalog(false).read(List.of(source)));
        }
    }

    /** 开启来源联调时对比测试库初始配置和内置规则，确认停用的 FAQ 未参与检索。 */
    @Test
    @EnabledIfSystemProperty(named = "sources.integration", matches = "true")
    void readsEnabledDemoSource() throws Exception {
        assertEquals(catalog(false).load("refund"), catalog(true).load("refund"));
    }
}
