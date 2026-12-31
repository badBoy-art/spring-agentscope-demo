-- 仅用于本机 test 演示库。已有配置不覆盖。
CREATE TABLE IF NOT EXISTS test.knowledge_source (
    id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    knowledge_base VARCHAR(64) NOT NULL COMMENT '公开知识库标识',
    source_key VARCHAR(96) NOT NULL COMMENT '库内唯一标识，同时作为引用来源',
    source_type VARCHAR(32) NOT NULL COMMENT '读取策略',
    source_config JSON NOT NULL COMMENT '只保存配置和凭证引用',
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_base_source (knowledge_base, source_key),
    KEY idx_active (knowledge_base, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

START TRANSACTION;
INSERT INTO test.knowledge_source (knowledge_base, source_key, source_type, source_config, enabled)
SELECT 'refund', 'refund.md', 'MARKDOWN', JSON_OBJECT('file','refund.md'), TRUE
WHERE NOT EXISTS (SELECT 1 FROM test.knowledge_source WHERE knowledge_base='refund' AND source_key='refund.md');
SELECT ROW_COUNT() AS inserted_markdown;
INSERT INTO test.knowledge_source (knowledge_base, source_key, source_type, source_config, enabled)
SELECT 'refund', 'demo-faq', 'FAQ', JSON_OBJECT('rows',JSON_ARRAY(
    JSON_OBJECT('question','如何查询退款进度','answer','演示规则：在原订单的售后记录查看。'))), FALSE
WHERE NOT EXISTS (SELECT 1 FROM test.knowledge_source WHERE knowledge_base='refund' AND source_key='demo-faq');
SELECT ROW_COUNT() AS inserted_faq;
SELECT knowledge_base, source_key, source_type, enabled, JSON_VALID(source_config) AS valid_config
FROM test.knowledge_source WHERE knowledge_base='refund' AND source_key IN ('refund.md','demo-faq');
COMMIT;
