-- 在 test 库手动执行。重复执行不会覆盖已有技能。
CREATE TABLE IF NOT EXISTS agentscope_demo_skill (
    tenant_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    skill_name VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    description VARCHAR(1000) NOT NULL,
    content MEDIUMTEXT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, skill_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO agentscope_demo_skill (tenant_id, skill_name, description, content)
VALUES ('default', 'finance-analysis',
'用户询问今日收款、退款、净收入或财务核对时使用。调用财务工具核对金额，报告差异。',
'# 财务分析

## 目标
核对今日演示收款、退款和净收入。

## 执行步骤
调用 query_finance，提取收款、退款和净收入，按规则核对。

## 业务规则
净收入 = 收款 - 退款。将计算值与工具返回的净收入对比，有差异时列出两个值。

## 输出格式
用表格列出收款、退款、净收入和核对结果，金额单位为元，注明为演示数据。

## 约束
缺少金额时说明无法核对，不推测数据，不发起退款。')
ON DUPLICATE KEY UPDATE skill_name = skill_name;
