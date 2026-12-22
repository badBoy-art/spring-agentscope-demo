package demo;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.UserMessage;
import io.agentscope.harness.agent.HarnessAgent;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AgentController {
    private final HarnessAgent.Builder builder;

    public AgentController(HarnessAgent.Builder builder) {
        this.builder = builder;
    }

    public record Question(String message) {}
    public record Answer(String sessionId, String answer) {}

    @PostMapping("/api/chat")
    public Answer chat(@RequestBody Question input) {
        if (input.message() == null || input.message().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "消息不能为空");
        }
        String sessionId = UUID.randomUUID().toString();
        var ctx = RuntimeContext.builder().userId("demo").sessionId(sessionId).build();
        try (HarnessAgent agent = builder.build()) {
            var result = agent.call(new UserMessage(input.message()), ctx)
                    .block(Duration.ofMinutes(2));
            if (result == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
            return new Answer(sessionId, result.getTextContent());
        }
    }
}
