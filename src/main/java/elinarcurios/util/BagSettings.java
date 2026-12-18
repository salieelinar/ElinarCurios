package elinarcurios.util;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants.NBT;

import elinarcurios.item.ItemInfiniteBackpack;

/**
 * Per-backpack "extra configuration" values (movement + perception + passive buffs), stored in the
 * bag NBT.
 *
 * <p>
 * Setting IDs are also wire indices. Append new IDs, even when inserting a page in the middle.
 */
public final class BagSettings {

    public static final String TAG_SETTINGS = "settings";
    public static final int PAGE_PROTECTION = 3;
    public static final int PAGE_EFFECTS = 4;
    public static final int PAGE_WAYPOINTS = 5;
    public static final int PAGE_APPEARANCE = 6;

    // Page 1: movement / perception.
    public static final int FLIGHT = 0;
    public static final int FLY_SPEED = 1;
    public static final int FLY_VERTICAL = 2;
    public static final int FLY_LOCK = 3;
    public static final int FLY_INERTIA = 4;
    public static final int WALK_SPEED = 5;
    public static final int JUMP = 6;
    public static final int HILL_STEP = 7;
    public static final int MINE_BOOST = 8;
    public static final int NATURALIST = 9;
    public static final int REVEAL = 10;
    public static final int NODES = 11;

    // Page 2: custom health + leveled buffs (0 = off, 1 = level I) + miner light.
    public static final int HEALTH_BONUS = 12;
    public static final int HEALTH_REGEN = 13;
    public static final int BUFF_RESISTANCE = 14;
    public static final int BUFF_ABSORPTION = 15;
    public static final int BUFF_HASTE = 16;
    public static final int BUFF_STRENGTH = 17;
    public static final int BUFF_JUMP = 18;
    public static final int BUFF_REFLECT = 19;
    public static final int BUFF_VIS_REGEN = 20;
    public static final int MINE_LIGHT = 21;

    // Passive effects.
    public static final int BUFF_WELL_FED = 22;
    public static final int BUFF_VAMPIRIC_AURA = 23;
    public static final int BUFF_SOUL_CROSS = 24;
    public static final int ITEM_MAGNET_RADIUS = 25;
    public static final int TOSS_DELAY_SECONDS = 26;

    public static final int HUD_RANGE = 27;
    public static final int HUD_IDLE_MARKERS = 28;
    public static final int HUD_TRANSPARENCY = 29;
    public static final int HUD_COLOR = 30;
    public static final int SHOW_BACKPACK = 31;
    public static final int CAT_MODEL = 32;
    public static final int CAT_PAWS = 33;
    public static final int CAT_HELMET = 34;

    // Page 3. Missing keys preserve the protections of existing bags. Death retention has no setting.
    public static final int PROTECTION = 35;
    public static final int DAMAGE_IMMUNITY = 36;
    public static final int DEATH_IMMUNITY = 37;
    public static final int CLEANSE = 38;
    public static final int EXTINGUISH = 39;
    public static final int CLEAR_WARP = 40;
    public static final int HAZMAT = 41;
    public static final int APIARIST = 42;
    public static final int SPACE_SUIT = 43;
    public static final int PREVENT_DISARM = 44;
    public static final int BLOCK_CLEAR = 45;
    public static final int AE_PICKUP = 46;
    // Preserve the old surface, mode, curvature and diameter wire slots (47-50).
    public static final int HUD_TILE_SIZE = 51;
    public static final int HUD_BEND = 52;
    public static final int COUNT = 53;
    private static final String AE_KEY = "aeSecurityKey";

    /** The last detent has no distance cutoff. */
    public static int hudRange(float index) {
        int step = (int) clamp(HUD_RANGE, index);
        return step == 7 ? Integer.MAX_VALUE : 64 << step;
    }

    private static boolean retired(int id) {
        return id >= 47 && id <= 50;
    }

