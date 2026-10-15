package com.sockywocky.creativeretabbed.mixin.roughlyenoughitems;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.HoverFade;

import me.shedaniel.rei.impl.client.gui.widget.EntryWidget;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

@Mixin(value = EntryWidget.class, remap = false)
public abstract class ReiHighlightMixin {

    // Shadowed methods
    @Shadow
    public abstract boolean hasHighlight();

    @Shadow
    public abstract boolean containsMouse(double mouseX, double mouseY);

    @Shadow
    protected abstract void drawHighlighted(GuiGraphics graphics, int mouseX, int mouseY, float delta);

    // State
    @Unique
    private float creativeretabbed$fade;

    @Unique
    private long creativeretabbed$lastFrame = -1L;

    @Unique
    private boolean creativeretabbed$hovered;

    // Step the hover fade
    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("HEAD"))
    private void creativeretabbed$stepFade(GuiGraphics graphics, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        long now = Util.getMillis();
        float dt = creativeretabbed$lastFrame < 0L ? 0f : now - creativeretabbed$lastFrame;
        creativeretabbed$lastFrame = now;
        creativeretabbed$hovered = hasHighlight() && containsMouse(mouseX, mouseY);
        creativeretabbed$fade = HoverFade.step(creativeretabbed$fade, creativeretabbed$hovered, dt);
    }

    // Draw the fading highlight trail
    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At(value = "INVOKE",
            target = "Lme/shedaniel/rei/impl/client/gui/widget/EntryWidget;drawExtra(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
    private void creativeretabbed$drawTrail(GuiGraphics graphics, int mouseX, int mouseY, float delta,
            CallbackInfo ci) {
        if (!creativeretabbed$hovered && creativeretabbed$fade > 0f && hasHighlight()) {
            drawHighlighted(graphics, mouseX, mouseY, delta);
        }
    }

    // Tint the highlight by the fade
    @WrapOperation(method = "drawHighlighted", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;fillGradient(IIIIII)V", ordinal = 0))
    private void creativeretabbed$tintHighlight(GuiGraphics graphics, int x1, int y1, int x2, int y2, int top,
            int bottom, Operation<Void> original) {
        int color = HoverFade.scale(Config.itemHighlightColor(), creativeretabbed$fade);
        if (color != 0) {
            original.call(graphics, x1, y1, x2, y2, color, color);
        }
    }
}
