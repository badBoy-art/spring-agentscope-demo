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

/** 启用技能数据库时验证预置财务技能及租户间的可见性。 */
@SpringBootTest(properties = "agentscope.workspace=target/test-workspace")
@EnabledIfEnvironmentVariable(named = "SKILL_DB_ENABLED", matches = "true")
class MysqlSkillRepositoryTest {
    /**
     * 检查默认租户技能内容、仓库只读性、空租户隔离及财务专家的技能授权。
     *
     * @param pool 连接已初始化技能表的共享数据源
     * @param builder 用于取得财务专家声明的构建器
     * @param workspace 构建专家时隔离测试文件的临时工作目录
     */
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
