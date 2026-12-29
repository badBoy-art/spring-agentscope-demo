package demo;

import com.zaxxer.hikari.HikariDataSource;
import io.agentscope.harness.agent.HarnessAgent;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "agentscope.workspace=target/test-workspace")
@EnabledIfEnvironmentVariable(named = "SKILL_DB_ENABLED", matches = "true")
class MysqlSkillRepositoryTest {
    @Test
    void readsSeedAndScopesFinanceSkill(@Autowired HikariDataSource pool,
            @Autowired HarnessAgent.Builder builder, @TempDir Path workspace) {
        var repository = new MysqlSkillRepository(pool, "default");
        String name = "finance-analysis";
        assertTrue(repository.getAllSkillNames().contains(name));
        assertTrue(repository.getSkill(name).getSkillContent().contains("query_finance"));
        assertFalse(repository.isWriteable());
        assertFalse(new MysqlSkillRepository(pool, "empty-test-tenant").skillExists(name));
        var expert = builder.buildSubagentEntries(workspace).stream()
                .filter(entry -> entry.name().equals("finance_agent")).findFirst().orElseThrow();
        assertTrue(expert.declaration().getSkills().contains(name));
    }
}
