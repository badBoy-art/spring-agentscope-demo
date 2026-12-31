package demo;

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 在启用 Milvus 时用同一套本地 BGE 模型编码知识片段和检索问题。 */
@Component
@ConditionalOnProperty(name = "rag.milvus.enabled", havingValue = "true")
class BgeEmbedding implements AutoCloseable {
    /** ONNX Runtime 共享环境，用来创建推理会话和输入张量。 */
    private final OrtEnvironment env = OrtEnvironment.getEnvironment();

    /** 已加载模型权重的推理会话，多次向量化复用，避免反复加载模型。 */
    private final OrtSession session;

    /** 与模型配套的分词器，将中文文本转换为模型需要的编号和掩码。 */
    private final HuggingFaceTokenizer tokenizer;

    /**
     * 从本机目录加载量化模型和分词器，限制单次编码的序列长度。
     *
     * @param dir 同时包含 tokenizer.json 和 model_quantized.onnx 的模型目录
     */
    BgeEmbedding(@Value("${rag.model-dir:models/bge}") Path dir) throws IOException, OrtException {
        tokenizer = HuggingFaceTokenizer.newInstance(dir.resolve("tokenizer.json"),
                Map.of("maxLength", "512", "truncation", "true"));
        session = env.createSession(dir.resolve("model_quantized.onnx").toString());
    }

    /**
     * 分词后执行推理，取首个词元的隐藏状态作为 512 维检索向量。
     *
     * @param text 待入库的知识正文或带检索指令的问题
     */
    float[] encode(String text) {
        var tokens = tokenizer.encode(text);
        try (var ids = OnnxTensor.createTensor(env, new long[][]{tokens.getIds()});
             var mask = OnnxTensor.createTensor(env, new long[][]{tokens.getAttentionMask()});
             var types = OnnxTensor.createTensor(env, new long[][]{tokens.getTypeIds()});
             var result = session.run(Map.of("input_ids", ids, "attention_mask", mask, "token_type_ids", types))) {
            // BGE 取首个 token 的隐藏状态，Milvus COSINE 自动处理向量长度。
            return ((float[][][]) result.get(0).getValue())[0][0];
        } catch (OrtException ex) {
            throw new IllegalStateException("BGE 向量化失败", ex);
        }
    }

    /** 组件销毁时释放分词器和推理会话持有的本机资源。 */
    @Override
    public void close() throws OrtException {
        tokenizer.close();
        session.close();
    }
}
