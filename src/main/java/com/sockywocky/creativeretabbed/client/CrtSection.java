package com.sockywocky.creativeretabbed.client;

import java.util.List;

import com.sockywocky.creativeretabbed.Config;

import net.mcexpanded.fancytabsections.Section.Section;
import net.mcexpanded.fancytabsections.Section.SectionAnimatedTextured;
import net.mcexpanded.fancytabsections.Section.SectionColored;
import net.mcexpanded.fancytabsections.Section.SectionTextured;
import net.mcexpanded.fancytabsections.Section.StickySection;
import net.mcexpanded.fancytabsections.creativetab.ConglomerateOfItems;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public record CrtSection(ResourceLocation id, Component title, ColorSpec bannerColor, ResourceLocation texture,
        ColorSpec textColor, ConglomerateOfItems items) implements Section<CrtSection>, StickySection {

    // Constants
    static final int CONTENT_H = SectionBanner.HEIGHT;

    // Construction
    public CrtSection(ResourceLocation id, Component title, ColorSpec bannerColor, ColorSpec textColor, ConglomerateOfItems items) {
        this(id, title, bannerColor, null, textColor, items);
    }

    // Copies with one field changed
    public CrtSection withBanner(ColorSpec spec) {
        return new CrtSection(id, title, spec, null, textColor, items);
    }

    public CrtSection withTexture(ResourceLocation newTexture) {
        return new CrtSection(id, title, bannerColor, newTexture, textColor, items);
    }

    public CrtSection withTextColor(ColorSpec spec) {
        return new CrtSection(id, title, bannerColor, texture, spec, items);
    }

    public CrtSection withTitle(Component newTitle) {
        return new CrtSection(id, newTitle, bannerColor, texture, textColor, items);
    }

    // Title lookup
    public static Component titleOf(Section<?> section) {
        if (section instanceof CrtSection s) {
            return s.title();
        }
        if (section instanceof SectionColored s) {
            return s.title;
        }
        if (section instanceof SectionTextured s) {
            return s.title;
        }
        if (section instanceof SectionAnimatedTextured s) {
            return s.title;
        }
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(section.id());
        return tab != null ? tab.getDisplayName() : Component.literal(section.id().toString());
    }

    // Section behavior
    @Override
    public boolean collapsible() {
        return Config.showCollapseToggle();
    }

    @Override
    public boolean isSticky() {
        return Config.stickySectionBanners();
    }

    // Icon
    @Override
    public ItemStack icon() {
        ItemStack tabIcon = SafeIcon.of(BuiltInRegistries.CREATIVE_MODE_TAB.get(id));
        if (!tabIcon.isEmpty()) {
            return tabIcon;
        }
        List<ItemStack> stacks = items.getStacks();
        return stacks.isEmpty() ? ItemStack.EMPTY : stacks.get(0);
    }

    // Rendering
    @Override
    public void render(GuiGraphics g, Font font, int topLeftX, int topLeftY) {
        SectionBanner.drawFor(g, font, topLeftX, topLeftY, id, title, true);
    }
}
