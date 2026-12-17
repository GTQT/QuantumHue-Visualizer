package meowmel.quantumhue.market;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraft.util.text.translation.LanguageMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SystemShopSchedulerMessageTest {

    private static Map<String, String> vanillaLang;

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
        vanillaLang = loadLangResource("/assets/minecraft/lang/en_us.lang");
    }

    @AfterEach
    void restoreLanguageMap() {
        LanguageMap.replaceWith(new HashMap<>(vanillaLang));
    }

    @Test
    void rendersCleanChineseBroadcastWithHoverEventAndNoRawComponentToString() {
        loadMergedLang("/assets/quantumhue/lang/zh_cn.lang");
        ItemStack diamond = new ItemStack(Items.DIAMOND, 16);
        BuyOrder buyOrder = new BuyOrder(diamond, 250L, 16, true);
        buyOrder.expireTime = System.currentTimeMillis() + 2L * 60L * 60L * 1000L + 30L * 1000L;
        TradeItem sellListing = new TradeItem(diamond, 320L, 8, new UUID(0L, 0L), "§6§l系统");
        sellListing.expireTime = System.currentTimeMillis() + 45L * 60L * 1000L + 30L * 1000L;

        List<ITextComponent> messages = SystemShopScheduler.buildBroadcastMessages(
                Collections.singletonList(buyOrder),
                Collections.singletonList(sellListing));

        assertEquals(4, messages.size());
        assertEquals("=== 系统收购 ===", messages.get(0).getUnformattedText());
        assertEquals("=== 系统出售 ===", messages.get(2).getUnformattedText());

        String buyText = messages.get(1).getUnformattedText();
        String sellText = messages.get(3).getUnformattedText();
        assertFalse(buyText.contains("TextComponent{"), buyText);
        assertFalse(buyText.contains("BaseComponent{"), buyText);
        assertFalse(sellText.contains("TextComponent{"), sellText);
        assertTrue(buyText.contains("收购 [Diamond] x16 @ 250货币/个 (2小时0分钟)"), buyText);
        assertTrue(sellText.contains("出售 [Diamond] x8 @ 320货币/个 (45分钟)"), sellText);

        assertNotNull(findShowItemHover(messages.get(1)));
        assertNotNull(findShowItemHover(messages.get(3)));
    }

    @Test
    void rendersCleanEnglishBroadcastAndSurvivesJsonSerializationRoundTrip() {
        loadMergedLang("/assets/quantumhue/lang/en_us.lang");
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD).setStackDisplayName("Relic Blade");
        BuyOrder buyOrder = new BuyOrder(sword, 1000L, 1, true);
        buyOrder.expireTime = System.currentTimeMillis() + 26L * 60L * 60L * 1000L + 30L * 1000L;

        ITextComponent message = SystemShopScheduler.formatBuyOrderMessage(buyOrder);
        String json = ITextComponent.Serializer.componentToJson(message);
        ITextComponent decoded = ITextComponent.Serializer.jsonToComponent(json);

        assertNotNull(decoded);
        String text = decoded.getUnformattedText();
        assertFalse(text.contains("TextComponent{"), text);
        assertTrue(text.contains("Buying [Relic Blade] x1 @ 1000 currency/ea (1d 2h)"), text);

        HoverEvent hover = findShowItemHover(decoded);
        assertNotNull(hover);
        assertEquals(HoverEvent.Action.SHOW_ITEM, hover.getAction());
        assertTrue(hover.getValue().getUnformattedText().contains("minecraft:diamond_sword"));
    }

    private static HoverEvent findShowItemHover(ITextComponent root) {
        for (ITextComponent part : root) {
            HoverEvent hover = part.getStyle().getHoverEvent();
            if (hover != null && hover.getAction() == HoverEvent.Action.SHOW_ITEM) {
                return hover;
            }
        }
        return null;
    }

    private static void loadMergedLang(String modLangPath) {
        Map<String, String> merged = new HashMap<>(vanillaLang);
        merged.putAll(loadLangResource(modLangPath));
        LanguageMap.replaceWith(merged);
    }

    private static Map<String, String> loadLangResource(String resourcePath) {
        InputStream stream = SystemShopSchedulerMessageTest.class.getResourceAsStream(resourcePath);
        assertNotNull(stream, "Missing lang resource: " + resourcePath);
        return LanguageMap.parseLangFile(stream);
    }
}
