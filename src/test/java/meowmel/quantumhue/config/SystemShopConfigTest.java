package meowmel.quantumhue.config;

import meowmel.quantumhue.market.ShopConfig;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SystemShopConfigTest {

    @Test
    void registrationClampsNegativePriceAndNormalizesUnlimitedStock() {
        ShopConfig.Item invalid = new ShopConfig.Item("minecraft:stone", -1, "", 0, -12L, -7);
        ShopConfig.Item limited = new ShopConfig.Item("minecraft:paper", 0, "", 4097, Long.MAX_VALUE, 0);

        List<ShopConfig.Item> items = PageConfigs.normalizeItems(Arrays.asList(invalid, limited));

        assertEquals(2, items.size());
        assertEquals(0L, items.get(0).price);
        assertEquals(1, items.get(0).count);
        assertEquals(-1, items.get(0).stock);
        assertEquals(0, items.get(0).meta);
        assertEquals(4096, items.get(1).count);
        assertEquals(Long.MAX_VALUE, items.get(1).price);
        assertEquals(0, items.get(1).stock);
    }

    @Test
    void skipsMissingItemsAndDisambiguatesStockIdsWithinEachCategory() {
        ShopConfig.Item first = new ShopConfig.Item("minecraft:dye", 4, "", 1, 8L, 3);
        ShopConfig.Item second = new ShopConfig.Item("minecraft:dye", 4, "", 4, 25L, 2);
        ShopConfig.Item named = new ShopConfig.Item("minecraft:dye", 5, "", 1, 7L, 1);
        named.id = "  special  ";

        List<ShopConfig.Item> items = PageConfigs.normalizeItems(Arrays.asList(
                null, new ShopConfig.Item(), first, second, named));

        assertEquals(3, items.size());
        assertEquals("minecraft:dye#4", items.get(0).id);
        assertEquals("minecraft:dye#4_2", items.get(1).id);
        assertEquals("special", items.get(2).id);
    }
}
