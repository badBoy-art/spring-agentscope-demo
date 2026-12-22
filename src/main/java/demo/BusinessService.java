package demo;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class BusinessService {
    public String orders() { return "今日已支付 12 单，售出 18 件。"; }

    private record Product(String name, int stock) {
        String summary() { return name + "剩 " + stock + " 件"; }
    }

    private final List<Product> products = List.of(
            new Product("无线机械键盘", 6),
            new Product("无线鼠标", 25),
            new Product("USB 数据线", 32));

    public String inventory() {
        return "库存预警线为 10 件，" + products.stream()
                .map(Product::summary).collect(Collectors.joining("，")) + "。";
    }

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


    public String finance() { return "今日收款 1800 元，退款 100 元，净收入 1700 元。"; }
}
