package elinarcurios.util;

import net.minecraft.item.ItemStack;

/** Public render state only. Zero is the no-bag default, one preserves legacy worn packets. */
public final class CatAppearance {

    private static final int WORN = 1;
    private static final int HIDDEN = 2;
    private static final int STELLAR = 4;
    private static final int PLAIN_HANDS = 8;
    private static final int HELMET_SHIFT = 4;

    private CatAppearance() {}

    public static int of(ItemStack bag) {
        if (bag == null) return 0;
        int bits = WORN;
        if (!BagSettings.getBoolean(bag, BagSettings.SHOW_BACKPACK)) bits |= HIDDEN;
        if (BagSettings.getFloat(bag, BagSettings.CAT_MODEL) == 1) {
            bits |= STELLAR | ((int) BagSettings.getFloat(bag, BagSettings.CAT_HELMET) << HELMET_SHIFT);
        } else if (!BagSettings.getBoolean(bag, BagSettings.CAT_PAWS)) {
            bits |= PLAIN_HANDS;
        }
        return bits;
    }

    public static boolean worn(int bits) {
        return (bits & WORN) != 0;
    }

    public static boolean showPack(int bits) {
        return worn(bits) && (bits & HIDDEN) == 0;
    }

    public static boolean stellar(int bits) {
        return (bits & STELLAR) != 0;
    }

    public static boolean paws(int bits) {
        return (bits & PLAIN_HANDS) == 0;
    }

    public static int helmet(int bits) {
        return (bits >> HELMET_SHIFT) & 3;
    }
}
