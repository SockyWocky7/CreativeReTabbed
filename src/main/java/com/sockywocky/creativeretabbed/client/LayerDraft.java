package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.nativesections.OverrideDiff;

import net.minecraft.resources.ResourceLocation;

final class LayerDraft {

    // Fill and layer kinds
    enum Fill { OFF, AUTO, SOLID, GRADIENT, IMAGE }

    enum Kind {
        BANNER(Fill.SOLID, Fill.GRADIENT, Fill.IMAGE),
        BOX(Fill.OFF, Fill.SOLID, Fill.IMAGE),
        TEXT(Fill.SOLID, Fill.GRADIENT),
        TEXT2(Fill.OFF, Fill.SOLID, Fill.GRADIENT),
        OUTLINE(Fill.OFF, Fill.SOLID, Fill.GRADIENT),
        SHADOW(Fill.OFF, Fill.AUTO, Fill.SOLID, Fill.GRADIENT),
        HIGHLIGHT(Fill.OFF, Fill.SOLID);

        final List<Fill> fills;

        Kind(Fill... fills) {
            this.fills = List.of(fills);
        }

        boolean onText() {
            return this == TEXT || this == TEXT2 || this == OUTLINE || this == SHADOW;
        }
    }

    // Gradient model
    static final class Stop {
        float pos;
        int argb;

        Stop(float pos, int argb) {
            this.pos = pos;
            this.argb = argb;
        }
    }

    static final class Gradient {
        final List<Stop> stops = new ArrayList<>();
        Stop selected;
        GradientSpec geometry;

        Gradient(GradientSpec spec) {
            load(spec);
        }

        void load(GradientSpec spec) {
            stops.clear();
            for (GradientSpec.Stop s : spec.stops()) {
                stops.add(new Stop(s.pos(), s.argb()));
            }
            selected = stops.get(0);
            geometry = spec;
        }

        List<Stop> sorted() {
            List<Stop> out = new ArrayList<>(stops);
            out.sort((a, b) -> Float.compare(a.pos, b.pos));
            return out;
        }

        Stop first() {
            return sorted().get(0);
        }

        GradientSpec spec() {
            List<GradientSpec.Stop> out = new ArrayList<>(stops.size());
            for (Stop s : stops) {
                out.add(new GradientSpec.Stop(s.pos, s.argb));
            }
            return geometry.withStops(out);
        }

        void apply(GradientSpec spec) {
            geometry = spec;
        }

        void addAt(float pos) {
            if (stops.size() >= GradientSpec.MAX_STOPS) {
                return;
            }
            int argb = GradientTextures.palette(spec()).at(pos);
            Stop s = new Stop(pos, argb);
            stops.add(s);
            selected = s;
        }

        void remove(Stop s) {
            if (stops.size() <= 2 || !stops.remove(s)) {
                return;
            }
            if (selected == s) {
                selected = first();
            }
        }

        void reverse() {
            for (Stop s : stops) {
                s.pos = 1f - s.pos;
            }
        }

        Gradient copy() {
            Gradient g = new Gradient(spec());
            int index = sorted().indexOf(selected);
            if (index >= 0 && index < g.stops.size()) {
                g.selected = g.stops.get(index);
            }
            return g;
        }
    }

    static final class Layer {
        final Kind kind;
        Fill fill;
        Gradient gradient;
        ColorSpec original;

        Layer(Kind kind, Fill fill, ColorSpec spec) {
            this.kind = kind;
            this.fill = fill;
            this.original = spec;
            this.gradient = new Gradient(GradientSpec.fromLegacy(spec));
        }

        Layer(Layer from) {
            this.kind = from.kind;
            this.fill = from.fill;
            this.original = from.original;
            this.gradient = from.gradient.copy();
        }

        boolean on() {
            return fill != Fill.OFF;
        }

        int solid() {
            return gradient.first().argb;
        }

        void setFill(Fill value) {
            if (value == Fill.SOLID) {
                gradient.selected = gradient.first();
            }
            fill = value;
        }

