package com.sockywocky.creativeretabbed.mixin;

import com.mojang.blaze3d.systems.RenderSystem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import com.sockywocky.creativeretabbed.client.ScreenSwoosh;

@Mixin(Screen.class)
public abstract class ScreenSwooshMixin {

    @Unique
    private boolean creativeretabbed$swooshing;

    @Unique
    private boolean creativeretabbed$backgroundLifted;

    @Unique
    private float creativeretabbed$opacity = 1f;

    @Inject(method = "renderWithTooltip", at = @At("HEAD"))
    private void creativeretabbed$beginSwoosh(GuiGraphics g, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        ScreenSwoosh.update();
        creativeretabbed$swooshing = ScreenSwoosh.appliesTo((Screen) (Object) this);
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

    @Inject(method = "renderWithTooltip", at = @At("RETURN"))
    private void creativeretabbed$endSwoosh(GuiGraphics g, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        if (!creativeretabbed$swooshing) {
            return;
        }
        creativeretabbed$swooshing = false;
        g.pose().popPose();
        g.flush();
        ScreenSwoosh.setBackgroundPass(false);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }
}
