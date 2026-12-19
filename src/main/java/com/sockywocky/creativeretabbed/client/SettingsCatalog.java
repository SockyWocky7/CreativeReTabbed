package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;

import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class SettingsCatalog {

    // Option kinds
    public enum Kind { TOGGLE, CHOICE, SLIDER, NUMBER, TEXT, COLOR, LIST }

    // Records
    public record Option(String key, ModConfigSpec.ConfigValue<?> value, ModConfigSpec.ValueSpec spec,
            Kind kind, Component title, Component description, String search) {

        public Object current() {
            return value.get();
        }

        public boolean isDefault() {
            return Objects.equals(value.get(), spec.getDefault());
        }
    }

    public record Group(Component title, List<Option> options) {}

    public record Category(String key, Component label, List<Group> groups) {}

    // Lang prefixes and limits
    private static final String PREFIX = ReTabbed.MODID + ".configuration.";
    private static final String CHOICE_PREFIX = ReTabbed.MODID + ".choice.";
    public static final String DEV_SECTION = "devmode";
    private static final long SLIDER_SPAN_LIMIT = 4096L;

    private static final Set<String> LIVE_CATEGORIES = Set.of("absorption", "autoCombines", "appearance", "saved");

    // Keys hidden from the settings screens
    private static final Set<String> HIDDEN_KEYS = Set.of(
            "autoNoticeShows", "welcomeSeen", "updateSeen", "editorHintSeen", "tabGroupsMigrated", "tabHintSeen", "sectionHintSeen", "menuTour", "studioTour",
            "editorTour", "arrangerTour", "bannerTour", "bannerImageTour", "bannerColorTour", "addSectionTour",
            "defaultBannerColor", "defaultBannerGradient", "tintedTextBox", "defaultBoxColor", "defaultBoxDarken",
            "defaultBoxOpacity", "defaultTextColor", "defaultTextGradient", "twoToneText", "defaultTextSecondaryColor",
            "defaultTextSecondaryGradient", "defaultTwoToneSplit", "defaultScrollCutoff", "titleTextShadow",
            "defaultTextShadowColor", "defaultTextOutlineColor", "defaultTextOutlineGradient", "itemHighlightColor",
            "menuAccentHue", "menuAccentSaturationDefault", "menuAccentColor", "tabEditorTips", "showAllBanners", "bannerGalleryColumns",
            "forceInclude", "forceExclude", "routes", "extraMainSections", "hubMoves", "hubsOff", "hubsOn", "hubPicks",
            "sectionColors", "banners", "animatedBanners", "alwaysAnimatedBanners", "extraBannerPool",
            "highlightColors", "boxColors", "boxTextures", "boxDarkens", "boxOpacities", "textBoxSections",
            "textColors", "textSecondaryColors", "textSplits", "scrollCutoffs", "titleTextShadowSections",
            "textShadowColors", "textShadowOffsets", "textOutlineColors", "textOutlineShapes", "tabOrder",
            "sectionOrder", "sectionNames", "collapsedSections", "unlocked");

    private static final Map<String, ModConfigSpec.BooleanValue> PARENTS = Map.of(
            "cacheIconsCreative", Config.CACHE_ITEM_ICONS,
            "cacheIconsTabs", Config.CACHE_ITEM_ICONS,
            "cacheIconsStudio", Config.CACHE_ITEM_ICONS,
            "cacheIconsJei", Config.CACHE_ITEM_ICONS,
            "cacheIconsEmi", Config.CACHE_ITEM_ICONS,
            "cacheIconsRei", Config.CACHE_ITEM_ICONS,
            "itemHighlightFadeInMs", Config.ANIM_ITEM_HIGHLIGHT,
            "itemHighlightFadeOutMs", Config.ANIM_ITEM_HIGHLIGHT);

    private static final Map<String, String> NEEDS_MOD = Map.of(
            "cacheIconsJei", "jei",
            "cacheIconsEmi", "emi",
            "cacheIconsRei", "roughlyenoughitems",
            "recipeViewerSmoothScroll", "emi",
            "musicButton", MusicNotificationSupport.MOD_ID);

    // Construction
    private SettingsCatalog() {}

    // Child and availability checks
    public static boolean isChild(Option option) {
        return PARENTS.containsKey(option.key());
    }

    public static boolean parentOff(Option option) {
        ModConfigSpec.BooleanValue parent = PARENTS.get(option.key());
        return parent != null && !parent.get();
    }

    private static boolean unavailable(String key) {
        String modId = NEEDS_MOD.get(key);
        return modId != null && !ModList.get().isLoaded(modId);
    }

    // Layout records
    private record Place(String category, String label, List<Slot> groups) {}

    private record Slot(String label, List<String> keys) {}

    // Lang key fragments
    private static final String CATEGORY = "settings.category.";
    private static final String GROUP = "settings.group.";
    private static final String CONFIG = "configuration.";
    private static final String GENERAL = "settings.general";

    // Screen layout of categories and groups
    private static final List<Place> LAYOUT = List.of(
            place("creative", CONFIG + "creative",
                    slot(GROUP + "itemGrid", "smoothCreativeGrid", "stickySectionBanners", "gridBridge",
                            "showCollapseToggle"),
                    slot(GROUP + "panels", "creativeSearchButton", "creativeEditButton", "creativeSectionButton",
                            "indexPanelStyle", "creativeToolsLook", "fabricPageArrows"),
                    slot(GROUP + "recipeViewers", "recipeViewerSmoothScroll")),
            place("menus", CONFIG + "menus",
                    slot(GENERAL, "seasonalTitles"),
                    slot(GROUP + "sectionList", "organizerBannerRows", "colorsSidebarSide"),
                    slot(GROUP + "tabEditor", "libraryGroupByMod", "musicButton"),
                    slot(GROUP + "arranger", "tabEditorLayout"),
                    slot(GROUP + "bannerEditor", "bannerEditorPreviewTop", "gradientCellSize")),
            place(AutoCombineRows.CATEGORY, CATEGORY + "autoCombines",
                    slot(GROUP + "autoMain", "sameModDetection", "classicCreateOnlyCombines")),
            place("animations", CONFIG + "animations",
                    slot(GENERAL, "allAnimations", "menuSlide", "smoothScroll"),
                    slot(CONFIG + "creative", "tabMotion", "itemHighlightFade", "itemHighlightFadeInMs", "itemHighlightFadeOutMs"),
                    slot(GROUP + "sectionList", "menuEntrance", "titleGlint"),
                    slot(GROUP + "tabEditor", "itemSlide", "itemPop", "paneResize", "controlTips"),
                    slot(GROUP + "bannerEditor", "layerHoverPulse")),
            place("sounds", CONFIG + "sounds",
                    slot(GENERAL, "allSounds", "sliderSounds", "dragSounds", "snapSounds", "pickupSounds", "deleteSounds")),
            place("online", CONFIG + "online",
                    slot(GROUP + "updates", "checkForUpdates"),
                    slot(GROUP + "communityBanners", "showNewBanners", "fetchOnlineBanners", "bannerManifestUrl",
                            "bannerPoolsManifestUrl"),
                    slot(GROUP + "communityText", "fetchOnlineBoxTextures", "boxManifestUrl")),
            place("classic", CATEGORY + "classic",
                    slot(CONFIG + "creative", "classicSectionSidebar"),
                    slot(CONFIG + "menus", "classicOrganizerLayout", "classicSectionListStyle",
                            "classicColorEditor", "classicTabEditor")),
            place("advanced", CATEGORY + "advanced",
                    slot(GROUP + "iconCache", "cacheItemIcons", "cacheIconsCreative", "cacheIconsTabs",
                            "cacheIconsStudio", "cacheIconsJei", "cacheIconsEmi", "cacheIconsRei"),
                    slot(GROUP + "diagnostics", "bannerDrawDiagnostics")),
            place(DEV_SECTION, CONFIG + DEV_SECTION,
                    slot(CONFIG + DEV_SECTION, "hideDevElements", "localTesting", "fakeUpdateAvailable",
                            "unrestrictedBannerPools", "textEditor")));

    // Layout builders
    private static Place place(String key, String label, Slot... groups) {
        return new Place(key, label, List.of(groups));
    }

    private static Slot slot(String label, String... keys) {
        return new Slot(label, List.of(keys));
    }

    // Building the category list
    public static List<Category> build() {
        return arrange(buildByFile());
    }

    private static List<Category> arrange(List<Category> byFile) {
        Map<String, Option> remaining = new LinkedHashMap<>();
        for (Category category : byFile) {
            for (Group group : category.groups()) {
                for (Option option : group.options()) {
                    remaining.put(option.key(), option);
                }
            }
        }
        List<Category> categories = new ArrayList<>();
        for (Place place : LAYOUT) {
            List<Group> groups = new ArrayList<>();
            for (Slot slot : place.groups()) {
                List<Option> options = new ArrayList<>();
                for (String key : slot.keys()) {
                    Option option = remaining.remove(key);
                    if (option != null) {
                        options.add(option);
                    }
                }
                addSorted(groups, text(slot.label()), options);
            }
            if (!groups.isEmpty()) {
                categories.add(new Category(place.category(), text(place.label()), groups));
            }
        }
        for (Category category : byFile) {
            List<Group> groups = new ArrayList<>();
            for (Group group : category.groups()) {
                List<Option> options = new ArrayList<>();
                for (Option option : group.options()) {
                    if (remaining.remove(option.key()) != null) {
                        options.add(option);
                    }
                }
                addSorted(groups, group.title(), options);
            }
            if (!groups.isEmpty()) {
                categories.add(new Category(category.key(), category.label(), groups));
            }
        }
        return categories;
    }

    // Sorting and labels
    private static void addSorted(List<Group> groups, Component title, List<Option> options) {
        if (options.isEmpty()) {
            return;
        }
        options.sort(Comparator.comparingInt(option -> rank(option.kind())));
        groups.add(new Group(title, options));
    }

    private static int rank(Kind kind) {
        return switch (kind) {
            case TOGGLE -> 0;
            case CHOICE -> 1;
            case SLIDER -> 2;
            case COLOR -> 3;
            case NUMBER -> 4;
            case TEXT -> 5;
            case LIST -> 6;
        };
    }

    private static Component text(String key) {
        return Component.translatableWithFallback(ReTabbed.MODID + '.' + key,
                prettify(key.substring(key.lastIndexOf('.') + 1)));
    }

    // Reading config definitions
    private static List<Category> buildByFile() {
        ModConfigSpec spec = Config.spec();
        UnmodifiableConfig specTree = spec.getSpec();
        UnmodifiableConfig valueTree = spec.getValues();
        List<Category> categories = new ArrayList<>();
        List<Option> loose = new ArrayList<>();

        for (UnmodifiableConfig.Entry entry : specTree.entrySet()) {
            String key = entry.getKey();
            Object node = entry.getRawValue();
            Object values = valueTree.get(List.of(key));
            if (node instanceof UnmodifiableConfig section && values instanceof UnmodifiableConfig sectionValues) {
                if (DEV_SECTION.equals(key) && !DevMode.isUnlocked()) {
                    continue;
                }
                Category category = category(key, section, sectionValues);
                if (category != null) {
                    categories.add(category);
                }
            } else if (node instanceof ModConfigSpec.ValueSpec valueSpec
                    && values instanceof ModConfigSpec.ConfigValue<?> configValue && !HIDDEN_KEYS.contains(key)) {
                loose.add(option(key, configValue, valueSpec));
            }
        }

        if (!loose.isEmpty()) {
            Component label = Component.translatable("creativeretabbed.settings.general");
            categories.add(0, new Category("general", label, List.of(new Group(label, loose))));
        }
        return categories;
    }

    private static Category category(String key, UnmodifiableConfig section, UnmodifiableConfig values) {
        Component label = label(key);
        List<Group> groups = new ArrayList<>();
        List<Option> direct = leaves(section, values);
        if (!direct.isEmpty()) {
            groups.add(new Group(label, direct));
        }
        for (UnmodifiableConfig.Entry entry : section.entrySet()) {
            if (entry.getRawValue() instanceof UnmodifiableConfig childSpec
                    && values.get(List.of(entry.getKey())) instanceof UnmodifiableConfig childValues) {
                List<Option> options = leaves(childSpec, childValues);
                if (!options.isEmpty()) {
                    groups.add(new Group(label(entry.getKey()), options));
                }
            }
        }
        return groups.isEmpty() ? null : new Category(key, label, groups);
    }

    private static List<Option> leaves(UnmodifiableConfig specTree, UnmodifiableConfig valueTree) {
        List<Option> options = new ArrayList<>();
        for (UnmodifiableConfig.Entry entry : specTree.entrySet()) {
            if (entry.getRawValue() instanceof ModConfigSpec.ValueSpec valueSpec
                    && valueTree.get(List.of(entry.getKey())) instanceof ModConfigSpec.ConfigValue<?> configValue
                    && !HIDDEN_KEYS.contains(entry.getKey()) && !unavailable(entry.getKey())) {
                options.add(option(entry.getKey(), configValue, valueSpec));
            }
        }
        return options;
    }

    // Option creation
    private static Option option(String key, ModConfigSpec.ConfigValue<?> value, ModConfigSpec.ValueSpec spec) {
        Component title = label(key);
        Component description = description(key, spec);
        String search = (title.getString() + ' ' + description.getString() + ' ' + key).toLowerCase(Locale.ROOT);
        return new Option(key, value, spec, kindOf(key, spec), title, description, search);
    }

    // Text for values
    public static String choiceLabel(Enum<?> value) {
        String key = CHOICE_PREFIX + value.getDeclaringClass().getSimpleName() + '.' + value.name();
        return Component.translatableWithFallback(key, prettify(value)).getString();
    }

    private static String prettify(Enum<?> value) {
        StringBuilder out = new StringBuilder(value.name().length());
        for (String part : value.name().toLowerCase(Locale.ROOT).split("_")) {
            if (part.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(part.charAt(0))).append(part, 1, part.length());
        }
        return out.toString();
    }

    // Labels and tooltips
    private static Component label(String key) {
        return Component.translatableWithFallback(PREFIX + key, prettify(key));
    }

    private static Component description(String key, ModConfigSpec.ValueSpec spec) {
        String translation = spec.getTranslationKey();
        String lang = (translation != null ? translation : PREFIX + key) + ".tooltip";
        return Component.translatableWithFallback(lang, comment(spec.getComment()));
    }

    private static String comment(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (String line : raw.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("Allowed Values:") || trimmed.startsWith("Range:")) {
                continue;
            }
            if (text.length() > 0) {
                text.append(' ');
            }
            text.append(trimmed);
        }
        return text.toString();
    }

    // Option kind from value type
    private static Kind kindOf(String key, ModConfigSpec.ValueSpec spec) {
        if (spec instanceof ModConfigSpec.ListValueSpec) {
            return Kind.LIST;
        }
        Class<?> clazz = spec.getClazz();
        Object fallback = spec.getDefault();
        if (clazz == Boolean.class || fallback instanceof Boolean) {
            return Kind.TOGGLE;
        }
        if ((clazz != null && clazz.isEnum()) || fallback instanceof Enum<?>) {
            return Kind.CHOICE;
        }
        if (fallback instanceof Integer) {
            if (isColorKey(key)) {
                return Kind.COLOR;
            }
            ModConfigSpec.Range<Integer> range = spec.getRange();
            if (range != null && (long) range.getMax() - (long) range.getMin() <= SLIDER_SPAN_LIMIT) {
                return Kind.SLIDER;
            }
            return Kind.NUMBER;
        }
        if (fallback instanceof Double || fallback instanceof Float) {
            return spec.getRange() != null ? Kind.SLIDER : Kind.NUMBER;
        }
        if (fallback instanceof Number) {
            return Kind.NUMBER;
        }
        return Kind.TEXT;
    }

    private static boolean isColorKey(String key) {
        return key.toLowerCase(Locale.ROOT).endsWith("color");
    }

    // Value access and writes
    public static Enum<?>[] choices(Option option) {
        Class<?> clazz = option.spec().getClazz();
        if (clazz != null && clazz.isEnum()) {
            return (Enum<?>[]) clazz.getEnumConstants();
        }
        if (option.current() instanceof Enum<?> value) {
            return value.getDeclaringClass().getEnumConstants();
        }
        return new Enum<?>[0];
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void stage(Option option, Object value) {
        ((ModConfigSpec.ConfigValue) option.value()).set(value);
        Config.mirror(option.value());
    }

    public static void apply(Option option, Object value) {
        stage(option, value);
        Config.save();
    }

    public static boolean accepts(Option option, Object value) {
        return option.spec().test(value);
    }

    public static boolean acceptsElement(Option option, Object element) {
        if (option.spec() instanceof ModConfigSpec.ListValueSpec list) {
            return list.testElement(element);
        }
        return true;
    }

    public static String newElement(Option option) {
        if (option.spec() instanceof ModConfigSpec.ListValueSpec list && list.getNewElementSupplier() != null) {
            Object created = list.getNewElementSupplier().get();
            return created == null ? "" : String.valueOf(created);
        }
        return "";
    }

    public static boolean affectsMenu(ModConfigSpec.ConfigValue<?> value) {
        List<String> path = value.getPath();
        return !path.isEmpty() && LIVE_CATEGORIES.contains(path.get(0));
    }

    // Text parsing and display
    public static String display(Option option) {
        Object current = option.current();
        if (option.kind() == Kind.COLOR && current instanceof Integer value) {
            return String.format("#%08X", value);
        }
        if (option.kind() == Kind.SLIDER && current instanceof Double value) {
            return String.format(Locale.ROOT, "%.2f", value);
        }
        return String.valueOf(current);
    }

    static Component invalidValue(Option option) {
        String key = "creativeretabbed.settings.invalid.";
        if (option.kind() == Kind.COLOR) {
            return Component.translatable(key + "color");
        }
        if (option.kind() == Kind.TEXT && option.key().endsWith("Url")) {
            return Component.translatable(key + "url");
        }
        var range = option.spec().getRange();
        if (range != null) {
            return Component.translatable(key + "range", range.getMin(), range.getMax());
        }
        return Component.translatable(key + "value", option.spec().getDefault());
    }

    public static Object parse(Option option, String text) {
        String trimmed = text.trim();
        Object current = option.current();
        try {
            Object parsed;
            if (option.kind() == Kind.COLOR) {
                String hex = trimmed.startsWith("#") ? trimmed.substring(1) : trimmed;
                if (hex.startsWith("0x") || hex.startsWith("0X")) {
                    hex = hex.substring(2);
                }
                if (hex.isEmpty() || hex.length() > 8) {
                    return null;
                }
                long raw = Long.parseLong(hex, 16);
                parsed = (int) (hex.length() <= 6 ? raw | 0xFF000000L : raw);
            } else if (current instanceof Integer) {
                parsed = Integer.decode(trimmed);
            } else if (current instanceof Long) {
                parsed = Long.decode(trimmed);
            } else if (current instanceof Double) {
                parsed = Double.parseDouble(trimmed);
            } else {
                parsed = trimmed;
            }
            return accepts(option, parsed) ? parsed : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // Slider mapping
    public static double sliderFraction(Option option) {
        Object current = option.current();
        if (current instanceof Integer value) {
            ModConfigSpec.Range<Integer> range = option.spec().getRange();
            if (range == null) {
                return 0;
            }
            double span = range.getMax() - (double) range.getMin();
            return span <= 0 ? 0 : (value - range.getMin()) / span;
        }
        if (current instanceof Double value) {
            ModConfigSpec.Range<Double> range = option.spec().getRange();
            if (range == null) {
                return 0;
            }
            double span = range.getMax() - range.getMin();
            return span <= 0 ? 0 : (value - range.getMin()) / span;
        }
        return 0;
    }

    public static Object sliderValue(Option option, double fraction) {
        double clamped = Math.max(0, Math.min(1, fraction));
        Object value;
        if (option.current() instanceof Integer) {
            ModConfigSpec.Range<Integer> range = option.spec().getRange();
            if (range == null) {
                return null;
            }
            value = range.getMin() + (int) Math.round(clamped * (range.getMax() - (double) range.getMin()));
        } else {
            ModConfigSpec.Range<Double> range = option.spec().getRange();
            if (range == null) {
                return null;
            }
            double raw = range.getMin() + clamped * (range.getMax() - range.getMin());
            value = Math.round(raw * 100d) / 100d;
        }
        return accepts(option, value) ? value : null;
    }

    // List values
    public static List<String> listValue(Option option) {
        List<String> out = new ArrayList<>();
        if (option.current() instanceof List<?> values) {
            for (Object value : values) {
                out.add(String.valueOf(value));
            }
        }
        return out;
    }

    // Key to display text
    public static String prettify(String key) {
        StringBuilder out = new StringBuilder(key.length() + 6);
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (i == 0) {
                out.append(Character.toUpperCase(c));
            } else if (Character.isUpperCase(c) && !Character.isUpperCase(key.charAt(i - 1))) {
                out.append(' ').append(c);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
