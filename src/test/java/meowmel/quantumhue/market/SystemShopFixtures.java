package meowmel.quantumhue.market;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

public final class SystemShopFixtures {

    private SystemShopFixtures() {}

    public static SystemShopCatalog catalog(long price, int count, int stock) {
        return catalog(price, count, stock, null);
    }

    public static SystemShopCatalog catalog(long price, int count, int stock, ShopDatabase database) {
        ShopConfig.SystemShop config = new ShopConfig.SystemShop();
        config.categories.add(category("tools", price, count, stock));
        return SystemShopCatalog.build(config, database);
    }

    static ShopConfig.Category category(String id, long price, int count, int stock) {
        ShopConfig.Category category = new ShopConfig.Category(id, id, "");
        ShopConfig.Item item = new ShopConfig.Item("minecraft:arrow", 0, "Arrow", count, price, stock);
        item.id = "arrow";
        item.prototype = new ItemStack(Items.ARROW);
        category.items.add(item);
        return category;
    }
}
