package demo;

import java.io.IOException;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 通过固定的只读 SQL 加载业务库中某个分类已发布的问答。 */
@Component
class MysqlFaqReader implements KnowledgeReader {
    /** 业务库 JDBC 地址，连接存放 business_faq 的数据库时使用。 */
    private final String url;

    /** 查询业务问答表的账号，建议只授予读取权限。 */
    private final String username;

    /** 业务问答库的登录凭证，不从知识来源表中获取。 */
    private final String password;

    /**
     * 保存业务库连接参数，只有选中该策略时才发起连接。
     *
     * @param url 业务 FAQ 库的 JDBC 地址
     * @param username 业务库登录账号
     * @param password 业务库登录凭证
     */
    MysqlFaqReader(@Value("${rag.faq.url:}") String url,
                   @Value("${rag.faq.username:}") String username,
                   @Value("${rag.faq.password:}") String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    /** 返回 MYSQL_FAQ，区分业务表问答与配置内嵌的 FAQ。 */
    @Override
    public String type() {
        return "MYSQL_FAQ";
    }

    /**
     * 绑定分类参数并按编号加载已发布记录，将问题编号和问题文本合成引用标题。
     *
     * @param source 提供业务分类和引用标识的知识来源
     */
    @Override
    public List<KnowledgeSource.Document> read(KnowledgeSource source) throws IOException {
        if (url.isBlank()) {
            throw new IllegalArgumentException("请配置 rag.faq.url");
        }
        String category = source.config().required("category").asText("");
        if (category.isBlank()) {
            throw new IllegalArgumentException("缺少 FAQ 分类");
        }
        String sql = "SELECT id, question, answer FROM business_faq WHERE status=1 AND category=? ORDER BY id";
        var docs = new ArrayList<KnowledgeSource.Document>();
        try (var db = DriverManager.getConnection(url, username, password)) {
            db.setReadOnly(true);
            try (var stmt = db.prepareStatement(sql)) {
                stmt.setString(1, category);
                stmt.setQueryTimeout(10);
                try (var rows = stmt.executeQuery()) {
                    while (rows.next()) {
                        docs.add(new KnowledgeSource.Document(source.key(),
                                rows.getLong("id") + " " + rows.getString("question"), rows.getString("answer")));
                    }
                }
            }
        } catch (SQLException ex) {
            throw new IOException("读取业务 FAQ 失败：" + source.key(), ex);
        }
        return docs;
    }
}
