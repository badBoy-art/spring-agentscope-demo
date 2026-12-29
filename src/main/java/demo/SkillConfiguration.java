package demo;

import io.agentscope.core.skill.repository.FileSystemSkillRepository;
import java.nio.file.Path;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class SkillConfiguration {
    @Bean
    FileSystemSkillRepository businessSkills(@Value("${agentscope.skills-dir}") Path directory) {
        return new FileSystemSkillRepository(directory, false);
    }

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
