package demo;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 在 knowledge_vector 中保存知识片段并按当前版本过滤语义检索结果。 */
@Component
@ConditionalOnProperty(name = "rag.milvus.enabled", havingValue = "true")
class MilvusKnowledge {
    /** 标记向量所属模型并参与主键计算，让不同模型产生的索引可区分。 */
    private static final String MODEL = "Xenova/bge-small-zh-v1.5-int8";

    /** 连接 Milvus REST 接口，用于查询已有记录、补写片段和搜索近邻。 */
    private final RestClient client;

    /** 本地 BGE 编码器，文档和查询需使用相同的向量空间。 */
    private final BgeEmbedding model;

    /**
     * 初始化带连接及读取超时的向量库客户端。
     *
     * @param url Milvus 服务地址，区别于 Attu 管理页面地址
     * @param model 生成知识向量与问题向量的模型
     */
    MilvusKnowledge(@Value("${milvus.url:http://localhost:19530}") String url, BgeEmbedding model) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(10000);
        client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
        this.model = model;
    }

    /**
     * 根据模型与文本生成稳定主键，只补写缺失片段，等记录可读后返回当前版本的过滤表达式。
     * 按模型和内容生成稳定主键。检索只查本版文档，旧版保留供回滚。
     *
     * @param chunks 此次启动从所有启用来源读取的知识片段
     */
    String index(List<KnowledgeSource.Document> chunks) {
        Map<Long, KnowledgeSource.Document> missing = new LinkedHashMap<>();
        for (var chunk : chunks) {
            long id = UUID.nameUUIDFromBytes((MODEL + chunk.text()).getBytes(StandardCharsets.UTF_8))
                    .getMostSignificantBits() & Long.MAX_VALUE;
            missing.put(id, chunk);
        }
        if (missing.isEmpty()) {
            throw new IllegalArgumentException("知识库为空");
        }
        String filter = "id in " + missing.keySet();
        for (var row : call("query", Map.of("filter", filter, "outputFields", List.of("id")))) {
            missing.remove(row.required("id").asLong());
        }
        if (!missing.isEmpty()) {
            var rows = missing.entrySet().stream().map(entry -> {
                var document = entry.getValue();
                String content = document.text();
                return Map.of("id", entry.getKey(), "source", document.source(), "model", MODEL,
                        "title", document.title(),
                        "content", content, "vector", model.encode(content));
            }).toList();
            call("upsert", Map.of("data", rows));
            // 2.4 的 REST 接口可能短暂读不到刚写入的片段。
            for (int attempt = 0; attempt < 40; attempt++) {
                if (call("query", Map.of("filter", filter, "outputFields", List.of("id"))).size() == chunks.stream().distinct().count()) {
                    return filter;
                }
                try {
                    Thread.sleep(250);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
            }
            throw new IllegalStateException("等待 Milvus 知识片段可见超时");
        }
        return filter;
    }

    /**
     * 编码问题并检索相似片段，保留达到相似度阈值的文本及得分供排名融合。
     *
     * @param question 需要查找相关规则的自然语言问题
     * @param filter 索引阶段生成的主键条件，用于排除旧版片段
     */
    Map<String, Double> search(String question, String filter) {
        var vector = model.encode("为这个句子生成表示以用于检索相关文章：" + question);
        var hits = call("search", Map.of("filter", filter, "data", List.of(vector),
                "limit", 5, "outputFields", List.of("content")));
        Map<String, Double> scores = new LinkedHashMap<>();
        for (var hit : hits) {
            double score = hit.required("distance").asDouble();
            if (score >= 0.5) {
                scores.put(hit.required("content").asText(), score);
            }
        }
        return scores;
    }

    /**
     * 向知识集合提交实体操作，检查 Milvus 业务状态码后返回响应数据。
     *
     * @param operation 实体接口操作名，例如 query、upsert 或 search
     * @param params 过滤条件、写入记录或待搜索向量等操作参数
     */
    private JsonNode call(String operation, Map<String, ?> params) {
        Map<String, Object> body = new HashMap<>(params);
        body.put("collectionName", "knowledge_vector");
        body.put("consistencyLevel", "Strong");
        var result = client.post().uri("/v2/vectordb/entities/" + operation)
                .header("Accept-Type-Allow-Int64", "true").body(body).retrieve().body(JsonNode.class);
        if (result == null || result.path("code").asInt() != 200) {
            throw new IllegalStateException("Milvus " + operation + " 失败 " + (result == null ? "" : result.path("message")));
        }
        return result.required("data");
    }
}
