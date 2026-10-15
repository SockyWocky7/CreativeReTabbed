package com.sockywocky.creativeretabbed.mixin.emi;

import java.util.List;
import java.util.function.Supplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.client.ViewerHighlight;
import com.sockywocky.creativeretabbed.compat.emi.EmiSidebarScroll;
import com.sockywocky.creativeretabbed.compat.emi.EmiSpaceExtras;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.runtime.EmiDrawContext;
import dev.emi.emi.screen.EmiScreenManager;

@Mixin(value = EmiScreenManager.ScreenSpace.class, remap = false)
public class EmiScreenSpaceMixin implements EmiSpaceExtras {

    // State
    @Unique
    private List<Bounds> creativeretabbed$exclusion = List.of();

    @Unique
    private final ViewerHighlight creativeretabbed$highlight = new ViewerHighlight();

    @Unique
    private ViewerHighlight.Cell creativeretabbed$pending;

    // Remember the exclusion zones
    @Inject(method = "<init>", at = @At("RETURN"))
    private void creativeretabbed$keepExclusion(int tx, int ty, int tw, int th, boolean rtl, List<Bounds> exclusion,
            Supplier<SidebarType> typeSupplier, boolean search, CallbackInfo ci) {
        creativeretabbed$exclusion = exclusion == null ? List.of() : List.copyOf(exclusion);
    }

    // Exclusion zone access
    @Override
    public List<Bounds> creativeretabbed$exclusion() {
        return creativeretabbed$exclusion;
    }

    // Render the scrolling index
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$scrollingIndex(EmiDrawContext context, int mouseX, int mouseY, float delta,
            int startIndex, CallbackInfo ci) {
        EmiScreenManager.ScreenSpace self = (EmiScreenManager.ScreenSpace) (Object) this;
        if (EmiSidebarScroll.active(self)) {
            EmiSidebarScroll.render(self, context, mouseX, mouseY, delta);
            ci.cancel();
            return;
        }
        creativeretabbed$pending = null;
    }

    // Offset mouse lookup by the scroll
    @Inject(method = "getRawOffsetFromMouse", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$scrolledMouseOffset(int mouseX, int mouseY, CallbackInfoReturnable<Integer> cir) {
        EmiScreenManager.ScreenSpace self = (EmiScreenManager.ScreenSpace) (Object) this;
        if (EmiSidebarScroll.active(self)) {
            cir.setReturnValue(EmiSidebarScroll.indexAt(self, mouseX, mouseY));
        }
    }

    // Hold back the slot highlight
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/EmiRenderHelper;drawSlotHightlight(Ldev/emi/emi/runtime/EmiDrawContext;IIIII)V"))
    private void creativeretabbed$deferHighlight(EmiDrawContext context, int x, int y, int w, int h, int z,
            Operation<Void> original) {
        creativeretabbed$pending = new ViewerHighlight.Cell(x, y, w, h);
    }

    // Draw the fading highlight
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/runtime/EmiDrawContext;push()V", ordinal = 0))
    private void creativeretabbed$fadeHighlight(EmiDrawContext context, int mouseX, int mouseY, float delta,
            int startIndex, CallbackInfo ci) {
        creativeretabbed$highlight.frame(creativeretabbed$pending);
        creativeretabbed$highlight.drawCells((x, y, w, h, color) ->
                EmiSidebarScroll.fillHighlight(context, x, y, w, h, color));
    }
}
