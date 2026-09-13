package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.client.MenuSkin;
import com.sockywocky.creativeretabbed.client.Sfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.resources.ResourceLocation;

@Mixin(AbstractSelectionList.class)
public abstract class MenuSkinListMixin {

    @Unique
    private double creativeretabbed$scrollBefore;

    @Unique
    private double creativeretabbed$scrollAmount() {
        return ((AbstractSelectionList<?>) (Object) this).getScrollAmount();
    }

    @Unique
    private boolean creativeretabbed$audible() {
        return MenuSkin.ownScreen(Minecraft.getInstance().screen);
    }

    @Inject(method = "mouseScrolled", require = 0, at = @At("HEAD"))
    private void creativeretabbed$scrollBefore(double mouseX, double mouseY, double scrollX, double scrollY,
            CallbackInfoReturnable<Boolean> cir) {
        creativeretabbed$scrollBefore = creativeretabbed$scrollAmount();
    }

    @Inject(method = "mouseScrolled", require = 0, at = @At("RETURN"))
    private void creativeretabbed$scrollAfter(double mouseX, double mouseY, double scrollX, double scrollY,
            CallbackInfoReturnable<Boolean> cir) {
        if (scrollY != 0 && creativeretabbed$audible()) {
            Sfx.scrolled(creativeretabbed$scrollBefore, creativeretabbed$scrollAmount(),
                    ((AbstractSelectionList<?>) (Object) this).getMaxScroll() > 0);
        }
    }

    @Inject(method = "mouseDragged", require = 0, at = @At("HEAD"))
    private void creativeretabbed$dragBefore(double mouseX, double mouseY, int button, double dragX, double dragY,
            CallbackInfoReturnable<Boolean> cir) {
        creativeretabbed$scrollBefore = creativeretabbed$scrollAmount();
    }

    @Inject(method = "mouseDragged", require = 0, at = @At("RETURN"))
    private void creativeretabbed$dragAfter(double mouseX, double mouseY, int button, double dragX, double dragY,
            CallbackInfoReturnable<Boolean> cir) {
        if (creativeretabbed$scrollBefore != creativeretabbed$scrollAmount()
                && creativeretabbed$audible()) {
            Sfx.scroll();
        }
    }

    @Inject(method = "renderListBackground", require = 0, at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$skinListBackground(GuiGraphics g, CallbackInfo ci) {
        if (!MenuSkin.active()) {
            return;
        }
        if (MenuSkin.full()) {
            AbstractSelectionList<?> self = (AbstractSelectionList<?>) (Object) this;
            MenuSkin.listBackground(g, self.getX(), self.getY(), self.getWidth(), self.getHeight(), 1f);
            ci.cancel();
            return;
        }
        g.setColor(1f, 1f, 1f, 1f - MenuSkin.blend());
    }

    @Inject(method = "renderListBackground", require = 0, at = @At("RETURN"))
    private void creativeretabbed$blendListBackground(GuiGraphics g, CallbackInfo ci) {
        if (!MenuSkin.active() || MenuSkin.full()) {
            return;
        }
        g.setColor(1f, 1f, 1f, 1f);
        AbstractSelectionList<?> self = (AbstractSelectionList<?>) (Object) this;
        MenuSkin.listBackground(g, self.getX(), self.getY(), self.getWidth(), self.getHeight(), MenuSkin.blend());
    }

    @Inject(method = "renderListSeparators", require = 0, at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$skinListSeparators(GuiGraphics g, CallbackInfo ci) {
        if (!MenuSkin.active()) {
            return;
        }
        if (MenuSkin.full()) {
            creativeretabbed$separators(g, 1f);
            ci.cancel();
            return;
        }
        g.setColor(1f, 1f, 1f, 1f - MenuSkin.blend());
    }

    @Inject(method = "renderListSeparators", require = 0, at = @At("RETURN"))
    private void creativeretabbed$blendListSeparators(GuiGraphics g, CallbackInfo ci) {
        if (!MenuSkin.active() || MenuSkin.full()) {
            return;
        }
        g.setColor(1f, 1f, 1f, 1f);
        creativeretabbed$separators(g, MenuSkin.blend());
    }

    private void creativeretabbed$separators(GuiGraphics g, float alpha) {
        AbstractSelectionList<?> self = (AbstractSelectionList<?>) (Object) this;
        int rule = MenuSkin.fade(MenuSkin.ruleColor(0xFFFFFFFF), alpha);
        g.fill(self.getX(), self.getY() - 1, self.getRight(), self.getY(), rule);
        g.fill(self.getX(), self.getBottom(), self.getRight(), self.getBottom() + 1, rule);
    }

    @WrapOperation(method = "renderWidget", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void creativeretabbed$skinScrollbar(GuiGraphics g, ResourceLocation sprite,
            int x, int y, int width, int height, Operation<Void> original) {
        if (!MenuSkin.active()) {
            original.call(g, sprite, x, y, width, height);
            return;
        }
        float blend = MenuSkin.blend();
        if (!MenuSkin.full()) {
            g.setColor(1f, 1f, 1f, 1f - blend);
            original.call(g, sprite, x, y, width, height);
            g.setColor(1f, 1f, 1f, 1f);
        }
        if (sprite.getPath().contains("scroller_background")) {
            MenuSkin.scrollTrack(g, x, y, width, height, blend);
        } else {
            MenuSkin.scrollThumb(g, x, y, width, height, blend);
        }
    }
}
