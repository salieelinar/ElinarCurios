package elinarcurios.network;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import elinarcurios.ElinarCurios;
import elinarcurios.inventory.ContainerInfiniteBackpack;
import elinarcurios.util.BagSettings;
import elinarcurios.util.BagUtils;
import io.netty.buffer.ByteBuf;

/** Server -> client: acknowledge settings for the backpack window that sent the edit. */
public class BagSettingsStatePacket implements IMessage {

    private float[] values = new float[BagSettings.COUNT];
    private int windowId;
    private Long aeKey;
    private String feedback = "";

    public BagSettingsStatePacket() {}

    public BagSettingsStatePacket(int windowId, ItemStack bag, String feedback) {
        this.windowId = windowId;
        this.values = BagSettings.readAll(bag);
        this.aeKey = BagSettings.aeKey(bag);
        this.feedback = feedback;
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
        if (buf.isReadable()) {
            aeKey = buf.readBoolean() ? buf.readLong() : null;
            feedback = ByteBufUtils.readUTF8String(buf);
        }
    }

    @Override
    public void toBytes(final ByteBuf buf) {
        buf.writeByte(BagSettings.COUNT);
        for (int i = 0; i < BagSettings.COUNT; i++) buf.writeFloat(values[i]);
        buf.writeByte(windowId);
        buf.writeBoolean(aeKey != null);
        if (aeKey != null) buf.writeLong(aeKey);
        ByteBufUtils.writeUTF8String(buf, feedback);
    }

    public String apply(EntityPlayer player) {
        // Window zero is reserved for an out-of-GUI hotkey update, always for the worn bag.
        ItemStack bag;
        if (windowId == 0) {
            bag = BagUtils.getWornInfiniteBackpack(player);
        } else {
            if (!(player.openContainer instanceof ContainerInfiniteBackpack)) return null;
            ContainerInfiniteBackpack window = (ContainerInfiniteBackpack) player.openContainer;
            if (windowId >= 0 && window.windowId != windowId) return null;
            bag = window.getBagStack();
        }
        if (bag == null) return null;
        BagSettings.setAeKey(bag, aeKey);
        BagSettings.writeAll(bag, values);
        return feedback;
    }

    public static class Handler implements IMessageHandler<BagSettingsStatePacket, IMessage> {

        @Override
        public IMessage onMessage(final BagSettingsStatePacket message, final MessageContext ctx) {
            if (!ctx.side.isClient()) return null;
            ElinarCurios.proxy.receiveBagSettings(ctx.netHandler, message);
            return null;
        }
    }
}