        ColorSpec spec() {
            if (fill == Fill.GRADIENT) {
                GradientSpec built = gradient.spec();
                if (original != null && original.isGradient() && original.ext() == null
                        && built.equals(GradientSpec.fromLegacy(original))) {
                    return original;
                }
                return built.toColorSpec();
            }
            return ColorSpec.solid(solid());
        }
    }

    // Draft state
    final ResourceLocation id;
    final boolean mainTab;
    final Map<Kind, Layer> layers = new EnumMap<>(Kind.class);

    // Banner and box textures
    String bannerRef;
    ResourceLocation bannerTexture;
    boolean bannerAnimated;
    int bannerFrameTicks = 2;
    String boxRef;
    ResourceLocation boxTexture;
    float boxDarken;
    float boxOpacity;
    float split;
    float cutoff;
    boolean outlineSquare;
    int shadowDx = 1;
    int shadowDy = 1;

    // Construction
    private LayerDraft(ResourceLocation id, boolean mainTab) {
        this.id = id;
        this.mainTab = mainTab;
    }

    // Layer access
    List<Kind> kinds() {
        List<Kind> out = new ArrayList<>(List.of(Kind.BANNER, Kind.BOX, Kind.TEXT, Kind.TEXT2, Kind.OUTLINE, Kind.SHADOW));
        if (mainTab) {
            out.add(Kind.HIGHLIGHT);
        }
        return out;
    }

    Layer layer(Kind kind) {
        return layers.get(kind);
    }

    // Loading
    static LayerDraft load(ResourceLocation id, boolean mainTab) {
        LayerDraft d = new LayerDraft(id, mainTab);
        for (Kind kind : Kind.values()) {
            d.loadLayer(kind, false);
        }
        d.loadExtras();
        return d;
    }

    void resetLayer(Kind kind) {
        loadLayer(kind, true);
        switch (kind) {
            case BANNER -> {
                bannerRef = Config.bannerRefBaseline(id);
                bannerTexture = bannerRef == null ? null : BannerTextures.resolve(bannerRef);
                if (bannerTexture == null) {
                    bannerRef = null;
                }
                layer(Kind.BANNER).fill = bannerTexture != null ? Fill.IMAGE
                        : layer(Kind.BANNER).original.isGradient() ? Fill.GRADIENT : Fill.SOLID;
                syncAnimation();
            }
            case BOX -> {
                boxRef = null;
                boxTexture = null;
                boxDarken = Config.boxDarkenBaseline(id);
                boxOpacity = Config.boxOpacityBaseline(id);
            }
            case TEXT -> cutoff = Config.DEFAULT_SCROLL_CUTOFF.get().floatValue();
            case TEXT2 -> split = Config.twoToneSplitBaseline(id);
            case OUTLINE -> outlineSquare = false;
            case SHADOW -> {
                shadowDx = 1;
                shadowDy = 1;
            }
            default -> { }
        }
    }

