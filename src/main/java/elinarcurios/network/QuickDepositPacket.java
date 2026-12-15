package elinarcurios.network;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import elinarcurios.inventory.ContainerMultiPage;
import io.netty.buffer.ByteBuf;

/** A player slot in the open storage window. Only the server reads and moves stacks. */
public final class QuickDepositPacket implements IMessageHandler<QuickDepositPacket.Message, IMessage> {

    @Override
    public IMessage onMessage(final Message message, final MessageContext ctx) {
        if (!ctx.side.isServer()) return null;
        final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
        if (player.isDead || !(player.openContainer instanceof ContainerMultiPage)) return null;
        final ContainerMultiPage container = (ContainerMultiPage) player.openContainer;
        if (container.windowId != message.window || container.getCurrentPage() != message.page
            || !container.isPlayerNotUsingContainer(player)
            || !container.canInteractWith(player)
            || player.inventory.getItemStack() != null) return null;

        player.func_143004_u();
        container.quickDeposit(player, message.slot, message.matching);
        // The normal server tick coalesces all changes into the existing int-sized slot updates.
        return null;
    }

    public static final class Message implements IMessage {

        private int window;
        private int page;
        private int slot;
        private boolean matching;

        public Message() {}

        public Message(int window, int page, int slot, boolean matching) {
            this.window = window;
            this.page = page;
            this.slot = slot;
            this.matching = matching;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            window = buf.readUnsignedByte();
            page = buf.readUnsignedByte();
            slot = buf.readUnsignedShort();
            matching = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(window);
            buf.writeByte(page);
            buf.writeShort(slot);
            buf.writeBoolean(matching);
        }
    }
}
