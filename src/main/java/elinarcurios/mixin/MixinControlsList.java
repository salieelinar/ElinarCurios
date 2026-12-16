package elinarcurios.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiKeyBindingList;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.renderer.Tessellator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import elinarcurios.client.ControlsDecoration;

/** Draw below the buttons, after GuiSlot has applied scrolling and selected the visible rows. */
@Mixin(GuiListExtended.class)
public abstract class MixinControlsList extends GuiSlot {

    protected MixinControlsList(Minecraft mc, int width, int height, int top, int bottom, int slotHeight) {
        super(mc, width, height, top, bottom, slotHeight);
    }

    @Inject(method = "drawSlot", at = @At("HEAD"), cancellable = true, require = 0)
    private void elinarcurios$decorate(int index, int x, int y, int rowHeight, Tessellator tessellator, int mouseX,
        int mouseY, CallbackInfo ci) {
        if (!((Object) this instanceof GuiKeyBindingList)) return;
        GuiListExtended list = (GuiListExtended) (Object) this;
        if (ControlsDecoration.draw(list, index, getSize(), x, y, rowHeight, top, bottom, getScrollBarX())) {
            ci.cancel();
        }
    }
}
