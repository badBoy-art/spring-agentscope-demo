package demo;

import io.agentscope.core.skill.repository.FileSystemSkillRepository;
import java.nio.file.Path;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 配置本地文件技能以及按需开启的 MySQL 只读技能数据源。 */
@Configuration(proxyBeanMethods = false)
class SkillConfiguration {
    /**
     * 从指定目录加载技能文件，让 Agent 获取业务分析步骤。
     *
     * @param directory 存放各技能子目录的文件系统路径
     */
    @Bean
    FileSystemSkillRepository businessSkills(@Value("${agentscope.skills-dir}") Path directory) {
        return new FileSystemSkillRepository(directory, false);
    }

    /**
     * 仅在启用 MySQL 技能时创建共享只读连接池，由 Spring 在关闭时回收。
     *
     * @param url 存放技能表的数据库 JDBC 地址
     * @param username 读取技能的数据库账号
     * @param password 技能库的登录凭证
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "skills.mysql.enabled", havingValue = "true")
    HikariDataSource skillDataSource(@Value("${skills.mysql.url}") String url,
            @Value("${skills.mysql.username}") String username,
            @Value("${skills.mysql.password}") String password) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setReadOnly(true);
        config.setMaximumPoolSize(4);
        config.setConnectionTimeout(5000);
        return new HikariDataSource(config);
    }
}
