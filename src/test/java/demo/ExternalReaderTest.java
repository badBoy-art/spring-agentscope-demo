package demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.util.List;
import java.util.Map;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

/** 用内存数据库和本机 HTTP 服务验证外部来源策略，避免依赖真实业务系统。 */
class ExternalReaderTest {
    /** 构造测试配置并解析模拟接口响应的 JSON 工具。 */
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * 从 JSON 文本构造统一的测试来源，方便切换读取策略。
     *
     * @param type 要测试的策略类型代码
     * @param json 模拟数据库中 source_config 的 JSON 文本
     */
    private KnowledgeSource source(String type, String json) throws IOException {
        return new KnowledgeSource("demo", type, mapper.readTree(json));
    }

    /** 在 MySQL 兼容模式下验证业务 FAQ 查询只返回指定分类中已发布的记录。 */
    @Test
    void readsOnlyPublishedRowsInCategory() throws Exception {
        String url = "jdbc:h2:mem:faq;MODE=MySQL";
        try (var db = DriverManager.getConnection(url, "sa", ""); var stmt = db.createStatement()) {
            stmt.execute("CREATE TABLE business_faq(id INT,question VARCHAR,answer VARCHAR,status INT,category VARCHAR)");
            stmt.execute("INSERT INTO business_faq VALUES (1,'问题','解答',1,'refund'), (2,'隐藏','内容',0,'refund'), (3,'其他','答案',1,'order')");
            var reader = new MysqlFaqReader(url, "sa", "");
            var docs = reader.read(source(reader.type(), "{\"category\":\"refund\"}"));
            assertEquals(List.of(new KnowledgeSource.Document("demo", "1 问题", "解答")), docs);
        }
    }

    /** 验证 Git 文档策略在发起网络请求前拒绝包含上级目录的路径。 */
    @Test
    void rejectsTraversal() throws Exception {
        var reader = new GitMarkdownReader(new KnowledgeHttp(new MockEnvironment()));
        assertThrows(IllegalArgumentException.class, () -> reader.read(source(reader.type(), "{\"path\":\"../secret.md\"}")));
    }

    /** 启动本机临时服务，验证工作簿解析、Git 原文切片和跨页文章合并。 */
    @Test
    void downloadsWorkbookRawMarkdownAndPagedJson() throws Exception {
        var output = new ByteArrayOutputStream();
        try (var book = new XSSFWorkbook()) {
            var sheet = book.createSheet("退款规则");
            for (var data : List.of(List.of("规则编号", "业务场景", "处理方式"), List.of("R1", "取消", "退回原账户"))) {
                var row = sheet.createRow(sheet.getPhysicalNumberOfRows());
                for (String value : data) row.createCell(row.getPhysicalNumberOfCells()).setCellValue(value);
            }
            book.write(output);
        }
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                byte[] bytes = switch (exchange.getRequestURI().getPath()) {
                    case "/excel/123" -> output.toByteArray();
                    case "/main/docs/refund.md" -> "## 退款\n原路退回".getBytes(StandardCharsets.UTF_8);
                    case "/articles" -> {
                        boolean first = exchange.getRequestURI().getQuery().contains("page=1&");
                        yield """
                            {"items":[{"id":%d,"title":"标题","content":"正文"}],"hasMore":%s}
                            """.formatted(first ? 1 : 2, first).getBytes(StandardCharsets.UTF_8);
                    }
                    default -> new byte[0];
                };
                exchange.sendResponseHeaders(bytes.length == 0 ? 404 : 200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            String host = "http://127.0.0.1:" + server.getAddress().getPort();
            var http = new KnowledgeHttp(new MockEnvironment()
                    .withProperty("rag.remote.excel.ops.url", host + "/excel/{fileId}")
                    .withProperty("rag.remote.git_markdown.docs.url", host + "/{ref}/{path}")
                    .withProperty("rag.remote.http_api.support.url", host + "/articles"));
            var catalog = new KnowledgeCatalog(List.of(new ExcelReader(http), new GitMarkdownReader(http),
                    new HttpApiReader(http, mapper)), mapper, false, "", "", "");
            var docs = catalog.read(List.of(
                    source("EXCEL", "{\"connection\":\"ops\",\"fileId\":\"123\",\"sheet\":\"退款规则\"}"),
                    source("GIT_MARKDOWN", "{\"connection\":\"docs\",\"path\":\"docs/refund.md\"}"),
                    source("HTTP_API", "{\"connection\":\"support\",\"category\":\"refund\"}")));
            assertEquals(4, docs.size());
            assertEquals("处理方式：退回原账户", docs.getFirst().content());
            assertEquals("[demo#退款] 原路退回", docs.get(1).text());
            assertEquals("2 标题", docs.getLast().title());
        } finally {
            server.stop(0);
        }
    }
}
