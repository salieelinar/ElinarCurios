package elinarcurios.util;

import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants.NBT;

/** Per-entity magnet cooldown. Nothing is written to the item stack that the player will pick up. */
public final class ManualItemToss {

    private static final String TAG = "elinarcuriosManualToss";
    private static final int VANILLA_TOSS_PICKUP_TICKS = 40;
    private static final ThreadLocal<ItemStack> INVENTORY_TOSS = new ThreadLocal<ItemStack>();

    private ManualItemToss() {}

    /**
     * The inventory throw and automatic container cleanup share a Forge event. Scope the explicit throw to its call.
     */
    public static ItemStack swapInventoryToss(final ItemStack stack) {
        final ItemStack previous = INVENTORY_TOSS.get();
        if (stack == null) INVENTORY_TOSS.remove();
        else INVENTORY_TOSS.set(stack);
        return previous;
    }

    public static void mark(final EntityPlayer player, final EntityItem item) {
        if (player.worldObj.isRemote) return;
        if (!player.getCommandSenderName()
            .equals(item.func_145800_j()) && INVENTORY_TOSS.get() != item.getEntityItem()) return;
        final ItemStack bag = BagUtils.getWornInfiniteBackpack(player);
        if (bag == null || BagSettings.getFloat(bag, BagSettings.ITEM_MAGNET_RADIUS) <= 0F) return;

        final int id = BagSettings.TOSS_DELAY_SECONDS;
        final int seconds = (int) BagSettings.clamp(id, BagSettings.getFloat(bag, id));
        final long now = player.worldObj.getTotalWorldTime();
        final UUID owner = player.getUniqueID();
        final NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("ownerMost", owner.getMostSignificantBits());
        tag.setLong("ownerLeast", owner.getLeastSignificantBits());
        tag.setLong("thrownAt", now);
        tag.setLong("until", now + 20L * seconds);
        item.getEntityData()
            .setTag(TAG, tag);
    }

    private static NBTTagCompound tag(final EntityItem item) {
        final NBTTagCompound data = item.getEntityData();
        return data.hasKey(TAG, NBT.TAG_COMPOUND) ? data.getCompoundTag(TAG) : null;
    }

    /** Forge can replace a vanilla drop with the mod item's own EntityItem before it enters the world. */
    public static void copyToReplacement(final EntityItem original, final EntityItem replacement) {
        final NBTTagCompound tag = tag(original);
        if (tag != null) replacement.getEntityData()
            .setTag(TAG, tag.copy());
    }

    public static boolean canAttract(final EntityPlayer player, final EntityItem item) {
        final NBTTagCompound tag = tag(item);
        final UUID id = player.getUniqueID();
        if (tag == null || id.getMostSignificantBits() != tag.getLong("ownerMost")
            || id.getLeastSignificantBits() != tag.getLong("ownerLeast")) return item.delayBeforeCanPickup <= 0;

        final long now = player.worldObj.getTotalWorldTime();
        if (now < tag.getLong("until")) return false;
        // A one-second magnet may start pulling during the vanilla two-second pickup delay.
        // Collision and pickup still use the original timer.
        final long elapsed = now - tag.getLong("thrownAt");
        return item.delayBeforeCanPickup <= 0 || (elapsed < VANILLA_TOSS_PICKUP_TICKS
            && item.delayBeforeCanPickup <= VANILLA_TOSS_PICKUP_TICKS - elapsed + 1);
    }

    public static boolean canMerge(final EntityItem first, final EntityItem second) {
        final long now = first.worldObj.getTotalWorldTime();
        final NBTTagCompound a = tag(first);
        final NBTTagCompound b = tag(second);
        final boolean firstActive = a != null && now < a.getLong("until");
        final boolean secondActive = b != null && now < b.getLong("until");
        return (!firstActive && !secondActive) || (firstActive && secondActive && a.equals(b));
    }
}