    // Reading config into layers
    private void loadLayer(Kind kind, boolean baseline) {
        Layer layer = switch (kind) {
            case BANNER -> {
                ColorSpec spec = baseline ? Config.bannerColorBaseline(id) : Config.bannerColorFor(id);
                yield new Layer(kind, spec.isGradient() ? Fill.GRADIENT : Fill.SOLID, spec);
            }
            case BOX -> {
                int argb = baseline ? Config.boxColorBaseline(id) : Config.boxColorFor(id);
                boolean on = baseline ? Config.tintedTextBoxBaseline(id) : Config.tintedTextBoxFor(id);
                yield new Layer(kind, on ? Fill.SOLID : Fill.OFF, ColorSpec.solid(argb));
            }
            case TEXT -> {
                ColorSpec spec = baseline ? Config.textColorBaseline(id) : Config.textColorFor(id);
                yield new Layer(kind, spec.isGradient() ? Fill.GRADIENT : Fill.SOLID, spec);
            }
            case TEXT2 -> {
                ColorSpec spec = baseline ? Config.textSecondaryColorBaseline(id) : Config.textSecondaryColorFor(id);
                ColorSpec shown = spec != null ? spec : Config.defaultTextSecondarySpec();
                yield new Layer(kind, spec == null ? Fill.OFF : spec.isGradient() ? Fill.GRADIENT : Fill.SOLID, shown);
            }
            case OUTLINE -> {
                ColorSpec spec = baseline ? Config.textOutlineColorBaseline(id) : Config.textOutlineColorFor(id);
                ColorSpec shown = spec != null ? spec : Config.defaultTextOutlineSpec();
                yield new Layer(kind, spec == null ? Fill.OFF : spec.isGradient() ? Fill.GRADIENT : Fill.SOLID, shown);
            }
            case SHADOW -> {
                boolean on = baseline ? Config.titleTextShadowBaseline(id) : Config.titleTextShadow(id);
                ColorSpec spec;
                if (baseline) {
                    Integer base = Config.textShadowColorBaseline(id);
                    spec = base != null ? ColorSpec.solid(base) : null;
                } else {
                    spec = Config.textShadowSpecFor(id);
                }
                ColorSpec shown = spec != null ? spec : ColorSpec.solid(Config.DEFAULT_TEXT_SHADOW_COLOR.get());
                Fill fill = !on ? Fill.OFF : spec == null ? Fill.AUTO : spec.isGradient() ? Fill.GRADIENT : Fill.SOLID;
                Layer l = new Layer(kind, fill, shown);
                l.original = spec;
                yield l;
            }
            case HIGHLIGHT -> {
                Integer color = baseline ? null : Config.highlightColorFor(id);
                yield new Layer(kind, color == null ? Fill.OFF : Fill.SOLID,
                        ColorSpec.solid(color != null ? color : 0xFF4A90D9));
            }
        };
        layers.put(kind, layer);
    }

    private void loadExtras() {
        bannerRef = Config.bannerRefFor(id);
        bannerTexture = bannerRef == null ? null : BannerTextures.resolve(bannerRef);
        if (bannerTexture != null) {
            layer(Kind.BANNER).fill = Fill.IMAGE;
        } else {
            bannerRef = null;
        }
        syncAnimation();
        boxRef = Config.boxTextureRefFor(id);
        boxTexture = boxRef == null ? null : BoxTextures.resolve(boxRef);
        if (boxTexture != null && layer(Kind.BOX).on()) {
            layer(Kind.BOX).fill = Fill.IMAGE;
        } else if (boxTexture == null) {
            boxRef = null;
        }
        boxDarken = Config.boxDarkenFor(id);
        boxOpacity = Config.boxOpacityFor(id);
        split = Config.twoToneSplitFor(id);
        cutoff = Config.scrollCutoffFor(id);
        outlineSquare = Config.textOutlineSquare(id);
        int[] offset = Config.textShadowOffset(id);
        shadowDx = offset[0];
        shadowDy = offset[1];
    }

    // Animation and derived values
    void syncAnimation() {
        var animation = bannerTexture == null ? null : BannerAnimation.get(bannerTexture).orElse(null);
        bannerAnimated = animation != null && animation.cycles();
        bannerFrameTicks = bannerAnimated ? animation.frameTicks() : 2;
    }

    ColorSpec bannerSpec() {
        return layer(Kind.BANNER).spec();
    }

    ColorSpec textSpec() {
        return layer(Kind.TEXT).spec();
    }

    TwoToneText.Look look() {
        Layer text2 = layer(Kind.TEXT2);
        Layer outline = layer(Kind.OUTLINE);
        Layer shadow = layer(Kind.SHADOW);
        boolean vanillaShadow = shadow.fill == Fill.AUTO;
        ColorSpec manual = shadow.fill == Fill.SOLID || shadow.fill == Fill.GRADIENT ? shadow.spec() : null;
        if (manual != null && !manual.isGradient() && (manual.color1() >>> 24) == 0) {
            manual = null;
        }
        return new TwoToneText.Look(textSpec(), text2.on() ? text2.spec() : null, split, vanillaShadow, manual,
                shadowDx, shadowDy, outline.on() ? outline.spec() : null, outlineSquare);
    }