    /** NBT keys, in setting id order. */
    public static final String[] KEYS = { "flight", "flySpeed", "flyVertical", "flyLock", "flyInertia", "walkSpeed",
        "jump", "hillStep", "mineBoost", "naturalist", "reveal", "nodes", "healthBonus", "healthRegen",
        "buffResistance", "buffAbsorption", "buffHaste", "buffStrength", "buffJump", "buffReflect", "buffVisRegen",
        "buffMineLight", "buffWellFed", "buffVampiricAura", "buffSoulCross", "itemMagnetRadius", "tossDelaySeconds",
        "hudRange", "hudIdleMarkers", "hudTransparency", "hudColor", "showBackpack", "catModel", "catPaws", "catHelmet",
        "protection", "damageImmunity", "deathImmunity", "cleanse", "extinguish", "clearWarp", "hazmat", "apiarist",
        "spaceSuit", "preventDisarm", "blockClear", "aePickup", "hudSurfaceChoice", "hudCurveMode", "hudCurvature",
        "hudSphereDiameter", "hudTileSize", "hudBend" };

    /** Translation keys of the labels, in setting id order. */
    public static final String[] LANG_KEYS = { "elinarcurios.config.flight", "elinarcurios.config.flySpeed",
        "elinarcurios.config.flyVertical", "elinarcurios.config.flyLock", "elinarcurios.config.flyInertia",
        "elinarcurios.config.walkSpeed", "elinarcurios.config.jump", "elinarcurios.config.hillStep",
        "elinarcurios.config.mineBoost", "elinarcurios.config.naturalist", "elinarcurios.config.reveal",
        "elinarcurios.config.nodes", "elinarcurios.config.healthBonus", "elinarcurios.config.healthRegen",
        "elinarcurios.config.buffResistance", "elinarcurios.config.buffAbsorption", "elinarcurios.config.buffHaste",
        "elinarcurios.config.buffStrength", "elinarcurios.config.buffJump", "elinarcurios.config.buffReflect",
        "elinarcurios.config.buffVisRegen", "elinarcurios.config.buffMineLight", "elinarcurios.config.buffWellFed",
        "elinarcurios.config.buffVampiricAura", "elinarcurios.config.buffSoulCross",
        "elinarcurios.config.itemMagnetRadius", "elinarcurios.config.tossDelaySeconds", "elinarcurios.config.hudRange",
        "elinarcurios.config.hudIdleMarkers", "elinarcurios.config.hudTransparency", "elinarcurios.config.hudColor",
        "elinarcurios.config.showBackpack", "elinarcurios.config.catModel", "elinarcurios.config.catPaws",
        "elinarcurios.config.catHelmet", "elinarcurios.config.protection", "elinarcurios.config.damageImmunity",
        "elinarcurios.config.deathImmunity", "elinarcurios.config.cleanse", "elinarcurios.config.extinguish",
        "elinarcurios.config.clearWarp", "elinarcurios.config.hazmat", "elinarcurios.config.apiarist",
        "elinarcurios.config.spaceSuit", "elinarcurios.config.preventDisarm", "elinarcurios.config.blockClear",
        "elinarcurios.config.aePickup", null, null, null, null, "elinarcurios.config.hudTileSize",
        "elinarcurios.config.hudBend" };

    private static final boolean[] BOOLEAN = { true, false, false, true, true, false, false, true, true, true, true,
        true, false, false, false, false, false, false, false, false, false, false, true, true, true, false, false,
        false, true, false, false, true, false, true, false, true, true, true, true, true, true, true, true, true, true,
        true, true, false, false, false, false, false, false };
    private static final float[] DEFAULTS = { 1F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 1F, 1F, 1F, 1F, 0F, 0F, 0F, 0F, 0F, 0F,
        0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 3F, 4F, 1F, 15F, 9F, 1F, 0F, 1F, 0F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F,
        0F, 1F, 0F, 100F, 100F, 100F, 100F };
    private static final float[] MAXIMUMS = { 1F, 6F, 8F, 1F, 1F, 8F, 15F, 1F, 1F, 1F, 1F, 1F, 65535F, 64F, 5F, 10F,
        10F, 10F, 10F, 10F, 8F, 15F, 1F, 1F, 1F, 64F, 640F, 7F, 1F, 100F, 15F, 1F, 1F, 1F, 3F, 1F, 1F, 1F, 1F, 1F, 1F,
        1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 250F, 150F, 150F, 250F };

    private BagSettings() {}

    public static boolean isBoolean(final int id) {
        return id >= 0 && id < COUNT && BOOLEAN[id];
    }

