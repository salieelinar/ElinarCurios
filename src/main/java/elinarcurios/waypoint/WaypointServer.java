package elinarcurios.waypoint;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.Teleporter;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraftforge.common.DimensionManager;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import elinarcurios.ElinarCurios;
import elinarcurios.util.BagUtils;
import elinarcurios.waypoint.WaypointBook.Node;
import elinarcurios.waypoint.WaypointPacket.Op;

public final class WaypointServer {

    private static final Map<EntityPlayerMP, WaypointPacket> pending = new LinkedHashMap<>();

    // At most one unsaved point per player. Only the server tick thread touches these records.
    private static final Map<EntityPlayerMP, CreationOrigin> origins = new WeakHashMap<>();

    private static final class CreationOrigin {

        final int token, dim, parent, slot, x, y, z;
        final float yaw, pitch;

        CreationOrigin(EntityPlayerMP player, WaypointPacket request) {
            token = request.token;
            dim = player.dimension;
            parent = request.parent;
            slot = request.slot;
            x = MathHelper.floor_double(player.posX);
            y = MathHelper.floor_double(player.posY);
            z = MathHelper.floor_double(player.posZ);
            yaw = player.rotationYaw;
            pitch = player.rotationPitch;
        }

        boolean matches(WaypointPacket request) {
            return token == request.token && dim == request.dim && parent == request.parent && slot == request.slot;
        }

