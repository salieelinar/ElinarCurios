package elinarcurios.client.model;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.AdvancedModelLoader;
import net.minecraftforge.client.model.IModelCustom;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.common.Reference;

/** Meshes authored in the local coordinates of the vanilla biped joints. */
@SideOnly(Side.CLIENT)
public final class ModelCatSuit extends ModelBiped {

    private static final ResourceLocation GEOMETRY = new ResourceLocation(Reference.MOD_ID, "models/cat_suit.obj");
    private static final ModelCatSuit[] SLOTS = new ModelCatSuit[4];
    private static final ModelCatSuit[] LATEX_SLOTS = new ModelCatSuit[4];
    private static boolean latexAvailable;
    private static IModelCustom mesh;
    private final boolean latex;

    private final List<FittedPart> fittedParts = new ArrayList<>();
    private final boolean fittedHip;
    private LatexSuitHip hip;

    public static boolean hasLatexModel() {
        return latexAvailable;
    }

    public static void reloadLatex(IResourceManager resources) {
        latexAvailable = false;
        for (ModelCatSuit model : LATEX_SLOTS) {
            if (model == null) continue;
            model.hip = null;
            for (FittedPart part : model.fittedParts) part.geometry = null;
        }
        try {
            requireResource(resources, new ResourceLocation(Reference.MOD_ID, "textures/models/latex_cat_suit.png"));
            requireResource(resources, LatexSuitHip.FILE);
            for (int slot = 0; slot < LATEX_SLOTS.length; slot++) {
                if (LATEX_SLOTS[slot] == null) LATEX_SLOTS[slot] = new ModelCatSuit(slot, true);
                for (FittedPart part : LATEX_SLOTS[slot].fittedParts) requireResource(resources, part.file);
            }
            latexAvailable = true;
        } catch (IOException missingResource) {
            // An absent or incomplete pack uses the ordinary suit in every armor slot.
        }
    }

    private static void requireResource(IResourceManager resources, ResourceLocation file) throws IOException {
        try (InputStream stream = resources.getResource(file)
            .getInputStream()) {
            // Only check availability on reload. Decode geometry when the piece is worn.
        }
    }

    private ModelCatSuit(final int slot, final boolean latex) {
        this.latex = latex;
        this.fittedHip = latex && slot == 2;
        if (slot == 0) {
            attach(bipedHead, "Helmet");
            if (latex) attach(bipedHead, "Visor");
        }
        if (slot == 1) {
            attach(bipedBody, "Torso");
            attach(bipedRightArm, "RightSleeve");
            attach(bipedLeftArm, "LeftSleeve");
        }
        if (slot == 2) {
            if (latex) bipedBody.cubeList.clear();
            attach(bipedRightLeg, "RightThigh");
            attach(bipedLeftLeg, "LeftThigh");
        }
        if (slot == 3) {
            attach(bipedRightLeg, "RightBoot");
            attach(bipedLeftLeg, "LeftBoot");
        }
        bipedHead.showModel = slot == 0;
        bipedHeadwear.showModel = false;
        bipedBody.showModel = slot == 1 || (latex && slot == 2);
        bipedRightArm.showModel = bipedLeftArm.showModel = slot == 1;
        bipedRightLeg.showModel = bipedLeftLeg.showModel = slot >= 2;
    }

    public static ModelBiped forWearer(final int slot, final EntityLivingBase wearer) {
        return forWearer(slot, wearer, false);
    }

    public static ModelBiped forWearer(final int slot, final EntityLivingBase wearer, final boolean latex) {
        final ModelCatSuit[] slots = latex ? LATEX_SLOTS : SLOTS;
        if (slots[slot] == null) slots[slot] = new ModelCatSuit(slot, latex);
        final ModelCatSuit model = slots[slot];
        model.isSneak = wearer.isSneaking();
        model.heldItemLeft = 0;
        model.heldItemRight = wearer.getHeldItem() == null ? 0 : 1;
        model.aimedBow = false;
        if (wearer instanceof EntityPlayer) {
            final ItemStack active = ((EntityPlayer) wearer).getItemInUse();
            if (active != null) {
                final EnumAction action = active.getItemUseAction();
                if (action == EnumAction.block) model.heldItemRight = 3;
                model.aimedBow = action == EnumAction.bow;
            }
        }
        return model;
    }

    @Override
    public void render(Entity entity, float swing, float amount, float time, float yaw, float pitch, float scale) {
        if (!latex) {
            super.render(entity, swing, amount, time, yaw, pitch, scale);
            return;
        }
        setRotationAngles(swing, amount, time, yaw, pitch, scale, entity);
        for (FittedPart part : fittedParts) {
            part.render(scale, isChild, part.joint == bipedHead);
        }
        if (fittedHip && bipedBody.showModel && !bipedBody.isHidden) {
            if (hip == null) hip = new LatexSuitHip();
            hip.render(this, scale);
        }
    }

    private void attach(final ModelRenderer joint, final String group) {
        joint.cubeList.clear();
        if (latex) fittedParts.add(new FittedPart(joint, group));
        else joint.addChild(new MeshPart(this, group));
    }

    /** Render indexed geometry in the armor pass, outside vanilla display-list compilation. */
    private static final class FittedPart {

        final ModelRenderer joint;
        final ResourceLocation file;
        final boolean visor;
        WearableMesh geometry;

        FittedPart(ModelRenderer joint, String group) {
            this.joint = joint;
            file = new ResourceLocation(Reference.MOD_ID, "models/latex_cat_suit/" + group + ".mesh.gz");
            visor = "Visor".equals(group);
        }

        void render(float scale, boolean child, boolean head) {
            if (!joint.showModel || joint.isHidden) return;
            if (geometry == null) geometry = WearableMesh.load(file);
            GL11.glPushMatrix();
            try {
                if (child) {
                    float size = head ? .75f : .5f;
                    GL11.glScalef(size, size, size);
                    GL11.glTranslatef(0, (head ? 16 : 24) * scale, 0);
                }
                GL11.glTranslatef(joint.offsetX, joint.offsetY, joint.offsetZ);
                joint.postRender(scale);
                GL11.glScalef(scale, scale, scale);
                geometry.draw(visor);
            } finally {
                GL11.glPopMatrix();
            }
        }
    }

    private static final class MeshPart extends ModelRenderer {

        private final String group;
        private int displayList;

        private MeshPart(final ModelCatSuit model, final String group) {
            super(model);
            this.group = group;
        }

        @Override
        public void render(final float scale) {
            if (displayList == 0) {
                if (mesh == null) mesh = AdvancedModelLoader.loadModel(GEOMETRY);
                final int list = GLAllocation.generateDisplayLists(1);
                GL11.glNewList(list, GL11.GL_COMPILE);
                try {
                    mesh.renderPart(group);
                } finally {
                    GL11.glEndList();
                }
                displayList = list;
            }
            GL11.glPushMatrix();
            try {
                GL11.glScalef(scale, scale, scale);
                GL11.glCallList(displayList);
            } finally {
                GL11.glPopMatrix();
            }
        }
    }
}
