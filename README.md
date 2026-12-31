# Spring Boot + AgentScope 业务助手

使用 Spring Boot 3.5.4、AgentScope 2.0.3 和 JDK 21。仅供本机演示，接口没有鉴权。调用百炼会产生模型费用。

## 本机运行（zsh）

```sh
cd /Users/admin/Projects/spring-agentscope-demo
export JAVA_HOME=/Library/Java/JavaVirtualMachines/amazon-corretto-21.jdk/Contents/Home
read -rs 'DASHSCOPE_API_KEY?请输入百炼 API Key：'
export DASHSCOPE_API_KEY
"$JAVA_HOME/bin/java" -jar target/spring-agentscope-demo-1.0.0.jar
```

如需重新构建，在项目目录执行 `mvn clean package`。测试进程使用占位密钥，仅验证 Spring 上下文、Agent 构建和示例工具，无需真实密钥。

另开终端调用

```sh
curl -sS http://127.0.0.1:8080/api/chat \
  -H 'Content-Type: application/json' \
  -d '{"message":"请分别委派给三个专家，汇总今天的销量、库存预警和净收入。"}'
```

返回字段为 sessionId 和 answer。示例数据为售出 18 件、键盘剩 6 件低于预警线、净收入 1700 元。实际委派由模型决定。

## 多轮对话与动态提示词

第一次请求省略 sessionId。以下示例使用 jq 提取返回的会话 ID。

```sh
url=http://127.0.0.1:8080/api/chat
first=$(curl -fsS "$url" -H 'Content-Type: application/json' \
  -d '{"tenantId":"shop20","userId":"alice","scene":"restock","message":"查一下无线机械键盘的库存"}')
echo "$first"
sid=$(echo "$first" | jq -er '.sessionId')
curl -fsS "$url" -H 'Content-Type: application/json' \
  -d "{\"tenantId\":\"shop20\",\"userId\":\"alice\",\"scene\":\"restock\",\"sessionId\":\"$sid\",\"message\":\"它低于预警线吗？\"}"
```

续聊时保持 tenantId、userId、scene 相同，省略时分别使用 default、demo、general。标识为 1 至 64 个小写字母、数字、下划线或短横线，以字母或数字开头。切换身份或场景时省略 sessionId 新建会话。找不到会话返回 404，单实例同一会话并发返回 409。

AgentScope 使用本地文件保存历史，目录为 `agent-workspace/sessions/<tenantId>/<userId>/<scene>/<sessionId>/`。重启需保留工作目录。示例没有自动过期清理。身份由请求方声明，部署到真实环境时应从已认证身份获取租户和用户。

每个 Agent 按以下顺序拼接 `src/main/resources/prompts/` 下的 Markdown。以 main_agent 为例：

1. `main_agent.md` 必需的角色与工具使用规则
2. `tenants/shop20/main_agent.md` 租户要求
3. `scenes/restock/main_agent.md` 补货场景要求
4. `tenants/shop20/users/alice/main_agent.md` 用户输出偏好

后三层缺少文件时跳过。子 Agent 使用同一目录规则，文件名换成 order_agent.md、inventory_agent.md 或 finance_agent.md。修改源码中的 Markdown 后重新打包并重启。不同租户共享演示数据。

## 修改入口

- AgentConfiguration.java 注册主 Agent 和三个 SubagentDeclaration，PromptLoader.java 按请求加载提示词。
- AgentController.java 每次请求创建并关闭 Agent，模型调用最长等待两分钟。
- BusinessTools.java 暴露四个只读查询工具。主 Agent 也能看到业务工具，提示词不构成权限控制。
- BusinessService.java 返回固定样例。接真实数据库前需要增加认证、用户隔离和业务权限校验。
- application.properties 配置模型、工作目录及监听地址。工作目录可能包含会话信息，请勿提交。

默认工作目录为 `/Users/admin/Projects/spring-agentscope-demo/agent-workspace`，与启动位置无关。移动项目后可通过环境变量 `AGENTSCOPE_WORKSPACE` 指定新路径。

## 商品名称模糊搜索

在 `POST /api/chat` 中发送 `{"message":"帮我找商品名包含无线的商品，列出库存"}`。库存子 Agent 可调用 `search_products`，参数为 `{"keyword":"无线"}`。示例商品中匹配无线机械键盘和无线鼠标。搜索按连续子串匹配，忽略首尾空白和英文大小写。

## Skills 与物流 MCP 演示

下面命令从项目根目录运行，两个终端均使用 JDK 21。共享技能目录默认是相对启动目录的 `./agent-workspace/skills`，从其他位置启动请用 `AGENTSCOPE_SKILLS_DIR` 指定绝对路径。仓库只跟踪共享技能，不提交会话文件。

