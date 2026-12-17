package meowmel.quantumhue.tooltips;

import meowmel.quantumhue.tooltips.gregtech.GregtechIntegration;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.LoaderState;

import java.util.Arrays;

/**
 * Stable item subtype used by hover-session identity.
 *
 * <p>Preserves semantic item variants (registry id, non-damageable metadata, GT/Tinker tool
 * materials/heads, fluid container fluid kind ignoring amount, enchantments, potions, and
 * discrete static subtype tags) while explicitly excluding volatile state such as
 * {@code storedTime}, durability/damage, energy/charge, fluid amount, timestamps, and stack size.
 * Never uses raw {@code nbt.hashCode()}, never keys on {@link ItemStack} object identity, and
 * never deep-copies NBT.</p>
 */
public final class StableItemSubtype {

    public static final StableItemSubtype EMPTY =
            new StableItemSubtype("", 0, "", "", "", "", "");

    private static final int MAX_LIST_ENTRIES = 32;
    private static final String[] GT_TOOL_SUBTYPE_KEYS = {
            "Material", "HeadMaterial", "PrimaryMaterial", "SecondaryMaterial",
            "HandleMaterial", "ToolHead", "Head", "SubType", "Type"
    };

    private static final boolean GREGTECH_LOADED = checkModLoaded("gregtech");

    private final String itemId;
    private final int stableMeta;
    private final String toolSubtype;
    private final String fluidKind;
    private final String enchantments;
    private final String potionSubtype;
    private final String extraSubtype;
    private final int cachedHash;

    private StableItemSubtype(String itemId, int stableMeta, String toolSubtype, String fluidKind,
                              String enchantments, String potionSubtype, String extraSubtype) {
        this.itemId = itemId;
        this.stableMeta = stableMeta;
        this.toolSubtype = toolSubtype;
        this.fluidKind = fluidKind;
        this.enchantments = enchantments;
        this.potionSubtype = potionSubtype;
        this.extraSubtype = extraSubtype;
        this.cachedHash = computeHash();
    }

