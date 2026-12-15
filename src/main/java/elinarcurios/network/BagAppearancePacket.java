package elinarcurios.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import elinarcurios.ElinarCurios;
import io.netty.buffer.ByteBuf;

/** The only backpack state disclosed to other players. */
public final class BagAppearancePacket implements IMessage {

    private int entityId;
    private int appearance;

    public BagAppearancePacket() {}

    public BagAppearancePacket(int entityId, int appearance) {
        this.entityId = entityId;
        this.appearance = appearance;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(entityId);
        buf.writeByte(appearance);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        entityId = buf.readInt();
        appearance = buf.readUnsignedByte();
    }

    public static final class Handler implements IMessageHandler<BagAppearancePacket, IMessage> {

        @Override
        public IMessage onMessage(BagAppearancePacket packet, MessageContext ctx) {
            if (ctx.side.isClient())
                ElinarCurios.proxy.updateBagAppearance(ctx.netHandler, packet.entityId, packet.appearance);
            return null;
        }
    }
}
