package com.sockywocky.creativeretabbed.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import com.sockywocky.creativeretabbed.client.ScreenSwoosh;
import com.sockywocky.creativeretabbed.client.SwooshBackdrop;
import com.sockywocky.creativeretabbed.perf.PerfLog;

@Mixin(Screen.class)
public abstract class ScreenSwooshMixin {

    // State
    @Unique
    private boolean creativeretabbed$swooshing;

    @Unique
    private boolean creativeretabbed$backgroundLifted;

    @Unique
    private boolean creativeretabbed$captured;

    // Time screen init
    @WrapMethod(method = "init(Lnet/minecraft/client/Minecraft;II)V")
    private void creativeretabbed$timeInit(Minecraft minecraft, int width, int height, Operation<Void> original) {
        if (!getClass().getName().startsWith("com.sockywocky.")) {
            original.call(minecraft, width, height);
            return;
        }
        long start = PerfLog.start();
        original.call(minecraft, width, height);
        PerfLog.end(getClass().getSimpleName() + " init", start, ((Screen) (Object) this).children().size());
    }

    // Start the screen animation
    @Inject(method = "renderWithTooltip", at = @At("HEAD"))
    private void creativeretabbed$beginSwoosh(GuiGraphics g, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        ScreenSwoosh.newScreenFrame();
        ScreenSwoosh.update();
        creativeretabbed$swooshing = ScreenSwoosh.appliesTo((Screen) (Object) this);
        creativeretabbed$captured = false;
        if (!creativeretabbed$swooshing) {
            return;
        }
        ScreenSwoosh.beginFrame(g);
        g.pose().pushPose();
        g.pose().translate(ScreenSwoosh.offsetX(), ScreenSwoosh.offsetY(), 0f);
    }

    // Keep the background still
    @Inject(method = "renderBackground", at = @At("HEAD"))
    private void creativeretabbed$holdBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        creativeretabbed$backgroundLifted = creativeretabbed$swooshing;
        if (!creativeretabbed$backgroundLifted) {
            return;
        }
        g.flush();
        g.pose().pushPose();
        g.pose().translate(-ScreenSwoosh.offsetX(), -ScreenSwoosh.offsetY(), 0f);
    }

    @Inject(method = "renderBackground", at = @At("RETURN"))
    private void creativeretabbed$releaseBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        if (!creativeretabbed$backgroundLifted) {
            return;
        }
        creativeretabbed$backgroundLifted = false;
        boolean first = !creativeretabbed$captured;
        if (first) {
            creativeretabbed$captured = true;
            ScreenSwoosh.drawPanels(g, (Screen) (Object) this);
            SwooshBackdrop.BEHIND.capture(g);
        }
        g.pose().popPose();
        g.flush();
        if (first) {
            ScreenSwoosh.beginClip(g);
        }
    }

    @Inject(method = "renderWithTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            shift = At.Shift.AFTER))
    private void creativeretabbed$releaseClip(GuiGraphics g, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        if (creativeretabbed$swooshing) {
            ScreenSwoosh.endClip(g);
        }
    }

    @Inject(method = "renderWithTooltip", at = @At("RETURN"))
    private void creativeretabbed$endSwoosh(GuiGraphics g, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        if (!creativeretabbed$swooshing) {
            return;
        }
        creativeretabbed$swooshing = false;
        g.pose().popPose();
        ScreenSwoosh.endFrame(g, creativeretabbed$captured);
    }
}
