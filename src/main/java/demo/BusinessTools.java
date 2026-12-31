package demo;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import org.springframework.stereotype.Component;

/** 将业务服务暴露为 AgentScope 工具，让不同专家按权限查询演示数据。 */
@Component
public class BusinessTools {
    /** 业务数据提供方，负责生成工具调用返回的订单、库存和财务结果。 */
    private final BusinessService service;

    /**
     * 绑定工具调用所需的演示数据服务。
     *
     * @param service 执行实际业务查询的服务实例
     */
    public BusinessTools(BusinessService service) {
        this.service = service;
    }

    /** 让订单专家获取今天的订单数与销量。 */
    @Tool(name = "query_orders", description = "查询今日演示订单与销量")
    public String orders() { return service.orders(); }

    /** 让库存专家获取库存明细和预警线。 */
    @Tool(name = "query_inventory", description = "查询演示库存与预警线")
    public String inventory() { return service.inventory(); }

    /**
     * 让库存专家按用户提到的商品名称筛选库存。
     *
     * @param keyword 从提问中提取的商品名称片段
     */
    @Tool(name = "search_products", description = "按商品名称片段模糊搜索演示商品，返回匹配的商品名称和库存")
    public String searchProducts(
            @ToolParam(name = "keyword", description = "商品名称关键词，例如无线、键盘或 USB", required = true)
            String keyword) {
        return service.searchProducts(keyword);
    }

    /** 让财务专家查询今日收款、退款及净收入。 */
    @Tool(name = "query_finance", description = "查询今日演示收入与退款")
    public String finance() { return service.finance(); }
}
