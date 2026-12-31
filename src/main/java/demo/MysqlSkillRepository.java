package demo;

import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.skill.repository.AgentSkillRepositoryInfo;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

/** 每个仓库只读取一个租户已启用的技能，维护者通过 SQL 发布技能。 */
public final class MysqlSkillRepository implements AgentSkillRepository {
    /** 查询技能名称、描述和正文的基础语句，始终按租户和启用状态过滤。 */
    private static final String SELECT = """
            SELECT skill_name, description, content
            FROM agentscope_demo_skill
            WHERE tenant_id = ? AND enabled = 1
            """;

    /** 由应用管理的共享数据库连接池，每次查询借用并归还连接。 */
    private final DataSource pool;

    /** 本仓库绑定的租户标识，所有查询都以此限定可见技能。 */
    private final String tenantId;

    /**
     * 创建只服务于当前租户的技能仓库，避免跨会话切换共享状态。
     *
     * @param pool 用于读取技能表的共享数据源
     * @param tenantId 当前会话所属的租户标识
     */
    public MysqlSkillRepository(DataSource pool, String tenantId) {
        this.pool = pool;
        this.tenantId = tenantId;
    }

    /**
     * 按名称查找当前租户的技能，名称为空或未找到时返回 null。
     *
     * @param name Agent 请求加载的技能名称
     */
    @Override
    public AgentSkill getSkill(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return query(name).stream().findFirst().orElse(null);
    }

    /** 列出当前租户所有已启用技能，按名称排序。 */
    @Override
    public List<AgentSkill> getAllSkills() {
        return query(null);
    }

    /**
     * 通过参数化查询加载技能内容并转换成 AgentScope 技能对象。
     *
     * @param name 指定单个技能名，传 null 时读取全部已启用技能
     */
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

    /** 提供技能名称列表，供 Agent 发现当前可用的技能。 */
    @Override
    public List<String> getAllSkillNames() {
        return getAllSkills().stream().map(AgentSkill::getName).toList();
    }

    /**
     * 判断指定技能对当前租户是否可见。
     *
     * @param name 待检查的技能名称
     */
    @Override
    public boolean skillExists(String name) {
        return getSkill(name) != null;
    }

    /** 返回 mysql 来源标记，便于区分数据库技能和文件技能。 */
    @Override
    public String getSource() {
        return "mysql";
    }

    /** 声明仓库只读，调用方可据此禁用写入入口。 */
    @Override
    public boolean isWriteable() {
        return false;
    }

    /**
     * 拒绝通过 Agent 保存技能，即使要求覆盖也返回 false。
     *
     * @param skills 调用方请求保存的技能列表
     * @param force 调用方是否要求强制覆盖，不能改变只读限制
     */
    @Override
    public boolean save(List<AgentSkill> skills, boolean force) {
        return false;
    }

    /**
     * 拒绝通过 Agent 删除数据库技能，返回 false。
     *
     * @param name 请求删除的技能名称
     */
    @Override
    public boolean delete(String name) {
        return false;
    }

    /**
     * 维持仓库只读状态，请求开启写权限时抛出异常。
     *
     * @param writeable 调用方期望的可写状态
     */
    @Override
    public void setWriteable(boolean writeable) {
        if (writeable) {
            throw new UnsupportedOperationException("演示技能仓库只读");
        }
    }

    /** 返回来源、表名和只读标记，供框架展示仓库信息。 */
    @Override
    public AgentSkillRepositoryInfo getRepositoryInfo() {
        return new AgentSkillRepositoryInfo(getSource(), "agentscope_demo_skill", false);
    }
}
