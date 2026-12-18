package elinarcurios.util;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants.NBT;

/**
 * Read settings using the exact writer type. Vanilla getters coerce other numeric tags and return zero for missing
 * keys.
 */
public final class SettingNbt {

    private SettingNbt() {}

    public static boolean flag(NBTTagCompound tag, String key, boolean fallback) {
        if (!tag.hasKey(key, NBT.TAG_BYTE)) return fallback;
        byte value = tag.getByte(key);
        if (value != 0 && value != 1) return fallback;
        return value == 1;
    }

    public static int unsignedByte(NBTTagCompound tag, String key, int fallback, int max) {
        if (!tag.hasKey(key, NBT.TAG_BYTE)) return fallback;
        int value = tag.getByte(key) & 255;
        return value <= max ? value : fallback;
    }

    public static int integer(NBTTagCompound tag, String key, int fallback, int min, int max) {
        if (!tag.hasKey(key, NBT.TAG_INT)) return fallback;
        int value = tag.getInteger(key);
        return value >= min && value <= max ? value : fallback;
    }

    public static void repairPage(NBTTagCompound root, String key, int pageCount) {
        int page = integer(root, key, -1, 0, pageCount - 1);
        if (page < 0) root.setInteger(key, 0);
    }

    public static long longValue(NBTTagCompound tag, String key, long fallback, long min, long max) {
        if (!tag.hasKey(key, NBT.TAG_LONG)) return fallback;
        long value = tag.getLong(key);
        return value >= min && value <= max ? value : fallback;
    }

    public static double doubleValue(NBTTagCompound tag, String key, double fallback, double min, double max) {
        if (!tag.hasKey(key, NBT.TAG_DOUBLE)) return fallback;
        double value = tag.getDouble(key);
        return Double.isFinite(value) && value >= min && value <= max ? value : fallback;
    }
}
