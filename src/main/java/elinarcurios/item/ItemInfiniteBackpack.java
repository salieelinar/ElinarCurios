package elinarcurios.item;

import java.util.List;

import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants.NBT;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.Config;
import elinarcurios.ElinarCurios;
import elinarcurios.common.Reference;
import elinarcurios.network.OpenBagPacket;
import elinarcurios.util.BagSettings;
import elinarcurios.util.FabulousText;
import elinarcurios.util.SettingNbt;

/**
 * The Infinite Backpack item.
 *
 * <p>
 * Storage core derived from Avaritiaddons' Infinity Chest (MPL-2.0, WanionCane):
 * 243 slots, each capable of holding up to {@link Integer#MAX_VALUE} items.
 */
public class ItemInfiniteBackpack extends Item {

    public static ItemInfiniteBackpack instance;

    public static final String TAG_ROOT = "elinarcurios";
    public static final String TAG_INVENTORY = "inventory";
    public static final String TAG_SLOT = "Slot";
    public static final int STORAGE_SLOTS = 243;

    // Multi-page storage: independent pages, each with STORAGE_SLOTS slots.
    public static final int PAGE_COUNT = 10;
    public static final String TAG_PAGES = "pages";
    public static final String TAG_CURRENT_PAGE = "currentPage";

    // Passive buffs, toggleable from the backpack GUI
    public static final String TAG_BUFFS = "buffs";
    public static final String BUFF_NIGHT_VISION = "nightVision";
    /** Ghost mode: visible to everyone, but hostile mobs no longer target the player. */
    public static final String BUFF_GHOST = "ghost";
    public static final String[] BUFF_KEYS = { BUFF_NIGHT_VISION, BUFF_GHOST };
    /**
     * State of each buff when the bag NBT carries no explicit flag. Must match {@link #BUFF_KEYS}
     * order: night vision has always defaulted to ON (existing bags), ghost mode must default to
     * OFF so upgrading never changes how a bag behaves.
     */
    public static final boolean[] BUFF_DEFAULTS = { true, false };
    /** Localisation keys of the GUI toggle buttons, in {@link #BUFF_KEYS} order. */
    public static final String[] BUFF_LANG_KEYS = { "button.elinarcurios.buff.nv", "button.elinarcurios.buff.ghost" };

    public ItemInfiniteBackpack() {
        setUnlocalizedName("infiniteBackpack");
        setTextureName(Reference.MOD_ID + ":infiniteBackpack");
        setCreativeTab(ElinarCurios.creativeTab);
        setMaxStackSize(1);
    }

    @Override
    public ItemStack onItemRightClick(final ItemStack stack, final World world, final EntityPlayer player) {
        if (world.isRemote) {
            ElinarCurios.networkWrapper.sendToServer(new OpenBagPacket.Message(OpenBagPacket.FROM_HOLDING));
        }
        return stack;
    }

    public static boolean isInfiniteBackpack(final ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemInfiniteBackpack;
    }

    public static NBTTagCompound getRootTag(final ItemStack stack) {
        if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
        if (!stack.getTagCompound()
            .hasKey(TAG_ROOT, NBT.TAG_COMPOUND)) {
            stack.getTagCompound()
                .setTag(TAG_ROOT, new NBTTagCompound());
        }
        return stack.getTagCompound()
            .getCompoundTag(TAG_ROOT);
    }

