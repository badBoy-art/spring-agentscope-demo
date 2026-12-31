package demo;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 描述一条来源配置，用于选择读取策略并追踪文档出处。
 *
 * @param key 库内唯一的来源标识，出现在回答引用中
 * @param type 决定采用哪个读取策略的类型代码
 * @param config 该策略需要的 JSON 参数，例如文件名、工作表或文章分类
 */
public record KnowledgeSource(String key, String type, JsonNode config) {
    /** 校验来源标识的长度和字符范围，避免破坏引用格式。 */
    public KnowledgeSource {
        if (!key.matches("[A-Za-z0-9_.-]{1,96}")) {
            throw new IllegalArgumentException("非法来源标识");
        }
    }

    /**
     * 不同读取策略共用的知识片段，向量入库时保留其来源和标题。
     *
     * @param source 生成该片段的来源标识
     * @param title 引用时定位条款的标题或问题
     * @param content 供模型编码和回答问题的规则、答案或文章正文
     */
    public record Document(String source, String title, String content) {
        /** 清理标题与正文两端的空白，拒绝空内容及可能截断引用的标题。 */
        public Document {
            title = title.strip();
            content = content.strip();
            if (title.isEmpty() || title.contains("]") || content.isEmpty()) {
                throw new IllegalArgumentException("知识标题或正文无效：" + source);
            }
        }

        /** 将来源、标题和正文拼成统一文本，用于检索、生成稳定主键和展示引用。 */
        public String text() {
            return "[" + source + "#" + title + "] " + content;
        }
    }
}
