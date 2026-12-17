package elinarcurios.network;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import elinarcurios.ElinarCurios;
import elinarcurios.compat.BackpackAe;
import elinarcurios.inventory.ContainerInfiniteBackpack;
import elinarcurios.util.BagSettings;
import elinarcurios.util.BagUtils;
import io.netty.buffer.ByteBuf;

/** The client sends a hit, never a station serial. The server resolves it on the player's next tick. */
public final class AeBackpackPacket implements IMessage {

    public static final int REACH = 16;
    private static final Map<EntityPlayerMP, AeBackpackPacket> PENDING = Collections
        .synchronizedMap(new WeakHashMap<>());
    private int windowId;
    private int x, y, z;
    private Vec3 hit;

    public AeBackpackPacket() {}

    public static AeBackpackPacket toggle() {
        return new AeBackpackPacket();
    }

    public static AeBackpackPacket bind(int windowId, MovingObjectPosition target) {
        AeBackpackPacket packet = new AeBackpackPacket();
        packet.windowId = windowId;
        packet.x = target.blockX;
        packet.y = target.blockY;
        packet.z = target.blockZ;
        packet.hit = target.hitVec;
        return packet;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(windowId);
        if (windowId == 0) return;
        buf.writeInt(x)
            .writeInt(y)
            .writeInt(z);
        buf.writeDouble(hit.xCoord)
            .writeDouble(hit.yCoord)
            .writeDouble(hit.zCoord);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        windowId = buf.readUnsignedByte();
        if (windowId == 0) return;
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        hit = Vec3.createVectorHelper(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    public static final class Handler implements IMessageHandler<AeBackpackPacket, IMessage> {

        @Override
        public IMessage onMessage(AeBackpackPacket message, MessageContext ctx) {
            if (ctx.side.isServer()) PENDING.put(ctx.getServerHandler().playerEntity, message);
            return null;
        }
    }

    public static void process(EntityPlayerMP player) {
        AeBackpackPacket request = PENDING.remove(player);
        if (request == null || !player.isEntityAlive()) return;
        if (request.windowId == 0) {
            ItemStack bag = BagUtils.getWornInfiniteBackpack(player);
            if (bag == null || BagSettings.aeKey(bag) == null) {
                player.addChatMessage(
                    new ChatComponentTranslation("elinarcurios.ae." + (bag == null ? "wear" : "unbound")));
                return;
            }
            boolean enabled = !BagSettings.getBoolean(bag, BagSettings.AE_PICKUP);
            BagSettings.set(bag, BagSettings.AE_PICKUP, enabled ? 1F : 0F);
            player.addChatMessage(new ChatComponentTranslation("elinarcurios.ae." + (enabled ? "on" : "off")));
            ElinarCurios.networkWrapper.sendTo(new BagSettingsStatePacket(0, bag, ""), player);
            return;
        }
        if (!(player.openContainer instanceof ContainerInfiniteBackpack)) return;
        ContainerInfiniteBackpack window = (ContainerInfiniteBackpack) player.openContainer;
        if (window.windowId != request.windowId || !window.canInteractWith(player)) return;
        ItemStack bag = window.getBagStack();
        String feedback = "unknown";
        if (Loader.isModLoaded("appliedenergistics2") && request.visible(player)) {
            feedback = BackpackAe.bind(player, bag, player.worldObj.getTileEntity(request.x, request.y, request.z));
        }
        ElinarCurios.networkWrapper.sendTo(new BagSettingsStatePacket(window.windowId, bag, feedback), player);
    }

    private boolean visible(EntityPlayerMP player) {
        Vec3 eye = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        double distance = eye.squareDistanceTo(hit);
        if (!Double.isFinite(distance) || distance > REACH * REACH
            || distance <= 0
            || Math.abs(hit.xCoord - x - .5) > .501
            || Math.abs(hit.yCoord - y - .5) > .501
            || Math.abs(hit.zCoord - z - .5) > .501
            || !player.worldObj.blockExists(x, y, z)) return false;
        // Trace to the actual face (thin cables and multipart faces can be far from the block center).
        Vec3 direction = eye.subtract(hit)
            .normalize();
        MovingObjectPosition first = player.worldObj.rayTraceBlocks(
            eye,
            hit.addVector(direction.xCoord * .01, direction.yCoord * .01, direction.zCoord * .01),
            true);
        return first != null && first.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
            && first.blockX == x
            && first.blockY == y
            && first.blockZ == z;
    }
}
