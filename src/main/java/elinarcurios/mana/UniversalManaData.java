package elinarcurios.mana;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;

/**
 * 寰宇魔法池的世界级长整型账本：每个放置者 UUID 一个 long 账户。
 *
 * <p>
 * 存在主世界的 {@link MapStorage} 里，所以同一放置者在主世界 / 下界 / 末地的池子共用一个账户
 * （芷若 2026-11-29 口径：按 UUID、跨维度生效）。账户不存在时不创建持久条目，只有真正放池子
 * 或收到 mana 时才建，避免多人服里堆一堆空账户。
 *
 * <p>
 * 数据只做“真实总量”；显示层的 1000 万上限（{@code TileUniversalManaPool.DISPLAY_CAP}）不在这里，
 * 池子对外的 int 接口只取前 1,000,000，避免把 10M 当成真实容量。
 */
public final class UniversalManaData extends WorldSavedData {

    public static final String NAME = "elinarcurios_universalMana";

    /** 无主池（自动化放置 / 旧数据）共用的账户。 */
    public static final UUID WORLD_OWNER = new UUID(0L, 0L);

    private static final String TAG_ACCOUNTS = "accounts";
    private static final String TAG_OWNER = "owner";
    private static final String TAG_MANA = "mana";
    private static final String TAG_CAP = "cap";
    private static final String TAG_VERSION = "version";

    private final Map<UUID, Account> accounts = new HashMap<UUID, Account>();

    /** Reflection ctor used by MapStorage#loadData. */
    public UniversalManaData() {
        super(NAME);
    }

    public UniversalManaData(final String name) {
        super(name);
    }

    /**
     * 取主世界上的唯一账本；只在服务端调用。
     *
     * <p>
     * 返回 null 表示当前没有可用的服务端世界（例如客户端线程误调），调用方应按 0 处理。
     */
    public static UniversalManaData get(final World world) {
        if (world == null || world.isRemote) return null;
        final MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return null;
        final World overworld = server.worldServerForDimension(0);
        if (overworld == null) return null;
        final MapStorage storage = overworld.mapStorage;
        if (storage == null) return null;

        UniversalManaData data = (UniversalManaData) storage.loadData(UniversalManaData.class, NAME);
        if (data == null) {
            data = new UniversalManaData(NAME);
            storage.setData(NAME, data);
            data.markDirty();
        }
        return data;
    }

    public Account getAccount(final UUID owner) {
        final UUID id = owner == null ? WORLD_OWNER : owner;
        Account account = accounts.get(id);
        if (account == null) {
            account = new Account(id);
            accounts.put(id, account);
            markDirty();
        }
        return account;
    }

    /**
     * 饱和加减；delta 为正/负都允许。返回账户值是否真的变了（调用方据此同步 HUD/水面）。
     */
    public boolean add(final Account account, final long delta) {
        if (account == null || delta == 0L) return false;
        final long old = account.mana;
        if (delta > 0L) {
            final long room = account.cap - account.mana;
            account.mana += Math.min(room, delta);
        } else {
            account.mana = Math.max(0L, account.mana + delta);
        }
        if (account.mana == old) return false;
        account.version++;
        markDirty();
        return true;
    }

    @Override
    public void readFromNBT(final NBTTagCompound nbt) {
        accounts.clear();
        final NBTTagList list = nbt.getTagList(TAG_ACCOUNTS, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            final NBTTagCompound tag = list.getCompoundTagAt(i);
            final UUID owner;
            try {
                owner = UUID.fromString(tag.getString(TAG_OWNER));
            } catch (final IllegalArgumentException ignored) {
                continue;
            }
            final long cap = tag.getLong(TAG_CAP);
            final Account account = new Account(owner);
            account.cap = cap > 0L ? cap : Long.MAX_VALUE;
            account.mana = Math.max(0L, Math.min(tag.getLong(TAG_MANA), account.cap));
            account.version = tag.getInteger(TAG_VERSION);
            accounts.put(owner, account);
        }
    }

    @Override
    public void writeToNBT(final NBTTagCompound nbt) {
        final NBTTagList list = new NBTTagList();
        for (final Account account : accounts.values()) {
            final NBTTagCompound tag = new NBTTagCompound();
            tag.setString(TAG_OWNER, account.owner.toString());
            tag.setLong(TAG_MANA, account.mana);
            tag.setLong(TAG_CAP, account.cap);
            tag.setInteger(TAG_VERSION, account.version);
            list.appendTag(tag);
        }
        nbt.setTag(TAG_ACCOUNTS, list);
    }

    public static final class Account {

        public final UUID owner;
        public long mana;
        public long cap = Long.MAX_VALUE;
        public int version;

        Account(final UUID owner) {
            this.owner = owner;
        }
    }
}
