package demo;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;

/** 从 Git 仓库的原文下载地址读取指定版本的 Markdown 规则。 */
@Component
class GitMarkdownReader implements KnowledgeReader {
    /** 按预设仓库地址和认证配置请求原文的客户端。 */
    private final KnowledgeHttp http;

    /**
     * 绑定访问 Git 原文接口的客户端。
     *
     * @param http 负责地址模板展开、认证和下载的组件
     */
    GitMarkdownReader(KnowledgeHttp http) {
        this.http = http;
    }

    /** 返回 GIT_MARKDOWN，供来源目录选择仓库文档策略。 */
    @Override
    public String type() {
        return "GIT_MARKDOWN";
    }

    /**
     * 检查相对路径和版本标识，下载原文后复用本地 Markdown 的切片规则。
     *
     * @param source 包含仓库连接名、文件路径和可选版本的配置
     */
    @Override
    public List<KnowledgeSource.Document> read(KnowledgeSource source) throws IOException {
        var config = source.config();
        String path = config.required("path").asText("");
        if (!path.endsWith(".md")) {
            throw new IllegalArgumentException("需要 .md 文件");
        }
        for (String segment : path.split("/", -1)) {
            KnowledgeHttp.segment(segment);
        }
        var vars = Map.of("ref", KnowledgeHttp.segment(config.path("ref").asText("main")), "path", path);
        byte[] bytes = http.get(source, vars, Map.of());
        return MarkdownReader.split(source.key(), new ByteArrayResource(bytes));
    }
}
