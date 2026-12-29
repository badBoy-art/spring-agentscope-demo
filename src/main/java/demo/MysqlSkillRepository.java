package demo;

import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.skill.repository.AgentSkillRepositoryInfo;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

/**
 * 每个仓库只读取一个租户已启用的技能。数据库由应用管理，技能由维护者通过 SQL 发布。
 */
public final class MysqlSkillRepository implements AgentSkillRepository {
    private static final String SELECT = """
            SELECT skill_name, description, content
            FROM agentscope_demo_skill
            WHERE tenant_id = ? AND enabled = 1
            """;
    private final DataSource pool;
    private final String tenantId;

    public MysqlSkillRepository(DataSource pool, String tenantId) {
        this.pool = pool;
        this.tenantId = tenantId;
    }

    @Override
    public AgentSkill getSkill(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return query(name).stream().findFirst().orElse(null);
    }

    @Override
    public List<AgentSkill> getAllSkills() {
        return query(null);
    }

    private List<AgentSkill> query(String name) {
        String sql = SELECT + (name == null ? " ORDER BY skill_name" : " AND skill_name = ?");
        try (var connection = pool.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, tenantId);
            if (name != null) {
                statement.setString(2, name);
            }
            try (var rows = statement.executeQuery()) {
                List<AgentSkill> skills = new ArrayList<>();
                while (rows.next()) {
                    skills.add(AgentSkill.builder()
                            .name(rows.getString("skill_name"))
                            .description(rows.getString("description"))
                            .skillContent(rows.getString("content"))
                            .source(getSource()).build());
                }
                return skills;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("读取 MySQL 技能失败，请检查连接和 sql/skills.sql 初始化结果", e);
        }
    }

    @Override
    public List<String> getAllSkillNames() {
        return getAllSkills().stream().map(AgentSkill::getName).toList();
    }

    @Override
    public boolean skillExists(String name) {
        return getSkill(name) != null;
    }

    @Override
    public String getSource() {
        return "mysql";
    }

    @Override
    public boolean isWriteable() {
        return false;
    }

    @Override
    public boolean save(List<AgentSkill> skills, boolean force) {
        return false;
    }

    @Override
    public boolean delete(String name) {
        return false;
    }

    @Override
    public void setWriteable(boolean writeable) {
        if (writeable) {
            throw new UnsupportedOperationException("演示技能仓库只读");
        }
    }

    @Override
    public AgentSkillRepositoryInfo getRepositoryInfo() {
        return new AgentSkillRepositoryInfo(getSource(), "agentscope_demo_skill", false);
    }
}
