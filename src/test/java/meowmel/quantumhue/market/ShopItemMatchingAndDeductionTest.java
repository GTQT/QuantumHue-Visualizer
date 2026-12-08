package meowmel.quantumhue.market;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShopItemMatchingAndDeductionTest {

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    void rejectsForgedClientShareTag() {
        ItemStack held = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack matching = held.copy();
        ItemStack forged = held.copy();
        forged.setStackDisplayName("Forged");

        assertTrue(ItemStack.areItemsEqual(held, forged));
        assertTrue(ShopDatabase.matchesClientShareTag(held, matching));
        assertFalse(ShopDatabase.matchesClientShareTag(held, forged));
    }

    @Test
    void matchesDecodedAsymmetricShareTagWithoutChangingHeldTag() {
        Item item = new AsymmetricShareTagItem();
        ItemStack held = taggedStackWithCapability(item);
        NBTTagCompound original = held.getTagCompound().copy();
        ItemStack decoded = new ItemStack(item);
        item.readNBTShareTag(decoded, item.getNBTShareTag(held).copy());

        assertFalse(ItemStack.areItemStackShareTagsEqual(held, decoded));
        assertEquals("Original", decoded.getTagCompound().getString("Label"));
        assertTrue(ShopDatabase.matchesClientShareTag(held, decoded));
        assertEquals(original, held.getTagCompound());
    }

    @Test
    void rejectsForgedVisibleTagOnDecodedAsymmetricStack() {
        Item item = new AsymmetricShareTagItem();
        ItemStack held = taggedStackWithCapability(item);
        ItemStack decoded = new ItemStack(item);
        NBTTagCompound forged = item.getNBTShareTag(held).copy();
        forged.getCompoundTag("NBT").setString("Label", "Forged");
        item.readNBTShareTag(decoded, forged);

        assertTrue(ItemStack.areItemsEqual(held, decoded));
        assertEquals("Forged", decoded.getTagCompound().getString("Label"));
        assertFalse(ShopDatabase.matchesClientShareTag(held, decoded));
    }

    @Test
    void plainSaleLeavesTaggedSwordUntouched() {
        IInventory inventory = new InventoryBasic("shop", false, 5);
        ItemStack tagged = new ItemStack(Items.DIAMOND_SWORD).setStackDisplayName("Named");
        ItemStack plain = new ItemStack(Items.DIAMOND_SWORD);
        inventory.setInventorySlotContents(0, tagged);
        inventory.setInventorySlotContents(4, plain.copy());

        assertEquals(1, ShopDatabase.countMatching(inventory, plain));
        assertTrue(ShopDatabase.deductMatching(inventory, 4, plain, 1));
        assertTrue(inventory.getStackInSlot(4).isEmpty());
        assertEquals(1, inventory.getStackInSlot(0).getCount());
        assertTrue(ShopDatabase.matchesExact(tagged, inventory.getStackInSlot(0)));
    }

    @Test
    void insufficientTaggedStockLeavesBothSlotsUntouched() {
        IInventory inventory = new InventoryBasic("shop", false, 5);
        ItemStack tagged = new ItemStack(Items.DIAMOND_SWORD).setStackDisplayName("Named");
        inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND_SWORD, 63));
        inventory.setInventorySlotContents(4, tagged.copy());

        assertEquals(1, ShopDatabase.countMatching(inventory, tagged));
        assertFalse(ShopDatabase.deductMatching(inventory, 4, tagged, 64));
        assertEquals(63, inventory.getStackInSlot(0).getCount());
        assertFalse(inventory.getStackInSlot(0).hasTagCompound());
        assertEquals(1, inventory.getStackInSlot(4).getCount());
        assertTrue(ShopDatabase.matchesExact(tagged, inventory.getStackInSlot(4)));
    }

    @Test
    void deductionUsesPreferredSlotBeforeEarlierMatches() {
        IInventory inventory = new InventoryBasic("shop", false, 5);
        inventory.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 3));
        inventory.setInventorySlotContents(4, new ItemStack(Items.DIAMOND, 2));
        ItemStack diamond = inventory.getStackInSlot(4);

        assertEquals(5, ShopDatabase.countMatching(inventory, diamond));
        assertTrue(ShopDatabase.deductMatching(inventory, 4, diamond, 3));
        assertTrue(inventory.getStackInSlot(4).isEmpty());
        assertEquals(2, inventory.getStackInSlot(0).getCount());
    }

    @Test
    void taggedOrderRejectsPlainInventory() {
        IInventory inventory = new InventoryBasic("shop", false, 5);
        ItemStack plain = new ItemStack(Items.DIAMOND_SWORD);
        inventory.setInventorySlotContents(4, plain.copy());
        ItemStack named = plain.copy().setStackDisplayName("Named");
        BuyOrder order = new BuyOrder(named, 1L, 1, false);

        assertEquals(0, ShopDatabase.countMatching(inventory, order.itemStack));
        assertFalse(ShopDatabase.deductMatching(inventory, 4, order.itemStack, 1));
        assertEquals(1, inventory.getStackInSlot(4).getCount());
        assertTrue(ShopDatabase.matchesExact(plain, inventory.getStackInSlot(4)));
    }

    @Test
    void orderLookupDistinguishesTagsOnSameItem() {
        ShopDatabase database = new ShopDatabase();
        ItemStack plain = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack named = plain.copy().setStackDisplayName("Named");
        BuyOrder plainOrder = new BuyOrder(plain, 1L, 1, false);
        BuyOrder namedOrder = new BuyOrder(named, 1L, 1, false);
        database.addBuyOrder(plainOrder);
        database.addBuyOrder(namedOrder);

        assertEquals(1, database.getOrdersForItem(plain).size());
        assertEquals(plainOrder, database.getOrdersForItem(plain).get(0));
        assertEquals(1, database.getOrdersForItem(named).size());
        assertEquals(namedOrder, database.getOrdersForItem(named).get(0));
    }

    private static ItemStack taggedStackWithCapability(Item item) {
        ItemStack stack = new ItemStack(item);
        NBTTagCompound visible = new NBTTagCompound();
        visible.setString("Label", "Original");
        NBTTagCompound capability = new NBTTagCompound();
        capability.setInteger("SelectedSlot", 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("NBT", visible);
        tag.setTag("Cap", capability);
        stack.setTagCompound(tag);
        return stack;
    }

    private static class AsymmetricShareTagItem extends Item {

        @Override
        public boolean getShareTag() {
            return true;
        }

        @Override
        public NBTTagCompound getNBTShareTag(ItemStack stack) {
            NBTTagCompound tag = stack.getTagCompound();
            if (tag.hasKey("Cap")) {
                return tag;
            }
            NBTTagCompound shareTag = new NBTTagCompound();
            shareTag.setTag("NBT", tag);
            return shareTag;
        }

        @Override
        public void readNBTShareTag(ItemStack stack, NBTTagCompound tag) {
            tag.removeTag("Cap");
            stack.setTagCompound(tag.getCompoundTag("NBT"));
        }
    }
}
