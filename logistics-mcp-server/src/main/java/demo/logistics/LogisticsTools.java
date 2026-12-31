package demo.logistics;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** 提供固定订单样例，便于在没有真实物流接口时验证 MCP 调用。 */
@Component
public class LogisticsTools {
    /**
     * 查询包裹状态和最近位置，查不到时返回提示。
     *
     * @param orderNo 演示订单编号，如 10001
     */
    @Tool(name = "query_logistics", description = "按订单编号查询演示物流状态和最新位置")
    public String logistics(@ToolParam(description = "订单编号") String orderNo) {
        return switch (orderNo) {
            case "10001" -> "演示订单 10001，顺丰速运，运输中，上海转运中心。";
            case "10002" -> "演示订单 10002，顺丰速运，已签收。";
            default -> "未找到该演示订单。";
        };
    }

    /**
     * 查询预计送达时间，已签收的订单直接返回签收状态。
     *
     * @param orderNo 需要跟踪的订单编号
     */
    @Tool(name = "query_delivery_time", description = "按订单编号查询演示预计送达时间")
    public String delivery(@ToolParam(description = "订单编号") String orderNo) {
        return switch (orderNo) {
            case "10001" -> "演示订单 10001，预计明日下午送达。";
            case "10002" -> "演示订单 10002 已签收。";
            default -> "未找到该演示订单。";
        };
    }
}
