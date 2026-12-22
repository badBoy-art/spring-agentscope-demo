# Spring Boot + AgentScope 业务助手

使用 Spring Boot 3.5.4、AgentScope 2.0.3 和 JDK 21。仅供本机演示，接口没有鉴权，每次请求使用新会话。调用百炼会产生模型费用。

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

## 修改入口

- AgentConfiguration.java 注册主 Agent 和三个 SubagentDeclaration，使用 Java 内联提示词，无需额外复制 Markdown 文件。
- AgentController.java 每次请求创建并关闭 Agent，模型调用最长等待两分钟。
- BusinessTools.java 暴露四个只读查询工具。主 Agent 也能看到业务工具，提示词不构成权限控制。
- BusinessService.java 返回固定样例。接真实数据库前需要增加认证、用户隔离和业务权限校验。
- application.properties 配置模型、工作目录及监听地址。工作目录可能包含会话信息，请勿提交。

默认工作目录为 `/Users/admin/Projects/spring-agentscope-demo/agent-workspace`，与启动位置无关。移动项目后可通过环境变量 `AGENTSCOPE_WORKSPACE` 指定新路径。

## 商品名称模糊搜索

在 `POST /api/chat` 中发送 `{"message":"帮我找商品名包含无线的商品，列出库存"}`。库存子 Agent 可调用 `search_products`，参数为 `{"keyword":"无线"}`。示例商品中匹配无线机械键盘和无线鼠标。搜索按连续子串匹配，忽略首尾空白和英文大小写。
