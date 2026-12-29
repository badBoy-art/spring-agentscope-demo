package demo.logistics;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class LogisticsTools {
    @Tool(name = "query_logistics", description = "按订单编号查询演示物流状态和最新位置")
    public String logistics(@ToolParam(description = "订单编号") String orderNo) {
        return switch (orderNo) {
            case "10001" -> "演示订单 10001，顺丰速运，运输中，上海转运中心。";
            case "10002" -> "演示订单 10002，顺丰速运，已签收。";
            default -> "未找到该演示订单。";
        };
    }

    @Tool(name = "query_delivery_time", description = "按订单编号查询演示预计送达时间")
    public String delivery(@ToolParam(description = "订单编号") String orderNo) {
        return switch (orderNo) {
            case "10001" -> "演示订单 10001，预计明日下午送达。";
            case "10002" -> "演示订单 10002 已签收。";
            default -> "未找到该演示订单。";
        };
    }
}
