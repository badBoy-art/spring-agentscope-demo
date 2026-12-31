package demo;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/** 读取来源配置中内嵌的问答，适合不需要独立业务表的少量规则。 */
@Component
class FaqReader implements KnowledgeReader {
    /** 返回 FAQ，供来源目录选择内嵌问答策略。 */
    @Override
    public String type() {
        return "FAQ";
    }

    /**
     * 将 rows 数组中的每个问题和答案转成一条知识。
     *
     * @param source 包含 question 与 answer 数据行的配置
     */
    @Override
    public List<KnowledgeSource.Document> read(KnowledgeSource source) {
        var rows = source.config().required("rows");
        if (!rows.isArray()) {
            throw new IllegalArgumentException("FAQ rows 应为数组");
        }
        var documents = new ArrayList<KnowledgeSource.Document>();
        for (var row : rows) {
            documents.add(new KnowledgeSource.Document(source.key(),
                    row.required("question").asText(""), row.required("answer").asText("")));
        }
        return documents;
    }
}
