package meowmel.quantumhue.tooltips;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class StableItemSubtypeTest {

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    void stableAcrossStoredTimeEnergyAndTimestampTicks() {
        ItemStack tick1 = new ItemStack(Items.CLOCK);
        NBTTagCompound tag1 = new NBTTagCompound();
        tag1.setInteger("storedTime", 100);
        tag1.setLong("Charge", 5000L);
        tag1.setInteger("Energy", 1200);
        tag1.setLong("LastCraftingUse", 10000L);
        tag1.setLong("timestamp", 20000L);
        tick1.setTagCompound(tag1);

        ItemStack tick2 = new ItemStack(Items.CLOCK);
        NBTTagCompound tag2 = new NBTTagCompound();
        tag2.setInteger("storedTime", 101);
        tag2.setLong("Charge", 4980L);
        tag2.setInteger("Energy", 1180);
        tag2.setLong("LastCraftingUse", 10020L);
        tag2.setLong("timestamp", 20050L);
        tick2.setTagCompound(tag2);

        StableItemSubtype first = StableItemSubtype.of(tick1);
        StableItemSubtype second = StableItemSubtype.of(tick2);
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals(TooltipUtils.getItemUniqueId(tick1), TooltipUtils.getItemUniqueId(tick2));
    }

    @Test
    void stableAcrossDamageableDurabilityAndGtToolDurabilityTicks() {
        ItemStack sword1 = new ItemStack(Items.DIAMOND_SWORD, 1, 10);
        ItemStack sword2 = new ItemStack(Items.DIAMOND_SWORD, 1, 42);
        assertEquals(StableItemSubtype.of(sword1), StableItemSubtype.of(sword2));

        ItemStack gtTool1 = gtToolStack("iron", "pickaxe", 5, 1000L);
        ItemStack gtTool2 = gtToolStack("iron", "pickaxe", 9, 950L);
        assertEquals(StableItemSubtype.of(gtTool1), StableItemSubtype.of(gtTool2));
    }

    @Test
    void invalidatesOnGtToolMaterialOrHeadSubtypeChange() {
        ItemStack ironTool = gtToolStack("iron", "pickaxe", 5, 1000L);
        ItemStack steelTool = gtToolStack("steel", "pickaxe", 5, 1000L);
        ItemStack ironWrench = gtToolStack("iron", "wrench", 5, 1000L);

        assertNotEquals(StableItemSubtype.of(ironTool), StableItemSubtype.of(steelTool));
        assertNotEquals(StableItemSubtype.of(ironTool), StableItemSubtype.of(ironWrench));
    }

    @Test
    void fluidContainerKeepsFluidKindAndIgnoresAmount() {
        ItemStack waterFull = fluidContainerStack("water", 1000);
        ItemStack waterHalf = fluidContainerStack("water", 500);
        ItemStack lavaFull = fluidContainerStack("lava", 1000);
        ItemStack empty = new ItemStack(Items.BUCKET);

        assertEquals(StableItemSubtype.of(waterFull), StableItemSubtype.of(waterHalf));
        assertNotEquals(StableItemSubtype.of(waterFull), StableItemSubtype.of(lavaFull));
        assertNotEquals(StableItemSubtype.of(waterFull), StableItemSubtype.of(empty));
    }

    @Test
    void distinguishesEnchantedBooksEnchantmentsAndPotions() {
        ItemStack bookSharp = enchantedBookStack((short) 16, (short) 5);
        ItemStack bookSharpLow = enchantedBookStack((short) 16, (short) 4);
        ItemStack bookMend = enchantedBookStack((short) 70, (short) 1);

        assertNotEquals(StableItemSubtype.of(bookSharp), StableItemSubtype.of(bookSharpLow));
        assertNotEquals(StableItemSubtype.of(bookSharp), StableItemSubtype.of(bookMend));

        ItemStack healing = potionStack("minecraft:healing");
        ItemStack swiftness = potionStack("minecraft:swiftness");
        assertNotEquals(StableItemSubtype.of(healing), StableItemSubtype.of(swiftness));
    }

    @Test
    void preservesNonDamageableMetadataAndCircuitConfiguration() {
        ItemStack whiteWool = new ItemStack(Blocks.WOOL, 1, 0);
        ItemStack redWool = new ItemStack(Blocks.WOOL, 1, 14);
        assertNotEquals(StableItemSubtype.of(whiteWool), StableItemSubtype.of(redWool));

        ItemStack circuit1 = new ItemStack(Items.PAPER);
        NBTTagCompound tag1 = new NBTTagCompound();
        tag1.setInteger("Configuration", 1);
        circuit1.setTagCompound(tag1);

        ItemStack circuit2 = new ItemStack(Items.PAPER);
        NBTTagCompound tag2 = new NBTTagCompound();
        tag2.setInteger("Configuration", 2);
        circuit2.setTagCompound(tag2);

        assertNotEquals(StableItemSubtype.of(circuit1), StableItemSubtype.of(circuit2));
    }

    @Test
    void distinguishesRootTinkerMaterialTagWhileIgnoringVolatileState() {
        ItemStack stoneHeadTick1 = tinkerPartStack("stone", 10, 100);
        ItemStack stoneHeadTick2 = tinkerPartStack("stone", 25, 180);
        ItemStack ironHead = tinkerPartStack("iron", 25, 180);

        assertEquals(StableItemSubtype.of(stoneHeadTick1), StableItemSubtype.of(stoneHeadTick2));
        assertNotEquals(StableItemSubtype.of(stoneHeadTick1), StableItemSubtype.of(ironHead));
    }

    private static ItemStack tinkerPartStack(String material, int durability, int storedTime) {
        ItemStack stack = new ItemStack(Items.DIAMOND_PICKAXE, 1, durability);
        NBTTagCompound root = new NBTTagCompound();
        root.setString("Material", material);
        root.setInteger("storedTime", storedTime);
        root.setInteger("Energy", storedTime * 10);
        stack.setTagCompound(root);
        return stack;
    }

    private static ItemStack gtToolStack(String material, String head, int durability, long charge) {
        ItemStack stack = new ItemStack(Items.DIAMOND_PICKAXE);
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound gtTool = new NBTTagCompound();
        gtTool.setString("Material", material);
        gtTool.setString("HeadMaterial", head);
        gtTool.setInteger("Durability", durability);
        gtTool.setLong("LastCraftingUse", durability * 100L);
        root.setTag("GT.Tool", gtTool);
        root.setLong("Charge", charge);
        stack.setTagCompound(root);
        return stack;
    }

    private static ItemStack fluidContainerStack(String fluidName, int amount) {
        ItemStack stack = new ItemStack(Items.BUCKET);
        NBTTagCompound fluid = new NBTTagCompound();
        fluid.setString("FluidName", fluidName);
        fluid.setInteger("Amount", amount);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Fluid", fluid);
        stack.setTagCompound(root);
        return stack;
    }

    private static ItemStack enchantedBookStack(short id, short level) {
        ItemStack stack = new ItemStack(Items.ENCHANTED_BOOK);
        NBTTagList list = new NBTTagList();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setShort("id", id);
        entry.setShort("lvl", level);
        list.appendTag(entry);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("StoredEnchantments", list);
        stack.setTagCompound(root);
        return stack;
    }

    private static ItemStack potionStack(String potionId) {
        ItemStack stack = new ItemStack(Items.POTIONITEM);
        NBTTagCompound root = new NBTTagCompound();
        root.setString("Potion", potionId);
        stack.setTagCompound(root);
        return stack;
    }
}
