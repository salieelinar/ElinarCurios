package elinarcurios.network;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import elinarcurios.ElinarCurios;
import elinarcurios.inventory.ContainerMultiPage;
import io.netty.buffer.ByteBuf;

/**
 * Full container resync. Derived from Avaritiaddons' InfinityChestSyncAllSlots (MPL-2.0).
 */
public class InfiniteBagSyncAllSlots implements IMessage {

    private int slotCount;
    private ItemStack[] itemStacks;
    private int[] stackSizes;

    public InfiniteBagSyncAllSlots() {}

    public InfiniteBagSyncAllSlots(@Nonnull final ItemStack[] itemStacks) {
        this.itemStacks = itemStacks;
        slotCount = itemStacks.length;
        stackSizes = new int[slotCount];
        for (int i = 0; i < slotCount; i++) stackSizes[i] = itemStacks[i] != null ? itemStacks[i].stackSize : 0;
    }

    @Override
    public void fromBytes(final ByteBuf buf) {
        slotCount = ByteBufUtils.readVarShort(buf);
        if (slotCount != ContainerMultiPage.PLAYER_SLOT_END)
            throw new IllegalArgumentException("Invalid container size");
        itemStacks = new ItemStack[slotCount];
        stackSizes = new int[slotCount];
        for (int i = 0; i < slotCount; i++) {
            itemStacks[i] = ByteBufUtils.readItemStack(buf);
            stackSizes[i] = ByteBufUtils.readVarInt(buf, 5);
        }
    }

    @Override
    public void toBytes(final ByteBuf buf) {
        ByteBufUtils.writeVarShort(buf, slotCount);
        for (int i = 0; i < slotCount; i++) {
            ByteBufUtils.writeItemStack(buf, itemStacks[i]);
            ByteBufUtils.writeVarInt(buf, stackSizes[i], 5);
        }
    }

    public static class Handler implements IMessageHandler<InfiniteBagSyncAllSlots, IMessage> {

        @Override
        public IMessage onMessage(final InfiniteBagSyncAllSlots message, final MessageContext ctx) {
            if (!ctx.side.isClient()) return null;
            final EntityPlayer entityPlayer = ElinarCurios.proxy.getEntityPlayerFromContext(ctx);
            if (entityPlayer == null || !(entityPlayer.openContainer instanceof ContainerMultiPage)) return null;
            ContainerMultiPage container = (ContainerMultiPage) entityPlayer.openContainer;
            if (container.inventorySlots.size() != message.slotCount) return null;
            for (int i = 0; i < message.slotCount; i++) {
                container.syncData(message.itemStacks[i], i, message.stackSizes[i]);
            }
            return null;
        }
    }
}
