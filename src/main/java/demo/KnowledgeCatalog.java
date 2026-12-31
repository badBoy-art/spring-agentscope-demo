package demo;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 启动时按知识库标识加载来源配置，并将每条配置交给对应的读取策略。 */
@Component
class KnowledgeCatalog {
    /** 按来源类型索引的策略表，用于按配置分发读取任务。 */
    private final Map<String, KnowledgeReader> readers;

    /** 将数据库中的 JSON 配置解析成读取策略可访问的字段。 */
    private final ObjectMapper mapper;

    /** 来源配置开关，开启时查询 MySQL，关闭时直接读取内置文档。 */
    private final boolean mysql;

    /** 知识来源配置库的 JDBC 地址，仅在启用数据库配置时使用。 */
    private final String url;

    /** 读取 knowledge_source 表的数据库账号。 */
    private final String user;

    /** 连接来源配置库时使用的凭证，独立于业务 FAQ 和技能库的密码。 */
    private final String password;

    /**
     * 将 Spring 提供的读取策略按类型注册，重复的类型会导致初始化失败。
     *
     * @param strategies 所有已注册的知识读取实现
     * @param mapper 来源配置的 JSON 解析器
     * @param mysql 是否从 MySQL 读取来源清单
     * @param url 存放来源配置表的 JDBC 地址
     * @param user 配置库登录账号
     * @param password 配置库登录凭证
     */
    KnowledgeCatalog(List<KnowledgeReader> strategies, ObjectMapper mapper,
                     @Value("${rag.sources.mysql.enabled:false}") boolean mysql,
                     @Value("${rag.sources.mysql.url:jdbc:mysql://localhost:3306/test}") String url,
                     @Value("${rag.sources.mysql.username:root}") String user,
                     @Value("${rag.sources.mysql.password:}") String password) {
        this.readers = strategies.stream().collect(Collectors.toUnmodifiableMap(
                KnowledgeReader::type, Function.identity()));
        this.mapper = mapper;
        this.mysql = mysql;
        this.url = url;
        this.user = user;
        this.password = password;
    }

    /**
     * 加载指定知识库的文档，离线模式下按知识库名称寻找同名 Markdown 文件。
     *
     * @param base 知识库标识，例如退款工具使用 refund
     */
    List<KnowledgeSource.Document> load(String base) throws IOException, SQLException {
        if (mysql) {
            return read(sources(base));
        }
        String file = base + ".md";
        return read(List.of(new KnowledgeSource(file, "MARKDOWN", mapper.createObjectNode().put("file", file))));
    }

    /**
     * 按配置顺序合并各策略返回的片段，遇到未知类型或无可用内容时停止加载。
     *
     * @param sources 待处理的有效来源清单
     */
    List<KnowledgeSource.Document> read(List<KnowledgeSource> sources) throws IOException {
        var documents = new ArrayList<KnowledgeSource.Document>();
        for (var source : sources) {
            var reader = readers.get(source.type());
            if (reader == null) {
                throw new IllegalArgumentException("未实现的知识来源：" + source.type());
            }
            documents.addAll(reader.read(source));
        }
        if (documents.isEmpty()) {
            throw new IllegalStateException("没有可用知识，请检查启用的来源和内容");
        }
        return List.copyOf(documents);
    }

    /**
     * 查询当前知识库已启用的来源，按主键排序以保证读取顺序稳定。
     * 启动时只读取一次配置，不注册额外的连接池以免改变 Skills 的自动装配。
     *
     * @param base 用于筛选 knowledge_base 列的知识库标识
     */
    private List<KnowledgeSource> sources(String base) throws SQLException, IOException {
        String sql = """
                SELECT source_key, source_type, source_config FROM knowledge_source
                WHERE knowledge_base = ? AND enabled = 1 ORDER BY id
                """;
        var sources = new ArrayList<KnowledgeSource>();
        try (var connection = DriverManager.getConnection(url, user, password);
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, base);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    sources.add(new KnowledgeSource(rows.getString(1), rows.getString(2),
                            mapper.readTree(rows.getString(3))));
                }
            }
        }
        return sources;
    }
}
