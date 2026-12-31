package demo;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/** 按分类逐页读取外部知识 API，将已发布的文章转换为知识片段。 */
@Component
class HttpApiReader implements KnowledgeReader {
    /** 用于发送带分类和页码的 GET 请求，统一处理认证与响应大小限制。 */
    private final KnowledgeHttp http;

    /** 解析文章数组及分页标志的 JSON 解析器。 */
    private final ObjectMapper mapper;

    /**
     * 准备文章下载与响应解析所需的组件。
     *
     * @param http 读取远程文章的客户端
     * @param mapper 解析 JSON 响应的工具
     */
    HttpApiReader(KnowledgeHttp http, ObjectMapper mapper) {
        this.http = http;
        this.mapper = mapper;
    }

    /** 返回 HTTP_API，供来源目录匹配文章接口。 */
    @Override
    public String type() {
        return "HTTP_API";
    }

    /**
     * 读取单页数组或按 hasMore 翻页，超过一百页时报错以避免无限请求。
     *
     * @param source 指定接口连接别名和文章分类的配置
     */
    @Override
    public List<KnowledgeSource.Document> read(KnowledgeSource source) throws IOException {
        String category = source.config().required("category").asText("");
        if (category.isBlank()) {
            throw new IllegalArgumentException("缺少 API 分类");
        }
        var docs = new ArrayList<KnowledgeSource.Document>();
        for (int page = 1; page <= 100; page++) {
            var query = Map.of("category", category, "page", page, "pageSize", 50);
            var response = mapper.readTree(http.get(source, Map.of(), query));
            var items = response.isArray() ? response : response.required("items");
            if (!items.isArray()) {
                throw new IOException("API items 必须为数组");
            }
            for (var item : items) {
                String title = item.required("title").asText("");
                if (title.isBlank()) {
                    throw new IOException("API 标题为空");
                }
                docs.add(new KnowledgeSource.Document(source.key(),
                        item.required("id").asText("") + " " + title, item.required("content").asText("")));
            }
            if (!response.path("hasMore").asBoolean(false)) {
                return docs;
            }
        }
        throw new IOException("API 超过 100 页，请缩小分类范围");
    }
}
