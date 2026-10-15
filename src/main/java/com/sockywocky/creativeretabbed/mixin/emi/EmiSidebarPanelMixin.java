package com.sockywocky.creativeretabbed.mixin.emi;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.compat.emi.EmiSidebarScroll;

import dev.emi.emi.runtime.EmiDrawContext;
import dev.emi.emi.screen.EmiScreenManager;

@Mixin(value = EmiScreenManager.SidebarPanel.class, remap = false)
public class EmiSidebarPanelMixin {

    // Keep the sidebar on page one
    @Inject(method = "render", at = @At("HEAD"))
    private void creativeretabbed$pinPage(EmiDrawContext context, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        EmiScreenManager.SidebarPanel self = (EmiScreenManager.SidebarPanel) (Object) this;
        if (EmiSidebarScroll.active(self)) {
            self.page = 0;
        }
    }

    // Draw the scroll header
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/screen/EmiScreenManager$SidebarPanel;drawHeader(Ldev/emi/emi/runtime/EmiDrawContext;IIFII)V"))
    private void creativeretabbed$scrollHeader(EmiScreenManager.SidebarPanel self, EmiDrawContext context,
            int mouseX, int mouseY, float delta, int page, int totalPages, Operation<Void> original) {
        if (EmiSidebarScroll.active(self)) {
            EmiSidebarScroll.drawHeader(self, context, mouseX, mouseY);
        } else {
            original.call(self, context, mouseX, mouseY, delta, page, totalPages);
        }
    }

    // Scroll the sidebar by rows
    @Inject(method = "scroll", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$pageByRows(int delta, CallbackInfo ci) {
        EmiScreenManager.SidebarPanel self = (EmiScreenManager.SidebarPanel) (Object) this;
        if (EmiSidebarScroll.active(self)) {
            EmiSidebarScroll.page(self, delta);
            ci.cancel();
        }
    }
}
