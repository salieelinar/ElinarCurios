package elinarcurios.recipe;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.FMLLog;
import elinarcurios.item.ItemChaosOrigin;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.TierEU;
import gregtech.api.recipe.RecipeMaps;

/**
 * 混沌之源的合成：9 个原版龙蛋 → 1 个混沌之源（格雷压缩机配方）。
 *
 * <p>
 * 配方参数由芷若 2026-11-29 拍板：<b>UV 电压等级、加工时间 60 秒</b>（1200 tick）。
 * 走 {@code RecipeMaps.compressorRecipes}，所有能执行压缩配方且电压达到 UV 的机器
 * （如 GT++ 的工业压缩机）都能跑；单方块压缩机（LV-HV）会因电压不足跑不了，属 GT 正常规则。
 *
 * <p>
 * 本类只在 {@code Loader.isModLoaded("gregtech")} 时由 CommonProxy 调用，类加载即意味着
 * GT5U 存在（同 FresnelLensRecipes 的调用点守卫模式）。
 */
public final class ChaosOriginRecipes {

    private ChaosOriginRecipes() {}

    public static void register() {
        if (ItemChaosOrigin.instance == null) {
            FMLLog.warning("[ElinarCurios] chaos origin item missing - its compressor recipe skipped");
            return;
        }
        GTValues.RA.stdBuilder()
            .itemInputs(new ItemStack(Blocks.dragon_egg, 9))
            .itemOutputs(new ItemStack(ItemChaosOrigin.instance, 1))
            .duration(1200)
            .eut(TierEU.RECIPE_UV)
            .addTo(RecipeMaps.compressorRecipes);
    }
}
