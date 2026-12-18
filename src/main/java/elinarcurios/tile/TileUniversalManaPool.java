package elinarcurios.tile;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.mana.UniversalManaData;
import elinarcurios.util.SettingNbt;
import vazkii.botania.api.BotaniaAPI;
import vazkii.botania.api.internal.VanillaPacketDispatcher;
import vazkii.botania.api.item.IManaDissolvable;
import vazkii.botania.api.mana.IManaItem;
import vazkii.botania.api.mana.ManaNetworkEvent;
import vazkii.botania.api.recipe.RecipeManaInfusion;
import vazkii.botania.client.core.handler.HUDHandler;
import vazkii.botania.common.Botania;
import vazkii.botania.common.block.ModBlocks;
import vazkii.botania.common.block.tile.mana.TileBellows;
import vazkii.botania.common.block.tile.mana.TilePool;
import vazkii.botania.common.core.handler.ManaNetworkHandler;
import vazkii.botania.common.lib.LibMisc;

/**
 * 寰宇魔法池：Botania 魔力池的 long 存储版本，按放置者 UUID 跨维度共享。
 *
 * <p>
 * 对外仍然是原版 {@link TilePool} 的 int 接口（spreader / 花 / 火花 / 镜子 / 注入都照常工作），
 * 内部把真实总量放进 {@link UniversalManaData} 的 long 账户。这样：
 * <ul>
 * <li>单次交互仍在 int 范围（spreader 1000/6400、花 20、火花 1000、物品 1M），不会改 Botania 的
 * 消费方；</li>
 * <li>池子总量可以到 {@link Long#MAX_VALUE}；</li>
 * <li>HUD 显示真实 long，水面按 1000 万显示上限线性缩放（见 {@link #DISPLAY_CAP}）。</li>
 * </ul>
 */
public class TileUniversalManaPool extends TilePool {

    /** 水面/HUD bar 的显示上限：1000 万。真实容量仍是 long。 */
    public static final long DISPLAY_CAP = 10_000_000L;

    private static final String TAG_OWNER = "owner";
    private static final String TAG_DISPLAY_MANA = "displayMana";
    private static final String TAG_OUTPUTTING = "outputting";
    private static final String TAG_COLOR = "color";
    private static final String TAG_MANA_CAP = "manaCap";

    private String ownerUUID = "";
    private long displayMana;
    private boolean outputting;
    private boolean syncPending;
    private int syncTicks;
    private int soundTicks;

    private UniversalManaData data;
    private UniversalManaData.Account account;
    private int lastVersion = -1;

    public TileUniversalManaPool() {
        // 仅用于 RenderTilePool 的显示比例，不是真实容量；真实容量在 UniversalManaData.Account。
        this.manaCap = (int) DISPLAY_CAP;
    }