    public static boolean isChoice(int id) {
        return id == CAT_MODEL || id == CAT_HELMET;
    }

    public static boolean visibleForModel(ItemStack bag, int id) {
        if (id == CAT_PAWS) return getFloat(bag, CAT_MODEL) == 0;
        if (id == CAT_HELMET) return getFloat(bag, CAT_MODEL) == 1;
        return true;
    }

    public static int pageOf(final int id) {
        if (id >= 0 && id <= NODES) return 1;
        if (id >= HEALTH_BONUS && id <= MINE_LIGHT) return 2;
        if (id >= PROTECTION && id <= BLOCK_CLEAR) return PAGE_PROTECTION;
        if (id == AE_PICKUP || (id >= BUFF_WELL_FED && id <= TOSS_DELAY_SECONDS)) return PAGE_EFFECTS;
        if (id == HUD_BEND || id == HUD_TILE_SIZE || (id >= HUD_RANGE && id <= HUD_COLOR)) return PAGE_WAYPOINTS;
        if (id >= SHOW_BACKPACK && id <= CAT_HELMET) return PAGE_APPEARANCE;
        return 0;
    }

    /** Row index of a setting inside its page. */
    public static int rowOf(final int id) {
        final int page = pageOf(id);
        if (page == 1) return id;
        if (page == 2) return id - HEALTH_BONUS;
        if (page == PAGE_PROTECTION) return id - PROTECTION;
        if (id == AE_PICKUP) return TOSS_DELAY_SECONDS - BUFF_WELL_FED + 1;
        if (page == PAGE_EFFECTS) return id - BUFF_WELL_FED;
        if (id == HUD_BEND) return 2;
        if (id == HUD_TILE_SIZE) return 3;
        if (page == PAGE_WAYPOINTS) return id - HUD_RANGE + (id >= HUD_TRANSPARENCY ? 2 : 0);
        if (page == PAGE_APPEARANCE) return Math.min(2, id - SHOW_BACKPACK);
        return 0;
    }

    public static boolean isProtectionOption(int id) {
        return id > PROTECTION && id <= BLOCK_CLEAR;
    }

    /** The master masks individual preferences without changing the saved values. */
    public static boolean hasProtection(ItemStack bag, int id) {
        return bag != null && isProtectionOption(id) && getBoolean(bag, PROTECTION) && getBoolean(bag, id);
    }

    /** True for settings that are implemented as a potion effect. */
    public static boolean isBuffSetting(final int id) {
        return id >= BUFF_RESISTANCE && id <= BUFF_SOUL_CROSS && id != MINE_LIGHT;
    }

    public static float minValue(final int id) {
        if (id == HUD_TILE_SIZE) return 75F;
        return id == TOSS_DELAY_SECONDS ? 1F : 0F;
    }

    public static float maxValue(final int id) {
        return id >= 0 && id < COUNT ? MAXIMUMS[id] : 0F;
    }

    public static float step(final int id) {
        return id == FLY_SPEED || id == FLY_VERTICAL || id == WALK_SPEED || id == JUMP ? 0.1F : 1F;
    }

