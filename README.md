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