- `SkillConfiguration` 用只读 FileSystemSkillRepository 加载共享技能。库存专家使用 [补货分析](agent-workspace/skills/inventory-restock/SKILL.md)，订单专家使用 [物流分析](agent-workspace/skills/order-logistics-analysis/SKILL.md)。技能指导模型执行步骤，不能保证模型每次都遵循。
- `McpConfiguration` 在 Spring 启动时组装工具。默认不连接物流服务，可单独演示补货。开启后先发现两个物流工具，缺少任一工具会停止启动。应用共享演示连接，每个会话复制 Toolkit，子 Agent 再按声明筛选工具。主 Agent 仍可见这些工具。不要把用户级凭据放入共享连接。
- 物流服务是独立的 Spring Boot 应用，仅监听本机。全部数据为模拟数据，没有真实物流或采购操作。

### 终端一，启动物流服务

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
mvn -f logistics-mcp-server/pom.xml package
"$JAVA_HOME/bin/java" -jar logistics-mcp-server/target/logistics-mcp-server-1.0.0.jar
```

### 终端二，验证工具并启动业务助手

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
mvn -Dmcp.logistics.enabled=true package
# 使用上文方式设置 DASHSCOPE_API_KEY 后启动，聊天会调用模型
LOGISTICS_MCP_ENABLED=true "$JAVA_HOME/bin/java" -jar target/spring-agentscope-demo-1.0.0.jar
```

默认连接 `http://127.0.0.1:9090/mcp`，可用 `LOGISTICS_MCP_URL` 修改。只运行 `mvn test` 时跳过物流联调。开启联调后测试直接调用订单子 Agent 的 MCP 工具，不调用模型。

### 发送示例请求

```sh
curl -sS http://127.0.0.1:8080/api/chat -H 'Content-Type: application/json' \
  -d '{"message":"请让库存专家按补货技能生成补货计划，列出计算依据。","scene":"restock"}'

curl -sS http://127.0.0.1:8080/api/chat -H 'Content-Type: application/json' \
  -d '{"message":"请让订单专家查询订单 10001 的物流位置和预计送达时间。"}'
```

补货示例中键盘剩 6 件，预警线为 10 件，目标库存为 20 件，应建议补货 14 件。物流示例中 10001 在上海转运中心，预计明日下午送达，10002 已签收，其他订单查无记录。

新增技能时在共享目录下创建 `技能名/SKILL.md`，填写 name、description 和具体步骤，并更新 AgentConfiguration 中对应专家的 skills、tools 及提示词。新增 MCP 工具时还需更新服务端 LogisticsTools 和客户端 McpConfiguration 的工具名单，重启两个服务后验证。

## MySQL 技能仓库

数据库功能独立于物流 MCP，默认关闭。开启后，文件技能继续生效，财务专家可使用当前租户启用的 `finance-analysis`。示例只给 `default` 租户发布此技能。仓库按名称查询或列出技能时从数据库读取，不在进程中缓存跨租户结果。

首次初始化时从项目根目录运行以下命令。脚本创建演示表并补齐示例记录，重复执行保留已有同名技能。

```sh
mysql --default-character-set=utf8mb4 -h127.0.0.1 -P3306 -uroot -p test < sql/skills.sql
```

在 zsh 中配置启动环境。默认连接 `jdbc:mysql://127.0.0.1:3306/test`，可用 `SKILL_DB_URL` 和 `SKILL_DB_USERNAME` 修改。应用只需该表 SELECT 权限，实际部署请使用专用只读账号。

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export SKILL_DB_ENABLED=true
export SKILL_DB_USERNAME=root
read -rs 'SKILL_DB_PASSWORD?MySQL 密码：'
export SKILL_DB_PASSWORD
mvn package
# 聊天前按上文配置 DASHSCOPE_API_KEY
"$JAVA_HOME/bin/java" -jar target/spring-agentscope-demo-1.0.0.jar
```

另开终端请求财务核对。

```sh
curl -sS http://127.0.0.1:8080/api/chat -H 'Content-Type: application/json' \
  -d '{"tenantId":"default","message":"请让财务专家使用 finance-analysis 核对今天的收款、退款和净收入。"}'
```

演示结果应为收款 1800 元、退款 100 元、净收入 1700 元。数据库保存技能说明和流程，金额仍由 query_finance 提供。可用下面的 SQL 查看配置。

```sql
SELECT tenant_id, skill_name, description, enabled, updated_at
FROM test.agentscope_demo_skill;
```

维护者可在表内修改 description、content 或 enabled。只发布受信任的指令。当前接口允许请求直接传入 tenantId，查询条件用于演示数据分区，生产环境应从已认证身份获取租户。技能规则不代替业务权限校验。

## 退款知识库实验

保持原有聊天模型配置，启动后向同一个接口提问。

```bash
curl http://127.0.0.1:8080/api/chat -H 'Content-Type: application/json' \
  -d '{"message":"退款提示 RF_409 是什么意思？请附来源。"}'