    /** Remembered page (0-based, clamped to the valid range). */
    public static int getCurrentPage(final ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) return 0;
        final NBTTagCompound root = stack.getTagCompound()
            .getCompoundTag(TAG_ROOT);
        return SettingNbt.integer(root, TAG_CURRENT_PAGE, 0, 0, PAGE_COUNT - 1);
    }

    public static void setCurrentPage(final ItemStack stack, final int page) {
        if (stack == null) return;
        getRootTag(stack).setInteger(TAG_CURRENT_PAGE, page < 0 ? 0 : page >= PAGE_COUNT ? PAGE_COUNT - 1 : page);
    }

    /** Count of occupied storage slots across all pages, for tooltip display. */
    public static int getTotalUsedSlots(final ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) return 0;
        final NBTTagCompound root = stack.getTagCompound()
            .getCompoundTag(TAG_ROOT);
        if (root.hasKey(TAG_PAGES, NBT.TAG_COMPOUND)) {
            final NBTTagCompound pages = root.getCompoundTag(TAG_PAGES);
            int total = 0;
            for (int i = 0; i < PAGE_COUNT; i++) {
                final NBTTagCompound pageTag = pages.getCompoundTag(Integer.toString(i));
                if (pageTag.hasKey(TAG_INVENTORY, NBT.TAG_LIST)) {
                    total += pageTag.getTagList(TAG_INVENTORY, NBT.TAG_COMPOUND)
                        .tagCount();
                }
            }
            return total;
        }
        return 0;
    }

    /** Count of occupied storage slots of the current page, for tooltip display. */
    public static int getUsedSlots(final ItemStack stack) {
        if (!stack.hasTagCompound()) return 0;
        final NBTTagCompound root = stack.getTagCompound()
            .getCompoundTag(TAG_ROOT);
        if (root.hasKey(TAG_PAGES, NBT.TAG_COMPOUND)) {
            final NBTTagCompound pageTag = root.getCompoundTag(TAG_PAGES)
                .getCompoundTag(Integer.toString(getCurrentPage(stack)));
            if (pageTag.hasKey(TAG_INVENTORY, NBT.TAG_LIST)) {
                return pageTag.getTagList(TAG_INVENTORY, NBT.TAG_COMPOUND)
                    .tagCount();
            }
            return 0;
        }
        return 0;
    }

    /** Buff state, falling back to {@link #BUFF_DEFAULTS} when the bag has no explicit flag. */
    public static boolean isBuffEnabled(final ItemStack stack, final String buffKey) {
        final int index = buffIndexOf(buffKey);
        final boolean fallback = index < 0 ? true : BUFF_DEFAULTS[index];
        if (stack == null || !stack.hasTagCompound()) return fallback;
        final NBTTagCompound root = stack.getTagCompound()
            .getCompoundTag(TAG_ROOT);
        if (!root.hasKey(TAG_BUFFS, NBT.TAG_COMPOUND)) return fallback;
        final NBTTagCompound buffs = root.getCompoundTag(TAG_BUFFS);
        return SettingNbt.flag(buffs, buffKey, fallback);
    }

    /** Keep storage pages and unknown tags intact while repairing the remembered page and passive toggles. */
    public static void repairPreferences(ItemStack stack) {
        NBTTagCompound root = getRootTag(stack);
        SettingNbt.repairPage(root, TAG_CURRENT_PAGE, PAGE_COUNT);
        if (!root.hasKey(TAG_BUFFS, NBT.TAG_COMPOUND)) root.setTag(TAG_BUFFS, new NBTTagCompound());
        NBTTagCompound buffs = root.getCompoundTag(TAG_BUFFS);
        for (int i = 0; i < BUFF_KEYS.length; i++) {
            String key = BUFF_KEYS[i];
            if (!buffs.hasKey(key, NBT.TAG_BYTE) || (buffs.getByte(key) != 0 && buffs.getByte(key) != 1))
                buffs.setBoolean(key, BUFF_DEFAULTS[i]);
        }
    }

    private static int buffIndexOf(final String buffKey) {
        for (int i = 0; i < BUFF_KEYS.length; i++) {
            if (BUFF_KEYS[i].equals(buffKey)) return i;
        }
        return -1;
    }

    /** Returns the new state. */
    public static boolean toggleBuff(final ItemStack stack, final String buffKey) {
        final boolean now = !isBuffEnabled(stack, buffKey);
        setBuffEnabled(stack, buffKey, now);
        return now;
    }

    public static void setBuffEnabled(final ItemStack stack, final String buffKey, final boolean enabled) {
        if (stack == null) return;
        final NBTTagCompound root = getRootTag(stack);
        if (!root.hasKey(TAG_BUFFS, NBT.TAG_COMPOUND)) root.setTag(TAG_BUFFS, new NBTTagCompound());
        root.getCompoundTag(TAG_BUFFS)
            .setBoolean(buffKey, enabled);
    }

    /** All four buff flags as booleans, in BUFF_KEYS order. */
    public static boolean[] getBuffFlags(final ItemStack stack) {
        final boolean[] flags = new boolean[BUFF_KEYS.length];
        for (int i = 0; i < BUFF_KEYS.length; i++) flags[i] = isBuffEnabled(stack, BUFF_KEYS[i]);
        return flags;
    }

    public static void setBuffFlags(final ItemStack stack, final boolean[] flags) {
        if (stack == null || flags == null) return;
        for (int i = 0; i < Math.min(flags.length, BUFF_KEYS.length); i++) {
            setBuffEnabled(stack, BUFF_KEYS[i], flags[i]);
        }
    }

    /**
     * Rainbow-animated display name (Avaritia's "fabulous" effect): shimmering colours in
     * NEI zoom, item tooltips and everywhere the name is rendered. NEI search strips the
     * colour codes, so searching still works normally.
     */
    @Override
    public String getItemStackDisplayName(final ItemStack stack) {
        return FabulousText.makeFabulous(super.getItemStackDisplayName(stack));
    }

    @Override
    @SuppressWarnings("unchecked")
    @SideOnly(Side.CLIENT)
    public void addInformation(final ItemStack stack, final EntityPlayer player, final List tooltips,
        final boolean advanced) {
        tooltips.add(
            EnumChatFormatting.GOLD.toString() + EnumChatFormatting.ITALIC.toString()
                + I18n.format("item.elinarcurios.tooltip.motto"));
        tooltips.add(
            I18n.format(
                "item.elinarcurios.tooltip.slots",
                Integer.toString(getTotalUsedSlots(stack)),
                Integer.toString(STORAGE_SLOTS * PAGE_COUNT)));
        if (player.isSneaking()) {
            tooltips.add(
                I18n.format(
                    "item.elinarcurios.tooltip.pages",
                    Integer.toString(PAGE_COUNT),
                    Integer.toString(STORAGE_SLOTS)));
            tooltips.add(I18n.format("item.elinarcurios.tooltip.max"));
            if (BagSettings.getBoolean(stack, BagSettings.PROTECTION)) {
                tooltips.add(
                    I18n.format(
                        "item.elinarcurios.tooltip.invulnerable",
                        protectionState(stack, BagSettings.DAMAGE_IMMUNITY),
                        protectionState(stack, BagSettings.DEATH_IMMUNITY)));
            } else {
                tooltips.add(I18n.format("item.elinarcurios.tooltip.protectionOff"));
            }
            tooltips.add(I18n.format("item.elinarcurios.tooltip.keepBag"));
            if (Loader.isModLoaded("witchery") && Config.witcheryFreeAltarPower) {
                tooltips.add(I18n.format("item.elinarcurios.tooltip.witchery"));
            }
            tooltips.add(I18n.format("item.elinarcurios.tooltip.equip"));
        } else {
            tooltips.add(I18n.format("item.elinarcurios.tooltip.hint"));
        }
    }

    @SideOnly(Side.CLIENT)
    private static String protectionState(ItemStack bag, int id) {
        return I18n.format(BagSettings.hasProtection(bag, id) ? "elinarcurios.config.on" : "elinarcurios.config.off");
    }
}
