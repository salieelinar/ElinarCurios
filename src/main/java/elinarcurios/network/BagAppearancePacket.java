package elinarcurios.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import elinarcurios.ElinarCurios;
import io.netty.buffer.ByteBuf;

/** The only backpack state disclosed to other players. */
public final class BagAppearancePacket implements IMessage {

    private int entityId;
    private boolean worn;

    public BagAppearancePacket() {}

    public BagAppearancePacket(int entityId, boolean worn) {
        this.entityId = entityId;
        this.worn = worn;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(entityId);
        buf.writeBoolean(worn);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        entityId = buf.readInt();
        worn = buf.readBoolean();
    }

    public static final class Handler implements IMessageHandler<BagAppearancePacket, IMessage> {

        @Override
        public IMessage onMessage(BagAppearancePacket packet, MessageContext ctx) {
            if (ctx.side.isClient())
                ElinarCurios.proxy.updateBagAppearance(ctx.netHandler, packet.entityId, packet.worn);
            return null;
        }
    }
}
