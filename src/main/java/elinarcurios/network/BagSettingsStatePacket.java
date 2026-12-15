package elinarcurios.network;

import net.minecraft.entity.player.EntityPlayer;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import elinarcurios.ElinarCurios;
import elinarcurios.inventory.ContainerInfiniteBackpack;
import elinarcurios.util.BagSettings;
import io.netty.buffer.ByteBuf;

/** Server -> client: acknowledge settings for the backpack window that sent the edit. */
public class BagSettingsStatePacket implements IMessage {

    private float[] values = new float[BagSettings.COUNT];
    private int windowId;

    public BagSettingsStatePacket() {}

    public BagSettingsStatePacket(int windowId, final float[] values) {
        this.windowId = windowId;
        this.values = values;
    }

    @Override
    public void fromBytes(final ByteBuf buf) {
        final int count = buf.readUnsignedByte();
        values = BagSettings.readAll(null);
        for (int i = 0; i < count; i++) {
            float value = buf.readFloat();
            if (i < values.length) values[i] = value;
        }
        windowId = buf.isReadable() ? buf.readUnsignedByte() : -1;
    }

    @Override
    public void toBytes(final ByteBuf buf) {
        buf.writeByte(BagSettings.COUNT);
        for (int i = 0; i < BagSettings.COUNT; i++) buf.writeFloat(values[i]);
        buf.writeByte(windowId);
    }

    public static class Handler implements IMessageHandler<BagSettingsStatePacket, IMessage> {

        @Override
        public IMessage onMessage(final BagSettingsStatePacket message, final MessageContext ctx) {
            if (!ctx.side.isClient()) return null;
            final EntityPlayer player = ElinarCurios.proxy.getEntityPlayerFromContext(ctx);
            if (player == null || !(player.openContainer instanceof ContainerInfiniteBackpack)) return null;
            ContainerInfiniteBackpack window = (ContainerInfiniteBackpack) player.openContainer;
            // A delayed reply for a held bag must never overwrite the worn bag.
            if (message.windowId >= 0 && window.windowId != message.windowId) return null;
            BagSettings.writeAll(window.getBagStack(), message.values);

            ElinarCurios.proxy.refreshExtraConfigIfOpen();
            return null;
        }
    }
}
