package elinarcurios.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import thaumcraft.api.ThaumcraftApiHelper;

/**
 * TC4 的 {@link ThaumcraftApiHelper#cullTags} 会在物品 aspect 种类 &gt; 6 时，按权重裁到只剩 6 种
 * ——这是「物品 aspect 最多 6 种」的硬上限。
 *
 * <p>
 * 芷若 2026-11-29 拍板：无差别 buff 所有物品——把 6 这个常量改成 {@link Integer#MAX_VALUE}，
 * 让所有物品都保留完整 aspect 列表（混沌之源 70 种才能全进魔导透镜 / 坩埚 / 源质冶炼厂）。
 *
 * <p>
 * 用 {@link ModifyConstant} 而不是 Overwrite：只改比较常量，cullTags 原有的复制 / 去 null 逻辑保留。
 */
@Mixin(value = ThaumcraftApiHelper.class, remap = false)
public class MixinThaumcraftApiHelper {

    @ModifyConstant(method = "cullTags", constant = @Constant(intValue = 6))
    private static int elinar$noAspectCullLimit(final int original) {
        return Integer.MAX_VALUE;
    }
}
