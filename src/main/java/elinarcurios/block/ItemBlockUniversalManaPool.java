package elinarcurios.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

/**
 * 寰宇魔法池的物品形态：名称/贴图走方块，tooltip 只有一句定场诗（芷若 2026-11-29 口径）。
 */
public class ItemBlockUniversalManaPool extends ItemBlock {

    public ItemBlockUniversalManaPool(final Block block) {
        super(block);
        setMaxStackSize(64);
    }

    @Override
    public String getUnlocalizedName(final ItemStack stack) {
        return "tile.universalManaPool";
    }

    @Override
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public void addInformation(final ItemStack stack, final EntityPlayer player, final List lines,
        final boolean advanced) {
        lines.add(StatCollector.translateToLocal("tile.universalManaPool.tooltip.flavor"));
    }
}
