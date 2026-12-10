package elinarcurios.client;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.common.Reference;
import elinarcurios.machine.ElinarMachines;

/** Appends the client-side signature to our registered items and GregTech machine stacks. */
@SideOnly(Side.CLIENT)
public final class TooltipBadgeHandler {

    /** 客户端 preInit 调用一次。 */
    public static void register() {
        MinecraftForge.EVENT_BUS.register(new TooltipBadgeHandler());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onItemTooltip(final ItemTooltipEvent event) {
        if (!isElinarItem(event.itemStack)) return;
        event.toolTip.add(TooltipSignature.LINE);
    }

    /** 该物品是不是本 mod 的内容（自注册物品 / 本 mod 的 GT 机器）。 */
    private static boolean isElinarItem(final ItemStack stack) {
        if (stack == null) return false;
        final Item item = stack.getItem();
        if (item == null) return false;
        final GameRegistry.UniqueIdentifier id = GameRegistry.findUniqueIdentifierFor(item);
        if (id != null && Reference.MOD_ID.equals(id.modId)) return true;
        // GT 不在时机器本就不存在，直接放过。
        if (!Loader.isModLoaded("gregtech")) return false;
        return ElinarMachines.isOwnMachineStack(stack);
    }

    private TooltipBadgeHandler() {}
}
