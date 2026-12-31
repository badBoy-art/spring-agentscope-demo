package demo;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.UserMessage;
import io.agentscope.harness.agent.HarnessAgent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 处理多轮聊天请求，按租户、用户和场景定位会话并防止并发覆盖历史。 */
@RestController
public class AgentController {
    /** 会话构建入口，每次请求用它创建绑定当前目录的 Agent。 */
    private final AgentConfiguration agents;

    /** 会话存储根目录，创建新对话和检查历史会话时使用。 */
    private final Path sessions;

    /** 当前进程正在处理的会话目录集合，用于拒绝同一会话的重叠请求。 */
    private final Set<Path> active = ConcurrentHashMap.newKeySet();

    /**
     * 接入 Agent 构建配置并确定会话存储位置。
     *
     * @param agents 按请求构建主协调员的配置
     * @param workspace 应用工作目录，使用其 sessions 子目录保存会话
     */
    public AgentController(AgentConfiguration agents, @Value("${agentscope.workspace}") Path workspace) {
        this.agents = agents;
        this.sessions = workspace.resolve("sessions");
    }

    /**
     * 客户端提交的聊天请求，首次提问和后续追问使用同一结构。
     *
     * @param message 本轮问题，不能为空白
     * @param sessionId 首次请求省略，追问时传上次返回的 UUID
     * @param tenantId 区分店铺的演示标识，缺省为 default
     * @param userId 区分用户会话的演示标识，缺省为 demo
     * @param scene 业务场景，缺省为 general，切换时会使用另一组会话
     */
    public record Question(String message, UUID sessionId, String tenantId, String userId, String scene) {
    }

    /**
     * 返回本轮答复和下次追问需要的会话标识。
     *
     * @param sessionId 客户端续聊时需要原样传回的标识
     * @param answer 主协调员汇总各专家结果后生成的文本
     */
    public record Answer(String sessionId, String answer) {
    }

    /**
     * 创建或恢复会话，等待 Agent 回答，并在请求结束时释放会话占用标记。
     *
     * @param input 含问题、可选会话标识和业务范围的请求体
     */
    @PostMapping("/api/chat")
    public Answer chat(@RequestBody Question input) throws IOException {
        if (input.message() == null || input.message().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "消息不能为空");
        }
        ChatScope scope = new ChatScope(input.tenantId(), input.userId(), input.scene());
        String sessionId = (input.sessionId() == null ? UUID.randomUUID() : input.sessionId()).toString();
        Path directory = scope.directory(sessions).resolve(sessionId);
        if (input.sessionId() == null) {
            Files.createDirectories(directory);
        } else if (!Files.isDirectory(directory)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "当前用户和场景下不存在该会话");
        }
        // 同一会话并发写入会覆盖上一轮历史。仅在请求执行期间保留占用标记。
        if (!active.add(directory)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "上一轮对话尚未完成");
        }
        try (HarnessAgent agent = agents.builder(scope, directory).build()) {
            var ctx = RuntimeContext.builder().userId(scope.userId()).sessionId(sessionId).build();
            var result = agent.call(new UserMessage(input.message()), ctx)
                    .block(Duration.ofMinutes(2));
            if (result == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
            }
            return new Answer(sessionId, result.getTextContent());
        } finally {
            active.remove(directory);
        }
    }
}
