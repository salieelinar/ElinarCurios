package elinarcurios.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

import cpw.mods.fml.common.FMLLog;
import elinarcurios.Config;
import elinarcurios.machine.MTEComprehensiveMiningPlant;
import elinarcurios.machine.MinerRegistry;
import elinarcurios.machine.MinerScheduler;
import elinarcurios.meout.MEOutputFlushHandler;
import elinarcurios.util.DimensionNames;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;

/** Commands for personal wireless-network mining plants and server administration. */
public class CommandElinar implements ICommand {

    private static final String USAGE = "/Elinar <infiore|setore|global|meflush|idmigrate|idcheck|gtid|help>";

    @Override
    public String getCommandName() {
        return "Elinar";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return USAGE;
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List getCommandAliases() {
        return new ArrayList<>();
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length < 1) {
            sendHelp(sender);
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if ("help".equals(sub) || "?".equals(sub)) {
            sendHelp(sender);
            return;
        }
        boolean global = !(sender instanceof EntityPlayer);
        if ("global".equals(sub)) {
            if (args.length < 2) {
                if (!requireAdmin(sender)) return;
                sendHelp(sender);
                return;
            }
            global = true;
            args = Arrays.copyOfRange(args, 1, args.length);
            sub = args[0].toLowerCase(Locale.ROOT);
        }
        if (global && !requireAdmin(sender)) return;
        if ("infiore".equals(sub) || "info".equals(sub)) {
            listMiners(sender, global);
            return;
        }
        if ("setore".equals(sub)) {
            setOre(sender, args, global);
            return;
        }
        if (!global && !requireAdmin(sender)) return;
        if ("meflush".equals(sub)) {
            meFlushStatus(sender);
            return;
        }
        if ("idmigrate".equals(sub)) {
            machineIdMigrate(sender);
            return;
        }
        if ("idcheck".equals(sub)) {
            machineIdCheck(sender);
            return;
        }
        if ("gtid".equals(sub)) {
            GtidExport.start(sender);
            return;
        }
        send(sender, EnumChatFormatting.RED + "未知子命令：" + args[0]);
        sendHelp(sender);
    }

    // ------------------------------------------------------------------
    // /Elinar infiore
    // ------------------------------------------------------------------

    private boolean requireAdmin(ICommandSender sender) {
        if (sender.canCommandSenderUseCommand(2, getCommandName())) return true;
        send(sender, EnumChatFormatting.RED + "此全服操作需要管理员权限。");
        return false;
    }

    private List<MTEComprehensiveMiningPlant> accessibleMiners(ICommandSender sender, boolean global) {
        List<MTEComprehensiveMiningPlant> miners = MinerRegistry.snapshot();
        if (!global) miners.removeIf(miner -> !miner.ownsPowerNetwork((EntityPlayer) sender));
        return miners;
    }

    private void listMiners(ICommandSender sender, boolean global) {
        List<MTEComprehensiveMiningPlant> miners = accessibleMiners(sender, global);
        if (miners.isEmpty()) {
            send(sender, EnumChatFormatting.GRAY + "综合采掘工厂：无（只统计已加载区块里的机器）");
            return;
        }
        send(sender, EnumChatFormatting.GOLD + "--- 综合采掘工厂（共 " + miners.size() + " 台）---");
        for (MTEComprehensiveMiningPlant miner : miners) {
            String line = describe(miner);
            if (line == null) continue;
            // 同时落日志：出问题时崩溃报告/日志里能直接对账
            FMLLog.info("[ElinarCurios] %s", line);
            send(sender, line);
        }
    }

    /** 一台机器的单行描述：维度（中文名）+ 坐标 + 并行。 */
    private String describe(MTEComprehensiveMiningPlant miner) {
        IGregTechTileEntity base = miner.getBaseMetaTileEntity();
        if (base == null) return null;
        World world = base.getWorld();
        String dim = String.valueOf(world == null ? 0 : world.provider.dimensionId);
        return "综合采掘工厂 " + dim
            + "（"
            + DimensionNames.of(world)
            + "） "
            + base.getXCoord()
            + " "
            + base.getYCoord()
            + " "
            + base.getZCoord()
            + "（坐标） 流体"
            + miner.getConfiguredFluid()
            + "X 矿石"
            + miner.getConfiguredOre()
            + "X";
    }

    // ------------------------------------------------------------------
    // /Elinar setore <流体并行> <矿石并行>
    // ------------------------------------------------------------------

    private void setOre(ICommandSender sender, String[] args, boolean global) {
        // /Elinar setore mod1|mod2|mod3 —— 三个产出模式的全局切换（不是并行数值）。
        Integer mode = args.length >= 2 ? parseMode(args[1]) : null;
        if (mode != null) {
            setMode(sender, mode, global);
            return;
        }
        if (args.length < 3) {
            send(
                sender,
                EnumChatFormatting.RED + "用法：/Elinar setore <流体并行> <矿石并行>"
                    + "（范围：流体 0~"
                    + MTEComprehensiveMiningPlant.MAX_FLUID_PARALLEL
                    + "，矿石 1~"
                    + MTEComprehensiveMiningPlant.MAX_ORE_PARALLEL
                    + "）");
            send(sender, EnumChatFormatting.GRAY + "例：/Elinar setore 10 256");
            send(sender, EnumChatFormatting.GRAY + "切换产出模式：/Elinar setore mod1|mod2|mod3");
            return;
        }
        Long fluid = parseLong(args[1]);
        Long ore = parseLong(args[2]);
        if (fluid == null || ore == null) {
            send(
                sender,
                EnumChatFormatting.RED + "参数必须是整数：流体=" + args[1] + "，矿石=" + args[2] + "（例：/Elinar setore 10 256）");
            return;
        }
        // 顺序提示：第一位是流体，上限比矿石小得多，填反了很容易触发
        if (fluid > MTEComprehensiveMiningPlant.MAX_FLUID_PARALLEL && ore >= 0
            && ore <= MTEComprehensiveMiningPlant.MAX_ORE_PARALLEL) {
            send(
                sender,
                EnumChatFormatting.RED + "流体并行上限 "
                    + MTEComprehensiveMiningPlant.MAX_FLUID_PARALLEL
                    + "（你填了 "
                    + fluid
                    + "）。第一位是流体、第二位是矿石，是不是顺序反了？");
            return;
        }
        if (fluid < 0 || fluid > MTEComprehensiveMiningPlant.MAX_FLUID_PARALLEL) {
            send(
                sender,
                EnumChatFormatting.RED + "流体并行超出限制：0~"
                    + MTEComprehensiveMiningPlant.MAX_FLUID_PARALLEL
                    + "（你填了 "
                    + fluid
                    + "），未做任何修改");
            return;
        }
        if (ore < 1 || ore > MTEComprehensiveMiningPlant.MAX_ORE_PARALLEL) {
            send(
                sender,
                EnumChatFormatting.RED + "矿石并行超出限制：1~"
                    + MTEComprehensiveMiningPlant.MAX_ORE_PARALLEL
                    + "（你填了 "
                    + ore
                    + "），未做任何修改");
            return;
        }

        List<MTEComprehensiveMiningPlant> miners = accessibleMiners(sender, global);
        if (miners.isEmpty()) {
            send(sender, EnumChatFormatting.GRAY + "没有检测到综合采掘工厂（只统计已加载区块里的机器）");
            return;
        }
        int noEnergy = 0;
        for (MTEComprehensiveMiningPlant miner : miners) {
            miner.setConfiguredFluid(fluid.intValue());
            miner.setConfiguredOre(ore.intValue());
            if (!miner.applyConfiguredParallel()) noEnergy++;
        }
        long euPerTick = (fluid + ore) * MTEComprehensiveMiningPlant.EU_PER_PARALLEL;
        send(
            sender,
            EnumChatFormatting.GREEN + "已设置 "
                + miners.size()
                + " 台综合采掘工厂：流体 "
                + fluid
                + "X / 矿石 "
                + ore
                + "X（已立即生效，无需开关机，单台耗电上限 "
                + String.format(Locale.ROOT, "%,d", euPerTick)
                + " EU/t）");
        if (noEnergy > 0) {
            send(sender, EnumChatFormatting.YELLOW + "其中 " + noEnergy + " 台无线电网电量不足，暂按现有电量缓冲运行（并行调高后耗电变大，注意电网）");
        }
        for (MTEComprehensiveMiningPlant miner : miners) {
            String line = describe(miner);
            if (line != null) send(sender, line);
        }
    }

    // ------------------------------------------------------------------
    // /Elinar setore mod1|mod2|mod3
    // ------------------------------------------------------------------

    /** mod1/mod2/mod3 → 1/2/3；不是模式词返回 null。 */
    private Integer parseMode(String raw) {
        if (raw == null) return null;
        String token = raw.trim()
            .toLowerCase(Locale.ROOT);
        if ("mod1".equals(token)) return MTEComprehensiveMiningPlant.MODE_REALTIME;
        if ("mod2".equals(token)) return MTEComprehensiveMiningPlant.MODE_ACCUMULATE;
        if ("mod3".equals(token)) return MTEComprehensiveMiningPlant.MODE_SETTLE;
        return null;
    }

    private static String modeToken(int mode) {
        return "mod" + mode;
    }

    /** 模式的一句话说明（README 口径，和机器 GUI 一致）。 */
    private static String modeSummary(int mode) {
        int seconds = MTEComprehensiveMiningPlant.intervalSecondsFor(mode);
        switch (mode) {
            case MTEComprehensiveMiningPlant.MODE_REALTIME:
                return "实时：每秒结算并排队送入 AE";
            case MTEComprehensiveMiningPlant.MODE_SETTLE:
                return "结算：每 " + seconds + " 秒结算一次并排队";
            default:
                return "汇集：每 " + seconds + " 秒批量排队";
        }
    }

    /**
     * 批量切换产出模式：把所有（已加载的）综合采掘工厂切到该档，并把该档写回 cfg 当作
     * 之后新放置机器的默认档。
     */
    private void setMode(ICommandSender sender, int mode, boolean global) {
        if (global) Config.setInfMinerMode(mode);
        List<MTEComprehensiveMiningPlant> miners = accessibleMiners(sender, global);
        if (miners.isEmpty()) {
            send(sender, global ? "全服新矿厂的默认模式已改为 " + modeToken(mode) + "。当前没有已加载的矿厂。" : "当前没有属于你电网的已加载矿厂。");
            return;
        }
        for (MTEComprehensiveMiningPlant miner : miners) {
            miner.setMode(mode);
        }
        send(
            sender,
            EnumChatFormatting.GREEN + "已把 "
                + miners.size()
                + " 台综合采掘工厂切到 "
                + modeToken(mode)
                + "（"
                + modeSummary(mode)
                + (global ? "），已设为全服新矿厂默认模式。" : "），已对你电网的矿厂生效。"));
        for (MTEComprehensiveMiningPlant miner : miners) {
            String line = describe(miner);
            if (line != null) send(sender, line);
        }
    }

    // ------------------------------------------------------------------
    // /Elinar meflush
    // ------------------------------------------------------------------

    /** 打印 ME 输出快刷的开关、hold 窗口和上一 tick 的命中情况（验收/排错用）。 */
    private void meFlushStatus(ICommandSender sender) {
        send(sender, MinerScheduler.INSTANCE.status());
        send(sender, EnumChatFormatting.GOLD + "===== ME 输出快刷（玩家下单期间当 tick 刷产）=====");
        send(
            sender,
            "开关：" + (Config.meOutFastFlushEnabled ? EnumChatFormatting.GREEN + "开启" : EnumChatFormatting.RED + "关闭")
                + EnumChatFormatting.GRAY
                + "（hold = "
                + Config.meOutFastFlushHoldTicks
                + " tick = "
                + String.format(Locale.ROOT, "%.2f", Config.meOutFastFlushHoldTicks / 20.0D)
                + " 秒）");
        send(
            sender,
            "上一 tick：有玩家单的 AE 网 " + MEOutputFlushHandler.lastTickPlayerJobGrids
                + " 张 / 在干活的多方块 "
                + MEOutputFlushHandler.lastTickWorkingMachines
                + " 台 / 实际刷出仓 "
                + MEOutputFlushHandler.lastTickFlushedHatches
                + " 个");
        send(sender, EnumChatFormatting.GRAY + "累计刷出：" + MEOutputFlushHandler.totalFlushedHatches + " 次");
        send(sender, EnumChatFormatting.DARK_GRAY + "口径：机器在干活（含停手后 hold 窗口）+ 这张网有玩家合成单，两个条件同时成立才快刷。");
        send(sender, EnumChatFormatting.DARK_GRAY + "库存维持器（AE2FC）走 MachineSource，不算玩家单；终端 / ECO / GTNL 量子计算机的单算。");
        send(sender, EnumChatFormatting.DARK_GRAY + "改 cfg 后需要重启客户端/服务端；hold 改 0 = 只在机器真正干活的 tick 快刷。");
    }

    // ------------------------------------------------------------------
    // /Elinar idmigrate —— 修旧号物品（c3 只注册 23100-23112；旧号仅作识别）
    // ------------------------------------------------------------------

    private void machineIdMigrate(ICommandSender sender) {
        send(sender, EnumChatFormatting.GOLD + "===== 旧号物品修正（本版只注册 23100-23112）=====");
        send(sender, EnumChatFormatting.GRAY + "扫描已加载的机器方块 / 机器物品 / 玩家背包 / 掉落物……");
        final elinarcurios.machine.MachineIdMigration.Stats stats = elinarcurios.machine.MachineIdMigration
            .migrateAll();
        send(
            sender,
            EnumChatFormatting.GREEN + "完成：修正物品 "
                + stats.stacksFixed
                + " 个 / 迁移机器 "
                + stats.tilesMigrated
                + " 台 / 扫描世界 "
                + stats.worldsScanned
                + " 个 / 玩家 "
                + stats.playersScanned
                + " 名");
        if (stats.tilesLocked > 0) {
            send(
                sender,
                EnumChatFormatting.RED + "发现 "
                    + stats.tilesLocked
                    + " 台旧号机器已经处于锁死状态（旧号在本版不注册）。它们不会在这里自动救活："
                    + "请装回 v1.0.0c2a 跑一次迁移，再换回本版。");
        }
        send(sender, EnumChatFormatting.DARK_GRAY + "物品侧：背包/箱子/机器库存/掉落物会自动修正；AE 存储单元里的旧号物品" + "请在取出时自动修正，或手动取出后跑本命令。");
    }

    // ------------------------------------------------------------------
    // /Elinar idcheck —— 检查还有没有旧号残留
    // ------------------------------------------------------------------

    private void machineIdCheck(ICommandSender sender) {
        final java.util.List<String> issues = elinarcurios.machine.MachineIdMigration.checkAll();
        if (issues.isEmpty()) {
            send(sender, EnumChatFormatting.GREEN + "没有检测到旧号残留（只统计已加载区块里的机器方块）");
            send(sender, EnumChatFormatting.DARK_GRAY + "物品残留靠背包/容器自动修正；离线的区块请去走一圈再查一次。");
            return;
        }
        send(sender, EnumChatFormatting.RED + "还有 " + issues.size() + " 台机器是旧号（前 20 条）：");
        for (int i = 0; i < Math.min(20, issues.size()); i++) {
            send(sender, EnumChatFormatting.GRAY + issues.get(i));
        }
        send(sender, EnumChatFormatting.YELLOW + "这些机器在本版（c3）里已锁死：装回 v1.0.0c2a 跑一次 /Elinar idmigrate，" + "再换回本版即可。");
    }

    // ------------------------------------------------------------------
    // /Elinar help
    // ------------------------------------------------------------------

    private void sendHelp(ICommandSender sender) {
        send(sender, EnumChatFormatting.GOLD + "===== ElinarCurios 命令 =====");
        send(sender, EnumChatFormatting.YELLOW + "/Elinar infiore" + EnumChatFormatting.GRAY + " —— 查询自己电网已加载的矿厂");
        send(sender, EnumChatFormatting.DARK_GRAY + "  维度（中文名）+ 坐标 + 当前并行");
        send(
            sender,
            EnumChatFormatting.YELLOW + "/Elinar setore <流体并行> <矿石并行>" + EnumChatFormatting.GRAY + " —— 批量改并行");
        send(sender, EnumChatFormatting.DARK_GRAY + "  改完立即生效，不用关机开机");
        send(
            sender,
            EnumChatFormatting.DARK_GRAY + "  范围：流体 0~"
                + MTEComprehensiveMiningPlant.MAX_FLUID_PARALLEL
                + "，矿石 1~"
                + MTEComprehensiveMiningPlant.MAX_ORE_PARALLEL
                + "；例："
                + EnumChatFormatting.WHITE
                + "/Elinar setore 10 256");
        send(
            sender,
            EnumChatFormatting.YELLOW + "/Elinar setore mod1|mod2|mod3" + EnumChatFormatting.GRAY + " —— 批量切产出模式");
        send(sender, EnumChatFormatting.DARK_GRAY + "  mod1 实时（每秒倒）/ mod2 汇集（每 N 秒倒）/ mod3 结算（每 N 秒算一次）");
        send(sender, EnumChatFormatting.DARK_GRAY + "  立即对自己电网的矿厂生效。");
        if (!sender.canCommandSenderUseCommand(2, getCommandName())) return;
        send(
            sender,
            EnumChatFormatting.YELLOW + "/Elinar global infiore|setore …"
                + EnumChatFormatting.GRAY
                + " —— 管理全服已加载的矿厂。global setore mod1|mod2|mod3 同时设置新矿厂默认值。");
        send(sender, EnumChatFormatting.YELLOW + "/Elinar meflush" + EnumChatFormatting.GRAY + " —— 查看 ME 输出快刷状态");
        send(sender, EnumChatFormatting.DARK_GRAY + "  玩家下单期间，输出总线(ME)/输出仓(ME) 改为每 tick 刷，停机 5 秒后恢复 2 秒");
        send(sender, EnumChatFormatting.YELLOW + "/Elinar idmigrate" + EnumChatFormatting.GRAY + " —— 修正旧号机器物品");
        send(sender, EnumChatFormatting.DARK_GRAY + "  本版只注册 23100-23112；旧号物品（背包/箱子/掉落物）会改成新号");
        send(sender, EnumChatFormatting.DARK_GRAY + "  若报「旧号机器已锁死」：装回 v1.0.0c2a 迁移，再换回本版");
        send(sender, EnumChatFormatting.YELLOW + "/Elinar idcheck" + EnumChatFormatting.GRAY + " —— 检查旧号残留（机器坐标）");
        send(sender, EnumChatFormatting.YELLOW + "/Elinar gtid" + EnumChatFormatting.GRAY + " —— 导出 GT 机器 ID 占用表");
        send(sender, EnumChatFormatting.DARK_GRAY + "  CSV 写到 logs/gregtech_machine_ids.csv，约 3 秒扫完，不打印明细");
        send(sender, EnumChatFormatting.YELLOW + "/Elinar help" + EnumChatFormatting.GRAY + " —— 显示本帮助");
    }

    private void send(ICommandSender sender, String text) {
        sender.addChatMessage(new ChatComponentText(text));
    }

    private Long parseLong(String raw) {
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return sender instanceof EntityPlayer || sender.canCommandSenderUseCommand(2, getCommandName());
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.add("infiore");
            options.add("setore");
            if (sender.canCommandSenderUseCommand(2, getCommandName())) {
                options.add("global");
                options.add("meflush");
                options.add("idmigrate");
                options.add("idcheck");
                options.add("gtid");
            }
            options.add("help");
            return options;
        }
        if (args.length >= 2 && "global".equalsIgnoreCase(args[0])
            && sender.canCommandSenderUseCommand(2, getCommandName())) {
            if (args.length == 2) return Arrays.asList("infiore", "setore");
            args = Arrays.copyOfRange(args, 1, args.length);
        }
        if (args.length == 2 && "setore".equalsIgnoreCase(args[0])) {
            // 只给一个起点，免得补全列表把屏幕刷满
            options.add("mod1");
            options.add("mod2");
            options.add("mod3");
            options.add("0");
            options.add("10");
            return options;
        }
        if (args.length == 3 && "setore".equalsIgnoreCase(args[0])) {
            options.add("256");
            options.add("1024");
            return options;
        }
        return options;
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        return false;
    }

    @Override
    public int compareTo(Object o) {
        // HelpFixer warns when a command's compareTo is not name-based.
        return getCommandName().compareTo(((ICommand) o).getCommandName());
    }
}
