package elinarcurios.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import elinarcurios.ElinarCurios;
import elinarcurios.inventory.ContainerMultiPage;
import io.netty.buffer.ByteBuf;

/**
 * Custom click packet carrying int-sized stack counts.
 * Derived from Avaritiaddons' InfinityChestClick (MPL-2.0, WanionCane).
 */
public class InfiniteBagClick implements IMessage {

    private int windowId;
    private int slotNumber;
    private int mouseButton;
    private int modifier;
    private ItemStack itemStack;
    private int stackSize;
    private short transactionID;

    public InfiniteBagClick() {}

    public InfiniteBagClick(final int windowId, final int slotNumber, final int mouseButton, final int modifier,
        final ItemStack itemStack, final short transactionID) {
        this.windowId = windowId;
        this.slotNumber = slotNumber;
        this.mouseButton = mouseButton;
        this.modifier = modifier;
        stackSize = (this.itemStack = itemStack) != null ? itemStack.stackSize : 0;
        this.transactionID = transactionID;
    }

    @Override
    public void fromBytes(final ByteBuf buf) {
        windowId = ByteBufUtils.readVarInt(buf, 4);
        slotNumber = ByteBufUtils.readVarShort(buf);
        // writeVarShort retains the low 23 bits of the vanilla outside-click sentinel.
        if (slotNumber == (-999 & 0x7FFFFF)) slotNumber = -999;
        mouseButton = ByteBufUtils.readVarInt(buf, 4);
        modifier = ByteBufUtils.readVarInt(buf, 4);
        itemStack = ByteBufUtils.readItemStack(buf);
        stackSize = ByteBufUtils.readVarInt(buf, 5);
        if (itemStack != null) itemStack.stackSize = stackSize;
        transactionID = (short) ByteBufUtils.readVarShort(buf);
    }

    @Override
    public void toBytes(final ByteBuf buf) {
        ByteBufUtils.writeVarInt(buf, windowId, 4);
        ByteBufUtils.writeVarShort(buf, slotNumber);
        ByteBufUtils.writeVarInt(buf, mouseButton, 4);
        ByteBufUtils.writeVarInt(buf, modifier, 4);
        ByteBufUtils.writeItemStack(buf, itemStack);
        ByteBufUtils.writeVarInt(buf, stackSize, 5);
        ByteBufUtils.writeVarShort(buf, transactionID);
    }

    public static class Handler implements IMessageHandler<InfiniteBagClick, IMessage> {

        @Override
        public IMessage onMessage(final InfiniteBagClick message, final MessageContext ctx) {
            if (!ctx.side.isServer()) return null;
            final EntityPlayerMP entityPlayer = ctx.getServerHandler().playerEntity;
            entityPlayer.func_143004_u();
            if (entityPlayer.openContainer == null) return null;
            if (entityPlayer.openContainer.windowId == message.windowId
                && entityPlayer.openContainer.isPlayerNotUsingContainer(entityPlayer)
                && entityPlayer.openContainer instanceof ContainerMultiPage
                && entityPlayer.openContainer.canInteractWith(entityPlayer)
                && (message.slotNumber >= 0 && message.slotNumber < entityPlayer.openContainer.inventorySlots.size()
                    || message.slotNumber == -999 && (message.modifier == 0 || message.modifier == 5))) {
                final ItemStack itemstack = entityPlayer.openContainer
                    .slotClick(message.slotNumber, message.mouseButton, message.modifier, entityPlayer);

                if (ItemStack.areItemStacksEqual(message.itemStack, itemstack)) {
                    ElinarCurios.networkWrapper.sendTo(
                        new InfiniteBagConfirmation(message.windowId, message.transactionID, true),
                        entityPlayer);
                    entityPlayer.isChangingQuantityOnly = true;
                    try {
                        entityPlayer.openContainer.detectAndSendChanges();
                    } finally {
                        entityPlayer.isChangingQuantityOnly = false;
                    }
                } else {
                    ((ContainerMultiPage) entityPlayer.openContainer).rejectTransaction(message.transactionID);
                    ElinarCurios.networkWrapper.sendTo(
                        new InfiniteBagConfirmation(message.windowId, message.transactionID, false),
                        entityPlayer);
                    entityPlayer.openContainer.setPlayerIsPresent(entityPlayer, false);

                    final ItemStack[] itemStacks = new ItemStack[entityPlayer.openContainer.inventorySlots.size()];
                    for (int i = 0; i < entityPlayer.openContainer.inventorySlots.size(); ++i)
                        itemStacks[i] = (((Slot) entityPlayer.openContainer.inventorySlots.get(i)).getStack());
                    ElinarCurios.networkWrapper.sendTo(new InfiniteBagSyncAllSlots(itemStacks), entityPlayer);
                }
                entityPlayer.updateHeldItem();
            }
            return null;
        }
    }
}
