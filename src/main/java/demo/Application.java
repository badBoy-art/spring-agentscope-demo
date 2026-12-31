package demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Spring Boot 主应用入口，负责启动聊天服务并扫描业务组件。 */
@SpringBootApplication
public class Application {
    /**
     * 启动主应用，按激活的配置加载知识来源、模型和工具。
     *
     * @param args 命令行参数，例如要激活的 Spring 配置
     */
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
