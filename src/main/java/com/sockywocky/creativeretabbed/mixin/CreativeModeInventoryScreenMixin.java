package com.sockywocky.creativeretabbed.mixin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.CondensedCreativeSupport;
import com.sockywocky.creativeretabbed.TabOrder;
import com.sockywocky.creativeretabbed.client.CollapseSync;
import com.sockywocky.creativeretabbed.client.ItemGroupSlots;
import com.sockywocky.creativeretabbed.client.SectionIndexPanel;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {

    @Shadow
    private static CreativeModeTab selectedTab;

    @Shadow
    protected abstract void refreshCurrentTabContents(Collection<ItemStack> items);

    @Inject(method = "getTooltipFromContainerItem", at = @At("RETURN"), cancellable = true)
    private void creativeretabbed$itemGroupTooltip(ItemStack stack,
            CallbackInfoReturnable<List<Component>> cir) {
        Slot hovered = ((AbstractContainerScreenAccessor) this).getHoveredSlot();
        Component line = ItemGroupSlots.tooltipFor((CreativeModeInventoryScreen) (Object) this, hovered);
        List<Component> lines = cir.getReturnValue();
        if (line == null || lines == null) {
            return;
        }
        List<Component> copy = new ArrayList<>(lines);
        copy.add(line);
        cir.setReturnValue(copy);
    }

    @WrapOperation(
            method = "init",
            at = @At(value = "INVOKE",
                    target = "Lnet/neoforged/neoforge/common/CreativeModeTabRegistry;getSortedCreativeModeTabs()Ljava/util/List;"))
    private List<CreativeModeTab> creativeretabbed$hideAbsorbedFromTabBar(
            Operation<List<CreativeModeTab>> original) {
        List<CreativeModeTab> all = original.call();
        List<CreativeModeTab> visible = all.stream().filter(tab -> {

            if (tab.getType() == CreativeModeTab.Type.CATEGORY
                    && (tab.getDisplayItems() == null || tab.getDisplayItems().isEmpty())) {
                return false;
            }
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            return id == null || !AbsorbedTabs.IDS.contains(id);
        }).toList();
        return TabOrder.apply(visible);
    }

    @ModifyArg(
            method = "renderLabels",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I"),
            index = 2)
    private int creativeretabbed$shiftTitleX(int x) {
        return SectionIndexPanel.active() ? SectionIndexPanel.titleX() : x;
    }

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$itemGroupClick(Slot slot, int slotId, int button, ClickType type,
            CallbackInfo ci) {
        if (ItemGroupSlots.slotClicked((CreativeModeInventoryScreen) (Object) this, slot)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderBg", at = @At("TAIL"))
    private void creativeretabbed$itemGroupOutlines(GuiGraphics guiGraphics, float partialTick,
            int mouseX, int mouseY, CallbackInfo ci) {
        ItemGroupSlots.renderRuns((CreativeModeInventoryScreen) (Object) this, guiGraphics);
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen;renderTooltip(Lnet/minecraft/client/gui/GuiGraphics;II)V"))
    private void creativeretabbed$renderSectionIndex(GuiGraphics guiGraphics, int mouseX, int mouseY,
            float partialTick, CallbackInfo ci) {
        SectionIndexPanel.render((CreativeModeInventoryScreen) (Object) this, guiGraphics, mouseX, mouseY);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void creativeretabbed$afterCreativeRender(GuiGraphics guiGraphics, int mouseX, int mouseY,
            float partialTick, CallbackInfo ci) {
        CollapseSync.tick();
        CondensedCreativeSupport.consumeResync(this);

        ResourceLocation tabId = selectedTab == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getKey(selectedTab);
        if (ReTabbed.reconcileOnTabView(tabId)) {
            this.refreshCurrentTabContents(selectedTab.getDisplayItems());
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$sectionIndexClick(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (SectionIndexPanel.mouseClicked((CreativeModeInventoryScreen) (Object) this, mouseX, mouseY, button)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$sectionIndexRelease(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (SectionIndexPanel.mouseReleased((CreativeModeInventoryScreen) (Object) this, mouseX, mouseY)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$sectionIndexScroll(double mouseX, double mouseY, double scrollX,
            double scrollY, CallbackInfoReturnable<Boolean> cir) {
        if (SectionIndexPanel.mouseScrolled((CreativeModeInventoryScreen) (Object) this, mouseX, mouseY, scrollY)) {
            cir.setReturnValue(true);
        }
    }

}
