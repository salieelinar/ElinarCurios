package elinarcurios.client.model;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GLAllocation;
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
    private static IModelCustom mesh;

    private ModelCatSuit(final int slot) {
        if (slot == 0) {
            attach(bipedHead, "Helmet");
        }
        if (slot == 1) {
            attach(bipedBody, "Torso");
            attach(bipedRightArm, "RightSleeve");
            attach(bipedLeftArm, "LeftSleeve");
        }
        if (slot == 2) {
            attach(bipedRightLeg, "RightThigh");
            attach(bipedLeftLeg, "LeftThigh");
        }
        if (slot == 3) {
            attach(bipedRightLeg, "RightBoot");
            attach(bipedLeftLeg, "LeftBoot");
        }
        bipedHead.showModel = slot == 0;
        bipedHeadwear.showModel = false;
        bipedBody.showModel = slot == 1;
        bipedRightArm.showModel = bipedLeftArm.showModel = slot == 1;
        bipedRightLeg.showModel = bipedLeftLeg.showModel = slot >= 2;
    }

    public static ModelBiped forWearer(final int slot, final EntityLivingBase wearer) {
        if (SLOTS[slot] == null) SLOTS[slot] = new ModelCatSuit(slot);
        final ModelCatSuit model = SLOTS[slot];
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

    private void attach(final ModelRenderer joint, final String group) {
        joint.cubeList.clear();
        joint.addChild(new MeshPart(this, group));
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
