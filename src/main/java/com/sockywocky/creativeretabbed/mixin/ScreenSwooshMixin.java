package com.sockywocky.creativeretabbed.mixin;

import com.mojang.blaze3d.systems.RenderSystem;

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
import com.sockywocky.creativeretabbed.perf.PerfLog;

@Mixin(Screen.class)
public abstract class ScreenSwooshMixin {

    // State
    @Unique
    private boolean creativeretabbed$swooshing;

    @Unique
    private boolean creativeretabbed$backgroundLifted;

    @Unique
    private float creativeretabbed$opacity = 1f;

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
        ScreenSwoosh.update();
        ScreenSwoosh.setScreenPass(true);
        creativeretabbed$swooshing = ScreenSwoosh.appliesTo((Screen) (Object) this);
        if (ScreenSwoosh.busy()) {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
        if (!creativeretabbed$swooshing) {
            return;
        }
        creativeretabbed$opacity = ScreenSwoosh.opacity();
        g.pose().pushPose();
        g.pose().translate(ScreenSwoosh.offsetX(), ScreenSwoosh.offsetY(), 0f);
        if (creativeretabbed$opacity < 1f) {
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1f, 1f, 1f, creativeretabbed$opacity);
        }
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
        ScreenSwoosh.setBackgroundPass(true);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        g.pose().pushPose();
        g.pose().translate(-ScreenSwoosh.offsetX(), -ScreenSwoosh.offsetY(), 0f);
    }

    // Release the background
    @Inject(method = "renderBackground", at = @At("RETURN"))
    private void creativeretabbed$releaseBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        if (!creativeretabbed$backgroundLifted) {
            return;
        }
        creativeretabbed$backgroundLifted = false;
        g.pose().popPose();
        g.flush();
        ScreenSwoosh.setBackgroundPass(false);
        if (creativeretabbed$opacity < 1f) {
            RenderSystem.setShaderColor(1f, 1f, 1f, creativeretabbed$opacity);
        }
    }

    // End the screen animation
    @Inject(method = "renderWithTooltip", at = @At("RETURN"))
    private void creativeretabbed$endSwoosh(GuiGraphics g, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        ScreenSwoosh.setScreenPass(false);
        if (!creativeretabbed$swooshing) {
            if (ScreenSwoosh.busy()) {
                g.flush();
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            }
            return;
        }
        creativeretabbed$swooshing = false;
        g.pose().popPose();
        g.flush();
        ScreenSwoosh.setBackgroundPass(false);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }
}
