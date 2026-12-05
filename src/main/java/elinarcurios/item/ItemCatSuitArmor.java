package elinarcurios.item;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.ElinarCurios;
import elinarcurios.client.model.ModelCatSuit;
import elinarcurios.common.Reference;

public final class ItemCatSuitArmor extends ItemArmor {

    private ItemCatSuitArmor(final int slot, final String piece) {
        super(ArmorMaterial.DIAMOND, 0, slot);
        setUnlocalizedName(Reference.MOD_ID + ".cat_suit_" + piece);
        setTextureName(Reference.MOD_ID + ":cat_suit_" + piece);
        setCreativeTab(ElinarCurios.creativeTab);
    }

    public static void register() {
        registerPiece(0, "helmet", "DDD", "DLD");
        registerPiece(1, "chestplate", "DLD", "DDD", "DDD");
        registerPiece(2, "leggings", "DDD", "DLD", "D D");
        registerPiece(3, "boots", "D D", "DLD");
    }

    private static void registerPiece(final int slot, final String piece, final String... pattern) {
        final ItemCatSuitArmor armor = new ItemCatSuitArmor(slot, piece);
        GameRegistry.registerItem(armor, "cat_suit_" + piece);
        final Object[] recipe = new Object[pattern.length + 4];
        System.arraycopy(pattern, 0, recipe, 0, pattern.length);
        recipe[pattern.length] = 'D';
        recipe[pattern.length + 1] = Items.diamond;
        recipe[pattern.length + 2] = 'L';
        recipe[pattern.length + 3] = Items.leather;
        GameRegistry.addRecipe(new ItemStack(armor), recipe);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public ModelBiped getArmorModel(final EntityLivingBase wearer, final ItemStack stack, final int renderSlot) {
        return ModelCatSuit.forWearer(armorType, wearer);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public String getArmorTexture(final ItemStack stack, final Entity wearer, final int renderSlot, final String type) {
        return Reference.MOD_ID + ":textures/models/cat_suit.png";
    }
}
