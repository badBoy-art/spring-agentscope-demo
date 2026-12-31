package demo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

/** 在商品集合具备演示数据时验证真实的向量近邻查询。 */
class MilvusProductsTest {
    /** 双向查询两部演示手机，检查返回了另一件商品并排除了查询基准本身。 */
    @Test
    @EnabledIfSystemProperty(named = "milvus.integration", matches = "true")
    void searchesLocalDemo() {
        var products = new MilvusProducts("http://localhost:19530");
        var result = products.similar(1);
        assertTrue(result.contains("ID 2 华为手机"), result);
        assertFalse(result.contains("ID 1 "), result);
        assertTrue(products.similar(2).contains("ID 1 苹果手机"));
    }
}
