package demo;

import java.nio.file.Path;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * 同一会话的身份和场景固定，标识同时用作目录名。
 */
record ChatScope(String tenantId, String userId, String scene) {
    private static final Pattern KEY = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");

    ChatScope {
        tenantId = key(tenantId, "default");
        userId = key(userId, "demo");
        scene = key(scene, "general");
    }

    private static String key(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        if (!KEY.matcher(value).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "租户、用户或场景标识格式错误");
        }
        return value;
    }

    Path directory(Path root) {
        return root.resolve(tenantId).resolve(userId).resolve(scene);
    }
}
