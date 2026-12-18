package elinarcurios.waypoint;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import elinarcurios.ElinarCurios;
import io.netty.buffer.ByteBuf;

/** Serverbound messages describe one operation. Ownership always comes from the connection. */
public final class WaypointPacket implements IMessage {

    public enum Op {
        OPEN,
        ADD,
        FOLDER,
        EDIT,
        MOVE,
        WRAP,
        DELETE,
        UNDO,
        PIN,
        HOME_HERE,
        SET_HOME,
        GO,
        BEGIN_ADD,
        ADD_FROM_ORIGIN,
        HUD_SYNC,
        HUD_GO
    }

    public Op op;
    public int token, revision, id, dim, parent, slot, icon;
    /** Absent on legacy edits. FOLLOW_BAG is an explicit reset. */
    public Integer hudColor;
    public WaypointItemIcon itemIcon;
    public String name = "";
    public double x, y, z;

    @Override
    public void toBytes(ByteBuf out) {
        out.writeByte(op.ordinal())
            .writeInt(token)
            .writeInt(revision)
            .writeInt(id)
            .writeInt(dim)
            .writeInt(parent)
            .writeByte(slot)
            .writeByte(icon)
            .writeDouble(x)
            .writeDouble(y)
            .writeDouble(z);
        byte[] bytes = name.getBytes(StandardCharsets.UTF_8);
        out.writeByte(bytes.length)
            .writeBytes(bytes);
        // A legacy optional item icon starts with a nonzero registry name length.
        if (hudColor != null) out.writeByte(0)
            .writeByte(hudColor);
        if (itemIcon != null) itemIcon.write(out);
    }

    @Override
    public void fromBytes(ByteBuf in) {
        // Opcode, five ints, slot, icon, three doubles and the name length.
        op = null;
        itemIcon = null;
        hudColor = null;
        if (in.readableBytes() < 48) return;
        int code = in.readUnsignedByte();
        if (code >= Op.values().length) return;
        op = Op.values()[code];
        token = in.readInt();
        revision = in.readInt();
        id = in.readInt();
        dim = in.readInt();
        parent = in.readInt();
        slot = in.readByte();
        icon = in.readUnsignedByte();
        x = in.readDouble();
        y = in.readDouble();
        z = in.readDouble();
        int length = in.readUnsignedByte();
        if (length > 192 || length > in.readableBytes()) {
            op = null;
            return;
        }
        name = in.toString(in.readerIndex(), length, StandardCharsets.UTF_8);
        in.skipBytes(length);
        if (in.isReadable() && in.getByte(in.readerIndex()) == 0) {
            if (in.readableBytes() < 2 || (op != Op.ADD && op != Op.ADD_FROM_ORIGIN && op != Op.EDIT)) {
                op = null;
                return;
            }
            in.skipBytes(1);
            int color = in.readByte();
            if (color < WaypointBook.FOLLOW_BAG || color >= WaypointBook.COLOR_COUNT) {
                op = null;
                return;
            }
            hudColor = color;
        }
        if (in.isReadable()) {
            if (op != Op.ADD && op != Op.ADD_FROM_ORIGIN && op != Op.FOLDER && op != Op.WRAP && op != Op.EDIT)
                op = null;
            else if ((itemIcon = WaypointItemIcon.read(in)) == null) op = null;
        }
    }

    public static final class Handler implements IMessageHandler<WaypointPacket, IMessage> {

        @Override
        public IMessage onMessage(WaypointPacket msg, MessageContext ctx) {
            if (ctx.side.isServer() && msg.op != null) WaypointServer.enqueue(ctx.getServerHandler().playerEntity, msg);
            return null;
        }
    }

    public static final class Reply implements IMessage {

        public int token;
        public String status;
        public NBTTagCompound snapshot;

        public Reply() {}

        public Reply(int token, String status, NBTTagCompound snapshot) {
            this.token = token;
            this.status = status;
            this.snapshot = snapshot;
        }

        @Override
        public void toBytes(ByteBuf out) {
            out.writeInt(token);
            cpw.mods.fml.common.network.ByteBufUtils.writeUTF8String(out, status);
            if (snapshot != null) {
                try {
                    out.writeBytes(CompressedStreamTools.compress(snapshot));
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }
        }

        @Override
        public void fromBytes(ByteBuf in) {
            token = in.readInt();
            status = cpw.mods.fml.common.network.ByteBufUtils.readUTF8String(in);
            if (in.isReadable()) {
                if (in.readableBytes() > 1024 * 1024) throw new IllegalArgumentException("Waypoint snapshot too large");
                byte[] data = new byte[in.readableBytes()];
                in.readBytes(data);
                try {
                    snapshot = CompressedStreamTools.func_152457_a(data, new NBTSizeTracker(8L << 20));
                } catch (IOException e) {
                    throw new IllegalArgumentException(e);
                }
            }
        }
    }

    public static final class Receiver implements IMessageHandler<Reply, IMessage> {

        @Override
        public IMessage onMessage(Reply reply, MessageContext ctx) {
            if (ctx.side.isClient()) ElinarCurios.proxy.receiveWaypoints(ctx.netHandler, reply);
            return null;
        }
    }
}
