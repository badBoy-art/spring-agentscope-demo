package demo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** 读取随应用打包的 Markdown 知识文件，也为 Git 原文提供统一切片逻辑。 */
@Component
class MarkdownReader implements KnowledgeReader {
    /** 返回 MARKDOWN，供来源目录选择本地文档策略。 */
    @Override
    public String type() {
        return "MARKDOWN";
    }

    /**
     * 限定在类路径的 knowledge 目录内读取单个 Markdown 文件。
     *
     * @param source 包含文件名和引用标识的来源配置
     */
    @Override
    public List<KnowledgeSource.Document> read(KnowledgeSource source) throws IOException {
        String file = source.config().required("file").asText();
        if (!file.matches("[\\p{L}0-9_-][\\p{L}0-9_.-]*\\.md")) {
            throw new IllegalArgumentException("只允许 knowledge 目录下的 Markdown 文件名");
        }
        return split(source.key(), new ClassPathResource("knowledge/" + file));
    }

    /**
     * 按二级标题分段，将每段首行用作标题，其余文字用作正文。
     *
     * @param key 写入每个片段的来源标识
     * @param file 本地类路径资源或下载后包装的 UTF-8 文档
     */
    static List<KnowledgeSource.Document> split(String key, Resource file) throws IOException {
        return Arrays.stream(file.getContentAsString(StandardCharsets.UTF_8).split("(?m)^## "))
                .map(String::strip).filter(s -> !s.isEmpty())
                .map(s -> {
                    String[] parts = s.split("\\R", 2);
                    if (parts.length < 2) {
                        throw new IllegalArgumentException("缺少正文：" + key);
                    }
                    return new KnowledgeSource.Document(key, parts[0], parts[1]);
                }).toList();
    }
}
