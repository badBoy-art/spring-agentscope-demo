package demo;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class BusinessTools {
    private final BusinessService service;

    public BusinessTools(BusinessService service) {
        this.service = service;
    }

    @Tool(name = "query_orders", description = "查询今日演示订单与销量")
    public String orders() { return service.orders(); }

    @Tool(name = "query_inventory", description = "查询演示库存与预警线")
    public String inventory() { return service.inventory(); }

    @Tool(name = "search_products", description = "按商品名称片段模糊搜索演示商品，返回匹配的商品名称和库存")
    public String searchProducts(
            @ToolParam(name = "keyword", description = "商品名称关键词，例如无线、键盘或 USB", required = true)
            String keyword) {
        return service.searchProducts(keyword);
    }

    @Tool(name = "query_finance", description = "查询今日演示收入与退款")
    public String finance() { return service.finance(); }
}
