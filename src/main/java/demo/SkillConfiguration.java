package demo;

import io.agentscope.core.skill.repository.FileSystemSkillRepository;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class SkillConfiguration {
    @Bean
    FileSystemSkillRepository businessSkills(@Value("${agentscope.skills-dir}") Path directory) {
        return new FileSystemSkillRepository(directory, false);
    }
}
