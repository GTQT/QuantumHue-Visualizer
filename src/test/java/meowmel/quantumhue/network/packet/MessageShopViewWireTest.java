package meowmel.quantumhue.network.packet;

import gregtech.api.items.toolitem.ItemGTToolbelt.ToolStackHandler;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import meowmel.quantumhue.market.BuyOrder;
import meowmel.quantumhue.market.MarketItem;
import meowmel.quantumhue.market.TradeItem;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.GameData;
import net.minecraftforge.registries.RegistryManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
class MessageShopViewWireTest {

    private static final String PUBLIC_DISPLAY = "PublicDisplay";
    private static final String PRIVATE_DATA = "PrivateContainerData";
    private static final String PRIVATE_CONTENTS = "private-container-contents";
    private static Item displayItem;
    private static boolean registryWasLocked;

    @BeforeAll
    static void registerDisplayItem() {
        Bootstrap.register();
        ForgeRegistry<Item> registry = RegistryManager.ACTIVE.getRegistry(GameData.ITEMS);
        assertEquals(RegistryManager.VANILLA.<Item>getRegistry(GameData.ITEMS).getEntries(), registry.getEntries());
        registryWasLocked = registry.isLocked();
        displayItem = new DisplayItem().setRegistryName("quantumhue_test", "wire_display");
        registry.unfreeze();
        registry.register(displayItem);
    }

    @AfterAll
    static void restoreItemRegistry() {
        if (displayItem != null) {
            GameData.revert(RegistryManager.VANILLA, GameData.ITEMS, registryWasLocked);
        }
    }

    @Test
    void listingRoundTripKeepsBusinessFieldsAndOnlySharesDisplayTag() throws ReflectiveOperationException {
        TradeItem listing = new TradeItem(displayStack(), 4_000_000_001L, 256,
                new UUID(67L, 89L), "卖家");
        listing.id = new UUID(23L, 45L);
        listing.createTime = 1_700_000_000_123L;
        listing.expireTime = 1_700_003_600_456L;

        MessageShopView decoded = roundTrip(MessageShopView.listings(
                Collections.singletonList(listing), 4321L, true, 0));
        TradeItem received = readEntry(decoded, "listings", TradeItem.class);
        assertMarketFields(listing, received);
        assertEquals(listing.sellerUUID, received.sellerUUID);
        assertEquals(listing.sellerName, received.sellerName);
        assertDisplayStack(listing.itemStack, received.itemStack);
    }

    @Test
    void orderRoundTripKeepsProgressAndOnlySharesDisplayTag() throws ReflectiveOperationException {
        BuyOrder order = new BuyOrder(displayStack(), 5_000_000_002L, 1024, true);
        order.id = new UUID(11L, 13L);
        order.totalBought = 37;
        order.createTime = 1_710_000_000_123L;
        order.expireTime = 1_710_007_200_456L;

        MessageShopView decoded = roundTrip(MessageShopView.buyOrders(
                Collections.singletonList(order), 1234L, false));
        BuyOrder received = readEntry(decoded, "buyOrders", BuyOrder.class);
        assertMarketFields(order, received);
        assertEquals(order.totalBought, received.totalBought);
        assertEquals(order.isSystemOrder, received.isSystemOrder);
        assertDisplayStack(order.itemStack, received.itemStack);
    }

