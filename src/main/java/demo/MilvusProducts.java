package demo;

import com.fasterxml.jackson.databind.JsonNode;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 只读访问 product_vector，利用已有商品向量查找其他候选商品。 */
@Component
public class MilvusProducts {
    /** 请求商品集合的 REST 客户端，供按编号查询和向量搜索共用。 */
    private final RestClient client;

    /**
     * 配置商品查询使用的 Milvus 地址和请求超时。
     *
     * @param url 提供商品集合的 Milvus 服务地址
     */
    public MilvusProducts(@Value("${milvus.url:http://localhost:19530}") String url) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(5000);
        client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    /**
     * 按编号取出原商品向量，排除原商品后按 L2 距离返回最多五个候选商品。
     *
     * @param id 作为相似度比较基准的商品编号
     */
    @Tool(name = "similar_products", description = "按商品 ID 在 Milvus 查找向量距离最近的其他商品，不含库存")
    public String similar(@ToolParam(name = "productId", description = "商品数字 ID", required = true) long id) {
        var rows = data("query", Map.of("collectionName", "product_vector",
                "filter", "id == " + id, "outputFields", List.of("name", "vector"), "limit", 1));
        if (rows.isEmpty()) {
            return "未找到商品 ID " + id;
        }
        var source = rows.get(0);
        var hits = data("search", Map.of("collectionName", "product_vector",
                "data", List.of(source.required("vector")), "annsField", "vector",
                "filter", "id != " + id, "limit", 5, "outputFields", List.of("name", "price")));
        if (hits.isEmpty()) {
            return "没有其他候选商品";
        }
        var result = new StringJoiner("\n");
        result.add(source.required("name").asText() + " 的近邻（L2 距离越小越近）");
        for (var hit : hits) {
            result.add("ID %s %s，价格 %s，距离 %s".formatted(hit.required("id").asText(),
                    hit.required("name").asText(), hit.required("price").asText(), hit.required("distance").asText()));
        }
        return result.toString();
    }

    /**
     * 调用商品实体查询接口，验证响应成功且结果为数组。
     *
     * @param operation 查询原商品时使用 query，寻找近邻时使用 search
     * @param request 指定商品集合、筛选条件及输出字段的请求体
     */
    private JsonNode data(String operation, Map<String, Object> request) {
        var response = client.post().uri("/v2/vectordb/entities/" + operation)
                .body(request).retrieve().body(JsonNode.class);
        if (response == null || response.path("code").asInt() != 200 || !response.path("data").isArray()) {
            throw new IllegalStateException("Milvus " + operation + " 查询失败");
        }
        return response.get("data");
    }
}
