-- 可选示例。先执行 knowledge_source.sql；配置真实连接后再逐项启用。
START TRANSACTION;
INSERT INTO test.knowledge_source (knowledge_base, source_key, source_type, source_config, enabled)
SELECT 'refund', demo.src, demo.kind, demo.cfg, 0
FROM (
    SELECT 'rules-excel' src, 'EXCEL' kind, '{"connection":"ops-drive","fileId":"rules-001","sheet":"退款规则"}' cfg
    UNION ALL SELECT 'rules-git','GIT_MARKDOWN','{"connection":"docs","path":"finance/refund.md","ref":"main"}'
    UNION ALL SELECT 'business-faq','MYSQL_FAQ','{"category":"refund"}'
    UNION ALL SELECT 'support-api','HTTP_API','{"connection":"support","category":"refund"}'
) demo
WHERE NOT EXISTS (
    SELECT 1 FROM test.knowledge_source s WHERE s.knowledge_base='refund' AND s.source_key=demo.src
);
COMMIT;
