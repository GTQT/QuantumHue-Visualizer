package meowmel.quantumhue.market;

import net.minecraft.init.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static meowmel.quantumhue.market.SystemShopFixtures.catalog;
import static meowmel.quantumhue.market.SystemShopFixtures.category;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SystemShopCatalogTest {

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    void sameItemInTwoCategoriesHasIndependentPriceBundleSizeAndStock() {
        ShopConfig.SystemShop config = new ShopConfig.SystemShop();
        config.categories.add(category("tools", 15L, 1, 2));
        config.categories.add(category("bundles", 60L, 4096, 1));
        ShopDatabase database = new ShopDatabase();
        database.addSystemSold("tools/arrow", 2);

        SystemShopCatalog catalog = SystemShopCatalog.build(config, database);
        SystemShopCatalog.Entry single = catalog.find("tools", "arrow");
        SystemShopCatalog.Entry bundle = catalog.find("bundles", "arrow");
        assertEquals(15L, single.price);
        assertEquals(1, single.count);
        assertTrue(single.soldOut());
        assertEquals(60L, bundle.price);
        assertEquals(4096, bundle.count);
        assertEquals(64, bundle.stack.getCount());
        assertEquals(1, bundle.stock);
        assertNull(catalog.find("retired", "arrow"));
        assertNull(catalog.find("tools", "retired"));
    }

    @Test
    void rebuildingAppliesPriorSalesEvenWhenConfiguredStockIsReduced() {
        ShopDatabase database = new ShopDatabase();
        database.addSystemSold(SystemShopCatalog.stockKey("tools", "arrow"), 3);

        SystemShopCatalog.Entry remaining = catalog(5L, 2, 4, database).find("tools", "arrow");
        SystemShopCatalog.Entry exhausted = catalog(5L, 2, 2, database).find("tools", "arrow");
        SystemShopCatalog.Entry unlimited = catalog(5L, 2, -1, database).find("tools", "arrow");
        assertEquals(1, remaining.stock);
        assertFalse(remaining.soldOut());
        assertEquals(0, exhausted.stock);
        assertTrue(exhausted.soldOut());
        assertEquals(-1, unlimited.stock);
        assertFalse(unlimited.soldOut());
    }
}
