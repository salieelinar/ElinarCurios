package elinarcurios.client;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.block.BlockUniversalManaPool;
import elinarcurios.client.model.ModelUniversalManaPool;
import elinarcurios.tile.TileUniversalManaPool;
import vazkii.botania.api.mana.IPoolOverlayProvider;
import vazkii.botania.client.core.handler.MultiblockRenderHandler;
import vazkii.botania.client.core.helper.RenderHelper;
import vazkii.botania.client.core.helper.ShaderHelper;
import vazkii.botania.common.block.mana.BlockPool;
import vazkii.botania.common.block.tile.mana.TilePool;

@SideOnly(Side.CLIENT)
public final class RenderUniversalManaPool extends TileEntitySpecialRenderer implements ISimpleBlockRenderingHandler {

    private static final ResourceLocation POOL_TEXTURE = new ResourceLocation(
        "botania", "textures/model/dilutedPool.png");
    private static final float LIQUID_INSET = 1.0F / 16.0F;
    private static final float EMPTY_SURFACE = 0.07F;
    private static final float LIQUID_RANGE = 0.4F;

    private final ModelUniversalManaPool model = new ModelUniversalManaPool();

    public static void register() {
        final RenderUniversalManaPool renderer = new RenderUniversalManaPool();
        BlockUniversalManaPool.renderId = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(renderer);
        ClientRegistry.bindTileEntitySpecialRenderer(TileUniversalManaPool.class, renderer);
    }

    @Override
    public void renderTileEntityAt(final TileEntity tile, final double x, final double y, final double z,
        final float partialTicks) {
        final TileUniversalManaPool pool = (TileUniversalManaPool) tile;
        final int capacity = pool.manaCap == -1 ? TilePool.MAX_MANA : pool.manaCap;
        final float fill = (float) pool.getCurrentMana() / capacity;
        renderPool(pool, x, y, z, fill, partialTicks);
    }

    @Override
    public void renderInventoryBlock(final Block block, final int metadata, final int modelId,
        final RenderBlocks renderer) {
        renderPool(null, -0.5, -0.5, -0.5, metadata == 1 ? 1.0F : 0.0F, 0);
    }

    private void renderPool(final TileUniversalManaPool pool, final double x, final double y, final double z,
        final float fill, final float partialTicks) {
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glTranslated(x, y, z);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            final float alpha = MultiblockRenderHandler.rendering ? 0.6F : 1.0F;
            GL11.glColor4f(1, 1, 1, alpha);
            bindPoolTexture(POOL_TEXTURE);
            model.render();

            bindPoolTexture(TextureMap.locationBlocksTexture);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            if (pool != null) renderCatalystOverlay(pool, partialTicks, alpha);
            if (fill > 0) {
                GL11.glColor4f(1, 1, 1, alpha);
                ShaderHelper.useShader(ShaderHelper.manaPool);
                try {
                    renderSurface(BlockPool.manaIcon, LIQUID_INSET, EMPTY_SURFACE + LIQUID_RANGE * fill);
                } finally {
                    ShaderHelper.releaseShader();
                }
            }
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private static void bindPoolTexture(final ResourceLocation texture) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture);
    }

    private static void renderCatalystOverlay(final TileUniversalManaPool pool, final float partialTicks,
        final float alpha) {
        final World world = pool.getWorldObj();
        if (world == null) return;
        final Block below = world.getBlock(pool.xCoord, pool.yCoord - 1, pool.zCoord);
        if (!(below instanceof IPoolOverlayProvider)) return;
        final IIcon overlay = ((IPoolOverlayProvider) below).getIcon(world, pool.xCoord, pool.yCoord - 1, pool.zCoord);
        if (overlay == null) return;

        final float time = vazkii.botania.client.core.handler.ClientTickHandler.ticksInGame + partialTicks;
        final float pulse = (float) ((Math.sin(time / 20.0) + 1.0) * 0.3 + 0.2);
        GL11.glColor4f(1, 1, 1, alpha * pulse);
        renderSurface(overlay, 0, EMPTY_SURFACE);
    }

    private static void renderSurface(final IIcon icon, final float inset, final float height) {
        final float scale = (1.0F - 2.0F * inset) / 16.0F;
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(inset, height, inset);
            GL11.glRotatef(90, 1, 0, 0);
            GL11.glScalef(scale, scale, scale);
            RenderHelper.renderIcon(0, 0, icon, 16, 16, 240);
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean renderWorldBlock(final IBlockAccess world, final int x, final int y, final int z,
        final Block block, final int modelId, final RenderBlocks renderer) {
        return false;
    }

    @Override
    public boolean shouldRender3DInInventory(final int modelId) {
        return true;
    }

    @Override
    public int getRenderId() {
        return BlockUniversalManaPool.renderId;
    }
}
