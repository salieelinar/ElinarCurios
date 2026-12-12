package elinarcurios.client;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.INetHandler;
import net.minecraftforge.client.event.RenderPlayerEvent;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.client.model.ModelBackpack;
import elinarcurios.client.model.ModelCatSuit;
import elinarcurios.item.ItemLatexCatSuit;
import elinarcurios.util.BagUtils;

/** Renders the Infinite Backpack whenever it is equipped in the back slot. */
@SideOnly(Side.CLIENT)
public class BackRenderHandler implements IResourceManagerReloadListener {

    private static final ModelBackpack MODEL = new ModelBackpack();

    @Override
    public void onResourceManagerReload(IResourceManager resources) {
        MODEL.resetFittedModel();
        ModelCatSuit.reloadLatex(resources);
    }

    // Tracking updates may arrive before the remote entity spawns. Entity IDs belong to one connection.
    private static final Map<INetHandler, Set<Integer>> wornByConnection = new WeakHashMap<>();

    static synchronized void updateAppearance(INetHandler connection, int entityId, boolean worn) {
        if (worn) {
            wornByConnection.computeIfAbsent(connection, ignored -> new HashSet<>())
                .add(entityId);
        } else {
            Set<Integer> tracked = wornByConnection.get(connection);
            if (tracked != null) tracked.remove(entityId);
        }
    }

    private static synchronized boolean remoteWearsBag(INetHandler connection, int entityId) {
        Set<Integer> tracked = wornByConnection.get(connection);
        return tracked != null && tracked.contains(entityId);
    }

    @SubscribeEvent
    public void playerSpecialsRendering(final RenderPlayerEvent.Specials.Pre event) {
        final EntityPlayer player = event.entityPlayer;
        final Minecraft mc = Minecraft.getMinecraft();
        boolean worn = player == mc.thePlayer ? BagUtils.isWearingInfiniteBackpack(player)
            : remoteWearsBag(mc.getNetHandler(), player.getEntityId());
        if (!worn) return;

        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            if (player.isInvisible()) {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.15F);
                GL11.glDepthMask(false);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            }
            ItemStack chest = player.getCurrentArmor(2);
            MODEL.renderWorn(
                event.renderer.modelBipedMain.bipedBody,
                0.0625F,
                player.worldObj.getTotalWorldTime(),
                chest != null || player.getCurrentArmor(3) != null,
                chest != null && chest.getItem() instanceof ItemLatexCatSuit && ModelCatSuit.hasLatexModel());
        } finally {
            GL11.glPopAttrib();
        }
    }
}
