package elinarcurios.compat;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.FMLLog;
import elinarcurios.item.ItemChaosOrigin;
import thaumcraft.api.ThaumcraftApi;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.api.aspects.AspectList;

/**
 * 混沌之源的源质注册：把 GTNH 里所有已注册 aspect（动态取，芷若口径 70 种）各
 * {@link #AMOUNT_PER_ASPECT} 挂到物品上。
 *
 * <p>
 * <b>为什么必须由主类的 @Mod.EventHandler 调、不能用 @SubscribeEvent：</b>1.7.10 的
 * {@code FMLLoadCompleteEvent} 是 FML 加载状态事件（{@code FMLEvent}），不是 Forge 事件总线上的
 * {@code Event} 子类——{@code FMLCommonHandler.instance().bus().register()} + {@code @SubscribeEvent}
 * 会在注册时直接抛 IllegalArgumentException（2026-11-29 实测崩溃，客户端启动阶段）。
 * 只能在 {@code @Mod} 类里用 {@code @Mod.EventHandler} 接。
 *
 * <p>
 * 读取方（MessTech 的小型源质冶炼厂 / GoodGenerator 的 LES / TC4 源质炉 / 魔导透镜）都用
 * {@code ThaumcraftCraftingManager.getObjectTags} + {@code getBonusTags} 读物品 aspect；TC4 的
 * {@code getBonusTags} 末尾会调 {@code ThaumcraftApiHelper.cullTags} 把 &gt;6 种裁到 6 种，
 * 由 {@code MixinThaumcraftApiHelper} 解除。
 *
 * <p>
 * 注意：Thaumcraft4Tweaks 的 objectTag 模块把 {@code getObjectTags} 换成了自己的实现，
 * 只要有任何一种 aspect 的 amount &gt; 64，就把整张表每种都截断到 64——所以这里直接按 64 写。
 *
 * <p>
 * 类加载守卫：本类引用 TC 类型，只允许在调用点 {@code Loader.isModLoaded("Thaumcraft")}
 * 之后加载（见 {@code ElinarCurios#loadComplete}），无 TC 环境不会被加载。
 */
public final class ChaosOriginAspects {

    /** 每种源质的数量（芷若 2026-11-29 拍板：64，匹配 TC4Tweaks 的截断上限）。 */
    public static final int AMOUNT_PER_ASPECT = 64;

    private ChaosOriginAspects() {}

    /** 由 {@code ElinarCurios#loadComplete(FMLLoadCompleteEvent)} 调用（仅 TC 环境）。 */
    public static void registerAll() {
        if (ItemChaosOrigin.instance == null) {
            FMLLog.warning("[ElinarCurios] chaos origin item missing - aspect registration skipped");
            return;
        }
        final AspectList all = new AspectList();
        for (Aspect aspect : Aspect.aspects.values()) {
            if (aspect != null) {
                all.add(aspect, AMOUNT_PER_ASPECT);
            }
        }
        ThaumcraftApi.registerObjectTag(new ItemStack(ItemChaosOrigin.instance), all);
    }
}
