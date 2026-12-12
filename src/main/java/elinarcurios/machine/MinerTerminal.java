package elinarcurios.machine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import com.cleanroommc.modularui.value.sync.SyncHandler;

import appeng.api.AEApi;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.util.GTUtility;

/** One catalog per open window. Stable server IDs survive reordering, scrolling and concurrent AE exports. */
public final class MinerTerminal extends SyncHandler<MinerTerminal> {

    public static final int ORES = 1, FLUIDS = 2, MODE = 3, POWER = 4, TAKE = 5;
    private static final int STATUS = 0, CATALOG = 1, COUNTS = 2;
    private final MTEComprehensiveMiningPlant plant;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Entry> changed = new ArrayList<>();
    private int session = ThreadLocalRandom.current()
        .nextInt();
    private boolean initialized;
    private long lastUpdate = -1;
    private boolean refresh = true;

    public int configuredOre, configuredFluid, activeOre, activeFluid, mode, seconds, remaining, dimension, revision;
    public long power, capacity, stored;
    public boolean enabled, connected, running;
    public String account = "", accountName = "", aeName = "", aeUuid = "";

    public static final class Entry {

        public final int id;
        public final ItemStack icon;
        public final Fluid fluid;
        private final GTUtility.ItemId key;
        // Per parallel, without rounding. Stock-only entries have no yield in this dimension.
        private final double yieldPerLane;
        public long amount;
        public double rate;

        private Entry(int id, GTUtility.ItemId key, ItemStack icon, Fluid fluid, double yieldPerLane) {
            this.id = id;
            this.key = key;
            this.icon = icon;
            this.fluid = fluid;
            this.yieldPerLane = yieldPerLane;
        }

        public boolean isFluid() {
            return fluid != null;
        }

        public boolean inPool() {
            return yieldPerLane > 0;
        }
    }

    public MinerTerminal(MTEComprehensiveMiningPlant plant) {
        this.plant = plant;
        allowC2S();
    }

    public List<Entry> entries() {
        return entries;
    }

    public boolean canUse(EntityPlayer player) {
        IGregTechTileEntity base = plant.getBaseMetaTileEntity();
        return base != null && player != null
            && player.isEntityAlive()
            && base.getWorld() == player.worldObj
            && player.getDistanceSq(base.getXCoord() + .5, base.getYCoord() + .5, base.getZCoord() + .5) <= 64
            && (player.worldObj.isRemote || (plant.isValid() && plant.canConfigure(player)
                && base.getWorld()
                    .getTileEntity(base.getXCoord(), base.getYCoord(), base.getZCoord()) == base));
    }

    private void populate() {
        MiningResources r = plant.profile();
        Set<GTUtility.ItemId> items = new HashSet<>();
        Set<Fluid> fluids = new HashSet<>();
        for (MiningResources.Ore ore : r.ores) {
            if (items.add(ore.id)) addOre(ore.id, ore.share * MTEComprehensiveMiningPlant.ORE_PER_SECOND_PER_PARALLEL);
        }
        for (MiningResources.Oil oil : r.oils) {
            if (fluids.add(oil.fluid)) addFluid(oil.fluid, oil.amount / 5000.0);
        }
        // A relocated controller may hold resources from a different dimension.
        for (GTUtility.ItemId key : plant.stock().items.stock.keySet()) if (items.add(key)) addOre(key, 0);
        for (Fluid f : plant.stock().fluids.stock.keySet()) if (fluids.add(f)) addFluid(f, 0);
    }

    private void addOre(GTUtility.ItemId key, double yield) {
        entries.add(new Entry(entries.size(), key, key.getItemStack(1), null, yield));
    }

    private void addFluid(Fluid fluid, double yield) {
        entries.add(new Entry(entries.size(), null, null, fluid, yield));
    }

    private void sendCatalog() {
        int from = 0;
        while (from < entries.size()) {
            final int start = from;
            // Do not place the full drop table or large item tags in a single packet.
            int limit = Math.min(entries.size(), start + 48);
            for (int i = start; i < limit; i++) {
                ItemStack icon = entries.get(i).icon;
                if (icon != null && icon.hasTagCompound()) {
                    limit = i == start ? start + 1 : i;
                    break;
                }
            }
            final int end = limit;
            syncToClient(CATALOG, buf -> {
                buf.writeInt(start);
                buf.writeInt(end - start);
                for (int i = start; i < end; i++) {
                    Entry e = entries.get(i);
                    buf.writeDouble(e.yieldPerLane);
                    buf.writeBoolean(e.isFluid());
                    if (e.isFluid()) buf.writeStringToBuffer(e.fluid.getName());
                    else buf.writeItemStackToBuffer(e.icon);
                }
            });
            from = end;
        }
    }

    @Override
    public void detectAndSendChanges(boolean init) {
        if (plant.profile() == null) return;
        long now = plant.getBaseMetaTileEntity()
            .getWorld()
            .getTotalWorldTime();
        if (!init && !refresh && now - lastUpdate < 5) return;
        if (!canUse(getSyncManager().getPlayer())) return;
        lastUpdate = now;
        refresh = false;
        if (!initialized) {
            populate();
            sendCatalog();
            initialized = true;
        }
        syncToClient(STATUS, this::writeStatus);
        changed.clear();
        for (Entry e : entries) {
            long n = e.isFluid() ? plant.stock().fluids.stock.getOrDefault(e.fluid, 0L)
                : plant.stock().items.stock.getOrDefault(e.key, 0L);
            if (e.amount == n) continue;
            e.amount = n;
            changed.add(e);
        }
        for (int i = 0; i < changed.size(); i += 512) {
            final int start = i;
            final int end = Math.min(i + 512, changed.size());
            syncToClient(COUNTS, buf -> {
                for (int j = start; j < end; j++) {
                    Entry e = changed.get(j);
                    buf.writeInt(e.id);
                    buf.writeLong(e.amount);
                }
            });
        }
    }

