package com.sockywocky.creativeretabbed.mixin.emi;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.sockywocky.creativeretabbed.compat.emi.EmiSidebarScroll;

import dev.emi.emi.screen.EmiScreenManager;

@Mixin(value = EmiScreenManager.class, remap = false)
public class EmiScreenManagerScrollMixin {

    // Scroll the wheel by rows
    @WrapOperation(method = "mouseScrolled", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/screen/EmiScreenManager$SidebarPanel;scroll(I)V"))
    private static void creativeretabbed$wheelRows(EmiScreenManager.SidebarPanel panel, int delta,
            Operation<Void> original) {
        if (EmiSidebarScroll.active(panel)) {
            EmiSidebarScroll.wheel(panel, delta);
        } else {
            original.call(panel, delta);
        }
    }

    // Offset hover lookup by the scroll
    @WrapOperation(method = "getHoveredStack(IIZZ)Ldev/emi/emi/api/stack/EmiStackInteraction;",
            at = @At(value = "INVOKE",
                    target = "Ldev/emi/emi/screen/EmiScreenManager$ScreenSpace;getRawOffset(II)I"))
    private static int creativeretabbed$scrolledOffset(EmiScreenManager.ScreenSpace space, int x, int y,
            Operation<Integer> original, @Local(argsOnly = true, ordinal = 0) int mouseX,
            @Local(argsOnly = true, ordinal = 1) int mouseY) {
        if (EmiSidebarScroll.active(space)) {
            return EmiSidebarScroll.indexAt(space, mouseX, mouseY);
        }
        return original.call(space, x, y);
    }

    // Press the scroll bar
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private static void creativeretabbed$pressBar(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (EmiSidebarScroll.pressBar(mouseX, mouseY, button)) {
            cir.setReturnValue(true);
        }
    }

    // Drag the scroll bar
    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private static void creativeretabbed$dragBar(double mouseX, double mouseY, int button, double deltaX,
            double deltaY, CallbackInfoReturnable<Boolean> cir) {
        if (EmiSidebarScroll.dragBar(mouseX)) {
            cir.setReturnValue(true);
        }
    }

    // Release the scroll bar
    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private static void creativeretabbed$releaseBar(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (EmiSidebarScroll.releaseBar()) {
            cir.setReturnValue(true);
        }
    }
}
