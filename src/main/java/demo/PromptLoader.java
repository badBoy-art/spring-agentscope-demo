package demo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** 从类路径按会话范围组合主协调员或专家的系统提示词。 */
@Component
class PromptLoader {
    /**
     * 先读取必需的基础提示词，依次追加租户、场景和用户的补充说明。
     *
     * @param agent 对应提示词文件名的 Agent 标识
     * @param scope 选择定制提示词目录时使用的会话范围
     */
    String load(String agent, ChatScope scope) {
        StringBuilder prompt = new StringBuilder(read(agent + ".md", true));
        String tenant = "tenants/" + scope.tenantId();
        append(prompt, tenant, agent);
        append(prompt, "scenes/" + scope.scene(), agent);
        append(prompt, tenant + "/users/" + scope.userId(), agent);
        return prompt.toString();
    }

    /**
     * 仅在补充提示词有内容时追加到已有文本，并用空行分隔。
     *
     * @param prompt 累积本次系统提示词的缓冲区
     * @param directory 相对 prompts 的定制目录
     * @param agent 决定 Markdown 文件名的 Agent 标识
     */
    private void append(StringBuilder prompt, String directory, String agent) {
        String extra = read(directory + "/" + agent + ".md", false);
        if (!extra.isBlank()) {
            prompt.append("\n\n").append(extra);
        }
    }

    /**
     * 读取并清理 UTF-8 提示词，可选文件缺失时返回空串，必需文件为空则报错。
     *
     * @param path 相对 prompts 目录的文件路径
     * @param required 是否要求文件存在且有内容
     */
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