    private static NBTTagCompound peekTag(final ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) return null;
        final NBTTagCompound root = stack.getTagCompound()
            .getCompoundTag(ItemInfiniteBackpack.TAG_ROOT);
        if (!root.hasKey(TAG_SETTINGS, NBT.TAG_COMPOUND)) return null;
        return root.getCompoundTag(TAG_SETTINGS);
    }

    private static NBTTagCompound getTag(final ItemStack stack) {
        final NBTTagCompound root = ItemInfiniteBackpack.getRootTag(stack);
        if (!root.hasKey(TAG_SETTINGS, NBT.TAG_COMPOUND)) root.setTag(TAG_SETTINGS, new NBTTagCompound());
        return root.getCompoundTag(TAG_SETTINGS);
    }

    // The station serial can be negative or zero. Never put it through the float settings array.
    public static Long aeKey(ItemStack bag) {
        NBTTagCompound tag = peekTag(bag);
        return tag != null && tag.hasKey(AE_KEY, NBT.TAG_LONG) ? tag.getLong(AE_KEY) : null;
    }

    public static void setAeKey(ItemStack bag, Long key) {
        if (key != null) getTag(bag).setLong(AE_KEY, key);
        else if (peekTag(bag) != null) {
            getTag(bag).removeTag(AE_KEY);
            getTag(bag).removeTag(KEYS[AE_PICKUP]);
        }
    }

    public static boolean editable(ItemStack bag, int id) {
        if (retired(id)) return false;
        if (id == AE_PICKUP) return aeKey(bag) != null;
        return !isProtectionOption(id) || getBoolean(bag, PROTECTION);
    }

    // The stored representation is byte for toggles and float for every numeric setting.
    // Only movement settings accept fractions. A missing value must not turn into a valid zero.
    private static float readSetting(NBTTagCompound tag, int id) {
        String key = KEYS[id];
        float fallback = DEFAULTS[id];
        if (isBoolean(id)) return SettingNbt.flag(tag, key, fallback != 0F) ? 1F : 0F;
        if (!tag.hasKey(key, NBT.TAG_FLOAT)) return fallback;
        float value = tag.getFloat(key);
        if (!Float.isFinite(value) || value < minValue(id) || value > maxValue(id)) return fallback;
        return step(id) < 1F || value == (int) value ? value : fallback;
    }

    /** Called only at server-side load, equip or open boundaries. Never walk all settings from a tick/render getter. */
    public static void repair(ItemStack stack) {
        if (!ItemInfiniteBackpack.isInfiniteBackpack(stack)) return;
        NBTTagCompound tag = getTag(stack);
        boolean bound = tag.hasKey(AE_KEY, NBT.TAG_LONG);
        if (!bound) {
            tag.removeTag(AE_KEY);
            tag.removeTag(KEYS[AE_PICKUP]);
        }
        for (int id = 0; id < COUNT; id++) {
            if (retired(id) || (id == AE_PICKUP && !bound)) continue;
            String key = KEYS[id];
            float value = readSetting(tag, id);
            if (isBoolean(id)) {
                if (!tag.hasKey(key, NBT.TAG_BYTE) || tag.getByte(key) != value) tag.setBoolean(key, value != 0F);
            } else if (!tag.hasKey(key, NBT.TAG_FLOAT) || tag.getFloat(key) != value) tag.setFloat(key, value);
        }
        ItemInfiniteBackpack.repairPreferences(stack);
    }

    public static float getFloat(final ItemStack stack, final int id) {
        if (id < 0 || id >= COUNT) return 0F;
        if (retired(id)) return DEFAULTS[id];
        final NBTTagCompound tag = peekTag(stack);
        if (tag == null) return DEFAULTS[id];
        if (id == AE_PICKUP && !tag.hasKey(AE_KEY, NBT.TAG_LONG)) return 0F;
        return readSetting(tag, id);
    }

    public static boolean getBoolean(final ItemStack stack, final int id) {
        return getFloat(stack, id) != 0F;
    }

    public static float clamp(final int id, final float value) {
        if (id < 0 || id >= COUNT) return 0F;
        if (!Float.isFinite(value)) return DEFAULTS[id];
        if (isBoolean(id)) return value == 0F ? 0F : 1F;
        float adjusted = step(id) < 1F ? value : Math.round(value);
        return Math.max(minValue(id), Math.min(adjusted, maxValue(id)));
    }

    /** Writes a value (clamped to its range). Returns the value actually stored. */
    public static float set(final ItemStack stack, final int id, float value) {
        if (stack == null || id < 0 || id >= COUNT) return 0F;
        if (retired(id)) return DEFAULTS[id];
        if (id == AE_PICKUP && aeKey(stack) == null) return 0F;
        value = clamp(id, value);
        if (isBoolean(id)) getTag(stack).setBoolean(KEYS[id], value != 0F);
        else getTag(stack).setFloat(KEYS[id], value);
        return value;
    }

    public static float[] readAll(final ItemStack stack) {
        final float[] values = new float[COUNT];
        for (int i = 0; i < COUNT; i++) values[i] = getFloat(stack, i);
        return values;
    }

    public static void writeAll(final ItemStack stack, final float[] values) {
        if (stack == null || values == null) return;
        for (int i = 0; i < COUNT && i < values.length; i++) set(stack, i, values[i]);
    }
}