    public static StableItemSubtype of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return EMPTY;
        }
        Item item = stack.getItem();
        ResourceLocation registryName = item.getRegistryName();
        String itemId = registryName != null ? registryName.toString() : item.getClass().getName();
        int stableMeta = isDamageable(item, stack) ? 0 : stack.getMetadata();

        NBTTagCompound nbt = stack.getTagCompound();
        String toolSubtype = extractToolSubtype(stack, nbt);
        String fluidKind = extractFluidKind(stack, nbt);
        String enchantments = extractEnchantments(nbt);
        String potionSubtype = extractPotionSubtype(nbt);
        String extraSubtype = extractExtraSubtype(nbt);

        return new StableItemSubtype(itemId, stableMeta, toolSubtype, fluidKind,
                enchantments, potionSubtype, extraSubtype);
    }

    private static boolean isDamageable(Item item, ItemStack stack) {
        return item.getMaxDamage(stack) > 0 && !item.getHasSubtypes();
    }

    private static String extractToolSubtype(ItemStack stack, NBTTagCompound nbt) {
        StringBuilder sb = null;
        if (GREGTECH_LOADED) {
            String gtTool = GregtechToolProbe.resolve(stack);
            if (gtTool != null && !gtTool.isEmpty()) {
                sb = new StringBuilder(32);
                sb.append("gt=").append(gtTool);
            }
        }
        if (nbt == null) {
            return sb == null ? "" : sb.toString();
        }
        if (nbt.hasKey("GT.Tool", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound gtToolTag = nbt.getCompoundTag("GT.Tool");
            for (String key : GT_TOOL_SUBTYPE_KEYS) {
                if (gtToolTag.hasKey(key, Constants.NBT.TAG_STRING)) {
                    sb = appendPart(sb, "t." + key + "=" + gtToolTag.getString(key));
                }
            }
        }
        if (nbt.hasKey("TinkerData", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound tinker = nbt.getCompoundTag("TinkerData");
            if (tinker.hasKey("Materials", Constants.NBT.TAG_LIST)) {
                String mats = extractStringList(tinker.getTagList("Materials", Constants.NBT.TAG_STRING));
                if (!mats.isEmpty()) {
                    sb = appendPart(sb, "tcon=" + mats);
                }
            }
        } else if (nbt.hasKey("Materials", Constants.NBT.TAG_LIST)) {
            String mats = extractStringList(nbt.getTagList("Materials", Constants.NBT.TAG_STRING));
            if (!mats.isEmpty()) {
                sb = appendPart(sb, "mats=" + mats);
            }
        }
        if (nbt.hasKey("Material", Constants.NBT.TAG_STRING)) {
            String material = nbt.getString("Material");
            if (!material.isEmpty()) {
                sb = appendPart(sb, "mat=" + material);
            }
        }
        return sb == null ? "" : sb.toString();
    }

    private static String extractFluidKind(ItemStack stack, NBTTagCompound nbt) {
        if (nbt != null) {
            if (nbt.hasKey("Fluid", Constants.NBT.TAG_COMPOUND)) {
                String fluid = extractFluidFromCompound(nbt.getCompoundTag("Fluid"));
                if (!fluid.isEmpty()) {
                    return fluid;
                }
            }
            if (nbt.hasKey("FluidName", Constants.NBT.TAG_STRING)) {
                if (nbt.hasKey("Amount", Constants.NBT.TAG_ANY_NUMERIC) && nbt.getInteger("Amount") <= 0) {
                    return "";
                }
                String name = nbt.getString("FluidName");
                if (!name.isEmpty()) {
                    if (nbt.hasKey("Tag", Constants.NBT.TAG_COMPOUND)) {
                        String potion = nbt.getCompoundTag("Tag").getString("Potion");
                        if (!potion.isEmpty()) {
                            return name + "|p=" + potion;
                        }
                    }
                    return name;
                }
            }
            if (nbt.hasKey("Tank", Constants.NBT.TAG_COMPOUND)) {
                String fluid = extractFluidFromCompound(nbt.getCompoundTag("Tank"));
                if (!fluid.isEmpty()) {
                    return fluid;
                }
            }
        }
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY != null
                && stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            IFluidHandlerItem handler = stack.getCapability(
                    CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            if (handler != null) {
                IFluidTankProperties[] properties = handler.getTankProperties();
                if (properties != null && properties.length > 0) {
                    StringBuilder sb = null;
                    for (IFluidTankProperties property : properties) {
                        if (property == null) {
                            continue;
                        }
                        FluidStack contents = property.getContents();
                        if (contents != null && contents.getFluid() != null) {
                            String name = contents.getFluid().getName();
                            if (contents.tag != null && contents.tag.hasKey("Potion", Constants.NBT.TAG_STRING)) {
                                name = name + "|p=" + contents.tag.getString("Potion");
                            }
                            sb = appendPart(sb, name);
                        }
                    }
                    return sb == null ? "" : sb.toString();
                }
            }
        }
        return "";
    }

    private static String extractFluidFromCompound(NBTTagCompound fluidTag) {
        if (!fluidTag.hasKey("FluidName", Constants.NBT.TAG_STRING)) {
            return "";
        }
        if (fluidTag.hasKey("Amount", Constants.NBT.TAG_ANY_NUMERIC) && fluidTag.getInteger("Amount") <= 0) {
            return "";
        }
        String fluidName = fluidTag.getString("FluidName");
        if (fluidName.isEmpty()) {
            return "";
        }
        if (fluidTag.hasKey("Tag", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound subTag = fluidTag.getCompoundTag("Tag");
            if (subTag.hasKey("Potion", Constants.NBT.TAG_STRING)) {
                return fluidName + "|p=" + subTag.getString("Potion");
            }
        }
        return fluidName;
    }

    private static String extractEnchantments(NBTTagCompound nbt) {
        if (nbt == null) {
            return "";
        }
        StringBuilder sb = null;
        if (nbt.hasKey("ench", Constants.NBT.TAG_LIST)) {
            String ench = canonicalEnchantmentList(nbt.getTagList("ench", Constants.NBT.TAG_COMPOUND));
            if (!ench.isEmpty()) {
                sb = appendPart(sb, "e:" + ench);
            }
        }
        if (nbt.hasKey("StoredEnchantments", Constants.NBT.TAG_LIST)) {
            String stored = canonicalEnchantmentList(
                    nbt.getTagList("StoredEnchantments", Constants.NBT.TAG_COMPOUND));
            if (!stored.isEmpty()) {
                sb = appendPart(sb, "s:" + stored);
            }
        }
        return sb == null ? "" : sb.toString();
    }

    private static String canonicalEnchantmentList(NBTTagList list) {
        int count = Math.min(list.tagCount(), MAX_LIST_ENTRIES);
        if (count == 0) {
            return "";
        }
        int[] packed = new int[count];
        for (int i = 0; i < count; i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            int id = entry.getShort("id") & 0xFFFF;
            int lvl = entry.getShort("lvl") & 0xFFFF;
            packed[i] = (id << 16) | lvl;
        }
        Arrays.sort(packed);
        StringBuilder sb = new StringBuilder(count * 8);
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append((packed[i] >>> 16) & 0xFFFF).append('=').append(packed[i] & 0xFFFF);
        }
        return sb.toString();
    }

    private static String extractPotionSubtype(NBTTagCompound nbt) {
        if (nbt == null) {
            return "";
        }
        StringBuilder sb = null;
        if (nbt.hasKey("Potion", Constants.NBT.TAG_STRING)) {
            sb = appendPart(sb, "p=" + nbt.getString("Potion"));
        }
        if (nbt.hasKey("CustomPotionEffects", Constants.NBT.TAG_LIST)) {
            NBTTagList effects = nbt.getTagList("CustomPotionEffects", Constants.NBT.TAG_COMPOUND);
            int count = Math.min(effects.tagCount(), MAX_LIST_ENTRIES);
            if (count > 0) {
                long[] packed = new long[count];
                for (int i = 0; i < count; i++) {
                    NBTTagCompound eff = effects.getCompoundTagAt(i);
                    long id = eff.getByte("Id") & 0xFFL;
                    long amp = eff.getByte("Amplifier") & 0xFFL;
                    long dur = eff.getInteger("Duration") & 0xFFFFFFFFL;
                    packed[i] = (id << 40) | (amp << 32) | dur;
                }
                Arrays.sort(packed);
                StringBuilder effSb = new StringBuilder(count * 10);
                for (int i = 0; i < count; i++) {
                    if (i > 0) {
                        effSb.append(',');
                    }
                    effSb.append((packed[i] >>> 40) & 0xFFL)
                            .append(':').append((packed[i] >>> 32) & 0xFFL)
                            .append(':').append(packed[i] & 0xFFFFFFFFL);
                }
                sb = appendPart(sb, "fx=" + effSb);
            }
        }
        if (nbt.hasKey("CustomPotionColor", Constants.NBT.TAG_ANY_NUMERIC)) {
            sb = appendPart(sb, "col=" + nbt.getInteger("CustomPotionColor"));
        }
        return sb == null ? "" : sb.toString();
    }

    private static String extractExtraSubtype(NBTTagCompound nbt) {
        if (nbt == null) {
            return "";
        }
        StringBuilder sb = null;
        if (nbt.hasKey("Configuration", Constants.NBT.TAG_ANY_NUMERIC)) {
            sb = appendPart(sb, "cfg=" + nbt.getInteger("Configuration"));
        }
        if (nbt.hasKey("EntityTag", Constants.NBT.TAG_COMPOUND)) {
            String entityId = nbt.getCompoundTag("EntityTag").getString("id");
            if (!entityId.isEmpty()) {
                sb = appendPart(sb, "ent=" + entityId);
            }
        }
        if (nbt.hasKey("SkullOwner", Constants.NBT.TAG_STRING)) {
            sb = appendPart(sb, "skull=" + nbt.getString("SkullOwner"));
        } else if (nbt.hasKey("SkullOwner", Constants.NBT.TAG_COMPOUND)) {
            String owner = nbt.getCompoundTag("SkullOwner").getString("Name");
            if (!owner.isEmpty()) {
                sb = appendPart(sb, "skull=" + owner);
            }
        }
        if (nbt.hasKey("BlockEntityTag", Constants.NBT.TAG_COMPOUND)) {
            String teId = nbt.getCompoundTag("BlockEntityTag").getString("id");
            if (!teId.isEmpty()) {
                sb = appendPart(sb, "be=" + teId);
            }
        }
        if (nbt.hasKey("display", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound display = nbt.getCompoundTag("display");
            if (display.hasKey("Name", Constants.NBT.TAG_STRING)) {
                sb = appendPart(sb, "name=" + display.getString("Name"));
            }
        }
        return sb == null ? "" : sb.toString();
    }

    private static String extractStringList(NBTTagList list) {
        int count = Math.min(list.tagCount(), MAX_LIST_ENTRIES);
        if (count == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(count * 8);
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(list.getStringTagAt(i));
        }
        return sb.toString();
    }

    private static StringBuilder appendPart(StringBuilder sb, String part) {
        if (sb == null) {
            return new StringBuilder(part);
        }
        return sb.append(';').append(part);
    }

    private static boolean checkModLoaded(String modId) {
        return Loader.instance().getLoaderState() != LoaderState.NOINIT
                && !Loader.instance().getIndexedModList().isEmpty()
                && Loader.isModLoaded(modId);
    }

    public String toStableId() {
        StringBuilder sb = new StringBuilder(itemId.length() + 32);
        sb.append(itemId).append('@').append(stableMeta);
        if (!toolSubtype.isEmpty()) sb.append("|tool=").append(toolSubtype);
        if (!fluidKind.isEmpty()) sb.append("|fluid=").append(fluidKind);
        if (!enchantments.isEmpty()) sb.append("|ench=").append(enchantments);
        if (!potionSubtype.isEmpty()) sb.append("|potion=").append(potionSubtype);
        if (!extraSubtype.isEmpty()) sb.append("|extra=").append(extraSubtype);
        return sb.toString();
    }

    private int computeHash() {
        int h = itemId.hashCode();
        h = 31 * h + stableMeta;
        h = 31 * h + toolSubtype.hashCode();
        h = 31 * h + fluidKind.hashCode();
        h = 31 * h + enchantments.hashCode();
        h = 31 * h + potionSubtype.hashCode();
        h = 31 * h + extraSubtype.hashCode();
        return h;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof StableItemSubtype)) return false;
        StableItemSubtype other = (StableItemSubtype) obj;
        return stableMeta == other.stableMeta
                && itemId.equals(other.itemId)
                && toolSubtype.equals(other.toolSubtype)
                && fluidKind.equals(other.fluidKind)
                && enchantments.equals(other.enchantments)
                && potionSubtype.equals(other.potionSubtype)
                && extraSubtype.equals(other.extraSubtype);
    }

    @Override
    public int hashCode() {
        return cachedHash;
    }

    @Override
    public String toString() {
        return toStableId();
    }

    private static final class GregtechToolProbe {
        private static String resolve(ItemStack stack) {
            return GregtechIntegration.getToolSubtype(stack);
        }
    }
}
