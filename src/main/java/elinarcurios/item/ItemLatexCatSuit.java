package elinarcurios.item;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.ElinarCurios;
import elinarcurios.client.model.ModelCatSuit;
import elinarcurios.common.Reference;

public final class ItemLatexCatSuit extends ItemArmor {

    private ItemLatexCatSuit(int slot, String name) {
        super(ArmorMaterial.DIAMOND, 0, slot);
        setUnlocalizedName(Reference.MOD_ID + "." + name);
        setTextureName(Reference.MOD_ID + ":" + name);
        setCreativeTab(ElinarCurios.creativeTab);
    }

    public static void register() {
        String[] pieces = { "helmet", "chestplate", "leggings", "boots" };
        for (int i = 0; i < pieces.length; i++) {
            String name = "latex_cat_suit_" + pieces[i];
            Item armor = new ItemLatexCatSuit(i, name);
            GameRegistry.registerItem(armor, name);
            Item original = GameRegistry.findItem(Reference.MOD_ID, "cat_suit_" + pieces[i]);
            GameRegistry.addShapelessRecipe(new ItemStack(armor), new ItemStack(original), Items.slime_ball);
        }
    }

    /** Keep the original registry names and recipes so existing armor upgrades in place. */
    public static boolean fullSet(EntityPlayer player) {
        for (int slot = 0; slot < 4; slot++) {
            ItemStack stack = player.getCurrentArmor(3 - slot);
            if (stack == null || stack.stackSize <= 0
                || !(stack.getItem() instanceof ItemLatexCatSuit)
                || ((ItemLatexCatSuit) stack.getItem()).armorType != slot) return false;
        }
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public ModelBiped getArmorModel(EntityLivingBase wearer, ItemStack stack, int slot) {
        return ModelCatSuit.forWearer(armorType, wearer);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public String getArmorTexture(ItemStack stack, Entity wearer, int slot, String type) {
        return Reference.MOD_ID + ":textures/models/cat_suit.png";
    }
}
