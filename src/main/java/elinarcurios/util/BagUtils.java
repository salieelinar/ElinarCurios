package elinarcurios.util;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;

import elinarcurios.ElinarCurios;
import elinarcurios.item.ItemInfiniteBackpack;
import elinarcurios.network.BagAppearancePacket;
import elinarcurios.network.SyncBagPacket;
import elinarcurios.player.BackpackBuffHandler;
import elinarcurios.player.BagProperty;

/**
 * Wearing helpers, fully self-contained: the worn backpack lives in the built-in
 * {@link BagProperty} player property (synced to the client for rendering).
 */
public final class BagUtils {

    private BagUtils() {}

    /** The worn infinite backpack, if any (server side, or client when the property is synced). */
    public static ItemStack getWornInfiniteBackpack(final EntityPlayer player) {
        final BagProperty prop = BagProperty.get(player);
        if (prop == null) return null;
        final ItemStack worn = prop.getWearable();
        return worn != null && worn.getItem() instanceof ItemInfiniteBackpack ? worn : null;
    }

    public static boolean isWearingInfiniteBackpack(final EntityPlayer player) {
        return getWornInfiniteBackpack(player) != null;
    }

    public static ItemStack waypointBag(EntityPlayer player) {
        ItemStack worn = getWornInfiniteBackpack(player);
        if (worn != null) return worn;
        ItemStack held = player.getHeldItem();
        if (ItemInfiniteBackpack.isInfiniteBackpack(held) && held.stackSize > 0) return held;
        for (ItemStack stack : player.inventory.mainInventory)
            if (ItemInfiniteBackpack.isInfiniteBackpack(stack) && stack.stackSize > 0) return stack;
        return null;
    }

    /** Client-side wearing check (the property is synced on equip/unequip/login). */
    public static boolean clientIsWearingInfiniteBackpack(final EntityPlayer player) {
        return isWearingInfiniteBackpack(player);
    }

    /** Equip the held backpack. Returns true on success. */
    public static boolean equip(final EntityPlayer player) {
        final ItemStack held = player.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemInfiniteBackpack)) return false;
        final BagProperty prop = BagProperty.get(player);
        if (prop == null || prop.getWearable() != null) return false;

        prop.setWearable(held.copy());
        // The wearable is a copy; remove the original from the hand and force an
        // inventory sync so the client stops showing it in the hotbar.
        player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
        player.inventoryContainer.detectAndSendChanges();
        syncWornBagToClient(player);
        notifyTrackingPlayers(player);
        return true;
    }

    public static void unequip(final EntityPlayer player) {
        final BagProperty prop = BagProperty.get(player);
        if (prop == null) return;
        final ItemStack worn = prop.getWearable();
        if (worn == null || !(worn.getItem() instanceof ItemInfiniteBackpack)) return;

        // Stop the buff-page potion effects immediately (server side; no-op on the client).
        BackpackBuffHandler.removeAllFor(player);
        prop.setWearable(null);
        if (!player.inventory.addItemStackToInventory(worn)) {
            player.dropPlayerItemWithRandomChoice(worn, false);
        }
        player.inventoryContainer.detectAndSendChanges();
        syncWornBagToClient(player);
        notifyTrackingPlayers(player);
    }

    public static BagAppearancePacket appearancePacket(EntityPlayer player) {
        return new BagAppearancePacket(player.getEntityId(), CatAppearance.of(getWornInfiniteBackpack(player)));
    }

    public static void notifyTrackingPlayers(EntityPlayer player) {
        if (player.worldObj instanceof WorldServer) {
            ((WorldServer) player.worldObj).getEntityTracker()
                .func_151247_a(player, ElinarCurios.networkWrapper.getPacketFrom(appearancePacket(player)));
        }
    }

    /** Send the worn backpack to the client (needed for back rendering and the hotkey check). */
    public static void syncWornBagToClient(final EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            final NBTTagCompound data = new NBTTagCompound();
            final BagProperty prop = BagProperty.get(player);
            if (prop != null) prop.saveNBTData(data);
            ((EntityPlayerMP) player).playerNetServerHandler.sendPacket(
                ElinarCurios.networkWrapper.getPacketFrom(new SyncBagPacket.Message(player.getEntityId(), data)));
        }
    }
}
