package com.sockywocky.creativeretabbed.mixin.simulated;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedHub;

import dev.simulated_team.simulated.api.SimpleResourceManager;
import dev.simulated_team.simulated.registrate.simulated_tab.SimulatedCreativeTab;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

@Mixin(targets = "dev.simulated_team.simulated.registrate.simulated_tab.SimulatedCreativeTab", remap = false)
public class SimulatedCreativeTabRenderMixin {

    private static final int BANNER_INSET_X = 8;
    private static final int BANNER_INSET_Y = 17;

    private static ResourceLocation creativeretabbed$currentId;
    private static boolean creativeretabbed$currentOwned;
    private static int creativeretabbed$left;
    private static int creativeretabbed$top;

    @Inject(method = "renderBanners", at = @At("HEAD"))
    private static void creativeretabbed$verify(CreativeModeInventoryScreen screen, GuiGraphics graphics,
            int mouseX, int mouseY, CallbackInfo ci) {
        SimulatedHub.verifyInjected();
        creativeretabbed$left = screen.getGuiLeft() + BANNER_INSET_X;
        creativeretabbed$top = screen.getGuiTop() + BANNER_INSET_Y;
    }

    @WrapOperation(method = "renderBanners", at = @At(value = "INVOKE",
            target = "Ldev/simulated_team/simulated/api/SimpleResourceManager;getId(Ljava/lang/Object;)Lnet/minecraft/resources/ResourceLocation;"))
    private static ResourceLocation creativeretabbed$captureId(SimpleResourceManager<Object> manager, Object section,
            Operation<ResourceLocation> original) {
        ResourceLocation id = original.call(manager, section);
        creativeretabbed$currentId = id;
        creativeretabbed$currentOwned = SimulatedHub.owns(id);
        return id;
    }

    @WrapOperation(method = "renderBanners", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private static void creativeretabbed$blitSprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h,
            Operation<Void> original) {
        if (creativeretabbed$currentOwned) {
            return;
        }
        original.call(g, sprite, x, y, w, h);
    }

    @WrapOperation(method = "renderBanners", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
    private static void creativeretabbed$fill(GuiGraphics g, int x1, int y1, int x2, int y2, int color,
            Operation<Void> original) {
        if (creativeretabbed$currentOwned) {
            return;
        }
        original.call(g, x1, y1, x2, y2, color);
    }

    @WrapOperation(method = "renderBanners", at = @At(value = "INVOKE",
            target = "Ldev/simulated_team/simulated/registrate/simulated_tab/SimulatedCreativeTab;drawAuraText(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/network/chat/Component;IIII)V"))
    private static void creativeretabbed$drawAuraText(GuiGraphics g, Component text, int color1, int color2, int x, int y,
            Operation<Void> original) {
        if (creativeretabbed$currentOwned) {
            int sectionRow = SimulatedCreativeTab.SECTION_Y_VALUES.getInt(creativeretabbed$currentId) - SimulatedCreativeTab.CURRENT_ROW;
            SimulatedHub.renderOwned(g, Minecraft.getInstance().font, creativeretabbed$currentId,
                    creativeretabbed$left, creativeretabbed$top, sectionRow);
            return;
        }
        original.call(g, text, color1, color2, x, y);
    }
}

