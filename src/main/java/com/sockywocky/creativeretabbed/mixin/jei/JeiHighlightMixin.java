package com.sockywocky.creativeretabbed.mixin.jei;

import java.util.Optional;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.sockywocky.creativeretabbed.client.ViewerHighlight;

import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.overlay.ingredients.IngredientGrid;
import mezz.jei.gui.overlay.ingredients.IngredientListRenderer;
import mezz.jei.gui.overlay.ingredients.IngredientListSlot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;

@Mixin(value = IngredientGrid.class, remap = false)
public class JeiHighlightMixin {

    // Shadowed fields
    @Shadow
    @Final
    private IngredientListRenderer ingredientListRenderer;

    // State
    @Unique
    private final ViewerHighlight creativeretabbed$highlight = new ViewerHighlight();

    // Fade the hovered slot highlight
    @WrapOperation(method = "drawContents", at = @At(value = "INVOKE",
            target = "Ljava/util/Optional;ifPresent(Ljava/util/function/Consumer;)V"))
    private void creativeretabbed$fadeHighlight(Optional<IngredientListSlot> hovered, Consumer<?> draw,
            Operation<Void> original, @Local(argsOnly = true) GuiGraphics graphics) {
        creativeretabbed$highlight.frame(hovered.flatMap(IngredientListSlot::getOptionalElement).orElse(null));
        creativeretabbed$highlight.draw(this::creativeretabbed$cellOf, (x, y, w, h, color) ->
                graphics.fillGradient(RenderType.guiOverlay(), x, y, x + w, y + h, color, color, 0));
    }

    // Helpers
    @Unique
    private ViewerHighlight.Cell creativeretabbed$cellOf(Object element) {
        return ingredientListRenderer.getSlots()
                .filter(slot -> slot.getOptionalElement().map(e -> e == element).orElse(false))
                .findFirst()
                .map(slot -> {
                    ImmutableRect2i area = slot.getArea();
                    return new ViewerHighlight.Cell(area.getX(), area.getY(), area.getWidth(), area.getHeight());
                })
                .orElse(null);
    }
}