    // ==================================================================
    // 外观 / 归属
    // ==================================================================

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1, yCoord + 1, zCoord + 1);
    }

    public String getOwnerUUID() {
        return ownerUUID;
    }

    public void setOwner(final String owner) {
        final String next = owner == null ? "" : owner;
        if (next.equals(ownerUUID)) return;
        ownerUUID = next;
        account = null;
        data = null;
        lastVersion = -1;
        syncPending = true;
    }

    @SideOnly(Side.CLIENT)
    public long getDisplayMana() {
        return displayMana;
    }

    private UUID ownerId() {
        if (ownerUUID == null || ownerUUID.isEmpty()) return UniversalManaData.WORLD_OWNER;
        try {
            return UUID.fromString(ownerUUID);
        } catch (final IllegalArgumentException ignored) {
            return UniversalManaData.WORLD_OWNER;
        }
    }

    private UniversalManaData data() {
        if (data == null && worldObj != null) data = UniversalManaData.get(worldObj);
        return data;
    }

    private UniversalManaData.Account account() {
        if (worldObj == null || worldObj.isRemote) return null;
        final UniversalManaData current = data();
        if (current == null) return null;
        final UUID owner = ownerId();
        if (account == null || !owner.equals(account.owner)) account = current.getAccount(owner);
        return account;
    }

    private long longMana() {
        if (worldObj != null && worldObj.isRemote) return displayMana;
        final UniversalManaData.Account current = account();
        return current == null ? 0L : current.mana;
    }

    private long longCapacity() {
        if (worldObj != null && worldObj.isRemote) return Long.MAX_VALUE;
        final UniversalManaData.Account current = account();
        return current == null ? Long.MAX_VALUE : current.cap;
    }

    // ==================================================================
    // Botania IManaPool / IManaReceiver（int 面孔）
    // ==================================================================

    @Override
    public int getCurrentMana() {
        if (worldObj == null) return 0;
        if (worldObj.isRemote) return (int) Math.min(displayMana, DISPLAY_CAP);
        // 对 Botania 消费方保持原版池的 1M 可见上限：这样 ItemManaMirror 的 1M 物品上限、
        // 魔力注入/精灵门/发射器的现有判断都不会被 long 值撑坏；真实总量只在 HUD/sync 里。
        return (int) Math.min(longMana(), TilePool.MAX_MANA);
    }

    @Override
    public void recieveMana(final int delta) {
        if (worldObj == null || worldObj.isRemote || delta == 0) return;
        final UniversalManaData current = data();
        final UniversalManaData.Account target = account();
        if (current == null || target == null) return;
        if (current.add(target, delta)) {
            syncPending = true;
            worldObj.func_147453_f(xCoord, yCoord, zCoord, worldObj.getBlock(xCoord, yCoord, zCoord));
        }
    }

    @Override
    public boolean isFull() {
        if (worldObj == null) return true;
        if (worldObj.getBlock(xCoord, yCoord - 1, zCoord) == ModBlocks.manaVoid) return false;
        if (worldObj.isRemote) return displayMana >= Long.MAX_VALUE;
        final UniversalManaData.Account current = account();
        return current != null && current.mana >= current.cap;
    }

    @Override
    public int getAvailableSpaceForMana() {
        final long space = Math.max(0L, longCapacity() - longMana());
        return (int) Math.min(space, Integer.MAX_VALUE);
    }

    @Override
    public boolean isOutputtingPower() {
        return outputting;
    }

    @Override
    public void markDispatchable() {
        syncPending = true;
    }

    // ==================================================================
    // 更新
    // ==================================================================

    @Override
    public void updateEntity() {
        if (worldObj == null) return;
        if (manaCap <= 0) manaCap = (int) DISPLAY_CAP;
        if (soundTicks > 0) soundTicks--;

        if (worldObj.isRemote) {
            clientParticles();
            return;
        }

        final UniversalManaData.Account current = account();
        if (current != null && current.version != lastVersion) {
            displayMana = current.mana;
            lastVersion = current.version;
            syncPending = true;
        }

        if (!ManaNetworkHandler.instance.isPoolIn(this)) ManaNetworkEvent.addPool(this);

        final boolean wasDoingTransfer = isDoingTransfer;
        isDoingTransfer = false;

        alchemy = worldObj.getBlock(xCoord, yCoord - 1, zCoord) == ModBlocks.alchemyCatalyst;
        conjuration = worldObj.getBlock(xCoord, yCoord - 1, zCoord) == ModBlocks.conjurationCatalyst;

        absorbOrOutputItems();
        if (wasDoingTransfer && !isDoingTransfer) {
            VanillaPacketDispatcher.dispatchTEToNearbyPlayers(this);
        }

        if (syncPending) {
            if (++syncTicks >= 10) {
                VanillaPacketDispatcher.dispatchTEToNearbyPlayers(this);
                syncPending = false;
                syncTicks = 0;
            }
        } else {
            syncTicks = 0;
        }
    }

    private void absorbOrOutputItems() {
        final AxisAlignedBB aabb = AxisAlignedBB
            .getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1, yCoord + 1, zCoord + 1);
        final List<EntityItem> items = worldObj.getEntitiesWithinAABB(EntityItem.class, aabb);
        for (final EntityItem item : items) {
            if (item == null || item.isDead) continue;
            final ItemStack stack = item.getEntityItem();
            if (stack == null || !(stack.getItem() instanceof IManaItem)) continue;

            final IManaItem manaItem = (IManaItem) stack.getItem();
            final boolean can = outputting ? manaItem.canReceiveManaFromPool(stack, this)
                : manaItem.canExportManaToPool(stack, this);
            if (!can) continue;

            int bellowCount = 0;
            if (outputting) {
                for (final ForgeDirection dir : LibMisc.CARDINAL_DIRECTIONS) {
                    final net.minecraft.tileentity.TileEntity tile = worldObj
                        .getTileEntity(xCoord + dir.offsetX, yCoord, zCoord + dir.offsetZ);
                    if (tile instanceof TileBellows && ((TileBellows) tile).getLinkedTile() == this) {
                        bellowCount++;
                    }
                }
            }
            final int transfRate = 1000 * (bellowCount + 1);

            if (outputting) {
                final int spaceInItem = manaItem.getMaxMana(stack) - manaItem.getMana(stack);
                final int value = Math.min(transfRate, Math.min(getCurrentMana(), spaceInItem));
                if (value > 0) {
                    manaItem.addMana(stack, value);
                    recieveMana(-value);
                    isDoingTransfer = true;
                }
            } else {
                final int value = Math.min(transfRate, Math.min(getAvailableSpaceForMana(), manaItem.getMana(stack)));
                if (value > 0) {
                    manaItem.addMana(stack, -value);
                    recieveMana(value);
                }
            }
        }

        if (isDoingTransfer) {
            ticksDoingTransfer++;
        } else {
            ticksDoingTransfer = 0;
        }
    }

    @SideOnly(Side.CLIENT)
    private void clientParticles() {
        final double ratio = Math.min(1.0D, (double) Math.min(displayMana, DISPLAY_CAP) / (double) DISPLAY_CAP);
        final double particleChance = 1.0D - ratio * 0.1D;
        if (Math.random() > particleChance) {
            Botania.proxy.wispFX(
                worldObj,
                xCoord + 0.3 + Math.random() * 0.5,
                yCoord + 0.6 + Math.random() * 0.25,
                zCoord + Math.random(),
                0.0F,
                0.78F,
                1.0F,
                (float) Math.random() / 3F,
                (float) -Math.random() / 25F,
                2F);
        }
    }

    // ==================================================================
    // 魔力注入 / 炼金 / 转化（普通池行为）
    // ==================================================================

    @Override
    public boolean collideEntityItem(final EntityItem item) {
        if (item == null || item.isDead) return false;
        final ItemStack stack = item.getEntityItem();
        if (stack == null) return false;

        if (stack.getItem() instanceof IManaDissolvable) {
            ((IManaDissolvable) stack.getItem()).onDissolveTick(this, stack, item);
            if (stack.stackSize == 0) item.setDead();
        }

        if (item.age > 100 && item.age < 130) return false;

        for (final RecipeManaInfusion recipe : BotaniaAPI.manaInfusionRecipes) {
            if (recipe.matches(stack) && (!recipe.isAlchemy() || alchemy) && (!recipe.isConjuration() || conjuration)) {
                final int mana = recipe.getManaToConsume();
                if (getCurrentMana() >= mana) {
                    recieveMana(-mana);
                    if (!worldObj.isRemote) {
                        stack.stackSize--;
                        if (stack.stackSize == 0) item.setDead();
                        final ItemStack output = recipe.getOutput()
                            .copy();
                        final EntityItem outputItem = new EntityItem(
                            worldObj,
                            xCoord + 0.5,
                            yCoord + 1.5,
                            zCoord + 0.5,
                            output);
                        outputItem.age = 105;
                        worldObj.spawnEntityInWorld(outputItem);
                    }
                    craftingFanciness();
                    return true;
                }
                break;
            }
        }
        return false;
    }

    @Override
    public void craftingFanciness() {
        if (soundTicks == 0) {
            worldObj.playSoundEffect(xCoord, yCoord, zCoord, "botania:manaPoolCraft", 0.4F, 4F);
            soundTicks = 6;
        }
        for (int i = 0; i < 25; i++) {
            final float red = (float) Math.random();
            final float green = (float) Math.random();
            final float blue = (float) Math.random();
            Botania.proxy.sparkleFX(
                worldObj,
                xCoord + 0.5 + Math.random() * 0.4 - 0.2,
                yCoord + 1,
                zCoord + 0.5 + Math.random() * 0.4 - 0.2,
                red,
                green,
                blue,
                (float) Math.random(),
                10);
        }
    }

    // ==================================================================
    // 比较器 / HUD / 魔杖
    // ==================================================================

    public int getComparatorOutput() {
        final long mana = longMana();
        int value = (int) ((double) Math.min(mana, DISPLAY_CAP) / (double) DISPLAY_CAP * 15.0D);
        if (mana > 0L) value = Math.max(value, 1);
        return Math.min(15, Math.max(0, value));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderHUD(final Minecraft mc, final ScaledResolution res) {
        final String name = StatCollector.translateToLocal("tile.universalManaPool.name");
        final int barMana = (int) Math.min(displayMana, DISPLAY_CAP);
        HUDHandler.drawSimpleManaHUD(0x55FFFF, barMana, (int) DISPLAY_CAP, name, res);

        final String value = String.format(Locale.US, "%,d", displayMana);
        final String line = StatCollector.translateToLocalFormatted("tile.universalManaPool.hud", value);
        final int x = res.getScaledWidth() / 2 - mc.fontRenderer.getStringWidth(line) / 2;
        final int y = res.getScaledHeight() / 2 + 32;
        mc.fontRenderer.drawStringWithShadow(line, x, y, 0xFFFFFF);
    }

    @Override
    public void onWanded(final EntityPlayer player, final ItemStack wand) {
        if (player == null) return;
        if (player.isSneaking()) {
            outputting = !outputting;
            syncPending = true;
        }
        if (!worldObj.isRemote) VanillaPacketDispatcher.dispatchTEToNearbyPlayers(this);
        worldObj.playSoundAtEntity(player, "botania:ding", 0.11F, 1F);
    }

    // ==================================================================
    // NBT / 同步
    // ==================================================================

    @Override
    public void writeCustomNBT(final NBTTagCompound cmp) {
        cmp.setString(TAG_OWNER, ownerUUID);
        cmp.setLong(TAG_DISPLAY_MANA, displayMana);
        cmp.setBoolean(TAG_OUTPUTTING, outputting);
        cmp.setInteger(TAG_COLOR, color);
        cmp.setInteger(TAG_MANA_CAP, manaCap);
    }

    @Override
    public void readCustomNBT(final NBTTagCompound cmp) {
        ownerUUID = cmp.getString(TAG_OWNER);
        displayMana = Math.max(0L, cmp.getLong(TAG_DISPLAY_MANA));
        outputting = SettingNbt.flag(cmp, TAG_OUTPUTTING, false);
        color = SettingNbt.integer(cmp, TAG_COLOR, 0, 0, 15);
        manaCap = SettingNbt.integer(cmp, TAG_MANA_CAP, (int) DISPLAY_CAP, 1, Integer.MAX_VALUE);
        data = null;
        account = null;
        lastVersion = -1;
    }
}
