package elinarcurios.machine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;
import com.gtnewhorizon.structurelib.structure.StructureUtility;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.MachineSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.util.AECableType;
import appeng.api.util.DimensionalCoord;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;
import appeng.util.Platform;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;
import elinarcurios.Config;
import gregtech.api.enums.Textures;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEEnhancedMultiBlockBase;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.render.TextureFactory;
import gregtech.api.structure.error.StructureError;
import gregtech.api.util.GTUtility;
import gregtech.api.util.MultiblockTooltipBuilder;
import gregtech.common.misc.WirelessNetworkManager;
import gregtech.common.misc.spaceprojects.SpaceProjectManager;
import mcp.mobius.waila.api.IWailaConfigHandler;
import mcp.mobius.waila.api.IWailaDataAccessor;

/**
 * 综合采掘工厂（1×1×1 多方块，0.2.0-alpha）。
 *
 * <p>
 * 控制器单方块即可成型，使用采掘终端。
 */
@IMetaTileEntity.SkipGenerateDescription
public class MTEComprehensiveMiningPlant extends MTEEnhancedMultiBlockBase<MTEComprehensiveMiningPlant>
    implements IGridProxyable, IActionHost, ISurvivalConstructable {

    public static final int EU_PER_PARALLEL = MinerMath.EU_PER_LANE;
    public static final int ORE_PER_SECOND_PER_PARALLEL = 64;
    public static final int MAX_ORE_PARALLEL = 1_024_000;
    public static final int MAX_FLUID_PARALLEL = 64_000;

    /** 产出模式 mod1：每秒产一次、每秒直接倾倒进 AE（前期）。 */
    public static final int MODE_REALTIME = 1;
    /** 产出模式 mod2：每秒产进内部缓存，每 N 秒批量倾倒进 AE（中期，默认）。 */
    public static final int MODE_ACCUMULATE = 2;
    /** 产出模式 mod3：每 N 秒才结算一次产出并倾倒进 AE（后期）。 */
    public static final int MODE_SETTLE = 3;

    private static final int TICKS_PER_SECOND = MinerProgress.SECOND;
    private static final int REFILL_INTERVAL = 1200;
    private static final int PREVIEW_LIMIT = 12;
    private static final String STRUCTURE_PIECE_MAIN = "main";

    private static IStructureDefinition<MTEComprehensiveMiningPlant> STRUCTURE_DEFINITION = null;

    private int oreParallel = 1;
    private int fluidParallel = 1;
    private int configuredOre = 1;
    private int configuredFluid = 1;
    /** 产出模式：{@link #MODE_REALTIME} / {@link #MODE_ACCUMULATE} / {@link #MODE_SETTLE}。 */
    private int mode = clampMode(Config.infMinerMode);
    private final MinerProgress progress = new MinerProgress();
    private final MiningInventory inventory = new MiningInventory();
    private MiningResources resources;
    private boolean nextFluid;
    private boolean waitingForGrid;
    private List<String> fluidLines = Collections.emptyList();
    private String fluidNames = "";
    private long energyBuffer;
    private long workTicks;
    private UUID owner;
    private transient boolean wasWorking;

    private transient AENetworkProxy proxy;
    private transient BaseActionSource actionSource;
    private boolean chunkLoaded;

    public MTEComprehensiveMiningPlant(int aID, String aName, String aNameRegional) {
        super(aID, aName, aNameRegional);
        hasMaintenanceChecks = false;
    }

    public MTEComprehensiveMiningPlant(String aName) {
        super(aName);
        hasMaintenanceChecks = false;
    }

    @Override
    public boolean getDefaultHasMaintenanceChecks() {
        return false;
    }

    @Override
    public void checkMaintenance() {}

    @Override
    public boolean doRandomMaintenanceDamage() {
        return false;
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity aTileEntity) {
        return new MTEComprehensiveMiningPlant(mName);
    }

    @Override
    protected gregtech.common.gui.modularui.multiblock.base.MTEMultiBlockBaseGui<?> getGui() {
        return new elinarcurios.gui.InfMinerGui(this);
    }

    public boolean ownsPowerNetwork(EntityPlayer player) {
        return owner != null && player.getUniqueID()
            .equals(SpaceProjectManager.getLeader(owner));
    }

    public boolean canConfigure(EntityPlayer player) {
        return player != null && (player.canCommandSenderUseCommand(2, "Elinar") || ownsPowerNetwork(player));
    }

    @Override
    public boolean onRightclick(IGregTechTileEntity base, EntityPlayer player) {
        if (base.isServerSide() && !canConfigure(player)) return false;
        return super.onRightclick(base, player);
    }

    public int getConfiguredOre() {
        return configuredOre;
    }

    public void setConfiguredOre(int value) {
        configuredOre = Math.max(1, Math.min(MAX_ORE_PARALLEL, value));
        markMachineDirty();
    }

    public int getConfiguredFluid() {
        return configuredFluid;
    }

    public boolean isWorkEnabled() {
        return getBaseMetaTileEntity() != null && getBaseMetaTileEntity().isAllowedToWork();
    }

    int workingOres() {
        return MinerMath.active(oreParallel, resources != null && resources.ores.length > 0);
    }

    int workingFluids() {
        return MinerMath.active(fluidParallel, resources != null && resources.oils.length > 0);
    }

    public long getPerTickEUt() {
        return MinerMath.power(workingOres(), workingFluids());
    }

    public long getPerSecondEUt() {
        return getPerTickEUt() * TICKS_PER_SECOND;
    }

    public long getEnergyPercent() {
        long cap = bufferCapacity();
        if (cap <= 0L) return 0L;
        return Math.max(0L, Math.min(100L, Math.min(cap, energyBuffer) * 100L / cap));
    }

    public long getOrePerSecond() {
        return (long) ORE_PER_SECOND_PER_PARALLEL * workingOres();
    }

    public String getDimensionHint() {
        return resources != null && resources.ores.length == 0 && resources.oils.length == 0 ? "该维度没有虚空矿脉/流体" : "";
    }

    public int getFluidTypeCount() {
        return resources == null || fluidParallel == 0 ? 0 : resources.oils.length;
    }

    public List<String> getFluidRateLines() {
        return fluidLines;
    }

    private double fluidRate(MiningResources.Oil oil) {
        return (double) oil.amount * fluidParallel * TICKS_PER_SECOND / MinerProgress.FLUID_DIVISOR;
    }

    private void updateFluidLines() {
        List<String> lines = new ArrayList<>();
        List<String> names = new ArrayList<>();
        int count = getFluidTypeCount();
        for (int i = 0; i < Math.min(10, count); i++) {
            MiningResources.Oil oil = resources.oils[i];
            String name = new FluidStack(oil.fluid, 1).getLocalizedName();
            if (i < 3) names.add(name);
            double rate = fluidRate(oil);
            String rateText = rate >= 1000.0 ? ((long) rate) + "mB/秒" : String.format(Locale.ROOT, "%.1fmB/秒", rate);
            String suffix = i == 9 && count > 10 ? " (+" + (count - 10) + ")" : "";
            lines.add(name + " " + rateText + suffix);
        }
        fluidLines = Collections.unmodifiableList(lines);
        fluidNames = String.join(", ", names);
    }

    public void setConfiguredFluid(int value) {
        configuredFluid = Math.max(0, Math.min(MAX_FLUID_PARALLEL, value));
        markMachineDirty();
    }

    // ------------------------------------------------------------------
    // 产出模式（mod1 实时 / mod2 汇集 / mod3 结算）
    // ------------------------------------------------------------------

    public int getMode() {
        return mode;
    }

    /**
     * 切换产出模式。立即生效（不用开关机）：离开结算档时先把"已经跑了、还没结算"的秒数补算进缓存，
     * 免得切档把这段产出吞掉。
     */
    public void setMode(int value) {
        int next = clampMode(value);
        if (next == mode) return;
        settlePending();
        mode = next;
        progress.flushTicks = 0;
        markMachineDirty();
    }

    public static int clampMode(int value) {
        return Math.max(MODE_REALTIME, Math.min(MODE_SETTLE, value));
    }

    /** 当前档位的一批间隔（秒）：实时档恒 1，其余取 {@code infMinerFlushSeconds}（0 按 1 秒处理）。 */
    public int getIntervalSeconds() {
        return intervalSecondsFor(mode);
    }

    public static int intervalSecondsFor(int mode) {
        if (mode == MODE_REALTIME) return 1;
        return Math.max(1, flushIntervalSeconds());
    }

    /** 一句话模式说明（GUI 副面板 / WAILA 用）。 */
    public String getModeSummary() {
        int seconds = getIntervalSeconds();
        switch (mode) {
            case MODE_REALTIME:
                return "实时：每秒排队送入 AE";
            case MODE_SETTLE:
                return "结算：每 " + seconds + " 秒结算一次";
            default:
                return "汇集：每 " + seconds + " 秒排队送入 AE";
        }
    }

    /**
     * 把 {@code configuredOre/configuredFluid} 立即应用到运行参数（{@code /Elinar setore} 用）。
     *
     * <p>
     * GUI 改完并行需要软锤关机再开机才生效；命令直接换掉
     * 并行、刷新显示，不用开关机。停机中的机器不补电（补了也用不上、还会白扣电网）。
     *
     * @return 机器正在运行时无线电网是否够付新容量的缓冲（false = 只按现有缓冲继续跑）
     */
    public boolean applyConfiguredParallel() {
        applyProductionSettings();
        boolean energyOk = !mMachine || !isWorkEnabled() || refillEnergy(bufferCapacity());
        markMachineDirty();
        return energyOk;
    }

    private void applyProductionSettings() {
        int nextOre = Math.max(1, Math.min(MAX_ORE_PARALLEL, configuredOre));
        int nextFluid = Math.max(0, Math.min(MAX_FLUID_PARALLEL, configuredFluid));
        boolean changed = nextOre != oreParallel || nextFluid != fluidParallel;
        oreParallel = nextOre;
        fluidParallel = nextFluid;
        long cap = bufferCapacity();
        if (energyBuffer > cap && owner != null
            && WirelessNetworkManager.addEUToGlobalEnergyMap(owner, energyBuffer - cap)) energyBuffer = cap;
        // Parallel-ticks already include the old settings. No table lookup or early settlement on a change.
        if (changed && resources != null) {
            updateFluidLines();
            updateDisplayOutputs();
        }
    }

    @Override
    public IStructureDefinition<MTEComprehensiveMiningPlant> getStructureDefinition() {
        if (STRUCTURE_DEFINITION == null) {
            STRUCTURE_DEFINITION = StructureDefinition.<MTEComprehensiveMiningPlant>builder()
                .addShape(STRUCTURE_PIECE_MAIN, StructureUtility.transpose(new String[][] { { "~" } }))
                .build();
        }
        return STRUCTURE_DEFINITION;
    }

    @Override
    public String[] getStructureDescription(ItemStack stackSize) {
        // 结构预览（blockrenderer6343）会对返回值取 length；1×1×1 没有可提示的方块
        return new String[0];
    }

    @Override
    public void construct(ItemStack stackSize, boolean hintsOnly) {
        // 1×1×1 只有控制器，结构预览没有可摆的方块；留空避免 StructureLib 崩溃
    }

    @Override
    public int survivalConstruct(ItemStack stackSize, int elementBudget, ISurvivalBuildEnvironment env) {
        return -1;
    }

    @Override
    public void checkMachine(IGregTechTileEntity aBaseMetaTileEntity, ItemStack aStack, List<StructureError> errors) {
        checkPiece(STRUCTURE_PIECE_MAIN, 0, 0, 0, errors);
    }

    @Override
    public int getMaxEfficiency(ItemStack aStack) {
        return 10000;
    }

    @Override
    public int getDamageToComponent(ItemStack aStack) {
        return 0;
    }

    @Override
    public boolean explodesOnComponentBreak(ItemStack aStack) {
        return false;
    }

    @Override
    protected MultiblockTooltipBuilder createTooltip() {
        int flush = Math.max(1, flushIntervalSeconds());
        return new MultiblockTooltipBuilder()
            .addMachineType(StatCollector.translateToLocal("elinarcurios.miner.desc.type"))
            .addInfo(StatCollector.translateToLocal("elinarcurios.miner.desc.summary"))
            .addInfo(StatCollector.translateToLocal("elinarcurios.miner.desc.power"))
            .addInfo(StatCollector.translateToLocal("elinarcurios.miner.desc.ore"))
            .addInfo(StatCollector.translateToLocal("elinarcurios.miner.desc.fluid"))
            .addInfo(StatCollector.translateToLocal("elinarcurios.miner.desc.modes"))
            .addInfo(StatCollector.translateToLocal("elinarcurios.miner.desc.realtime"))
            .addInfo(StatCollector.translateToLocalFormatted("elinarcurios.miner.desc.gather", flush))
            .addInfo(StatCollector.translateToLocalFormatted("elinarcurios.miner.desc.settle", flush))
            .addInfo(StatCollector.translateToLocal("elinarcurios.miner.desc.interval"))
            .addInfo(StatCollector.translateToLocal("elinarcurios.miner.desc.network"))
            .addInfo(StatCollector.translateToLocal("elinarcurios.miner.desc.chunk"))
            .toolTipFinisher("Elinar");
    }

    @Override
    public CheckRecipeResult checkProcessing() {
        mEUt = 0;
        mMaxProgresstime = TICKS_PER_SECOND;
        // The preview is a rate snapshot, independent of GT's dummy recipe cycle.
        return CheckRecipeResultRegistry.SUCCESSFUL;
    }

    @Override
    public ITexture[] getTexture(IGregTechTileEntity aBaseMetaTileEntity, ForgeDirection side, ForgeDirection aFacing,
        int colorIndex, boolean aActive, boolean redstoneLevel) {
        ITexture casing = Textures.BlockIcons.MACHINE_CASINGS[9][Math.min(colorIndex + 1, 16)];
        boolean working = aActive && getBaseMetaTileEntity() != null && getBaseMetaTileEntity().isAllowedToWork();
        if (side == aFacing) {
            return working
                ? new ITexture[] { casing, TextureFactory.of(Textures.BlockIcons.OVERLAY_FRONT_ORE_DRILL_ACTIVE) }
                : new ITexture[] { casing, TextureFactory.of(Textures.BlockIcons.OVERLAY_FRONT_ORE_DRILL) };
        }
        return new ITexture[] { casing, TextureFactory.of(Textures.BlockIcons.OVERLAY_ME_HATCH) };
    }

    @Override
    public AENetworkProxy getProxy() {
        if (proxy == null) {
            proxy = new AENetworkProxy(this, "aeProxy", getStackForm(1), true);
            proxy.setFlags(GridFlags.REQUIRE_CHANNEL);
            proxy.setValidSides(connectableSides());
        }
        return proxy;
    }

    private EnumSet<ForgeDirection> connectableSides() {
        EnumSet<ForgeDirection> sides = EnumSet.allOf(ForgeDirection.class);
        sides.remove(getBaseMetaTileEntity().getFrontFacing());
        return sides;
    }

    private void refreshProxySides() {
        if (proxy != null) {
            proxy.setValidSides(connectableSides());
            IGridNode node = proxy.getNode();
            if (node != null) node.updateState();
        }
    }

    @Override
    public DimensionalCoord getLocation() {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        return new DimensionalCoord(base.getWorld(), base.getXCoord(), base.getYCoord(), base.getZCoord());
    }

    @Override
    public void gridChanged() {}

    @Override
    public IGridNode getGridNode(ForgeDirection side) {
        return getProxy().getNode();
    }

    @Override
    public IGridNode getActionableNode() {
        return getProxy().getNode();
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection side) {
        return side == getBaseMetaTileEntity().getFrontFacing() ? AECableType.NONE : AECableType.SMART;
    }

    @Override
    public void onFacingChange() {
        refreshProxySides();
    }

    @Override
    public void securityBreak() {}

    @Override
    public void onFirstTick(IGregTechTileEntity aBaseMetaTileEntity) {
        super.onFirstTick(aBaseMetaTileEntity);
        if (!aBaseMetaTileEntity.isServerSide()) return;
        owner = aBaseMetaTileEntity.getOwnerUuid();
        if (owner == null) owner = WirelessNetworkManager.processInitialSettings(aBaseMetaTileEntity);
        if (owner != null) WirelessNetworkManager.strongCheckOrAddUser(owner);
        resources = MiningResources.forWorld(aBaseMetaTileEntity.getWorld());
        updateFluidLines();
        updateDisplayOutputs();
        getProxy().onReady();
        waitingForGrid = inventory.hasRequests();
        MinerRegistry.register(this);
        chunkLoaded = ElinarChunkManager.requestChunk((TileEntity) aBaseMetaTileEntity);
    }

    @Override
    public void onPostTick(IGregTechTileEntity aBaseMetaTileEntity, long aTick) {
        super.onPostTick(aBaseMetaTileEntity, aTick);
        if (!aBaseMetaTileEntity.isServerSide()) return;

        // 世界锚票据在 onFirstTick 申请；配额满等极端情况下每 5 秒重试一次。
        if (!chunkLoaded && aTick % 100L == 0L) {
            chunkLoaded = ElinarChunkManager.requestChunk((TileEntity) aBaseMetaTileEntity);
        }

        BaseMetaTileEntity base = (BaseMetaTileEntity) aBaseMetaTileEntity;
        // A reloaded AE network often needs several ticks before it has channels again.
        if (waitingForGrid && aTick % TICKS_PER_SECOND == 0 && proxy != null && proxy.isActive()) {
            MinerScheduler.INSTANCE.enqueue(this);
            waitingForGrid = false;
        }
        boolean allowed = base.isAllowedToWork() && mMachine;
        if (allowed && !wasWorking) {
            workTicks = 0L;
            applyProductionSettings();
            refillEnergy(bufferCapacity());
            loadChunk();
        }

        boolean working = false;
        if (allowed && !inventory.hasRoom(resources, progress, workingOres(), workingFluids())) {
            // Preserve paid work; even a full local stock can still be emptied manually or through AE.
            if (!inventory.hasRequests()) scheduleExport();
            base.disableWorking();
            allowed = false;
        }
        if (allowed) {
            long cost = getPerTickEUt();
            if (energyBuffer >= cost || refillEnergy(getPerSecondEUt())) {
                energyBuffer -= cost;
                workTicks++;
                if (cost > 0) progress.paidTick(workingOres(), workingFluids());
                working = true;
                if (aTick % REFILL_INTERVAL == 0) refillEnergy(bufferCapacity());
            } else {
                base.disableWorking();
            }
        }
        int interval = getIntervalSeconds() * TICKS_PER_SECOND;
        boolean settleMode = mode == MODE_SETTLE;
        boolean produced = progress.ticks >= (settleMode ? interval : TICKS_PER_SECOND);
        if (produced) settlePending();
        boolean producing = working && getPerTickEUt() > 0;
        boolean timerActive = producing || produced || inventory.hasStock();
        if (timerActive && progress.flushDue(interval, settleMode, produced, producing)) scheduleExport();
        if (working != wasWorking || (working && !produced && workTicks % TICKS_PER_SECOND == 0)) markMachineDirty();
        wasWorking = working;
    }

    private void settlePending() {
        if (progress.ticks == 0) return;
        if (resources == null) resources = MiningResources.forWorld(getBaseMetaTileEntity().getWorld());
        inventory.produce(resources, progress);
        progress.settled();
        markMachineDirty();
    }

    /** A bounded per-second preview for GT and WAILA. It never participates in AE accounting. */
    private void updateDisplayOutputs() {
        int ores = Math.min(PREVIEW_LIMIT, resources.ores.length);
        mOutputItems = ores == 0 ? null : new ItemStack[ores];
        for (int i = 0; i < ores; i++) {
            MiningResources.Ore ore = resources.ores[i];
            mOutputItems[i] = ore.id.getItemStack((int) Math.max(1L, Math.round(ore.share * getOrePerSecond())));
        }
        int fluids = Math.min(PREVIEW_LIMIT, getFluidTypeCount());
        mOutputFluids = fluids == 0 ? null : new FluidStack[fluids];
        for (int i = 0; i < fluids; i++) {
            MiningResources.Oil oil = resources.oils[i];
            mOutputFluids[i] = new FluidStack(
                oil.fluid,
                (int) Math.min(Integer.MAX_VALUE, Math.max(1L, Math.round(fluidRate(oil)))));
        }
    }

    private void scheduleExport() {
        if (!inventory.hasStock()) return;
        inventory.items.schedule();
        inventory.fluids.schedule();
        MinerScheduler.INSTANCE.enqueue(this);
        markMachineDirty();
    }

    /** One turn, one synchronous AE call. Never hold an iterator over a tick or an AE callback. */
    MinerFlushQueue.Result flushOne() {
        if (!isValid() || !inventory.hasRequests()) return MinerFlushQueue.Result.DONE;
        waitingForGrid = proxy == null || !proxy.isActive();
        if (waitingForGrid) {
            return MinerFlushQueue.Result.DONE;
        }
        try {
            IStorageGrid storage = proxy.getStorage();
            MinerStock<GTUtility.ItemId> items = inventory.items;
            MinerStock<Fluid> fluids = inventory.fluids;
            MinerFlushQueue.Result result;
            if (items.requests.isEmpty() || (nextFluid && !fluids.requests.isEmpty())) {
                Fluid fluid = fluids.first();
                int batch = fluids.batch(fluid);
                IAEFluidStack rest = Platform.poweredInsert(
                    proxy.getEnergy(),
                    storage.getFluidInventory(),
                    AEFluidStack.create(new FluidStack(fluid, batch)),
                    getActionSource());
                result = fluids.commit(fluid, batch, rest == null ? 0L : rest.getStackSize());
                nextFluid = false;
            } else {
                GTUtility.ItemId id = items.first();
                int batch = items.batch(id);
                IAEItemStack rest = Platform.poweredInsert(
                    proxy.getEnergy(),
                    storage.getItemInventory(),
                    AEItemStack.create(id.getItemStack(batch)),
                    getActionSource());
                result = items.commit(id, batch, rest == null ? 0L : rest.getStackSize());
                nextFluid = true;
            }
            markMachineDirty();
            if (!inventory.hasRequests() || !isValid()) return MinerFlushQueue.Result.DONE;
            return result == MinerFlushQueue.Result.NEXT_TICK ? result : MinerFlushQueue.Result.MORE;
        } catch (GridAccessException unavailable) {
            waitingForGrid = true;
            return MinerFlushQueue.Result.DONE;
        }
    }

    /** 配置里的 AE 批量倾倒间隔（秒）；0 = 实时（每秒倒一次，旧行为）。 */
    private static int flushIntervalSeconds() {
        return Math.max(0, Math.min(86400, Config.infMinerFlushSeconds));
    }

    private BaseActionSource getActionSource() {
        if (actionSource == null) actionSource = new MachineSource(this);
        return actionSource;
    }

    long bufferCapacity() {
        return MinerMath.capacity(oreParallel, fluidParallel);
    }

    MiningResources profile() {
        return resources;
    }

    MiningInventory stock() {
        return inventory;
    }

    long storedEnergy() {
        return energyBuffer;
    }

    int secondsToExport() {
        int ticks = mode == MODE_SETTLE ? progress.ticks : progress.flushTicks;
        return Math.max(0, getIntervalSeconds() - ticks / TICKS_PER_SECOND);
    }

    UUID wirelessAccount() {
        return owner == null ? null : SpaceProjectManager.getLeader(owner);
    }

    boolean operating() {
        return wasWorking && getPerTickEUt() > 0;
    }

    boolean gridOnline() {
        return proxy != null && proxy.isActive();
    }

    int gridOwner() {
        if (gridOnline()) {
            try {
                return proxy.getSecurity()
                    .getOwner();
            } catch (GridAccessException ignored) {
                // A grid rebuild may briefly invalidate the cache.
            }
        }
        return -1;
    }

    private boolean refillEnergy(long target) {
        long need = target - energyBuffer;
        if (need <= 0L) return true;
        boolean ok = owner != null && WirelessNetworkManager.addEUToGlobalEnergyMap(owner, -need);
        if (ok) energyBuffer += need;
        return ok;
    }

    private void markMachineDirty() {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base != null) base.markDirty();
    }

    /** 区块票据当前是否已经建立（WAILA/信息面板用）。 */
    public boolean isChunkLoaded() {
        return chunkLoaded;
    }

    private void loadChunk() {
        if (chunkLoaded) return;
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base == null) return;
        chunkLoaded = ElinarChunkManager.requestChunk((TileEntity) base);
    }

    private void releaseChunk() {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base == null) return;
        ElinarChunkManager.releaseChunk((TileEntity) base);
        chunkLoaded = false;
    }

    @Override
    public void setItemNBT(NBTTagCompound tag) {
        super.setItemNBT(tag);
        // Stored EU belongs to the original wireless account, never to the portable controller.
        tag.removeTag("energyBuffer");
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base == null || !base.isServerSide() || base.getWorld() == null) return;
        // GT normally asks for the drop BEFORE onBlockDestroyed. Settle a copy in the source dimension.
        MiningResources profile = resources == null ? MiningResources.forWorld(base.getWorld()) : resources;
        MiningInventory drop = inventory.forDrop(profile, progress);
        if (!drop.hasContents()) return;
        drop.items.schedule();
        drop.fluids.schedule();
        NBTTagCompound contents = new NBTTagCompound();
        drop.write(contents);
        tag.setTag("minerContents", contents);
    }

    @Override
    public void onBlockDestroyed() {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base != null && base.isServerSide()) {
            // The portable stock is already in the drop. Exporting here would duplicate it.
            MinerScheduler.INSTANCE.cancel(this);
            UUID account = owner != null ? owner : base.getOwnerUuid();
            if (account != null) {
                energyBuffer = MinerMath
                    .refund(energyBuffer, amount -> WirelessNetworkManager.addEUToGlobalEnergyMap(account, amount));
            }
            releaseChunk();
        }
        super.onBlockDestroyed();
    }

    @Override
    public void onUnload() {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base != null && base.isServerSide()) {
            MinerScheduler.INSTANCE.cancel(this);
            MinerRegistry.unregister(this);
        }
        super.onUnload();
    }

    @Override
    public void onRemoval() {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base != null && base.isServerSide()) MinerScheduler.INSTANCE.cancel(this);
        MinerRegistry.unregister(this);
        if (proxy != null) proxy.invalidate();
        super.onRemoval();
    }

    @Override
    public void saveNBTData(NBTTagCompound aNBT) {
        super.saveNBTData(aNBT);
        aNBT.setInteger("oreParallel", oreParallel);
        aNBT.setInteger("fluidParallel", fluidParallel);
        aNBT.setInteger("configuredOre", configuredOre);
        aNBT.setInteger("configuredFluid", configuredFluid);
        aNBT.setInteger("miningMode", mode);
        aNBT.setInteger("paidTicks", progress.ticks);
        aNBT.setLong("paidOreTicks", progress.oreTicks);
        aNBT.setLong("paidFluidTicks", progress.fluidTicks);
        aNBT.setInteger("flushTicks", progress.flushTicks);
        aNBT.setLong("energyBuffer", energyBuffer);
        if (owner != null) aNBT.setString("owner", owner.toString());
        inventory.write(aNBT);
        if (proxy != null) proxy.writeToNBT(aNBT);
    }

    @Override
    public void loadNBTData(NBTTagCompound aNBT) {
        super.loadNBTData(aNBT);
        resources = null;
        wasWorking = false;
        oreParallel = Math.max(1, Math.min(MAX_ORE_PARALLEL, aNBT.getInteger("oreParallel")));
        fluidParallel = aNBT.hasKey("fluidParallel")
            ? Math.max(0, Math.min(MAX_FLUID_PARALLEL, aNBT.getInteger("fluidParallel")))
            : 1;
        configuredOre = aNBT.hasKey("configuredOre") ? aNBT.getInteger("configuredOre") : oreParallel;
        configuredFluid = aNBT.hasKey("configuredFluid") ? aNBT.getInteger("configuredFluid") : fluidParallel;
        if (configuredOre < 1) configuredOre = 1;
        if (configuredOre > MAX_ORE_PARALLEL) configuredOre = MAX_ORE_PARALLEL;
        if (configuredFluid < 0) configuredFluid = 0;
        if (configuredFluid > MAX_FLUID_PARALLEL) configuredFluid = MAX_FLUID_PARALLEL;
        // 老存档没有 miningMode：按配置默认档开局（默认 mod2 汇集），行为和 v1.2.29 一致。
        mode = clampMode(aNBT.hasKey("miningMode") ? aNBT.getInteger("miningMode") : Config.infMinerMode);
        int legacyTicks = Math.min(86400, Math.max(0, aNBT.getInteger("settleSeconds"))) * TICKS_PER_SECOND;
        boolean hasPaidTicks = aNBT.hasKey("paidTicks");
        progress.restore(
            hasPaidTicks ? aNBT.getInteger("paidTicks") : legacyTicks,
            hasPaidTicks ? aNBT.getLong("paidOreTicks") : (long) legacyTicks * oreParallel,
            hasPaidTicks ? aNBT.getLong("paidFluidTicks") : (long) legacyTicks * fluidParallel,
            aNBT.getInteger("flushTicks"),
            MAX_ORE_PARALLEL,
            MAX_FLUID_PARALLEL);
        energyBuffer = Math.max(0L, aNBT.getLong("energyBuffer"));
        String ownerRaw = aNBT.getString("owner");
        if (ownerRaw != null && !ownerRaw.isEmpty()) {
            try {
                owner = UUID.fromString(ownerRaw);
            } catch (IllegalArgumentException ignored) {
                owner = null;
            }
        }
        inventory.read(aNBT.hasKey("minerContents") ? aNBT.getCompoundTag("minerContents") : aNBT);
        if (aNBT.hasKey("aeProxy")) getProxy().readFromNBT(aNBT);
    }

    // ---- IInventory / ISidedInventory 空实现（无物品槽） ----
    @Override
    public int getSizeInventory() {
        return 0;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return null;
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        return null;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {}

    @Override
    public String getInventoryName() {
        return mName;
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return player != null && (player.worldObj.isRemote || canConfigure(player));
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack itemStack) {
        return false;
    }

    @Override
    public boolean canInsertItem(int index, ItemStack itemStack, int direction) {
        return false;
    }

    @Override
    public boolean canExtractItem(int index, ItemStack itemStack, int direction) {
        return false;
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return new int[0];
    }

    @Override
    public void markDirty() {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base != null) base.markDirty();
    }

    // ------------------------------------------------------------------
    // WAILA / 信息
    // ------------------------------------------------------------------

    @Override
    public boolean isGivingInformation() {
        return true;
    }

    @Override
    public String[] getInfoData() {
        return new String[] { "状态: " + (isWorkEnabled() ? "运行" : "停机"), "模式: " + getModeSummary(),
            "耗电: " + getPerTickEUt() + " EU/t (" + getPerSecondEUt() + " EU/s)", "剩余电量: " + getEnergyPercent() + "%",
            "运行: " + (workTicks / TICKS_PER_SECOND) + "s", "区块加载: " + (chunkLoaded ? "已加载" : "未加载"),
            "缓存: " + inventory.items.stock.size() + " 种矿 / " + inventory.fluids.stock.size() + " 种流体" };
    }

    @Override
    public void getWailaNBTData(EntityPlayerMP player, TileEntity tile, NBTTagCompound tag, World world, int x, int y,
        int z) {
        super.getWailaNBTData(player, tile, tag, world, x, y, z);
        tag.setBoolean("infRunning", isWorkEnabled());
        tag.setString("infMode", getModeSummary());
        tag.setLong("infEUt", getPerTickEUt());
        tag.setLong("infEUtSec", getPerSecondEUt());
        tag.setLong("infPct", getEnergyPercent());
        tag.setLong("infSec", workTicks / TICKS_PER_SECOND);
        tag.setInteger("infOreTypes", inventory.items.stock.size());
        tag.setInteger("infFluidTypes", inventory.fluids.stock.size());
        tag.setBoolean("infChunkLoaded", chunkLoaded);
        tag.setString("infFluidNames", fluidNames);
    }

    @Override
    public void getWailaBody(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor,
        IWailaConfigHandler config) {
        super.getWailaBody(itemStack, currenttip, accessor, config);
        NBTTagCompound tag = accessor.getNBTData();
        currenttip.add("状态: " + (tag.getBoolean("infRunning") ? "运行" : "停机"));
        String modeText = tag.getString("infMode");
        if (modeText != null && !modeText.isEmpty()) currenttip.add("模式: " + modeText);
        currenttip.add("耗电: " + tag.getLong("infEUt") + " EU/t (" + tag.getLong("infEUtSec") + " EU/s)");
        currenttip.add("剩余电量: " + tag.getLong("infPct") + "%");
        currenttip.add("运行: " + tag.getLong("infSec") + "s");
        currenttip.add("区块加载: " + (tag.getBoolean("infChunkLoaded") ? "已加载" : "未加载"));
        currenttip.add("缓存: " + tag.getInteger("infOreTypes") + " 种矿 / " + tag.getInteger("infFluidTypes") + " 种流体");
        String names = tag.getString("infFluidNames");
        if (names != null && !names.isEmpty()) currenttip.add("流体: " + names);
    }
}
