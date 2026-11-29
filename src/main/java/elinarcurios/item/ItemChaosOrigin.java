package elinarcurios.item;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import elinarcurios.ElinarCurios;
import elinarcurios.common.Reference;

/**
 * 混沌之源 —— 9 个原版龙蛋压缩而成，蕴含全部源质。
 *
 * <p>
 * 物品本身只是载体：真正的「万能源质包」效果来自
 * {@code elinarcurios.compat.ChaosOriginAspects} 在 FMLLoadCompleteEvent 里给它注册的全部
 * aspect（GTNH 里所有已注册源质，芷若口径 70 种，每种 256）。
 *
 * <p>
 * 提炼入口是 GTNH 的「大型源质冶炼厂」（GoodGenerator 的
 * {@code MTELargeEssentiaSmeltery}，简称 LES）：它读物品 aspect 走
 * {@code ThaumcraftCraftingManager.getObjectTags}，没有 vis 上限。原版 TC4 源质炉
 * {@code TileAlchemyFurnace} 的 maxVis 写死 50，会直接拒绝 70×256=17920 vis，因此
 * 天然满足「只有后期多方块能用」。
 *
 * <p>
 * 2026-11-29 芷若拍板：图标用原版龙蛋图标 + 附魔的物品显示效果。
 */
public class ItemChaosOrigin extends Item {

    public static ItemChaosOrigin instance;

    public ItemChaosOrigin() {
        setUnlocalizedName("chaosOrigin");
        setTextureName(Reference.MOD_ID + ":chaos_origin");
        setCreativeTab(ElinarCurios.creativeTab);
        setMaxStackSize(64);
    }

    /** 附魔光效：1.7.10 的 ItemStack.hasEffect() 只调这个单参版本。 */
    @Override
    public boolean hasEffect(ItemStack stack) {
        return true;
    }
}
