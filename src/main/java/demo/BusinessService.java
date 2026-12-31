package demo;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 提供固定订单、商品和财务数据，方便在没有业务后台时演示工具调用。 */
@Service
public class BusinessService {
    /** 返回今日已支付订单数与售出件数，供订单专家区分两个统计口径。 */
    public String orders() { return "今日已支付 12 单，售出 18 件。"; }

    /**
     * 单个演示商品的库存快照。
     *
     * @param name 用于关键词匹配和结果展示的商品名称
     * @param stock 当前剩余件数，供库存专家判断是否低于预警线
     */
    private record Product(String name, int stock) {
        /** 将商品名和库存数量组成一行供查询工具返回的文字。 */
        String summary() { return name + "剩 " + stock + " 件"; }
    }

    /** 库存查询与名称检索共享的演示商品清单，与 Milvus 商品样例独立。 */
    private final List<Product> products = List.of(
            new Product("无线机械键盘", 6),
            new Product("无线鼠标", 25),
            new Product("USB 数据线", 32));

    /** 列出所有商品的剩余库存和预警线，供补货分析使用。 */
    public String inventory() {
        return "库存预警线为 10 件，" + products.stream()
                .map(Product::summary).collect(Collectors.joining("，")) + "。";
    }

    /**
     * 忽略大小写按名称片段查库存，分别提示空关键词和无匹配的情况。
     *
     * @param keyword 商品名称的一部分，例如 USB
     */
    public String searchProducts(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return "请提供商品名称关键词。";
        }
        String term = keyword.strip().toLowerCase(Locale.ROOT);
        String matches = products.stream()
                .filter(product -> product.name().toLowerCase(Locale.ROOT).contains(term))
                .map(Product::summary)
                .collect(Collectors.joining("，"));
        return matches.isEmpty() ? "未找到匹配的商品。" : matches;
    }


    /** 返回当日收款、退款和净收入示例，供财务专家核账。 */
    public String finance() { return "今日收款 1800 元，退款 100 元，净收入 1700 元。"; }
}
