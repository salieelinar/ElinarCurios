package elinarcurios.recipe;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.registry.GameRegistry;
import elinarcurios.block.BlockUniversalManaPool;
import elinarcurios.item.ItemChaosOrigin;
import vazkii.botania.common.block.ModBlocks;

/**
 * 寰宇魔法池：1 个普通魔力池 + 8 个混沌之源（九宫格中心放池子，四边/四角放混沌之源）。
 */
public final class UniversalManaPoolRecipes {

    public static void register() {
        if (BlockUniversalManaPool.instance == null || ItemChaosOrigin.instance == null) return;
        GameRegistry.addRecipe(
            new ItemStack(BlockUniversalManaPool.instance, 1, 1),
            "CCC",
            "CPC",
            "CCC",
            'C',
            new ItemStack(ItemChaosOrigin.instance),
            'P',
            new ItemStack(ModBlocks.pool, 1, 0));
    }

    private UniversalManaPoolRecipes() {}
}
