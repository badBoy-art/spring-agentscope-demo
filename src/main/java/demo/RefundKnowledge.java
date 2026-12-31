package demo;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

import java.io.IOException;
import java.sql.SQLException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** 供财务专家查询各演示店铺共享的公开退款规则，支持关键词、内存向量和 Milvus 检索。 */
@Component
public class RefundKnowledge {
    /** 当前启用的知识片段文本，保留引用标识用于关键词匹配和返回出处。 */
    private final List<String> chunks;

    /** 可选的 Milvus 索引与搜索服务，启用后优先使用本地 BGE 向量检索。 */
    private final MilvusKnowledge milvus;

    /** 当前有效片段的主键过滤条件，仅在 Milvus 搜索时用于排除历史版本。 */
    private final String filter;

    /** 与片段下标一一对应的向量缓存，仅在内存向量模式使用。 */
    private final List<double[]> vectors;

    /** 将文本转换成向量的函数，内存检索时用于统一编码文档和问题。 */
    private final Function<String, double[]> embed;

    /**
     * 加载退款来源并选择检索方式，优先采用 Milvus，未配置向量服务时仍支持关键词查询。
     *
     * @param catalog 加载 refund 知识库的来源目录
     * @param url 内存向量模式使用的远程编码接口地址
     * @param model 远程编码模型名称
     * @param key 远程接口认证密钥，免认证时可为空
     * @param store 启用本地向量库时注入的索引服务
     */
    @org.springframework.beans.factory.annotation.Autowired
    public RefundKnowledge(KnowledgeCatalog catalog,
                           @Value("${rag.embedding.url:}") String url,
                           @Value("${rag.embedding.model:}") String model,
                           @Value("${rag.embedding.key:}") String key, Optional<MilvusKnowledge> store) throws IOException, SQLException {
        this(catalog.load("refund"), store.isPresent() || url.isBlank() ? null : embeddingClient(url, model, key), store.orElse(null));
    }

    /**
     * 从单份文档创建离线检索实例，适用于不连接 Milvus 的单元测试。
     *
     * @param file 测试用退款 Markdown 资源
     * @param embed 模拟或实际编码函数，传 null 仅测试关键词匹配
     */
    RefundKnowledge(Resource file, Function<String, double[]> embed) throws IOException {
        this(file, embed, null);
    }

    /**
     * 用单份退款文档验证指定检索后端，跳过来源配置库。
     *
     * @param file 用于生成片段的 Markdown 文件
     * @param embed 可选的内存向量编码函数
     * @param milvus 集成测试时使用的本地向量库服务
     */
    RefundKnowledge(Resource file, Function<String, double[]> embed, MilvusKnowledge milvus) throws IOException {
        this(MarkdownReader.split("refund.md", file), embed, milvus);
    }

    /**
     * 从已加载的文档构建检索所需的片段和索引。
     *
     * @param documents 来自一种或多种读取策略的退款条款
     * @param embed 内存向量模式的文本编码函数，其他模式传 null
     * @param milvus 负责持久化和检索的可选服务
     */
    RefundKnowledge(List<KnowledgeSource.Document> documents, Function<String, double[]> embed,
                    MilvusKnowledge milvus) {
        chunks = documents.stream().map(KnowledgeSource.Document::text).toList();
        this.milvus = milvus;
        filter = milvus == null ? null : milvus.index(documents);
        this.embed = embed;
        vectors = embed == null ? List.of() : chunks.stream().map(embed).toList();
    }

