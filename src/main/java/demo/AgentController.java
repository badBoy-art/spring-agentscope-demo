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

@RestController
public class AgentController {
    private final AgentConfiguration agents;
    private final Path sessions;
    private final Set<Path> active = ConcurrentHashMap.newKeySet();

    public AgentController(AgentConfiguration agents, @Value("${agentscope.workspace}") Path workspace) {
        this.agents = agents;
        this.sessions = workspace.resolve("sessions");
    }

    public record Question(String message, UUID sessionId, String tenantId, String userId, String scene) {
    }

    public record Answer(String sessionId, String answer) {
    }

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
