package com.sockywocky.creativeretabbed.mixin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.TabOrder;
import com.sockywocky.creativeretabbed.client.FastSectionRows;
import com.sockywocky.creativeretabbed.client.CreativeHint;
import com.sockywocky.creativeretabbed.client.CreativePageButton;
import com.sockywocky.creativeretabbed.client.CreativeTabTools;
import com.sockywocky.creativeretabbed.client.IconAtlas;
import com.sockywocky.creativeretabbed.client.SectionIndexPanel;
import com.sockywocky.creativeretabbed.client.SectionRail;
import com.sockywocky.creativeretabbed.client.SlotHighlight;
import com.sockywocky.creativeretabbed.client.SmoothGrid;
import com.sockywocky.creativeretabbed.client.TabMotion;
import com.sockywocky.creativeretabbed.client.WhiteTooltip;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.perf.PerfLog;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.gui.CreativeTabsScreenPage;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {

    // Shadowed members
    @Shadow
    private static CreativeModeTab selectedTab;

    @Shadow
    @Final
    private List<CreativeTabsScreenPage> pages;

    @Shadow
    protected abstract void refreshCurrentTabContents(Collection<ItemStack> items);

    // Set up the wide window on init
    @Inject(method = "init", at = @At("HEAD"))
    private void creativeretabbed$railWidth(CallbackInfo ci) {
        ((AbstractContainerScreenAccessor) this).setImageWidth(SectionRail.windowWidth());
        TabMotion.beginInit();
        SlotHighlight.reset();
        SectionIndexPanel.resetHover();
    }

    // Finish tab motion setup
    @Inject(method = "init", at = @At("RETURN"))
    private void creativeretabbed$tabMotionReady(CallbackInfo ci) {
        TabMotion.endInit();
    }

    // Animate tab buttons
    @WrapMethod(method = "renderTabButton")
    private void creativeretabbed$tabMotion(GuiGraphics graphics, CreativeModeTab tab, Operation<Void> original) {
        TabMotion.render((CreativeModeInventoryScreen) (Object) this, tab, () -> original.call(graphics, tab));
    }

    // Animate the tab sprite
    @WrapOperation(
            method = "renderTabButton",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"),
            require = 0)
    private void creativeretabbed$tabSpriteMotion(GuiGraphics graphics, ResourceLocation sprite, int x, int y,
            int width, int height, Operation<Void> original) {
        TabMotion.sprite(graphics, () -> original.call(graphics, sprite, x, y, width, height));
    }

    // Animate the tab icon from the atlas
    @WrapOperation(
            method = "renderTabButton",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderItem(Lnet/minecraft/world/item/ItemStack;II)V"),
            require = 0)
    private void creativeretabbed$tabIconMotion(GuiGraphics graphics, ItemStack stack, int x, int y,
            Operation<Void> original) {
        TabMotion.icon(graphics, () -> {
            if (!IconAtlas.draw(graphics, stack, x, y, Config.IconSurface.CREATIVE_TABS)) {
                original.call(graphics, stack, x, y);
            }
        });
    }

    // Animate the tab icon decorations
    @WrapOperation(
            method = "renderTabButton",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"),
            require = 0)
    private void creativeretabbed$tabIconDecorationMotion(GuiGraphics graphics, Font font, ItemStack stack, int x,
            int y, Operation<Void> original) {
        TabMotion.icon(graphics, () -> original.call(graphics, font, stack, x, y));
    }

    // Stretch the window background for the rail
    @WrapOperation(
            method = "renderBg",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIIII)V"))
    private void creativeretabbed$stretchBackground(GuiGraphics graphics, ResourceLocation texture, int x, int y,
            int u, int v, int width, int height, Operation<Void> original) {
        if (width != SectionRail.VANILLA_W + SectionRail.EXTRA) {
            original.call(graphics, texture, x, y, u, v, width, height);
        } else {
            int split = SectionRail.split(selectedTab != null && selectedTab.canScroll());
            int extra = SectionRail.EXTRA;
            original.call(graphics, texture, x, y, u, v, split, height);
            graphics.blit(texture, x + split, y, extra, height, (float) (u + split - 1), (float) v, 1, height, 256,
                    256);
            original.call(graphics, texture, x + split + extra, y, u + split, v, SectionRail.VANILLA_W - split,
                    height);
        }
        SmoothGrid.renderFrames(graphics, (CreativeModeInventoryScreen) (Object) this, texture);
    }

    // Start the per-frame effects
    @Inject(method = "render", at = @At("HEAD"))
    private void creativeretabbed$gridGlide(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        FastSectionRows.beginFrame(selectedTab == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getKey(selectedTab));
        TabMotion.frame();
        SlotHighlight.frame(self, mouseX, mouseY);
        SmoothGrid.frame(self);
    }

    // Draw rows sliding in
    @Inject(method = "renderBg", at = @At("TAIL"))
    private void creativeretabbed$gridIncomingRows(GuiGraphics guiGraphics, float partialTick, int mouseX,
            int mouseY, CallbackInfo ci) {
        SmoothGrid.renderIncomingRows(guiGraphics, (CreativeModeInventoryScreen) (Object) this);
    }

    // Draw the wide scroller
    @WrapOperation(
            method = "renderBg",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void creativeretabbed$wideScroller(GuiGraphics graphics, ResourceLocation sprite, int x, int y,
            int width, int height, Operation<Void> original) {
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        if (!SectionRail.wide(self)) {
            original.call(graphics, sprite, x, y, width, height);
            return;
        }
        if (SectionIndexPanel.railShowsSections(self)) {
            return;
        }
        SectionRail.drawScroller(graphics, sprite, x, y);
    }

    @Inject(method = "insideScrollbar", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$railScrollbar(double mouseX, double mouseY,
            CallbackInfoReturnable<Boolean> cir) {
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        if (SectionRail.wide(self)) {
            cir.setReturnValue(!SectionIndexPanel.railShowsSections(self)
                    && SectionRail.insideScrollbar(self, mouseX, mouseY));
        }
    }

    // Draw the section rail
    @Inject(method = "renderBg", at = @At("TAIL"))
    private void creativeretabbed$renderRail(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY,
            CallbackInfo ci) {
        SectionIndexPanel.renderRailBackground((CreativeModeInventoryScreen) (Object) this, guiGraphics, mouseX,
                mouseY);
    }

    // Time tab selection
    @WrapMethod(method = "selectTab")
    private void creativeretabbed$timeSelectTab(CreativeModeTab tab, Operation<Void> original) {
        long start = PerfLog.start();
        original.call(tab);
        PerfLog.end("selectTab", start, () -> creativeretabbed$shownSize());
    }

    // Close tab tools on tab switch
    @Inject(method = "selectTab", at = @At("HEAD"))
    private void creativeretabbed$closeTabToolsOnSwitch(CreativeModeTab tab, CallbackInfo ci) {
        TabMotion.onSelect(selectedTab, tab);
        CreativeTabTools.onSelectTab(tab);
    }

    // Filter the tab contents
    @WrapMethod(method = "refreshCurrentTabContents")
    private void creativeretabbed$filterTabContents(Collection<ItemStack> items, Operation<Void> original) {
        original.call(CreativeTabTools.filter(items));
        SmoothGrid.snap();
    }

    // Handle tab tool keys
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$tabToolsKey(int keyCode, int scanCode, int modifiers,
            CallbackInfoReturnable<Boolean> cir) {
        if (CreativeHint.keyPressed(keyCode)) {
            cir.setReturnValue(true);
            return;
        }
        if (CreativeTabTools.keyPressed((CreativeModeInventoryScreen) (Object) this, keyCode, scanCode, modifiers)) {
            cir.setReturnValue(true);
        }
    }

    // Handle tab tool typing
    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$tabToolsChar(char codePoint, int modifiers,
            CallbackInfoReturnable<Boolean> cir) {
        if (CreativeTabTools.charTyped((CreativeModeInventoryScreen) (Object) this, codePoint, modifiers)) {
            cir.setReturnValue(true);
        }
    }

    // Time the background render
    @WrapMethod(method = "renderBg")
    private void creativeretabbed$timeRenderBg(GuiGraphics guiGraphics, float partialTick, int mouseX,
            int mouseY, Operation<Void> original) {
        long start = PerfLog.start();
        original.call(guiGraphics, partialTick, mouseX, mouseY);
        PerfLog.end("creative renderBg", start, () -> creativeretabbed$shownSize());
    }

    // Helpers
    private static int creativeretabbed$shownSize() {
        return selectedTab == null || selectedTab.getDisplayItems() == null ? -1
                : selectedTab.getDisplayItems().size();
    }

    // Hide folded tabs from the tab bar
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

    // Insert gap tabs into pages
    @Inject(method = "init", at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z", ordinal = 0),
            require = 0)
    private void creativeretabbed$insertGaps(CallbackInfo ci) {
        List<CreativeModeTab> shown = new ArrayList<>();
        for (CreativeTabsScreenPage page : this.pages) {
            shown.addAll(((CreativeTabsScreenPageAccessor) (Object) page).creativeretabbed$tabs());
        }
        List<List<CreativeModeTab>> paged = TabOrder.pagesWithGaps(shown);
        if (paged == null) {
            return;
        }
        this.pages.clear();
        for (List<CreativeModeTab> tabs : paged) {
            this.pages.add(new CreativeTabsScreenPage(tabs));
        }
    }

    // Hide the stock page label
    @WrapOperation(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I"),
            require = 0)
    private int creativeretabbed$hideStockPageLabel(GuiGraphics graphics, Font font, FormattedCharSequence text,
            int x, int y, int color, Operation<Integer> original) {
        return 0;
    }

    @WrapOperation(
            method = "renderLabels",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I"),
            require = 0)
    private int creativeretabbed$clipTitleBeforePageButtons(GuiGraphics graphics, Font font, Component text,
            int x, int y, int color, boolean shadow, Operation<Integer> original) {
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        if (SectionRail.wide(self)) {
            x = ((AbstractContainerScreenAccessor) this).getTitleLabelX();
        }
        int limit = Math.min(CreativeTabTools.titleLimit(self), SectionIndexPanel.titleLimit(self));
        if (this.pages.size() > 1 && com.sockywocky.creativeretabbed.Config.fabricPageArrows()) {
            limit = Math.min(limit, CreativePageButton.titleLimitX(self));
        }
        int room = limit == Integer.MAX_VALUE ? Integer.MAX_VALUE : limit - x;
        if (font.width(text) <= room) {
            return original.call(graphics, font, text, x, y, color, shadow);
        }
        if (room < font.width("...")) {
            return 0;
        }
        String clipped = font.plainSubstrByWidth(text.getString(), Math.max(0, room - font.width("..."))) + "...";
        return original.call(graphics, font, Component.literal(clipped).withStyle(text.getStyle()), x, y, color, shadow);
    }

    // Shift the title for the section panel
    @ModifyArg(
            method = "renderLabels",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I"),
            index = 2)
    private int creativeretabbed$shiftTitleX(int x) {
        return SectionIndexPanel.shiftsTitle((CreativeModeInventoryScreen) (Object) this)
                ? SectionIndexPanel.titleX() : x;
    }

    // Draw the section index panel
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen;renderTooltip(Lnet/minecraft/client/gui/GuiGraphics;II)V"))
    private void creativeretabbed$renderSectionIndex(GuiGraphics guiGraphics, int mouseX, int mouseY,
            float partialTick, CallbackInfo ci) {
        boolean covered = CreativeHint.covers(mouseX, mouseY);
        SectionIndexPanel.render((CreativeModeInventoryScreen) (Object) this, guiGraphics,
                covered ? Integer.MIN_VALUE / 2 : mouseX, covered ? Integer.MIN_VALUE / 2 : mouseY);
    }

    // Hide tab tooltips under a hint
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen;checkTabHovering(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/item/CreativeModeTab;II)Z"))
    private boolean creativeretabbed$hintHidesTabTooltip(CreativeModeInventoryScreen self, GuiGraphics guiGraphics,
            CreativeModeTab tab, int mouseX, int mouseY, Operation<Boolean> original) {
        if (CreativeHint.covers(mouseX, mouseY)) {
            return true;
        }
        WhiteTooltip.Palette was = WhiteTooltip.arm(tab == selectedTab ? WhiteTooltip.WHITE : WhiteTooltip.DIM);
        try {
            return original.call(self, guiGraphics, tab, mouseX, mouseY);
        } finally {
            WhiteTooltip.restore(was);
        }
    }

    // Hide item tooltips under a hint
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen;renderTooltip(Lnet/minecraft/client/gui/GuiGraphics;II)V"))
    private void creativeretabbed$hintHidesItemTooltip(CreativeModeInventoryScreen self, GuiGraphics guiGraphics,
            int mouseX, int mouseY, Operation<Void> original) {
        if (!CreativeHint.covers(mouseX, mouseY)) {
            original.call(self, guiGraphics, mouseX, mouseY);
        }
    }

    // Run per-frame upkeep after render
    @Inject(method = "render", at = @At("TAIL"))
    private void creativeretabbed$afterCreativeRender(GuiGraphics guiGraphics, int mouseX, int mouseY,
            float partialTick, CallbackInfo ci) {
        FastSectionRows.endFrame();

        ResourceLocation tabId = selectedTab == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getKey(selectedTab);
        long reconcileStart = PerfLog.start();
        if (ReTabbed.reconcileOnTabView(tabId)) {
            this.refreshCurrentTabContents(selectedTab.getDisplayItems());
        }
        PerfLog.end("tab view reconcile", reconcileStart, () -> creativeretabbed$shownSize());
        CreativeHint.render((CreativeModeInventoryScreen) (Object) this, guiGraphics, mouseX, mouseY);
    }

    // Handle clicks
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$sectionIndexClick(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (CreativeHint.mouseClicked((CreativeModeInventoryScreen) (Object) this, mouseX, mouseY, button)) {
            cir.setReturnValue(true);
            return;
        }
        if (SectionIndexPanel.mouseClicked((CreativeModeInventoryScreen) (Object) this, mouseX, mouseY, button)) {
            cir.setReturnValue(true);
        }
    }

    // Handle releases
    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$sectionIndexRelease(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (CreativeHint.mouseReleased(button)) {
            cir.setReturnValue(true);
            return;
        }
        if (SectionIndexPanel.mouseReleased((CreativeModeInventoryScreen) (Object) this, mouseX, mouseY)) {
            cir.setReturnValue(true);
        }
    }

    // Handle scrolling
    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void creativeretabbed$sectionIndexScroll(double mouseX, double mouseY, double scrollX,
            double scrollY, CallbackInfoReturnable<Boolean> cir) {
        if (SectionIndexPanel.mouseScrolled((CreativeModeInventoryScreen) (Object) this, mouseX, mouseY, scrollY)) {
            cir.setReturnValue(true);
        }
    }

}