    /**
     * 按双字匹配和可选的向量排名选出最多两条带出处的规则，未命中时明确提示。
     *
     * @param question 包含退款条件或错误码的完整提问
     */
    @Tool(name = "search_refund_policy", description = "查询公开演示退款条件、流程和错误码，返回带来源的条款")
    public String search(@ToolParam(name = "question", description = "完整退款问题", required = true)
                         String question) {
        if (question == null || question.isBlank()) {
            return "请提供退款问题";
        }
        // 仅扩展检索词，实际订单状态仍需业务系统确认。
        question = expand(question);
        Map<String, Double> ranks = new LinkedHashMap<>();
        Map<String, Double> scores = new LinkedHashMap<>();
        // 中文相邻双字匹配，便于离线演示。
        Set<String> terms = pairs(question);
        for (String chunk : chunks) {
            var matches = pairs(chunk);
            matches.retainAll(terms);
            if (!matches.isEmpty()) {
                scores.put(chunk, (double) matches.size());
            }
        }
        fuse(scores, ranks);
        if (milvus != null) {
            fuse(milvus.search(question, filter), ranks);
        } else if (embed != null) {
            double[] query = embed.apply(question);
            scores.clear();
            for (int i = 0; i < vectors.size(); i++) {
                double similarity = cosine(query, vectors.get(i));
                if (similarity >= 0.5) {
                    scores.put(chunks.get(i), similarity);
                }
            }
            fuse(scores, ranks);
        }
        if (ranks.isEmpty()) {
            return "未找到相关退款条款";
        }
        return ranks.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .limit(2).map(Map.Entry::getKey).collect(Collectors.joining("\n"));
    }

    /**
     * 将寄出、拿回钱等口语替换成规则中的常用检索词，不据此判定订单状态。
     *
     * @param question 尚未做同义词处理的原始提问
     */
    static String expand(String question) {
        return question.replaceAll("已(经)?(寄出|发货)", "已出库")
                .replaceAll("(还没|尚未|未)寄出", "未出库")
                .replace("把钱拿回来", "申请退款");
    }

    /**
     * 统一英文大小写并提取不重复的相邻双字组合，供问题和片段计算交集。
     *
     * @param text 问题文本或带来源的知识片段
     */
    private static Set<String> pairs(String text) {
        String value = text.toLowerCase(Locale.ROOT);
        Set<String> result = new HashSet<>();
        for (int i = 1; i < value.length(); i++) {
            result.add(value.substring(i - 1, i + 1));
        }
        return result;
    }

    /**
     * 使用倒数排名融合，将单路检索的名次贡献累加到各片段的综合得分。
     * RRF 按名次融合，避免直接相加两种尺度不同的分数。
     *
     * @param scores 本路返回的片段及原始得分
     * @param ranks 由各路检索共同更新的累计得分表
     */
    private static void fuse(Map<String, Double> scores, Map<String, Double> ranks) {
        var sorted = scores.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).toList();
        for (int i = 0; i < sorted.size(); i++) {
            ranks.merge(sorted.get(i).getKey(), 1.0 / (61 + i), Double::sum);
        }
    }

    /**
     * 在内存检索时计算两个等维向量的余弦相似度，维度不一致时拒绝比较。
     *
     * @param a 问题向量
     * @param b 候选片段向量
     */
    private static double cosine(double[] a, double[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("向量维度不一致");
        }
        double dot = 0, aa = 0, bb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            aa += a[i] * a[i];
            bb += b[i] * b[i];
        }
        return dot / Math.sqrt(aa * bb);
    }

    /**
     * 映射远程向量接口的响应体，供客户端提取编码结果。
     *
     * @param data 服务返回的向量条目列表，单条请求读取第一项
     */
    record Response(List<Item> data) {
    }

    /**
     * 映射远程服务针对一段文本返回的编码结果。
     *
     * @param embedding 用于内存相似度计算的浮点向量
     */
    record Item(double[] embedding) {
    }

    /**
     * 创建兼容 OpenAI 接口的编码函数，供未启用 Milvus 的环境按需调用。
     *
     * @param url 向量生成接口的完整地址
     * @param model 向服务请求的编码模型名称
     * @param key 用于 Bearer 认证的密钥，留空时不附加认证头
     */
    private static Function<String, double[]> embeddingClient(String url, String model, String key) {
        if (model.isBlank()) {
            throw new IllegalArgumentException("请配置 rag.embedding.model");
        }
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(10000);
        var client = RestClient.builder().requestFactory(factory).build();
        return text -> {
            var request = client.post().uri(url);
            if (!key.isBlank()) {
                request.headers(h -> h.setBearerAuth(key));
            }
            return request.body(Map.of("input", text, "model", model)).retrieve()
                    .body(Response.class).data().getFirst().embedding();
        };
    }
}
