package demo;

import java.io.IOException;
import java.util.List;

/** 知识来源的读取策略接口，新增数据源时实现此接口并注册为 Spring 组件。 */
public interface KnowledgeReader {

    /** 声明能处理的 source_type，供目录在启动时注册和查找策略。 */
    String type();

    /**
     * 把一个来源转换成保留出处的文档列表，供后续关键词和向量检索共用。
     *
     * @param source 包含来源标识、类型和该策略专属配置的记录
     */
    List<KnowledgeSource.Document> read(KnowledgeSource source) throws IOException;
}