    boolean boxVisible() {
        return layer(Kind.BOX).on();
    }

    int boxArgb() {
        return layer(Kind.BOX).solid();
    }

    ResourceLocation boxImage() {
        return layer(Kind.BOX).fill == Fill.IMAGE ? boxTexture : null;
    }

    // Change detection
    String fingerprint() {
        StringBuilder out = new StringBuilder();
        for (Kind kind : Kind.values()) {
            Layer l = layer(kind);
            out.append(kind).append(':').append(l.fill).append(':')
                    .append(Config.formatColorSpec(l.spec(), true)).append(';');
        }
        out.append(bannerRef).append(';').append(bannerAnimated).append(';').append(bannerFrameTicks).append(';')
                .append(boxRef).append(';').append(boxDarken).append(';').append(boxOpacity).append(';')
                .append(split).append(';').append(cutoff).append(';').append(outlineSquare).append(';')
                .append(shadowDx).append(',').append(shadowDy);
        return out.toString();
    }

    // Saving to config
    void write() {
        // Banner
        Layer banner = layer(Kind.BANNER);
        if (banner.fill != Fill.IMAGE) {
            ColorSpec bannerSpec = banner.spec();
            Config.clearSectionBanner(id);
            if (OverrideDiff.sameSpec(bannerSpec, Config.bannerColorBaseline(id))) {
                Config.clearSectionColor(id);
            } else {
                Config.setSectionColor(id, bannerSpec);
            }
            LiveColors.apply(id, bannerSpec);
        } else if (bannerRef == null) {
            Config.clearSectionBanner(id);
        } else if (bannerTexture != null) {
            if (bannerRef.equals(Config.bannerRefBaseline(id))) {
                Config.revealBannerBaseline(id);
            } else {
                Config.setSectionBanner(id, bannerRef);
            }
            LiveColors.applyTexture(id, bannerTexture);
            if (BannerAnimation.isAnimatable(bannerTexture)) {
                var current = BannerAnimation.get(bannerTexture).orElseThrow();
                if (current.cycles() != bannerAnimated || (bannerAnimated && current.frameTicks() != bannerFrameTicks)) {
                    Config.setAnimatedBanner(bannerTexture, bannerAnimated ? bannerFrameTicks : 0);
                    BannerAnimation.invalidate(bannerTexture);
                }
            }
        }

        // Title text
        ColorSpec textSpec = textSpec();
        if (OverrideDiff.sameSpec(textSpec, Config.textColorBaseline(id))) {
            Config.clearTextColor(id);
        } else {
            Config.setTextColor(id, textSpec);
        }
        LiveColors.applyTextColor(id, textSpec);
        Config.setScrollCutoff(id, cutoff);

        // Text box
        Layer box = layer(Kind.BOX);
        if (box.on() != Config.tintedTextBoxBaseline(id)) {
            Config.setTintedTextBoxFor(id, box.on());
        } else {
            Config.clearTintedTextBoxFor(id);
        }
        if (box.fill == Fill.IMAGE && boxRef != null && boxTexture != null) {
            Config.setSectionBoxTexture(id, boxRef);
        } else if (box.on() || (box.fill == Fill.IMAGE && boxRef == null)) {
            Config.clearSectionBoxTexture(id);
        }
        if (box.solid() == Config.boxColorBaseline(id)) {
            Config.clearBoxColor(id);
        } else {
            Config.setBoxColor(id, box.solid());
        }
        if (OverrideDiff.sameFloat(boxDarken, Config.boxDarkenBaseline(id))) {
            Config.clearBoxDarken(id);
        } else {
            Config.setBoxDarken(id, boxDarken);
        }
        if (OverrideDiff.sameFloat(boxOpacity, Config.boxOpacityBaseline(id))) {
            Config.clearBoxOpacity(id);
        } else {
            Config.setBoxOpacity(id, boxOpacity);
        }

        // Secondary text
        Layer text2 = layer(Kind.TEXT2);
        if (text2.on()) {
            ColorSpec secondarySpec = text2.spec();
            if (OverrideDiff.sameSpec(secondarySpec, Config.textSecondaryColorBaseline(id))) {
                Config.clearTextSecondaryColor(id);
            } else {
                Config.setTextSecondaryColor(id, secondarySpec);
            }
            if (OverrideDiff.sameFloat(split, Config.twoToneSplitBaseline(id))) {
                Config.clearTwoToneSplit(id);
            } else {
                Config.setTwoToneSplit(id, split);
            }
        } else {
            Config.hideTextSecondaryColor(id);
            Config.clearTwoToneSplit(id);
        }

        // Outline
        Layer outline = layer(Kind.OUTLINE);
        if (!outline.on()) {
            Config.hideTextOutlineColor(id);
        } else if (OverrideDiff.sameSpec(outline.spec(), Config.textOutlineColorBaseline(id))) {
            Config.clearTextOutlineColor(id);
        } else {
            Config.setTextOutlineColor(id, outline.spec());
        }
        Config.setTextOutlineSquare(id, outline.on() && outlineSquare);

        // Shadow
        Layer shadow = layer(Kind.SHADOW);
        if (shadow.on() == Config.titleTextShadowBaseline(id)) {
            Config.clearTitleTextShadow(id);
        } else {
            Config.setTitleTextShadow(id, shadow.on());
        }
        Integer shadowBaseline = Config.textShadowColorBaseline(id);
        if (shadow.fill == Fill.SOLID || shadow.fill == Fill.GRADIENT) {
            ColorSpec spec = shadow.spec();
            if (!spec.isGradient() && shadowBaseline != null && spec.color1() == shadowBaseline) {
                Config.clearTextShadowColor(id);
            } else {
                Config.setTextShadowSpec(id, spec);
            }
        } else if (shadow.fill == Fill.AUTO) {
            Config.useAutoTextShadow(id);
        } else {
            Config.clearTextShadowColor(id);
        }
        Config.setTextShadowOffset(id, shadowDx, shadowDy);

        // Highlight on main tabs
        if (mainTab) {
            Layer highlight = layer(Kind.HIGHLIGHT);
            if (highlight.on()) {
                Config.setHighlightColor(id, highlight.solid());
            } else {
                Config.clearHighlightColor(id);
            }
        }
    }

