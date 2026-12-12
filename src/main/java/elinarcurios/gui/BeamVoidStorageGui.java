package elinarcurios.gui;

import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.sizer.Unit;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.machine.MTEBeamVoidStorage;

/** A read-only panel. The server still owns all particle counts and hatch bindings. */
public final class BeamVoidStorageGui extends ModularPanel {

    private final LongSyncValue[] counts = new LongSyncValue[MTEBeamVoidStorage.PARTICLE_COUNT];
    private final IntSyncValue inputs;
    private final IntSyncValue outputs;

    @SideOnly(Side.CLIENT)
    private BeamVoidStorageRenderer renderer;

    public BeamVoidStorageGui(MTEBeamVoidStorage storage) {
        super("elinarBeamVoidStorage");
        for (int i = 0; i < counts.length; i++) {
            final int id = i;
            counts[i] = new LongSyncValue(() -> storage.getCount(id));
        }
        inputs = new IntSyncValue(() -> storage.countBoundHatches(true));
        outputs = new IntSyncValue(() -> storage.countBoundHatches(false));

        // Size the actual panel (including its NEI exclusion area) on each GUI resize.
        width(() -> Math.floor(BeamVoidDisplay.WIDTH * fit()), Unit.Measure.PIXEL);
        height(() -> Math.floor(BeamVoidDisplay.HEIGHT * fit()), Unit.Measure.PIXEL);
        disableThemeBackground(true);
        disableHoverThemeBackground(true);
    }

    private double fit() {
        if (!isValid()) return 1D;
        return BeamVoidDisplay.scale(getParentArea().w(), getParentArea().h());
    }

    public ModularPanel build(PosGuiData guiData, PanelSyncManager syncManager, UISettings uiSettings) {
        for (int i = 0; i < counts.length; i++) {
            syncManager.syncValue("beamVoidCount" + i, counts[i]);
        }
        syncManager.syncValue("beamVoidInputs", inputs);
        syncManager.syncValue("beamVoidOutputs", outputs);
        return this;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> theme) {
        if (renderer == null) renderer = new BeamVoidStorageRenderer(counts.length);
        renderer.draw(
            getArea().w(),
            getArea().h(),
            context.getMouseX(),
            context.getMouseY(),
            counts,
            inputs.getIntValue(),
            outputs.getIntValue());
    }
}
