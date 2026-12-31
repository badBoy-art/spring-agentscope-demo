package demo;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Map;
import java.util.Set;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/** 为 Excel、Git 原文和文章接口提供统一的远程下载及连接限制。 */
@Component
class KnowledgeHttp {
    /** Spring 配置环境，按策略类型和连接别名查找可信地址及可选令牌。 */
    private final Environment env;

    /**
     * 绑定远程连接配置的查询入口。
     *
     * @param env 包含 rag.remote 配置的运行环境
     */
    KnowledgeHttp(Environment env) {
        this.env = env;
    }

    /**
     * 展开可信地址模板并发起限时 GET 请求，拒绝重定向和超过 10 MiB 的响应。
     * 每种策略独立配置可信地址。来源表只提供变量，不接收任意 URL 或认证头。
     *
     * @param source 提供策略类型、连接别名以及出错时显示的来源标识
     * @param variables 替换文件编号、版本或路径等模板占位符的值
     * @param query 追加到请求的分类、页码等查询参数
     */
    byte[] get(KnowledgeSource source, Map<String, String> variables, Map<String, ?> query) throws IOException {
        String alias = source.config().required("connection").asText("");
        if (!alias.matches("[a-z][a-z0-9-]{0,47}")) {
            throw new IllegalArgumentException("无效的连接名");
        }
        String prefix = "rag.remote." + source.type().toLowerCase(java.util.Locale.ROOT) + "." + alias;
        String template = env.getRequiredProperty(prefix + ".url");
        if (!template.contains("://")) {
            throw new IllegalArgumentException("请配置完整的来源地址");
        }
        String authority = template.split("://", 2)[1].split("[/?]", 2)[0];
        if (authority.contains("{")) {
            throw new IllegalArgumentException("主机不能使用模板变量");
        }
        // Git 原文地址中的目录分隔符需要保留。
        if (variables.containsKey("path")) {
            template = template.replace("{path}", variables.get("path"));
        }
        var builder = UriComponentsBuilder.fromUriString(template);
        query.forEach(builder::queryParam);
        URI uri = builder.encode().buildAndExpand(variables).toUri();
        if (uri.getHost() == null || uri.getUserInfo() != null ||
                !("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme())
                        && Set.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost())))) {
            throw new IllegalArgumentException("仅支持 HTTPS 或本机 HTTP");
        }

        var connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(10000);
        connection.setInstanceFollowRedirects(false);
        String token = env.getProperty(prefix + ".token", "");
        if (!token.isBlank()) {
            connection.setRequestProperty("Authorization", "Bearer " + token);
        }
        try {
            int status = connection.getResponseCode();
            if (status != 200) {
                throw new IOException(source.key() + " HTTP " + status);
            }
            try (var input = connection.getInputStream()) {
                int limit = 10 * 1024 * 1024;
                byte[] bytes = input.readNBytes(limit + 1);
                if (bytes.length > limit) {
                    throw new IOException(source.key() + " 超过 10 MiB");
                }
                return bytes;
            }
        } finally {
            connection.disconnect();
        }
    }

    /**
     * 校验单个文件名或路径段，拒绝目录跳转标记与路径分隔符。
     *
     * @param value 进入路径模板前的原始片段
     */
    static String segment(String value) {
        if (!value.matches("[\\p{L}0-9_. -]+") || value.isBlank() || value.equals(".") || value.equals("..")) {
            throw new IllegalArgumentException("无效的路径段");
        }
        return value;
    }
}