```

主 Agent 委派给 finance_agent。它通过 search_refund_policy 查规则，通过 query_finance 查今日金额。预期回答包含已有申请、查看原申请进度及 [refund.md#重复申请]。工具选择和最终引用由模型决定。运行 RefundKnowledgeTest、AgentExtensionsTest 可在不调用聊天模型的情况下检查检索和工具注册。

编辑 src/main/resources/knowledge/refund.md，每条规则用一行唯一的二级标题（## 加空格），下一行开始写完整条件、结论与例外。重新打包并重启加载。规则是所有租户共享的演示数据，请勿放入私有资料。

默认按相邻双字重合数量排序。若有可信的 OpenAI 兼容向量服务，在启动前设置以下环境变量（示例地址需替换）。

```bash
export RAG_EMBEDDING_URL='https://example.com/v1/embeddings'
export RAG_EMBEDDING_MODEL='your-embedding-model'
# 如需认证，通过运行环境注入 RAG_EMBEDDING_KEY
```

启用后启动时逐条发送条款并缓存向量，检索时发送问题。服务不可用会导致启动或查询失败。内存全量计算余弦相似度，0.5 为演示阈值，使用真实问答集调优。两路结果按 RRF 融合并取前两条，适合少量规则。迁移到 pgvector 或 Elasticsearch 时保留工具参数及来源格式，替换检索实现。私有资料需从已认证身份获取租户并在两路检索前过滤，不能依赖请求体 tenantId。

## Milvus 商品近邻检索

向 /api/chat 提问“找出与商品 ID 1 相似的商品”。inventory_agent 通过 similar_products 只读访问本机 Milvus（MILVUS_URL 默认 http://localhost:19530，8000 是 Attu）。先按 ID 取 default.product_vector 的 vector，再按 L2 找最多 5 个其他商品。启动不连接 Milvus。该演示集合跨租户共享，与退款知识库、库存样例相互独立。向量来源未知，距离不能直接解释为推荐置信度。

本机样例含 ID 1 苹果手机和 ID 2 华为手机时，用 JDK 21 执行 `mvn -Dmilvus.integration=true -Dtest=MilvusProductsTest test` 验证双向查询。

## 本机 Milvus 退款知识库

项目根目录使用 JDK 21。默认启动仍支持离线关键词检索。启用本机 BGE 与 Milvus 时运行

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
mvn package
"$JAVA_HOME/bin/java" -jar target/spring-agentscope-demo-1.0.0.jar --spring.profiles.active=milvus
```

聊天沿用原项目配置。仅验证本地向量检索可执行 `mvn -Dknowledge.integration=true -Dtest=MilvusKnowledgeTest test`，会同步演示文档到本机集合。可问“货物已经寄出，怎样把钱拿回来？”或“退款提示 RF_409 是什么意思？”。

- 本机 models/bge/ 已放置 Xenova/bge-small-zh-v1.5 的 tokenizer.json 和 onnx/model_quantized.onnx（两文件放在同一目录）。模型未纳入 Git，可通过 RAG_MODEL_DIR 指定路径。迁移到新机器可从 https://huggingface.co/Xenova/bge-small-zh-v1.5/tree/main 下载。
- Java 用 DJL 分词、ONNX Runtime 取首 token 的 512 维表示。milvus 配置优先使用本地模型，忽略远程 RAG_EMBEDDING_*。发送给聊天模型的上下文仍包含召回的条款。
- 本机 default.knowledge_vector 已创建。空环境先执行以下命令一次。使用手动 Int64 主键和动态字段，模型、标题、来源、正文保存在动态字段中。
- 启动同步 refund.md，模型标识和内容决定主键。只补缺失片段，更新后保留旧记录，按当前文档 ID 列表过滤。检索用 COSINE 和双字匹配按 RRF 融合。仅适用于共享小样本，不用于租户私有文档。

```bash
curl http://localhost:19530/v2/vectordb/collections/create -H 'Content-Type: application/json' \
  -d '{"collectionName":"knowledge_vector","dimension":512,"metricType":"COSINE","autoID":false,"primaryFieldName":"id","vectorFieldName":"vector"}'
```

## 使用 MySQL 管理退款知识来源

本机 test 已初始化。新环境先执行 [配置表脚本](sql/knowledge_source.sql)。用环境变量 RAG_DB_PASSWORD 注入密码，RAG_DB_USERNAME 和 RAG_DB_URL 可覆盖本机默认值。项目根目录用 JDK 21 启动：

```bash
java -jar target/spring-agentscope-demo-1.0.0.jar --spring.profiles.active=knowledge-db,milvus
```

只启用 knowledge-db 也可离线测试关键词检索。未启用 knowledge-db 时继续加载内置 refund.md。配置与 Skills 数据源独立。[读取策略与在线 Excel 等扩展示例](docs/knowledge-sources.md)