    private void writeStatus(PacketBuffer buf) throws IOException {
        IGregTechTileEntity base = plant.getBaseMetaTileEntity();
        buf.writeInt(session);
        buf.writeInt(plant.getConfiguredOre());
        buf.writeInt(plant.getConfiguredFluid());
        buf.writeInt(plant.workingOres());
        buf.writeInt(plant.workingFluids());
        buf.writeInt(plant.getMode());
        buf.writeInt(plant.getIntervalSeconds());
        buf.writeInt(plant.secondsToExport());
        buf.writeInt(base.getWorld().provider.dimensionId);
        buf.writeLong(plant.getPerTickEUt());
        buf.writeLong(plant.bufferCapacity());
        buf.writeLong(plant.storedEnergy());
        buf.writeBoolean(plant.isWorkEnabled());
        buf.writeBoolean(plant.gridOnline());
        buf.writeBoolean(plant.operating());
        UUID leader = plant.wirelessAccount();
        String name = leader != null && leader.equals(base.getOwnerUuid()) ? base.getOwnerName() : "";
        if (leader != null && leader.equals(
            getSyncManager().getPlayer()
                .getUniqueID()))
            name = getSyncManager().getPlayer()
                .getCommandSenderName();
        buf.writeStringToBuffer(leader == null ? "" : leader.toString());
        buf.writeStringToBuffer(name == null ? "" : name);
        int ae = plant.gridOwner();
        EntityPlayer admin = ae < 0 ? null
            : AEApi.instance()
                .registries()
                .players()
                .findPlayer(ae);
        buf.writeStringToBuffer(admin != null ? admin.getCommandSenderName() : ae < 0 ? "" : "#" + ae);
        buf.writeStringToBuffer(
            admin == null ? ""
                : admin.getUniqueID()
                    .toString());
    }

    @Override
    public void readOnClient(int id, PacketBuffer buf) throws IOException {
        if (id == CATALOG) {
            int start = buf.readInt();
            int size = buf.readInt();
            if (start == 0) entries.clear();
            if (start != entries.size()) throw new IOException("Mining catalog out of sequence");
            for (int i = 0; i < size; i++) {
                double yield = buf.readDouble();
                boolean fluid = buf.readBoolean();
                if (fluid) addFluid(FluidRegistry.getFluid(buf.readStringFromBuffer(1024)), yield);
                else entries.add(new Entry(entries.size(), null, buf.readItemStackFromBuffer(), null, yield));
            }
        } else if (id == COUNTS) {
            while (buf.isReadable()) entries.get(buf.readInt()).amount = buf.readLong();
        } else if (id == STATUS) {
            int lastOre = activeOre, lastFluid = activeFluid;
            session = buf.readInt();
            configuredOre = buf.readInt();
            configuredFluid = buf.readInt();
            activeOre = buf.readInt();
            activeFluid = buf.readInt();
            mode = buf.readInt();
            seconds = buf.readInt();
            remaining = buf.readInt();
            dimension = buf.readInt();
            power = buf.readLong();
            capacity = buf.readLong();
            stored = buf.readLong();
            enabled = buf.readBoolean();
            connected = buf.readBoolean();
            running = buf.readBoolean();
            account = buf.readStringFromBuffer(64);
            accountName = buf.readStringFromBuffer(128);
            aeName = buf.readStringFromBuffer(128);
            aeUuid = buf.readStringFromBuffer(64);
            if (lastOre == activeOre && lastFluid == activeFluid) return;
            for (Entry e : entries) e.rate = e.yieldPerLane * (e.isFluid() ? activeFluid : activeOre);
        }
        revision++;
    }

    public void request(int action, int value, int flags) {
        syncToServer(action, buf -> {
            buf.writeInt(session);
            buf.writeInt(value);
            buf.writeByte(flags);
        });
    }

    @Override
    public void readOnServer(int id, PacketBuffer buf) {
        EntityPlayer player = getSyncManager().getPlayer();
        if (!initialized || buf.readableBytes() != 9
            || session != buf.readInt()
            || player.openContainer != getSyncManager().getContainer()
            || !canUse(player)) return;
        int value = buf.readInt();
        int flags = buf.readUnsignedByte();
        // Apply relative steps on the server so quick clicks do not overwrite one another in flight.
        if ((id == ORES || id == FLUIDS) && flags == 1) {
            if (value != -10 && value != -1 && value != 1 && value != 10) return;
            value += id == ORES ? plant.getConfiguredOre() : plant.getConfiguredFluid();
        }
        switch (id) {
            case ORES:
                plant.setConfiguredOre(value);
                break;
            case FLUIDS:
                plant.setConfiguredFluid(value);
                break;
            case MODE:
                plant.setMode(value);
                break;
            case POWER: {
                if (value == 1) plant.getBaseMetaTileEntity()
                    .enableWorking();
                else if (value == 0) plant.getBaseMetaTileEntity()
                    .disableWorking();
                break;
            }
            case TAKE: {
                if (value < 0 || value >= entries.size() || flags > 3) return;
                Entry e = entries.get(value);
                MinerWithdrawal.take(plant, getSyncManager(), e.key, e.fluid, (flags & 1) != 0, (flags & 2) != 0);
                break;
            }
            default:
                return;
        }
        refresh = true;
    }
}
