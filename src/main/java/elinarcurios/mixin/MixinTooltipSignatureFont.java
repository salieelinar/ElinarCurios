package elinarcurios.mixin;

import net.minecraft.client.gui.FontRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import elinarcurios.client.TooltipSignature;

/** Measure and draw the same badge in vanilla tooltips, NEI and the backpack overlay. */
@Mixin(value = FontRenderer.class, priority = 2000)
public abstract class MixinTooltipSignatureFont {

    @Inject(method = "getStringWidth", at = @At("HEAD"), cancellable = true, order = 900)
    private void elinarcurios$signatureWidth(String text, CallbackInfoReturnable<Integer> result) {
        if (TooltipSignature.matches(text)) result.setReturnValue(TooltipSignature.width((FontRenderer) (Object) this));
    }

    @Inject(method = "drawString(Ljava/lang/String;IIIZ)I", at = @At("HEAD"), cancellable = true, order = 900)
    private void elinarcurios$drawSignature(String text, int x, int y, int color, boolean shadow,
        CallbackInfoReturnable<Integer> result) {
        if (TooltipSignature.matches(text)) {
            result.setReturnValue(TooltipSignature.draw((FontRenderer) (Object) this, x, y, color, shadow));
        }
    }
}
