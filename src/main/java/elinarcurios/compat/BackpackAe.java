package elinarcurios.compat;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import appeng.api.AEApi;
import appeng.api.config.SecurityPermissions;
import appeng.api.features.ILocatable;
import appeng.api.implementations.parts.IPartCable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.pathing.IPathingGrid;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.storage.data.IAEItemStack;
import appeng.tile.misc.TileSecurity;
import elinarcurios.util.BagSettings;

/** Server-only AE2 integration. Retain only the station's serial, never a grid or an unloaded tile. */
public final class BackpackAe {

    private BackpackAe() {}

    private static IGridNode selectedNode(TileEntity tile) {
        if (tile instanceof TileSecurity) return ((TileSecurity) tile).getActionableNode();
        if (tile instanceof IGridHost && AEApi.instance()
            .definitions()
            .blocks()
            .controller()
            .isSameAs(tile.getWorldObj(), tile.xCoord, tile.yCoord, tile.zCoord)) {
            return ((IGridHost) tile).getGridNode(ForgeDirection.UNKNOWN);
        }
        if (tile instanceof IPartHost) {
            // A P2P face on the same block can point at an entirely different network.
            IPart center = ((IPartHost) tile).getPart(ForgeDirection.UNKNOWN);
            if (center instanceof IPartCable) return center.getGridNode();
        }
        return null;
    }

    public static String bind(EntityPlayer player, ItemStack bag, TileEntity tile) {
        IGridNode selected = selectedNode(tile);
        if (selected == null) return "unknown";
        IGrid grid = selected.getGrid();
        if (grid == null) return "offline";
        TileSecurity station = null;
        for (IGridNode node : grid.getMachines(TileSecurity.class)) {
            if (station != null) return "offline";
            station = (TileSecurity) node.getMachine();
        }
        if (station == null) return "missing";
        long serial = station.getSecurityKey();
        if (!online(grid) || !station.isSecurityEnabled() || locate(serial) != station) return "offline";
        // Same permission as opening AE2's security terminal to encode a wireless device.
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        if (!security.hasPermission(player, SecurityPermissions.SECURITY)
            || !security.hasPermission(player, SecurityPermissions.INJECT)) return "denied";
        BagSettings.setAeKey(bag, serial);
        return "bound";
    }

    private static TileSecurity locate(long serial) {
        ILocatable target = AEApi.instance()
            .registries()
            .locatable()
            .getLocatableBy(serial);
        if (!(target instanceof TileSecurity)) return null;
        TileSecurity station = (TileSecurity) target;
        return !station.isInvalid() && station.getSecurityKey() == serial ? station : null;
    }

    private static boolean online(IGrid grid) {
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        IEnergyGrid energy = grid.getCache(IEnergyGrid.class);
        IPathingGrid pathing = grid.getCache(IPathingGrid.class);
        // hasPermission alone can allow access while the security provider is still booting.
        return security != null && security.isAvailable()
            && energy != null
            && energy.isNetworkPowered()
            && pathing != null
            && !pathing.isNetworkBooting();
    }

    /** Return how many items remain for the regular pickup. AE only sees a copy of the stack. */
    public static int insert(EntityPlayer player, long serial, ItemStack stack) {
        TileSecurity station = locate(serial);
        if (station == null || !station.isSecurityEnabled()) return stack.stackSize;
        IGridNode node = station.getActionableNode();
        IGrid grid = node == null ? null : node.getGrid();
        if (grid == null || !online(grid)) return stack.stackSize;
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        if (!security.hasPermission(player, SecurityPermissions.INJECT)) return stack.stackSize;

        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        IEnergyGrid energy = grid.getCache(IEnergyGrid.class);
        if (storage == null || storage.getItemInventory() == null) return stack.stackSize;
        IAEItemStack input = AEApi.instance()
            .storage()
            .createItemStack(stack.copy());
        if (input == null) return stack.stackSize;
        IAEItemStack rest = AEApi.instance()
            .storage()
            .poweredInsert(energy, storage.getItemInventory(), input, new PlayerSource(player, station));
        return rest == null ? 0 : (int) Math.max(0L, Math.min(stack.stackSize, rest.getStackSize()));
    }
}
