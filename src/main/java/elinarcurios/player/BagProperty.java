package elinarcurios.player;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.IExtendedEntityProperties;

import elinarcurios.inventory.ContainerInfiniteBackpack;
import elinarcurios.item.ItemInfiniteBackpack;
import elinarcurios.util.BagSettings;

/**
 * Player property holding the worn Infinite Backpack.
 * Modeled after AdventureBackpack2's BackpackProperty (LGPL-3.0).
 */
public class BagProperty implements IExtendedEntityProperties {

    private static final String PROPERTY_NAME = "elinarcurios.property";

    private EntityPlayer player;
    private ItemStack wearable = null;

    public BagProperty(final EntityPlayer player) {
        this.player = player;
    }

    public static void register(final EntityPlayer player) {
        player.registerExtendedProperties(PROPERTY_NAME, new BagProperty(player));
    }

    public static BagProperty get(final EntityPlayer player) {
        return (BagProperty) player.getExtendedProperties(PROPERTY_NAME);
    }

    @Override
    public void saveNBTData(final NBTTagCompound compound) {
        if (wearable != null) compound.setTag("wearable", wearable.writeToNBT(new NBTTagCompound()));
    }

    @Override
    public void loadNBTData(final NBTTagCompound compound) {
        if (compound == null) return;
        // Client snapshots may clear the slot. A partial player NBT reload on the server may not.
        if (wearable != null && player instanceof EntityPlayerMP) return;
        wearable = compound.hasKey("wearable") ? ItemStack.loadItemStackFromNBT(compound.getCompoundTag("wearable"))
            : null;
        if (player instanceof EntityPlayerMP) BagSettings.repair(wearable);
    }

    @Override
    public void init(final Entity entity, final World world) {
        this.player = (EntityPlayer) entity;
    }

    public boolean equipCopy(ItemStack stack) {
        if (wearable != null || !ItemInfiniteBackpack.isInfiniteBackpack(stack)) return false;
        wearable = stack.copy();
        if (player instanceof EntityPlayerMP) BagSettings.repair(wearable);
        return true;
    }

    /** Only the owner interacting with this worn stack can vacate a live server slot. */
    public boolean returnToOwner(EntityPlayer owner) {
        if (owner != player || !(owner instanceof EntityPlayerMP)
            || owner.isDead
            || owner.getHealth() <= 0
            || wearable == null
            || !(owner.openContainer instanceof ContainerInfiniteBackpack)) return false;
        ContainerInfiniteBackpack window = (ContainerInfiniteBackpack) owner.openContainer;
        if (window.getBagStack() != wearable || !window.canInteractWith(owner)) return false;
        int slot = owner.inventory.getFirstEmptyStack();
        if (slot < 0) {
            owner.addChatComponentMessage(new ChatComponentTranslation("elinarcurios:messages.bag_full"));
            return false;
        }
        owner.inventory.setInventorySlotContents(slot, wearable);
        wearable = null;
        return true;
    }

    public ItemStack getWearable() {
        return wearable;
    }

    public EntityPlayer getPlayer() {
        return player;
    }
}
