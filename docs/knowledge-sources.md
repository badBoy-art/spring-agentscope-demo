# 退款知识来源

启动时，KnowledgeCatalog 按知识库标识 refund 查询启用的配置，按 source_type 选择 Spring 注册的 KnowledgeReader。各策略返回 KnowledgeSource.Document 列表，每项是一段可独立引用的知识。RefundKnowledge 将这些片段交给关键词检索和可选的 MilvusKnowledge。引用格式为 `[source_key#标题]`。

## 当前可运行的策略

| source_type | source_config 示例 | 切片 |
|---|---|---|
| MARKDOWN | `{"file":"refund.md"}` | classpath 下 knowledge 目录的 Markdown，每个二级标题一段 |
| FAQ | `{"rows":[{"question":"如何查询退款进度","answer":"查看原订单售后记录"}]}` | 配置表内的每个问答一段 |
| EXCEL | `{"connection":"ops-drive","fileId":"rules-001","sheet":"退款规则"}` | 每个有效数据行一段 |
| GIT_MARKDOWN | `{"connection":"docs","path":"finance/refund.md","ref":"main"}` | 从 Git 原文地址读取 Markdown |
| MYSQL_FAQ | `{"category":"refund"}` | 业务表中每条已发布问答一段 |
| HTTP_API | `{"connection":"support","category":"refund"}` | 每篇文章一段 |

可在测试库开启第二个来源，重启后询问“如何查询退款进度”，预期检索到 [demo-faq#如何查询退款进度]。将 enabled 改回 0 并重启即可停用。

```sql
UPDATE test.knowledge_source SET enabled = 1
WHERE knowledge_base = 'refund' AND source_key = 'demo-faq';
```

配置仅在启动读取。停用或修改后，旧向量留在 Milvus，当前检索按启用来源的片段 ID 过滤。若无有效内容或启用了未知类型，应用启动报错，避免误用内置文档。此库供演示店铺共享，不放租户私有数据。

## 配置四个外部来源

[SQL 示例](../sql/knowledge_source_examples.sql) 按上表插入四个默认关闭的来源，不覆盖已有配置。先将下方需要的属性加入本机 Spring 配置（例如项目根目录下的外部 application-knowledge-db.properties），将 example.com 替换为已获授权的服务。使用环境变量保存凭证。随后只启用已配置好的来源，按 README 使用 knowledge-db,milvus 启动。应用启动时同步，配置错误、下载失败或解析失败会阻止启动。

```properties
rag.remote.excel.ops-drive.url=https://files.example.com/export/{fileId}.xlsx
rag.remote.git_markdown.docs.url=https://git.example.com/team/docs/-/raw/{ref}/{path}
rag.remote.http_api.support.url=https://support.example.com/api/articles
rag.remote.http_api.support.token=${SUPPORT_TOKEN:}
rag.faq.url=jdbc:mysql://localhost:3306/test?connectTimeout=3000&socketTimeout=10000
rag.faq.username=${FAQ_DB_USERNAME}
rag.faq.password=${FAQ_DB_PASSWORD}
```

远程连接属性采用 rag.remote.小写类型.连接别名.url。同前缀下可选 token 会作为 Bearer 凭证发送。仅允许 HTTPS 和本机 HTTP，拒绝跳转，单次响应上限 10 MiB，连接及读取超时分别为 3 秒和 10 秒。别名仅使用小写字母开头的英文、数字和连字符。

### Excel

支持直接返回 XLS 或 XLSX 字节的 GET 下载接口。需要登录的网页分享链接应先接入授权导出服务。本地文件可放入 src/main/resources/knowledge 并重新打包，此时配置使用 file 替代 connection 和 fileId。

```json
{"file":"rules.xlsx","sheet":"退款规则","idColumn":"规则编号","titleColumn":"业务场景","contentColumns":["适用条件","处理方式"]}
```

首行是表头，列名不可重复。编号和标题默认使用上例列名。省略 contentColumns 时采用其余有列名的列。空行跳过，公式读取缓存结果。只需公开列时建议显式指定 contentColumns。

### Git Markdown

配置固定仓库的 raw 路径模板，避免使用 HTML 浏览页。ref 默认 main，支持单段分支名、标签或提交 ID。path 为仓库相对路径，可含子目录，不允许上级目录。使用 UTF-8 和 `## 标题` 加正文的格式。

### MySQL 业务表

业务库单独配置 rag.faq.*，请使用只读账号。需要已有 business_faq 表，包含数值 id、非空 question 和 answer、status、category。参数化查询只读取 status=1 且 category 匹配的行，按 id 排序。应用不会创建或更改业务表。

### HTTP API

GET 请求附带 category、page（从 1 开始）、pageSize（50）。支持单页 JSON 数组，或以下分页格式。hasMore 为 true 时继续请求，最多 100 页。服务端应只返回允许进入共享库的已发布正文。

```json
{"items":[{"id":"R01","title":"退款进度","content":"在原订单查看退款状态。"}],"hasMore":false}
```

所有来源均面向小规模短规则。长文章应先拆分，大表需额外设计批量入库，当前启动流程会在内存汇总全部片段。
