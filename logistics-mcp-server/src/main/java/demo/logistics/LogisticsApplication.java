package demo.logistics;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/** 独立运行的物流 MCP 服务，供订单专家跨进程查询演示订单。 */
@SpringBootApplication
public class LogisticsApplication {
    /**
     * 启动物流服务并加载 Spring AI 的 MCP 服务端配置。
     *
     * @param args 传给 Spring Boot 的启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(LogisticsApplication.class, args);
    }

    /**
     * 将物流查询方法发布为 MCP 客户端可发现的工具。
     *
     * @param tools 提供物流状态和送达时间的工具实例
     */
    @Bean
    ToolCallbackProvider logisticsProvider(LogisticsTools tools) {
        return MethodToolCallbackProvider.builder().toolObjects(tools).build();
    }
}
