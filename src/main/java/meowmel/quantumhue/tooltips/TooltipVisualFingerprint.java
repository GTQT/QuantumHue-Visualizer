package meowmel.quantumhue.tooltips;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

import java.util.Arrays;

/**
 * Zero-copy 64-bit structural fingerprint for Layer-C visual metadata caching
 * (colors, Thaumcraft aspects, AppleSkin foodInfo).
 *
 * <p>Detects changes in item identity, item damage, and underlying NBT content without
 * deep-copying NBT and without relying on {@link NBTTagCompound#hashCode()}.</p>
 */
public final class TooltipVisualFingerprint {

    private static final int MAX_DEPTH = 8;
    private static final int MAX_NODES = 256;
    private static final long SEED = 0x9E3779B97F4A7C15L;

    private TooltipVisualFingerprint() {
    }

    public static long of(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0L;
        }
        Item item = stack.getItem();
        ResourceLocation reg = item.getRegistryName();
        long h = SEED;
        h = mix(h, reg != null ? hashString64(reg.toString()) : hashString64(item.getClass().getName()));
        h = mix(h, stack.getItemDamage());
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            return mix(h, 0x101L);
        }
        int[] budget = {MAX_NODES};
        h = mix(h, hashTag(tag, 0, budget));
        return h;
    }

    private static long hashTag(NBTBase tag, int depth, int[] budget) {
        if (tag == null) {
            return 0L;
        }
        if (budget[0] <= 0) {
            return mix(0x7F4A7C15L, tag.getId());
        }
        budget[0]--;
        byte id = tag.getId();
        switch (id) {
            case Constants.NBT.TAG_BYTE:
                return mix(id, ((NBTPrimitive) tag).getByte());
            case Constants.NBT.TAG_SHORT:
                return mix(id, ((NBTPrimitive) tag).getShort());
            case Constants.NBT.TAG_INT:
                return mix(id, ((NBTPrimitive) tag).getInt());
            case Constants.NBT.TAG_LONG:
                return mix(id, ((NBTPrimitive) tag).getLong());
            case Constants.NBT.TAG_FLOAT:
                return mix(id, Float.floatToIntBits(((NBTPrimitive) tag).getFloat()));
            case Constants.NBT.TAG_DOUBLE:
                return mix(id, Double.doubleToLongBits(((NBTPrimitive) tag).getDouble()));
            case Constants.NBT.TAG_STRING:
                return mix(id, hashString64(((NBTTagString) tag).getString()));
            case Constants.NBT.TAG_BYTE_ARRAY: {
                byte[] bytes = ((NBTTagByteArray) tag).getByteArray();
                return mix(mix(id, bytes.length), Arrays.hashCode(bytes));
            }
            case Constants.NBT.TAG_INT_ARRAY: {
                int[] ints = ((NBTTagIntArray) tag).getIntArray();
                return mix(mix(id, ints.length), Arrays.hashCode(ints));
            }
            case Constants.NBT.TAG_LIST: {
                NBTTagList list = (NBTTagList) tag;
                int size = list.tagCount();
                long acc = mix(id, size);
                if (depth >= MAX_DEPTH) {
                    return mix(acc, list.getTagType());
                }
                for (int i = 0; i < size && budget[0] > 0; i++) {
                    acc = mix(acc, hashTag(list.get(i), depth + 1, budget));
                }
                return acc;
            }
            case Constants.NBT.TAG_COMPOUND: {
                NBTTagCompound compound = (NBTTagCompound) tag;
                int size = compound.getSize();
                if (size == 0) {
                    return mix(id, 0L);
                }
                if (depth >= MAX_DEPTH) {
                    return mix(id, size);
                }
                // Commutative order-independent mix over entries: zero sorting allocations.
                long sum = 0L;
                long xor = 0L;
                for (String key : compound.getKeySet()) {
                    if (budget[0] <= 0) {
                        break;
                    }
                    long entry = mix(hashString64(key), hashTag(compound.getTag(key), depth + 1, budget));
                    sum += entry;
                    xor ^= entry;
                }
                return mix(mix(mix(id, size), sum), xor);
            }
            default:
                return mix(id, tag.hashCode());
        }
    }

    private static long hashString64(String value) {
        long h = 0xCBF29CE484222325L;
        for (int i = 0; i < value.length(); i++) {
            h ^= value.charAt(i);
            h *= 0x100000001B3L;
        }
        return mix64(h);
    }

    private static long mix(long a, long b) {
        return mix64(a ^ mix64(b + 0x9E3779B97F4A7C15L));
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
