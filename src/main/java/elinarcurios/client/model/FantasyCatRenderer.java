package elinarcurios.client.model;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.IItemRenderer.ItemRenderType;
import net.minecraftforge.client.IItemRenderer.ItemRendererHelper;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.client.BackRenderHandler;
import elinarcurios.common.Reference;
import elinarcurios.item.ItemLatexCatSuit;
import elinarcurios.util.CatAppearance;

/** One pass for the complete player, including the suit-specific pack and hair. */
@SideOnly(Side.CLIENT)
public final class FantasyCatRenderer {

    private static final ResourceLocation PALETTE = new ResourceLocation(
        Reference.MOD_ID,
        "textures/models/fantasy_cat.png");
    private static final String[] LIMBS = { "ArmL", "ArmR", "LegL", "LegR" };
    private static final FantasyCatRenderer[] MODELS = new FantasyCatRenderer[2];
    private static final boolean[] FAILED = new boolean[2];
    private final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
    private final Map<String, FantasyPart> parts = new HashMap<>();
    private final FantasyPose pose;
    private final boolean stellar;

    private FantasyCatRenderer(boolean stellar) throws IOException {
        this.stellar = stellar;
        pose = new FantasyPose(stellar);
        String file = stellar ? "stellar" : "swim";
        String path = "/assets/" + Reference.MOD_ID + "/models/fantasy_cat/" + file + ".mesh.gz";
        InputStream data = FantasyCatRenderer.class.getResourceAsStream(path);
        if (data == null) throw new IOException("Missing " + path);
        try (InputStream source = data;
            DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(source), 65536))) {
            if (in.readInt() != 0x43415431) throw new IOException("Expected CAT1");
            int count = in.readInt();
            if (count != (stellar ? 23 : 20)) throw new IOException("Wrong part count");
            for (float[] pivot : pose.pivot) {
                for (int i = 0; i < 3; i++) pivot[i] = in.readFloat();
            }
            for (int i = 0; i < count; i++) {
                FantasyPart part = new FantasyPart(in);
                if (parts.put(part.name, part) != null) throw new IOException("Duplicate " + part.name);
            }
            if (in.read() != -1) throw new IOException("Unexpected trailing data");
        }
    }

    private static FantasyCatRenderer model(int appearance) {
        int index = CatAppearance.stellar(appearance) ? 1 : 0;
        if (!FAILED[index] && MODELS[index] == null) {
            try {
                MODELS[index] = new FantasyCatRenderer(index == 1);
            } catch (IOException error) {
                FAILED[index] = true;
                FMLLog.warning("ElinarCurios: cannot load built-in cat model: %s", error);
            }
        }
        return MODELS[index];
    }

    public static boolean active(EntityPlayer player) {
        return ItemLatexCatSuit.fullSet(player) && model(BackRenderHandler.appearance(player)) != null;
    }

    public static boolean replaces(EntityPlayer player, ModelBiped biped) {
        if (!ItemLatexCatSuit.fullSet(player)) return false;
        Object renderer = RenderManager.instance.getEntityRenderObject(player);
        return renderer instanceof RenderPlayer && ((RenderPlayer) renderer).modelBipedMain == biped
            && model(BackRenderHandler.appearance(player)) != null;
    }

    public static void draw(EntityPlayer player, ModelBiped biped, float scale) {
        int appearance = BackRenderHandler.appearance(player);
        FantasyCatRenderer renderer = model(appearance);
        if (renderer == null) return;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_NORMALIZE);
            GL11.glScalef(scale, scale, scale);
            renderer.prepare(biped, appearance);
            renderer.drawParts(appearance, player.worldObj.getTotalWorldTime());
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private String suffix(int appearance) {
        return stellar || CatAppearance.paws(appearance) ? "" : "Plain";
    }

    private void prepare(ModelBiped biped, int appearance) {
        pose.update(biped);
        if (!biped.isRiding) {
            String suffix = suffix(appearance);
            float left = parts.get("LegL" + suffix)
                .sole(pose.matrix[FantasyPose.LEFT_LEG]);
            float right = parts.get("LegR" + suffix)
                .sole(pose.matrix[FantasyPose.RIGHT_LEG]);
            pose.ground(Math.max(left, right));
        }
    }

    private void part(String name) {
        parts.get(name)
            .render(pose, matrix, 0);
    }

    private void drawParts(int appearance, long ticks) {
        boolean pack = CatAppearance.showPack(appearance);
        int helmet = stellar ? CatAppearance.helmet(appearance) : 0;
        Minecraft mc = Minecraft.getMinecraft();
        mc.renderEngine.bindTexture(PALETTE);
        part("Body");
        if (stellar) {
            part("Zipper");
            part("CollarZip");
        }
        for (String limb : LIMBS) part(limb + suffix(appearance));
        part("Face");
        part("Eyes");
        part("Halo");
        if (helmet == 0) {
            part("Ears");
            part("Hair");
            part(pack ? "PackTail" : "Tail");
        } else {
            part("Hood");
            part("HoodHair");
            if (helmet != 3) part("Shell");
            if (helmet == 2) part("Dark");
        }
        if (pack) {
            part("Harness");
            part("Pack");
            mc.renderEngine.bindTexture(ModelBackpack.SHELL);
            part("Print");
            parts.get("Window")
                .render(pose, matrix, ticks);
        }
        if (helmet == 1) {
            mc.renderEngine.bindTexture(PALETTE);
            part("Clear");
        }
    }

    /** Use the mesh's live right-arm transform. Preserve vanilla's item rotations and scale. */
    public static boolean attachItem(EntityPlayer player, ModelBiped biped, float scale) {
        if (!replaces(player, biped)) return false;
        int appearance = BackRenderHandler.appearance(player);
        FantasyCatRenderer rig = model(appearance);
        if (rig == null) return false;
        rig.prepare(biped, appearance);
        rig.grip(appearance, scale, player.getHeldItem());
        return true;
    }

    private void grip(int appearance, float scale, ItemStack stack) {
        float[] arm = pose.matrix[FantasyPose.RIGHT_ARM];
        FloatBuffer buffer = matrix;
        buffer.clear();
        buffer.put(arm);
        for (int i = 12; i < 15; i++) buffer.put(i, arm[i] * scale);
        buffer.flip();
        GL11.glMultMatrix(buffer);
        // Palm centres in the approved bind mesh. RenderPlayer adds (-1,7,1)
        // immediately after postRender, so subtract that offset exactly once.
        boolean paws = CatAppearance.paws(appearance);
        float x = stellar ? -.355F : paws ? -.295F : -.286F;
        float y = stellar ? .765F : paws ? .655F : .654F;
        float z = stellar ? .003F : paws ? .044F : .012F;
        GL11.glTranslatef((16 * x + 1) * scale, (24 - 16 * y - 7) * scale, (-16 * z - 1) * scale);
        if (stack == null) return;

        // RenderPlayer then offsets each item class differently. Put the handle
        // or near edge at the palm instead of treating the sprite origin as a grip.
        Item item = stack.getItem();
        IItemRenderer custom = MinecraftForgeClient.getItemRenderer(stack, ItemRenderType.EQUIPPED);
        boolean cube = custom != null
            && custom.shouldUseRenderHelper(ItemRenderType.EQUIPPED, stack, ItemRendererHelper.BLOCK_3D);
        if (item instanceof ItemBlock) {
            Block block = Block.getBlockFromItem(item);
            cube |= RenderBlocks.renderItemIn3d(block.getRenderType());
        }
        if (cube) {
            GL11.glTranslatef(0, -2 * scale, 1.5F * scale);
            return;
        }
        if (item == Items.bow) {
            GL11.glTranslatef(0, 0, scale);
            return;
        }
        boolean centered = custom != null
            && custom.shouldUseRenderHelper(ItemRenderType.EQUIPPED, stack, ItemRendererHelper.EQUIPPED_BLOCK);
        if (centered) {
            // Forge's centered grip, including the Celestial Wand.
            if (item.isFull3D()) GL11.glTranslatef(0, -3 * scale, 0);
            else GL11.glTranslatef(-4 * scale, -3 * scale, 3 * scale);
        } else if (item.isFull3D()) {
            GL11.glTranslatef(.375F * scale, -2 * scale, -.25F * scale);
        } else {
            GL11.glTranslatef(0, -1.625F * scale, 2.75F * scale);
        }
    }
}