        NBTTagCompound preview() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("x", x);
            tag.setInteger("y", y);
            tag.setInteger("z", z);
            return tag;
        }
    }

    static synchronized void enqueue(EntityPlayerMP player, WaypointPacket request) {
        // A background read can wait. Never displace a wheel edit or teleport in the same tick.
        if (request.op != Op.HUD_SYNC || !pending.containsKey(player)) pending.put(player, request);
    }

    private static synchronized Map<EntityPlayerMP, WaypointPacket> drain() {
        Map<EntityPlayerMP, WaypointPacket> batch = new LinkedHashMap<>(pending);
        pending.clear();
        return batch;
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (Map.Entry<EntityPlayerMP, WaypointPacket> entry : drain().entrySet()) {
            EntityPlayerMP player = entry.getKey();
            if (MinecraftServer.getServer()
                .getConfigurationManager().playerEntityList.contains(player)) {
                handle(player, entry.getValue());
            }
        }
    }

    public static boolean hasBag(EntityPlayer player) {
        return BagUtils.waypointBag(player) != null;
    }

    private static void handle(EntityPlayerMP player, WaypointPacket req) {
        String status = "bag";
        NBTTagCompound snapshot = null;
        if (player.isEntityAlive() && hasBag(player)) {
            MapStorage storage = MinecraftServer.getServer()
                .worldServerForDimension(0).mapStorage;
            String key = "elinar_waypoints_" + player.getUniqueID();
            WaypointBook book = (WaypointBook) storage.loadData(WaypointBook.class, key);
            if (book == null) {
                book = new WaypointBook(key);
                storage.setData(key, book);
            }
            if (req.op == Op.OPEN) {
                origins.remove(player);
                status = "";
            } else if (req.op == Op.HUD_SYNC) status = "";
            else if (req.revision != book.revision) status = "stale";
            else status = apply(player, book, req);
            if (req.op == Op.BEGIN_ADD && status.isEmpty()) snapshot = origins.get(player)
                .preview();
            else if (req.op == Op.OPEN || status.equals("stale") || status.isEmpty()) {
                snapshot = new NBTTagCompound();
                book.writeToNBT(snapshot);
                snapshot.setBoolean("undo", book.canUndo());
            }
        }
        ElinarCurios.networkWrapper.sendTo(new WaypointPacket.Reply(req.token, status, snapshot), player);
    }

    private static String apply(EntityPlayerMP p, WaypointBook book, WaypointPacket q) {
        Node n = book.nodes.get(q.id);
        boolean folder = q.op == Op.FOLDER;
        if (q.icon >= WaypointBook.ICON_COUNT || q.name.length() > 48) return "invalid";
        switch (q.op) {
            case BEGIN_ADD:
                origins.remove(p);
                if (p.dimension != q.dim) return "dimension";
                if (!WaypointBook.validPosition(p.posX, p.posY, p.posZ)) return "invalid";
                origins.put(p, new CreationOrigin(p, q));
                return "";
            case ADD_FROM_ORIGIN:
                CreationOrigin origin = origins.get(p);
                if (p.dimension != q.dim) return "dimension";
                if (origin == null || !origin.matches(q)) return "stale";
                n = book.add(origin.dim, origin.parent, origin.slot, q.name, q.icon, false);
                if (n == null) return "slot";
                n.x = origin.x;
                n.y = origin.y;
                n.z = origin.z;
                n.yaw = origin.yaw;
                n.pitch = origin.pitch;
                n.itemIcon = q.itemIcon;
                origins.remove(p);
                break;
            case HOME_HERE:
            case ADD:
            case FOLDER:
                if (q.dim != p.dimension) return "dimension";
                int slot = q.slot;
                if (!folder && !WaypointBook.validPosition(p.posX, p.posY, p.posZ)) return "invalid";
                int x = MathHelper.floor_double(p.posX), y = MathHelper.floor_double(p.posY),
                    z = MathHelper.floor_double(p.posZ);
                if (q.op == Op.HOME_HERE) {
                    for (Node point : book.nodes.values()) {
                        if (!point.folder && point.dim == p.dimension
                            && MathHelper.floor_double(point.x) == x
                            && MathHelper.floor_double(point.y) == y
                            && MathHelper.floor_double(point.z) == z) {
                            book.home = point.id;
                            book.changed(false);
                            return "";
                        }
                    }
                    slot = book.free(p.dimension, q.parent);
                }
                n = book.add(p.dimension, q.parent, slot, q.name, q.icon, folder);
                if (n == null)
                    return folder && book.folderDepth(q.parent) >= WaypointBook.MAX_FOLDER_DEPTH ? "depth" : "slot";
                n.itemIcon = q.itemIcon;
                n.x = x;
                n.y = y;
                n.z = z;
                n.yaw = p.rotationYaw;
                n.pitch = p.rotationPitch;
                if (q.op == Op.HOME_HERE) book.home = n.id;
                break;
            case UNDO:
                if (!book.undo()) return "invalid";
                break;
            case PIN:
                if (q.slot < 0 || q.slot >= book.pins.length) return "invalid";
                if (q.id == 0) {
                    if (book.pins[q.slot] == null) return "invalid";
                    book.rememberRemoval();
                    book.pins[q.slot] = null;
                } else {
                    if (!book.dimensions()
                        .contains(q.dim)) return "dimension";
                    for (int i = 0; i < book.pins.length; i++) {
                        if (Integer.valueOf(q.dim)
                            .equals(book.pins[i])) {
                            book.pins[i] = book.pins[q.slot];
                            break;
                        }
                    }
                    book.pins[q.slot] = q.dim;
                }
                break;
            default:
                if (n == null) return "invalid";
                switch (q.op) {
                    case EDIT:
                        if (!WaypointBook.validText(q.name)
                            || (!n.folder && !WaypointBook.validPosition(q.x, q.y, q.z))) return "invalid";
                        n.name = q.name.trim();
                        n.icon = q.icon;
                        n.itemIcon = q.itemIcon;
                        if (!n.folder) {
                            n.x = editedCoordinate(n.x, q.x);
                            n.y = editedCoordinate(n.y, q.y);
                            n.z = editedCoordinate(n.z, q.z);
                        }
                        break;
                    case WRAP:
                        String wrapStatus = book.tryWrap(n, q.name, q.icon);
                        if (!wrapStatus.isEmpty()) return wrapStatus;
                        book.nodes.get(n.parent).itemIcon = q.itemIcon;
                        break;
                    case MOVE:
                        String moveStatus = book.tryMove(n, q.dim, q.parent, q.slot);
                        if (!moveStatus.isEmpty()) return moveStatus;
                        break;
                    case DELETE:
                        book.delete(n);
                        break;
                    case SET_HOME:
                        if (n.folder) return "invalid";
                        book.home = n.id;
                        break;
                    case HUD_GO:
                        if (n.dim != p.dimension || q.dim != p.dimension) return "dimension";
                        return n.folder ? "invalid" : teleport(p, n);
                    case GO:
                        return n.folder ? "invalid" : teleport(p, n);
                    default:
                        return "invalid";
                }
        }
        if (q.hudColor != null && n != null && !n.folder) n.hudColor = q.hudColor;
        book.changed(q.op == Op.DELETE || (q.op == Op.PIN && q.id == 0));
        return "";
    }

    private static double editedCoordinate(double original, double requested) {
        int block = MathHelper.floor_double(requested);
        // An unchanged block coordinate retains the exact landing position of older waypoints.
        return block == MathHelper.floor_double(original) ? original : block;
    }

    private static String teleport(EntityPlayerMP p, Node n) {
        if (p.ridingEntity != null || p.riddenByEntity != null || p.isPlayerSleeping()) return "mounted";
        if (!DimensionManager.isDimensionRegistered(n.dim)) return "dimension";
        WorldServer dest = MinecraftServer.getServer()
            .worldServerForDimension(n.dim);
        if (dest == null || !WaypointBook.validPosition(n.x, n.y, n.z)) return "dimension";
        int bx = MathHelper.floor_double(n.x), bz = MathHelper.floor_double(n.z);
        // Resolve nearby chunks before asking the collision system about the destination.
        for (int cx = (bx - 2) >> 4; cx <= (bx + 2) >> 4; cx++) {
            for (int cz = (bz - 2) >> 4; cz <= (bz + 2) >> 4; cz++) dest.getChunkFromChunkCoords(cx, cz);
        }
        double[] spot = null;
        for (int radius = 0; radius <= 2 && spot == null; radius++) {
            for (int dy : new int[] { 0, 1, -1, 2, -2 }) {
                for (int dx = -radius; dx <= radius && spot == null; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                        double x = n.x + dx, y = n.y + dy, z = n.z + dz;
                        if (safe(dest, p, x, y, z)) {
                            spot = new double[] { x, y, z };
                            break;
                        }
                    }
                }
                if (spot != null) break;
            }
        }
        if (spot == null) return "blocked";
        final double x = spot[0], y = spot[1], z = spot[2];
        if (p.dimension != n.dim) {
            boolean leavingEnd = p.dimension == 1;
            if (leavingEnd) p.setLocationAndAngles(x, y, z, n.yaw, n.pitch);
            MinecraftServer.getServer()
                .getConfigurationManager()
                .transferPlayerToDimension(p, n.dim, new Teleporter(dest) {

                    @Override
                    public void placeInPortal(Entity entity, double oldX, double oldY, double oldZ, float oldYaw) {
                        entity.setLocationAndAngles(x, y, z, n.yaw, n.pitch);
                    }
                });
            // Forge skips transferEntityToWorld's placement/spawn block when leaving dimension 1.
            if (leavingEnd && !dest.loadedEntityList.contains(p)) {
                p.setLocationAndAngles(x, y, z, n.yaw, n.pitch);
                dest.spawnEntityInWorld(p);
                dest.updateEntityWithOptionalForce(p, false);
            }
        }
        p.playerNetServerHandler.setPlayerLocation(x, y, z, n.yaw, n.pitch);
        p.motionX = p.motionY = p.motionZ = 0;
        p.fallDistance = 0;
        p.velocityChanged = true;
        return "arrived";
    }

    private static boolean safe(WorldServer w, EntityPlayerMP p, double x, double y, double z) {
        if (y < 0 || y + p.height > w.getHeight()) return false;
        double half = p.width / 2.0;
        AxisAlignedBB body = AxisAlignedBB.getBoundingBox(x - half, y, z - half, x + half, y + p.height, z + half);
        if (!w.getCollidingBoundingBoxes(p, body)
            .isEmpty() || w.isAnyLiquid(body) || w.func_147470_e(body)) return false;
        int bx = MathHelper.floor_double(x), by = MathHelper.floor_double(y - 0.01), bz = MathHelper.floor_double(z);
        if (w.getBlock(bx, by, bz) == Blocks.cactus || w.getBlock(bx, by, bz) == Blocks.fire) return false;
        return !w.getCollidingBoundingBoxes(p, body.getOffsetBoundingBox(0, -0.08, 0))
            .isEmpty();
    }
}
