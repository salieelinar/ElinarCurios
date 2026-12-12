package elinarcurios.recipe;

import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.registry.GameRegistry;
import elinarcurios.machine.ElinarMachines;
import ggfab.GGItemList;
import gregtech.api.enums.ItemList;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;

public final class HighTierAssemblyLineRecipes {

    private HighTierAssemblyLineRecipes() {}

    public static void register() {
        final IMetaTileEntity mte = ElinarMachines.getHighTierAssemblyLine();
        if (mte == null) {
            FMLLog.warning("[ElinarCurios] high-tier assembly line missing - its recipe skipped");
            return;
        }

        if (!ItemList.Machine_Multi_Assemblyline.hasBeenSet() || !GGItemList.AdvAssLine.hasBeenSet()) {
            FMLLog.warning("[ElinarCurios] missing assembly line ingredient - high-tier assembly line recipe skipped");
            return;
        }

        GameRegistry.addRecipe(
            mte.getStackForm(1),
            "ABA",
            "BAB",
            "ABA",
            'A',
            GGItemList.AdvAssLine.get(1),
            'B',
            ItemList.Machine_Multi_Assemblyline.get(1));
    }
}
