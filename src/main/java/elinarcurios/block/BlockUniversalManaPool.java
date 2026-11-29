package elinarcurios.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.ElinarCurios;
import elinarcurios.common.Reference;
import elinarcurios.tile.TileUniversalManaPool;
import vazkii.botania.api.internal.VanillaPacketDispatcher;
import vazkii.botania.api.wand.IWandHUD;
import vazkii.botania.api.wand.IWandable;
import vazkii.botania.client.lib.LibRenderIDs;
import vazkii.botania.common.block.ModBlocks;

/**
 * 寰宇魔法池方块：外观直接复用 Botania 创造魔力池（TE 的 block metadata 固定为 1，
 * {@code RenderTilePool} 会选创造池模型/贴图），因此不需要新增任何美术资源。
 *
 * <p>
 * 方块只负责放置/归属、注入碰撞、比较器、魔杖 HUD 和渲染入口；mana 的 long 账本在
 * {@link TileUniversalManaPool} + {@code UniversalManaData}。
 */
public class BlockUniversalManaPool extends BlockContainer implements IWandHUD, IWandable {

    public static BlockUniversalManaPool instance;

    public BlockUniversalManaPool() {
        super(Material.rock);
        setBlockName("universalManaPool");
        setHardness(2.0F);
        setResistance(10.0F);
        setStepSound(Block.soundTypeStone);
        setBlockBounds(0F, 0F, 0F, 1F, 0.5F, 1F);
        setCreativeTab(ElinarCurios.creativeTab);
    }

    public static void register() {
        instance = new BlockUniversalManaPool();
        GameRegistry.registerBlock(instance, ItemBlockUniversalManaPool.class, "universalManaPool");
        GameRegistry.registerTileEntity(TileUniversalManaPool.class, Reference.MOD_ID + ".universalManaPool");
    }

    @Override
    public TileEntity createNewTileEntity(final World world, final int metadata) {
        return new TileUniversalManaPool();
    }

    // ==================================================================
    // 外观：复用 Botania 创造池
    // ==================================================================

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(final int side, final int meta) {
        return ModBlocks.livingrock.getIcon(side, 0);
    }

    @Override
    public int getRenderType() {
        return LibRenderIDs.idPool;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isSideSolid(final IBlockAccess world, final int x, final int y, final int z,
        final ForgeDirection side) {
        return side == ForgeDirection.DOWN;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addCollisionBoxesToList(final World world, final int x, final int y, final int z,
        final AxisAlignedBB mask, final List list, final Entity collider) {
        final float f = 1F / 16F;
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, f, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, collider);
        setBlockBounds(0.0F, 0.0F, 0.0F, f, 0.5F, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, collider);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, f);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, collider);
        setBlockBounds(1.0F - f, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, collider);
        setBlockBounds(0.0F, 0.0F, 1.0F - f, 1.0F, 0.5F, 1.0F);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, collider);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.5F, 1.0F);
    }

    // ==================================================================
    // 放置归属 / 掉落
    // ==================================================================

    @Override
    public void onBlockPlacedBy(final World world, final int x, final int y, final int z, final EntityLivingBase placer,
        final ItemStack stack) {
        if (world.isRemote) return;
        final TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileUniversalManaPool) {
            final String owner;
            if (placer instanceof EntityPlayer) {
                owner = ((EntityPlayer) placer).getUniqueID()
                    .toString();
            } else {
                owner = "";
            }
            ((TileUniversalManaPool) tile).setOwner(owner);
        }
    }

    @Override
    public int damageDropped(final int metadata) {
        return 1;
    }

    @Override
    public ArrayList<ItemStack> getDrops(final World world, final int x, final int y, final int z, final int metadata,
        final int fortune) {
        final ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(new ItemStack(this, 1, 1));
        return drops;
    }

    @Override
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public void getSubBlocks(final Item item, final CreativeTabs tab, final List list) {
        list.add(new ItemStack(item, 1, 1));
    }

    // ==================================================================
    // 交互：注入 / 比较器 / 魔杖
    // ==================================================================

    @Override
    public void onEntityCollidedWithBlock(final World world, final int x, final int y, final int z,
        final Entity collider) {
        if (!(collider instanceof EntityItem)) return;
        final TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileUniversalManaPool
            && ((TileUniversalManaPool) tile).collideEntityItem((EntityItem) collider)) {
            VanillaPacketDispatcher.dispatchTEToNearbyPlayers(world, x, y, z);
        }
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(final World world, final int x, final int y, final int z, final int side) {
        final TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileUniversalManaPool ? ((TileUniversalManaPool) tile).getComparatorOutput() : 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderHUD(final Minecraft mc, final ScaledResolution res, final World world, final int x, final int y,
        final int z) {
        final TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileUniversalManaPool) ((TileUniversalManaPool) tile).renderHUD(mc, res);
    }

    @Override
    public boolean onUsedByWand(final EntityPlayer player, final ItemStack stack, final World world, final int x,
        final int y, final int z, final int side) {
        final TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileUniversalManaPool) {
            ((TileUniversalManaPool) tile).onWanded(player, stack);
            return true;
        }
        return false;
    }
}
