package demo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
class PromptLoader {
    String load(String agent, ChatScope scope) {
        StringBuilder prompt = new StringBuilder(read(agent + ".md", true));
        String tenant = "tenants/" + scope.tenantId();
        append(prompt, tenant, agent);
        append(prompt, "scenes/" + scope.scene(), agent);
        append(prompt, tenant + "/users/" + scope.userId(), agent);
        return prompt.toString();
    }

    private void append(StringBuilder prompt, String directory, String agent) {
        String extra = read(directory + "/" + agent + ".md", false);
        if (!extra.isBlank()) {
            prompt.append("\n\n").append(extra);
        }
    }

    private String read(String path, boolean required) {
        ClassPathResource resource = new ClassPathResource("prompts/" + path);
        if (!required && !resource.exists()) {
            return "";
        }
        try {
            String text = resource.getContentAsString(StandardCharsets.UTF_8).strip();
            if (required && text.isEmpty()) {
                throw new IllegalStateException("提示词为空 " + path);
            }
            return text;
        } catch (IOException e) {
            throw new UncheckedIOException("无法加载提示词 " + path, e);
        }
    }
}
