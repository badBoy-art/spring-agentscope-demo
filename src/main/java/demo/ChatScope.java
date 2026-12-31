package demo;

import java.nio.file.Path;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * 固定一次会话的身份和场景，这些标识同时用作目录名。
 *
 * @param tenantId 店铺标识，用于选择租户提示词和数据库技能
 * @param userId 用户标识，用于区分个人提示词和历史会话
 * @param scene 业务场景，用于区分常规问答与补货等任务
 */
record ChatScope(String tenantId, String userId, String scene) {
    /** 目录标识的合法格式，限制字符与长度，避免输入改变目录层级。 */
    private static final Pattern KEY = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");

    /** 为缺失的标识填入演示默认值，并拒绝不符合目录规则的标识。 */
    ChatScope {
        tenantId = key(tenantId, "default");
        userId = key(userId, "demo");
        scene = key(scene, "general");
    }

    /**
     * 校验单个目录标识，只有未提供时才使用默认值。
     *
     * @param value 请求中提供的原始标识
     * @param fallback 该标识为 null 时使用的默认值
     */
    private static String key(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        if (!KEY.matcher(value).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "租户、用户或场景标识格式错误");
        }
        return value;
    }

    /**
     * 按租户、用户、场景依次拼接目录，供控制器继续追加会话 UUID。
     *
     * @param root 所有会话共用的存储根目录
     */
    Path directory(Path root) {
        return root.resolve(tenantId).resolve(userId).resolve(scene);
    }
}