    // Snapshots
    LayerDraft snapshot() {
        LayerDraft d = new LayerDraft(id, mainTab);
        d.restore(this);
        return d;
    }

    void restore(LayerDraft from) {
        take(from, true);
    }

    private void take(LayerDraft from, boolean highlight) {
        for (Kind kind : Kind.values()) {
            if (kind != Kind.HIGHLIGHT || highlight) {
                layers.put(kind, new Layer(from.layer(kind)));
            }
        }
        bannerRef = from.bannerRef;
        bannerTexture = from.bannerTexture;
        bannerAnimated = from.bannerAnimated;
        bannerFrameTicks = from.bannerFrameTicks;
        boxRef = from.boxRef;
        boxTexture = from.boxTexture;
        boxDarken = from.boxDarken;
        boxOpacity = from.boxOpacity;
        split = from.split;
        cutoff = from.cutoff;
        outlineSquare = from.outlineSquare;
        shadowDx = from.shadowDx;
        shadowDy = from.shadowDy;
    }

    // Copy and paste clipboard
    private static LayerDraft clip;

    static boolean hasClip() {
        return clip != null;
    }

    static void copy(LayerDraft source) {
        clip = source.snapshot();
    }

    static void copyFrom(ResourceLocation source) {
        clip = load(source, false);
    }

    void paste() {
        if (clip != null) {
            take(clip, false);
        }
    }

    static void duplicate(ResourceLocation from, ResourceLocation to) {
        LayerDraft d = load(to, false);
        d.take(load(from, false), false);
        d.write();
    }

    static void pasteOnto(ResourceLocation target) {
        if (clip == null) {
            return;
        }
        LayerDraft d = load(target, false);
        d.paste();
        d.write();
    }
}