    @Test
    void toolbeltPreviewIncludesOnlySelectedToolShareTag() {
        String previewKey = "quantumhue:market_selected_tool";
        ItemStack belt = new ItemStack(Items.LEATHER).setStackDisplayName("belt");
        ItemStack selected = displayStack();
        ToolStackHandler inventory = new ToolStackHandler(4);
        inventory.setStackInSlot(0, new ItemStack(Items.DIAMOND_PICKAXE).setStackDisplayName("unselected-tool"));
        inventory.setStackInSlot(2, selected);
        inventory.setSelectedSlot(2);
        NBTTagCompound originalInventory = inventory.serializeNBT();

        ItemStack display = MessageShopView.ToolbeltDisplay.create(belt, inventory);
        String wire = new String(display.getTagCompound().getByteArray(previewKey), StandardCharsets.ISO_8859_1);
        assertTrue(wire.contains(PUBLIC_DISPLAY));
        assertFalse(wire.contains(PRIVATE_CONTENTS));
        assertFalse(wire.contains("unselected-tool"));
        assertFalse(belt.getTagCompound().hasKey(previewKey));
        assertEquals(originalInventory, inventory.serializeNBT());

        ToolStackHandler received = new ToolStackHandler(4);
        MessageShopView.ToolbeltDisplay.restore(display, received);
        assertEquals(0, received.getSelectedSlot());
        assertDisplayStack(selected, received.getSelectedStack());
        assertTrue(received.getStackInSlot(2).isEmpty());
        assertEquals(belt.getTagCompound(), display.getTagCompound());
    }

    private static MessageShopView roundTrip(MessageShopView original) {
        ByteBuf buf = Unpooled.buffer();
        try {
            original.toBytes(buf);
            String wire = buf.toString(StandardCharsets.ISO_8859_1);
            assertTrue(wire.contains(PUBLIC_DISPLAY));
            assertFalse(wire.contains(PRIVATE_DATA));
            assertFalse(wire.contains(PRIVATE_CONTENTS));

            MessageShopView decoded = new MessageShopView();
            decoded.fromBytes(buf);
            assertEquals(0, buf.readableBytes());
            return decoded;
        } finally {
            buf.release();
        }
    }

    private static <T extends MarketItem> T readEntry(MessageShopView message, String name, Class<T> type)
            throws ReflectiveOperationException {
        Field field = MessageShopView.class.getDeclaredField(name);
        field.setAccessible(true);
        List<?> entries = (List<?>) field.get(message);
        assertEquals(1, entries.size());
        return type.cast(entries.get(0));
    }

    private static void assertMarketFields(MarketItem original, MarketItem received) {
        assertEquals(original.id, received.id);
        assertEquals(original.pricePerUnit, received.pricePerUnit);
        assertEquals(original.quantity, received.quantity);
        assertEquals(original.createTime, received.createTime);
        assertEquals(original.expireTime, received.expireTime);
    }

    private static void assertDisplayStack(ItemStack original, ItemStack received) {
        assertFalse(received.isEmpty());
        assertSame(displayItem, received.getItem());
        assertEquals(original.getMetadata(), received.getMetadata());
        assertEquals(1, received.getCount());
        assertEquals(original.getTagCompound().getCompoundTag(PUBLIC_DISPLAY),
                received.getTagCompound().getCompoundTag(PUBLIC_DISPLAY));
        assertFalse(received.getTagCompound().hasKey(PRIVATE_DATA));
        assertEquals(256, original.getCount());
        assertTrue(original.getTagCompound().hasKey(PRIVATE_DATA));
    }

    private static ItemStack displayStack() {
        NBTTagCompound display = new NBTTagCompound();
        display.setString("name", "container");
        NBTTagCompound container = new NBTTagCompound();
        container.setString("contents", PRIVATE_CONTENTS);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(PUBLIC_DISPLAY, display);
        tag.setTag(PRIVATE_DATA, container);
        ItemStack stack = new ItemStack(displayItem, 256, 7);
        stack.setTagCompound(tag);
        return stack;
    }

    private static class DisplayItem extends Item {

        @Override
        public boolean getShareTag() {
            return true;
        }

        @Override
        public NBTTagCompound getNBTShareTag(ItemStack stack) {
            NBTTagCompound shareTag = new NBTTagCompound();
            shareTag.setTag(PUBLIC_DISPLAY, stack.getTagCompound().getCompoundTag(PUBLIC_DISPLAY).copy());
            return shareTag;
        }
    }
}
