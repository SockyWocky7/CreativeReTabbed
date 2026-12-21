package com.sockywocky.creativeretabbed;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.sockywocky.creativeretabbed.autocombine.AutoPlan;
import com.sockywocky.creativeretabbed.client.BannerTextures;
import com.sockywocky.creativeretabbed.client.ColorSpec;
import com.sockywocky.creativeretabbed.client.GradientSpec;
import com.sockywocky.creativeretabbed.client.ColorUtil;
import com.sockywocky.creativeretabbed.client.SectionArt;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.client.simulated.SimulatedSupport;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLooks;
import com.sockywocky.creativeretabbed.nativesections.NativeSeedCleanup;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

public class Config {
    // Spec builder
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final int GALLERY_COLUMNS_MAX = 2;
    public static final int MENU_SATURATION_DEFAULT = 100;
    public static final int MENU_SATURATION_MAX = 200;
    public static final int AUTO_NOTICE_MAX = 3;
    public static final int SHADOW_OFFSET_DEFAULT = 1;
    public static final int SHADOW_OFFSET_MAX = 3;

    // Built-in tab rules
    private static final Set<String> BUILTIN_INCLUDE = Set.of(
            "bits_n_bobs:bnb_based",
            "bits_n_bobs:bnb_palettes",
            "bits_n_bobs:bnb_deco",
            "create_more_automation:create_more_automation");

    private static final Map<String, String> BUILTIN_ROUTES = Map.of(
            "bits_n_bobs:bnb_palettes", "create:palettes",
            "bits_n_bobs:bnb_deco", "create:palettes",
            "railways:palettes", "create:palettes");

    private static final Set<String> BUILTIN_EXCLUDE = Set.of();

    // Config group: absorption
    static {
        BUILDER.comment("Which addon tabs get absorbed into Create, and where.")
                .push("absorption");
    }

    public static final ModConfigSpec.ConfigValue<List<? extends String>> FORCE_INCLUDE = BUILDER
            .comment("Tab IDs to always absorb under Create, even without a Create dependency.")
            .defineListAllowEmpty("forceInclude", List.of(), () -> "somemod:main", Config::isValidTabId);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> FORCE_EXCLUDE = BUILDER
            .comment("Tab IDs to never absorb; they keep their own standalone tab.")
            .defineListAllowEmpty("forceExclude", List.of(), () -> "somemod:main", Config::isValidTabId);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> ROUTES = BUILDER
            .comment("Fold a tab into a chosen Create parent tab. Format: \"<addonTabId> > <parentTabId>\",",
                    "e.g. \"somemod:deco > create:palettes\".")
            .defineListAllowEmpty("routes", List.of(), () -> "somemod:deco > create:palettes", Config::isValidRoute);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> EXTRA_MAIN_SECTIONS = BUILDER
            .comment("Tabs promoted to hub status (can have others folded into them) even without routes",
                    "pointing at them yet. Managed via shift+\"+\" in the creative menu.")
            .defineListAllowEmpty("extraMainSections", List.of(), () -> "somemod:main", Config::isValidTabId);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> HUB_MOVES = BUILDER
            .comment("Tabs whose group moved to another tab because a different section was put on top.",
                    "Format: \"<oldTabId> > <newTabId>\".")
            .defineListAllowEmpty("hubMoves", List.of(), () -> "create:base > somemod:main", Config::isValidRoute);

    // Config group: auto combines
    static {
        BUILDER.pop();
        BUILDER.comment("Combining other mods' tabs: a mod's extra tabs fold into its main tab, and add-ons fold",
                        "into the mod they extend. Create add-ons are handled by the absorption section above.")
                .push("autoCombines");
    }

    public static final ModConfigSpec.BooleanValue SAME_MOD_DETECTION = BUILDER
            .comment("A mod with several creative tabs gets one main tab, and its other tabs become sections.")
            .define("sameModDetection", true);

    public static final ModConfigSpec.BooleanValue CLASSIC_CREATE_ONLY_COMBINES = BUILDER
            .comment("Turns off every combine in this section. Create add-ons still combine as in older versions.")
            .define("classicCreateOnlyCombines", false);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> HUBS_OFF = BUILDER
            .comment("Mod ids whose combine is turned off, overriding the pack's default.")
            .defineListAllowEmpty("hubsOff", List.of(), () -> "farmersdelight", Config::isValidModId);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> HUBS_ON = BUILDER
            .comment("Mod ids whose combine is turned on even though the pack turned it off.")
            .defineListAllowEmpty("hubsOn", List.of(), () -> "farmersdelight", Config::isValidModId);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> HUB_PICKS = BUILDER
            .comment("Which tab a mod's other tabs fold into. Format: \"<modId> > <tabId>\".")
            .defineListAllowEmpty("hubPicks", List.of(), () -> "somemod > somemod:main", Config::isValidRoute);

    // Config group: appearance
    static {
        BUILDER.pop();
        BUILDER.comment("Default look of section banners, their contrast boxes, and their title text.",
                        "Per-section overrides made in the editors are stored under \"saved\".")
                .push("appearance");
    }

    // Config group: banner defaults
    static {
        BUILDER.comment("The colored bar drawn at the top of each section.")
                .push("banner");
    }

    public static final String DEFAULT_GRAY_GRADIENT = "#FF484848|HORIZONTAL|DITHER_4X4|"
            + "v2:s:L;a:0,0.5;b:1,0.5;p:BAYER_4;n:4;f:0;m:RGB;c:FF262626@0,FF484848@1";

    public static final ModConfigSpec.IntValue DEFAULT_BANNER_COLOR = BUILDER
            .comment("Default section banner color (ARGB int).")
            .defineInRange("defaultBannerColor", 0xFF262626, Integer.MIN_VALUE, Integer.MAX_VALUE);

    public static final ModConfigSpec.ConfigValue<String> DEFAULT_BANNER_GRADIENT = BUILDER
            .comment("Optional gradient for the default banner, as \"<secondHex>|<DIRECTION>|<STYLE>\"",
                    "(DIRECTION: VERTICAL/HORIZONTAL/DIAGONAL_UP/DIAGONAL_DOWN, STYLE: SMOOTH/DITHER_2X2/",
                    "DITHER_4X4/DITHER_TRICOLOR/DITHER_QUADCOLOR), optionally followed by a \"v2:\" layer token.",
                    "The default is a gray that lightens to the right in four dithered steps. Empty means a flat color.")
            .define("defaultBannerGradient", DEFAULT_GRAY_GRADIENT);

    public static final ModConfigSpec.BooleanValue SHOW_ALL_BANNERS = BUILDER
            .comment("Ignore curated banner pools and always show the full gallery.")
            .define("showAllBanners", false);

    public static final ModConfigSpec.IntValue BANNER_GALLERY_COLUMNS = BUILDER
            .comment("How many banners sit side by side in the banner picker (1 or 2).")
            .defineInRange("bannerGalleryColumns", GALLERY_COLUMNS_MAX, 1, GALLERY_COLUMNS_MAX);

    // Config group: box defaults
    static {
        BUILDER.pop();
        BUILDER.comment("The contrast box drawn behind a section's title text.")
                .push("box");
    }

    public static final ModConfigSpec.BooleanValue TINTED_TEXT_BOX = BUILDER
            .comment("Draw a semi-transparent box behind section title text for contrast.")
            .define("tintedTextBox", true);

    public static final ModConfigSpec.IntValue DEFAULT_BOX_COLOR = BUILDER
            .comment("Default tinted-box color (ARGB int).")
            .defineInRange("defaultBoxColor", 0x64000000, Integer.MIN_VALUE, Integer.MAX_VALUE);

    public static final ModConfigSpec.DoubleValue DEFAULT_BOX_DARKEN = BUILDER
            .comment("How much to darken a per-section contrast-box IMAGE when rendered (0 = no darkening,",
                    "1 = fully black). Only applies while a box texture is set.")
            .defineInRange("defaultBoxDarken", 0.0, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue DEFAULT_BOX_OPACITY = BUILDER
            .comment("Opacity of a per-section contrast-box IMAGE when rendered (0 = fully transparent,",
                    "1 = fully opaque). Only applies while a box texture is set.")
            .defineInRange("defaultBoxOpacity", 1.0, 0.0, 1.0);

    // Config group: text defaults
    static {
        BUILDER.pop();
        BUILDER.comment("Section title text: color, shading, outline and shadow.")
                .push("text");
    }

    public static final ModConfigSpec.IntValue DEFAULT_TEXT_COLOR = BUILDER
            .comment("Default section title text color (ARGB int).")
            .defineInRange("defaultTextColor", 0xFFFFFFFF, Integer.MIN_VALUE, Integer.MAX_VALUE);

    public static final ModConfigSpec.ConfigValue<String> DEFAULT_TEXT_GRADIENT = BUILDER
            .comment("Optional gradient for the default text color, as \"<secondHex>|<DIRECTION>\".",
                    "Text gradients always render smooth.")
            .define("defaultTextGradient", "");

    public static final ModConfigSpec.BooleanValue TWO_TONE_TEXT = BUILDER
            .comment("Shade title text two-tone: primary color on top, secondary on bottom of each glyph.")
            .define("twoToneText", true);

    public static final ModConfigSpec.IntValue DEFAULT_TEXT_SECONDARY_COLOR = BUILDER
            .comment("Default secondary text color (ARGB int).")
            .defineInRange("defaultTextSecondaryColor", 0xFFCCCCCC, Integer.MIN_VALUE, Integer.MAX_VALUE);

    public static final ModConfigSpec.ConfigValue<String> DEFAULT_TEXT_SECONDARY_GRADIENT = BUILDER
            .comment("Optional gradient for the default secondary text color, as \"<secondHex>|<DIRECTION>\".")
            .define("defaultTextSecondaryGradient", "");

    public static final ModConfigSpec.DoubleValue DEFAULT_TWO_TONE_SPLIT = BUILDER
            .comment("Default vertical split of two-tone text, as a fraction of glyph height from the top",
                    "(0 = secondary, 1 = primary).")
            .defineInRange("defaultTwoToneSplit", 0.55, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue DEFAULT_SCROLL_CUTOFF = BUILDER
            .comment("Fraction of the banner's title width text must exceed before scrolling. 1.0 (default)",
                    "scrolls only on true overflow; lower values make shorter titles scroll too.")
            .defineInRange("defaultScrollCutoff", 1.0, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue TITLE_TEXT_SHADOW = BUILDER
            .comment("Draw title text with the vanilla drop shadow by default. Per-section overrides take",
                    "precedence.")
            .define("titleTextShadow", true);

    public static final ModConfigSpec.IntValue DEFAULT_TEXT_SHADOW_COLOR = BUILDER
            .comment("Default custom drop-shadow color (ARGB int), used once a section's shadow is",
                    "unlinked from its text color.")
            .defineInRange("defaultTextShadowColor", 0xFF000000, Integer.MIN_VALUE, Integer.MAX_VALUE);

    public static final ModConfigSpec.IntValue DEFAULT_TEXT_OUTLINE_COLOR = BUILDER
            .comment("Default title text outline color (ARGB int). Starting color in the banner editor's",
                    "Outline panel.")
            .defineInRange("defaultTextOutlineColor", 0xFF000000, Integer.MIN_VALUE, Integer.MAX_VALUE);

    public static final ModConfigSpec.ConfigValue<String> DEFAULT_TEXT_OUTLINE_GRADIENT = BUILDER
            .comment("Optional gradient for the default outline color, as \"<secondHex>|<DIRECTION>\".")
            .define("defaultTextOutlineGradient", "");

    // Config group: creative menu
    static {
        BUILDER.pop();
        BUILDER.pop();
        BUILDER.comment("How organized tabs behave inside the creative menu itself.")
                .push("creative");
    }

    public enum IndexPanelStyle { INTEGRATED, CLASSIC }

    public static final ModConfigSpec.EnumValue<IndexPanelStyle> INDEX_PANEL_STYLE = BUILDER
            .comment("Where the creative menu lists a tab's sections: INTEGRATED (default) swaps the scrollbar",
                    "for the section list, opened from a title bar button; CLASSIC opens the 1.5 sidebar on",
                    "the left of the menu from a button in its top-left corner. Always matches",
                    "classicSectionSidebar. Takes effect the next time the creative menu opens.")
            .defineEnum("indexPanelStyle", IndexPanelStyle.INTEGRATED);

    public static final ModConfigSpec.BooleanValue GRID_BRIDGE = BUILDER
            .comment("Draw the one-pixel lines that bridge the gaps the item grid leaves along the top and",
                    "bottom of a section banner. Their colors are taken from the creative menu's own",
                    "texture, so they follow a resource pack; turn this off to leave the grid untouched.")
            .define("gridBridge", true);

    public static final ModConfigSpec.BooleanValue SHOW_COLLAPSE_TOGGLE = BUILDER
            .comment("Show Fancy Tab Sections' collapse/expand button on each banner. Off by default.")
            .define("showCollapseToggle", false);

    public static final ModConfigSpec.BooleanValue STICKY_SECTION_BANNERS = BUILDER
            .comment("Keep each section's banner pinned to the top while scrolling its items, instead of scrolling away.")
            .define("stickySectionBanners", false);

    public static final ModConfigSpec.BooleanValue CREATIVE_SEARCH_BUTTON = BUILDER
            .comment("Show a search button in the creative menu's title bar. It opens a search box over the title",
                    "bar buttons that filters the open tab and the section index.")
            .define("creativeSearchButton", true);

    public static final ModConfigSpec.BooleanValue CREATIVE_EDIT_BUTTON = BUILDER
            .comment("Show an edit button in the creative menu's title bar. It lets you edit the open tab or rearrange banners.")
            .define("creativeEditButton", true);

    public static final ModConfigSpec.BooleanValue CREATIVE_SECTION_BUTTON = BUILDER
            .comment("Show the button in the creative menu's title bar that swaps the scrollbar for the section list.",
                    "Only used by the section rail, not the classic section sidebar.")
            .define("creativeSectionButton", true);

    public static final ModConfigSpec.BooleanValue FABRIC_PAGE_ARROWS = BUILDER
            .comment("Where the creative menu's tab page arrows go. On (default) puts them in the title bar, Fabric",
                    "style. Off keeps NeoForge's stock arrows above the menu. Takes effect the next time the creative",
                    "menu opens.")
            .define("fabricPageArrows", true);

    public enum ToolsLook { NORMAL, ALTERNATE }

    public static final ModConfigSpec.EnumValue<ToolsLook> CREATIVE_TOOLS_LOOK = BUILDER
            .comment("Icon set of the creative menu's search, edit and section list buttons: NORMAL (default) or",
                    "ALTERNATE. Both follow the resource pack: buttons come from its Fabric page arrows and the",
                    "search box from its tab_item_search.png, otherwise they are recolored from the menu palette.")
            .defineEnum("creativeToolsLook", ToolsLook.NORMAL);

    public static final ModConfigSpec.BooleanValue SMOOTH_CREATIVE_GRID = BUILDER
            .comment("Glide the creative item grid and its section banners between rows when scrolling, like the",
                    "section sidebar. Off snaps a whole row per wheel notch, as vanilla does. Follows the Smooth",
                    "Scrolling animation toggle too.")
            .define("smoothCreativeGrid", true);

    public static final ModConfigSpec.BooleanValue RECIPE_VIEWER_SMOOTH_SCROLL = BUILDER
            .comment("Scroll EMI's item lists by rows with a glide instead of flipping whole pages. Off gives EMI its",
                    "own paging back. Follows the Smooth Scrolling animation toggle too.")
            .define("recipeViewerSmoothScroll", true);

    public static final ModConfigSpec.BooleanValue CLASSIC_SECTION_SIDEBAR = BUILDER
            .comment("Use the 1.5 section sidebar on the left of the creative menu instead of the section rail,",
                    "which widens the scrollbar and swaps it for the section list on button press.",
                    "Always matches indexPanelStyle. Takes effect the next time the creative menu opens.")
            .define("classicSectionSidebar", false);

    public static final ModConfigSpec.IntValue ITEM_HIGHLIGHT_COLOR = BUILDER
            .comment("Color of the highlight on a hovered slot in the creative menu and in JEI, EMI and REI, as",
                    "ARGB. The alpha sets its strength. The default matches vanilla.")
            .defineInRange("itemHighlightColor", 0x80FFFFFF, Integer.MIN_VALUE, Integer.MAX_VALUE);

    // Config group: menus
    static {
        BUILDER.pop();
        BUILDER.comment("This mod's own screens: the section list, tab studio, arranger and editors.")
                .push("menus");
    }

    public static final ModConfigSpec.BooleanValue CLASSIC_ORGANIZER_LAYOUT = BUILDER
            .comment("Use the classic (pre-1.3) organizer menu: centered column, per-row Edit button, no search or sidebar.")
            .define("classicOrganizerLayout", false);

    public static final ModConfigSpec.BooleanValue CLASSIC_SECTION_LIST_STYLE = BUILDER
            .comment("Use the older, tighter spacing in the section list menu.",
                    "Ignored by the classic organizer layout.")
            .define("classicSectionListStyle", false);

    public static final ModConfigSpec.BooleanValue CLASSIC_COLOR_EDITOR = BUILDER
            .comment("Use the classic banner color editor (two-stop gradients, cycle buttons) instead of the",
                    "layered editor. Layered gradients saved by the new editor are kept but shown as their",
                    "nearest classic equivalent while this is on.")
            .define("classicColorEditor", false);

    public static final ModConfigSpec.BooleanValue CLASSIC_TAB_EDITOR = BUILDER
            .comment("Use the classic tab editor (header and footer rows) instead of the top bar or side bar",
                    "layouts.")
            .define("classicTabEditor", false);

    public enum TabEditorLayout { TOP_BAR, SIDE_BAR }

    public static final ModConfigSpec.EnumValue<TabEditorLayout> TAB_EDITOR_LAYOUT = BUILDER
            .comment("How the tab editor arranges its tools: TOP_BAR (every tool in one toolbar above framed",
                    "panes) or SIDE_BAR (a column of tools on the left edge). classicTabEditor overrides this.")
            .defineEnum("tabEditorLayout", TabEditorLayout.TOP_BAR);

    public static final ModConfigSpec.BooleanValue TAB_EDITOR_TIPS = BUILDER
            .comment("Show the control tips in the top bar and side bar tab editor layouts. They play through",
                    "once and then switch this off; the editor's ... menu turns them back on.")
            .define("tabEditorTips", true);

    public static final ModConfigSpec.BooleanValue LIBRARY_GROUP_BY_MOD = BUILDER
            .comment("Group the item library in tab studio by mod, in creative menu order, with a divider",
                    "per mod. Off lists every item alphabetically.")
            .define("libraryGroupByMod", true);

    public static final ModConfigSpec.BooleanValue MUSIC_BUTTON = BUILDER
            .comment("Show the music disc button in All Settings and the tab editor when Music Notification",
                    "is installed. It opens Music Notification's track list beside your work.")
            .define("musicButton", true);

    public enum SidebarSide { LEFT, RIGHT }

    public static final ModConfigSpec.EnumValue<SidebarSide> COLORS_SIDEBAR_SIDE = BUILDER
            .comment("Which edge of the section list screen keeps its tool sidebar: LEFT (default,",
                    "matching the All Settings screen, which also keeps its sidebar on the left) or",
                    "RIGHT. Ignored by the classic organizer layout, which has no sidebar.")
            .defineEnum("colorsSidebarSide", SidebarSide.LEFT);

    public static final ModConfigSpec.IntValue MENU_ACCENT_HUE = BUILDER
            .comment("Hue in degrees for every accent: button",
                    "outlines, text, rules, scrollbars and highlights. 205 is Create's own blue;",
                    "raise it toward 280 for purple, drop it toward 120 for green. Use -1 for a",
                    "neutral grayscale theme with no color at all.")
            .defineInRange("menuAccentHue", 205, -1, 360);

    public static final ModConfigSpec.IntValue MENU_ACCENT_SATURATION_DEFAULT = BUILDER
            .comment("Saturation of every accent, as a percentage of the accent color. 100 leaves it",
                    "exactly as authored, 0 is grayscale and 200 doubles the intensity.")
            .defineInRange("menuAccentSaturationDefault", MENU_SATURATION_DEFAULT, 0, MENU_SATURATION_MAX);

    public static final ModConfigSpec.IntValue MENU_ACCENT_COLOR = BUILDER
            .comment("Accent color picked in the Accent Color menu, as a decimal RGB number. When set, it",
                    "replaces menuAccentHue and menuAccentSaturationDefault. -1 means no color is picked.")
            .defineInRange("menuAccentColor", -1, -1, 0xFFFFFF);

    public static final ModConfigSpec.BooleanValue BANNER_EDITOR_PREVIEW_TOP = BUILDER
            .comment("Where the banner preview sits in the editor: true = under the title, false = above",
                    "the OK/Cancel buttons.")
            .define("bannerEditorPreviewTop", false);

    public static final ModConfigSpec.BooleanValue ORGANIZER_BANNER_ROWS = BUILDER
            .comment("Show each section in the section list as its full banner, the way it looks in the",
                    "creative menu, instead of a small preview with the name beside it.")
            .define("organizerBannerRows", false);

    public static final ModConfigSpec.BooleanValue SEASONAL_TITLES = BUILDER
            .comment("Holiday and event colors on the menu titles, set from the mod's GitHub. Clicking any",
                    "menu title also turns this on or off.")
            .define("seasonalTitles", true);

    public static final ModConfigSpec.IntValue GRADIENT_CELL_SIZE = BUILDER
            .comment("Pixel chunkiness of the hue/saturation/value gradients in the banner editor. 1 =",
                    "smooth, higher = blockier.")
            .defineInRange("gradientCellSize", 5, 1, 20);

    // Config group: performance
    static {
        BUILDER.pop();
        BUILDER.comment("Rendering cost of this mod's screens. Lower these first if a menu feels slow.")
                .push("performance");
    }

    public static final ModConfigSpec.BooleanValue CACHE_ITEM_ICONS = BUILDER
            .comment("Render each item icon once into a cached texture instead of rebuilding its model every",
                    "frame. Large item grids get much faster. Turn this off if icons look wrong.")
            .define("cacheItemIcons", true);

    public static final ModConfigSpec.BooleanValue CACHE_ICONS_CREATIVE = BUILDER
            .comment("Use the icon cache for the item grid in the creative menu.")
            .define("cacheIconsCreative", true);

    public static final ModConfigSpec.BooleanValue CACHE_ICONS_TABS = BUILDER
            .comment("Use the icon cache for the tab icons in the creative menu.")
            .define("cacheIconsTabs", true);

    public static final ModConfigSpec.BooleanValue CACHE_ICONS_STUDIO = BUILDER
            .comment("Use the icon cache for the item library and section contents in Tab Studio.")
            .define("cacheIconsStudio", true);

    public static final ModConfigSpec.BooleanValue CACHE_ICONS_JEI = BUILDER
            .comment("Use the icon cache for item icons in Just Enough Items.")
            .define("cacheIconsJei", true);

    public static final ModConfigSpec.BooleanValue CACHE_ICONS_EMI = BUILDER
            .comment("Use the icon cache for item icons in EMI.")
            .define("cacheIconsEmi", true);

    public static final ModConfigSpec.BooleanValue CACHE_ICONS_REI = BUILDER
            .comment("Use the icon cache for item icons in Roughly Enough Items.")
            .define("cacheIconsRei", true);

    // Config group: online
    static {
        BUILDER.pop();
        BUILDER.comment("Community banners and text banners fetched from the internet. Turn the two fetch",
                        "switches off to keep the mod fully offline.")
                .push("online");
    }

    public static final ModConfigSpec.BooleanValue FETCH_ONLINE_BANNERS = BUILDER
            .comment("Check GitHub once per launch for new/updated community banners and credits. Disable",
                    "for offline use.")
            .define("fetchOnlineBanners", true);

    public static final ModConfigSpec.BooleanValue SHOW_NEW_BANNERS = BUILDER
            .comment("Mark newly fetched artwork and text banners in Credits until hovered.")
            .define("showNewBanners", true);

    public static final ModConfigSpec.ConfigValue<String> BANNER_MANIFEST_URL = BUILDER
            .comment("URL of the remote banner manifest (JSON). Used only when fetchOnlineBanners is true.")
            .define("bannerManifestUrl",
                    Links.CDN + "banners/index.json",
                    Config::isValidUrl);

    public static final ModConfigSpec.ConfigValue<String> BANNER_POOLS_MANIFEST_URL = BUILDER
            .comment("URL of the remote banner-pool manifest (JSON) listing curated banners per tab. Used only",
                    "when fetchOnlineBanners is true; edit the file at this URL to update pools without a",
                    "mod update.")
            .define("bannerPoolsManifestUrl",
                    Links.CDN + "banners/pools.json",
                    Config::isValidUrl);

    public static final ModConfigSpec.BooleanValue CHECK_FOR_UPDATES = BUILDER
            .comment("Ask Modrinth once per launch whether a newer build of this mod exists for your",
                    "Minecraft version, and show its changelog in the config menu if so. Nothing is",
                    "downloaded or installed. The popup only links to the mod pages.")
            .define("checkForUpdates", true);

    public static final ModConfigSpec.BooleanValue FETCH_ONLINE_BOX_TEXTURES = BUILDER
            .comment("Check GitHub once per launch for new/updated community text-banner textures. Disable",
                    "for offline use.")
            .define("fetchOnlineBoxTextures", true);

    public static final ModConfigSpec.ConfigValue<String> BOX_MANIFEST_URL = BUILDER
            .comment("URL of the remote text-banner manifest (JSON). Used only when fetchOnlineBoxTextures",
                    "is true.")
            .define("boxManifestUrl",
                    Links.CDN + "text_banners/index.json",
                    Config::isValidUrl);

        static {
        BUILDER.pop();
    }

    // Config group: sounds
    static {
        BUILDER.comment("Sound effects played by this mod's own screens. Nothing here affects the game.")
                .push("sounds");
    }

    public static final ModConfigSpec.BooleanValue SFX_ENABLED = BUILDER
            .comment("Master switch for every sound below. Off keeps this mod's menus silent.")
            .define("allSounds", true);

    public static final ModConfigSpec.BooleanValue SFX_SLIDERS = BUILDER
            .comment("A soft tick as a slider or color picker moves.")
            .define("sliderSounds", true);

    public static final ModConfigSpec.BooleanValue SFX_DRAG = BUILDER
            .comment("Clicks when you pick something up to drag, move it past each slot, and drop it.")
            .define("dragSounds", true);

    public static final ModConfigSpec.BooleanValue SFX_SNAP = BUILDER
            .comment("A click when the tab editor's split bar settles on a column, or an item enters the bin.")
            .define("snapSounds", true);

    public static final ModConfigSpec.BooleanValue SFX_PICKUP = BUILDER
            .comment("A pop for each item you add or sweep up in the tab editor, rising in pitch.")
            .define("pickupSounds", true);

    public static final ModConfigSpec.BooleanValue SFX_DELETE = BUILDER
            .comment("A thunk when you delete a page in the Tab Arranger or bin something in the tab editor.")
            .define("deleteSounds", true);

    static {
        BUILDER.pop();
    }

    // Config group: animations
    static {
        BUILDER.comment("Motion in this mod's own screens. Turning one off makes that effect snap straight",
                        "to its finished state. Nothing is hidden, it just stops moving.")
                .push("animations");
    }

    public static final ModConfigSpec.BooleanValue ANIM_ENABLED = BUILDER
            .comment("Master switch for every animation below.")
            .define("allAnimations", true);

    public static final ModConfigSpec.BooleanValue ANIM_MENU_SLIDE = BUILDER
            .comment("Menus sliding out the way you are heading and the next one arriving from behind it. Off",
                    "switches screens instantly.")
            .define("menuSlide", true);

    public static final ModConfigSpec.BooleanValue ANIM_MENU_ENTRANCE = BUILDER
            .comment("The section list's opening sequence: the title sliding down, then buttons, rules and",
                    "rows fading in.")
            .define("menuEntrance", true);

    public static final ModConfigSpec.BooleanValue ANIM_TITLE_GLINT = BUILDER
            .comment("The shine that sweeps across the menu titles every few seconds.")
            .define("titleGlint", true);

    public static final ModConfigSpec.BooleanValue ANIM_SMOOTH_SCROLL = BUILDER
            .comment("Eased scrolling in lists and item grids. Off means each notch jumps straight to its",
                    "new position.")
            .define("smoothScroll", true);

    public static final ModConfigSpec.BooleanValue ANIM_ITEM_SLIDE = BUILDER
            .comment("Items and section rows gliding to their new places in the tab editor as a drag",
                    "reorders them.")
            .define("itemSlide", true);

    public static final ModConfigSpec.BooleanValue ANIM_ITEM_POP = BUILDER
            .comment("The brief pop an item makes when it lands in the tab editor's contents.")
            .define("itemPop", true);

    public static final ModConfigSpec.BooleanValue ANIM_PANE_RESIZE = BUILDER
            .comment("The tab editor's split bar easing into place after a resize instead of snapping.")
            .define("paneResize", true);

    public static final ModConfigSpec.BooleanValue ANIM_CONTROL_TIPS = BUILDER
            .comment("The tab editor's control hints fading between each other. Off leaves one hint on",
                    "screen; clicking it still moves to the next.")
            .define("controlTips", true);

    public static final ModConfigSpec.BooleanValue ANIM_LAYER_HOVER = BUILDER
            .comment("The pulsing highlight on the banner layer under the mouse in the banner editor. Off leaves",
                    "a still tint.")
            .define("layerHoverPulse", true);

    public static final ModConfigSpec.BooleanValue ANIM_TAB_MOTION = BUILDER
            .comment("Creative menu and recipe book tabs rising when selected and sinking back when another is",
                    "picked.")
            .define("tabMotion", true);

    public static final ModConfigSpec.BooleanValue ANIM_ITEM_HIGHLIGHT = BUILDER
            .comment("Fades the slot highlight in the creative menu, JEI, EMI and REI in on hover, and out when the",
                    "mouse leaves.",
                    "Off snaps it on and off as vanilla does.")
            .define("itemHighlightFade", true);

    public static final ModConfigSpec.IntValue ITEM_HIGHLIGHT_FADE_IN_MS = BUILDER
            .comment("How long the slot highlight takes to fade in, in milliseconds.")
            .defineInRange("itemHighlightFadeInMs", 70, 0, 10000);

    public static final ModConfigSpec.IntValue ITEM_HIGHLIGHT_FADE_OUT_MS = BUILDER
            .comment("How long the slot highlight takes to fade out, in milliseconds.")
            .defineInRange("itemHighlightFadeOutMs", 180, 0, 10000);

    static {
        BUILDER.pop();
    }

    // Config group: saved values written by the editors
    static {
        BUILDER.comment("Written by the in-game editors: banner colors, images, names, orders and the",
                        "like, keyed by tab ID. Editing these by hand works, but the editors are easier.")
                .push("saved");
    }

    // Saved banner looks
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SECTION_COLORS = BUILDER
            .comment("Per-section banner colors, keyed by tab ID. Format: \"<tabId> = <hex>\", optionally a",
                    "gradient: \"<tabId> = <hex1>|<hex2>|<DIRECTION>|<STYLE>\". Accepts #RRGGBB, #AARRGGBB, or",
                    "0x-prefixed hex.")
            .defineListAllowEmpty("sectionColors", List.of(), () -> "somemod:main = #4A4A4A", Config::isValidBannerColorSpecEntry);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> BANNERS = BUILDER
            .comment("Per-section banner IMAGES, keyed by tab ID; overrides the color. Format:",
                    "\"<tabId> = <ref>\" (\"res:ns:path\", \"file:name.png\", or \"remote:name.png\").",
                    "Managed by the in-game banner editor; banners are 160x17.")
            .defineListAllowEmpty("banners", List.of(),
                    () -> "somemod:main = res:creativeretabbed:textures/banner/create1.png", Config::isValidBanner);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> ANIMATED_BANNERS = BUILDER
            .comment("Marks a banner texture as animated (vertical strip of 17px frames), keyed by texture id.",
                    "Format: \"<textureId> = <frametime>\" (ticks, 0 disables playback). Bundled textures auto-detect via .mcmeta.",
                    "Managed by the in-game banner editor.")
            .defineListAllowEmpty("animatedBanners", List.of(),
                    () -> "creativeretabbed:custom_banner/example = 2", Config::isValidAnimatedBanner);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> ALWAYS_ANIMATED_BANNERS = BUILDER
            .comment("Banner textures that keep animating while not hovered, keyed by texture id.",
                    "Format: \"<textureId> = true\". Banners absent from this list only animate on hover.")
            .defineListAllowEmpty("alwaysAnimatedBanners", List.of(),
                    () -> "creativeretabbed:native_banner/example = true", Config::isValidSectionBoolean);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> EXTRA_BANNER_POOL = BUILDER
            .comment("Your own uploads added to a curated tab's banner pool, keyed by tab ID. Format:",
                    "\"<tabId> = <ref>\". Managed by the in-game banner editor.")
            .defineListAllowEmpty("extraBannerPool", List.of(),
                    () -> "somemod:main = file:example.png", Config::isValidBanner);

    // Saved box looks
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BOX_COLORS = BUILDER
            .comment("Per-section tinted-box colors, keyed by tab ID. Same format as sectionColors; alpha",
                    "controls opacity.")
            .defineListAllowEmpty("boxColors", List.of(), () -> "somemod:main = #64000000", Config::isValidSectionColor);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> BOX_TEXTURES = BUILDER
            .comment("Per-section contrast-box IMAGES, keyed by tab ID (3-sliced horizontally so any width",
                    "fits). Format: \"<tabId> = <ref>\" (\"res:ns:path\" or \"file:name.png\"). Fixed 14px height.",
                    "Managed by the in-game box editor.")
            .defineListAllowEmpty("boxTextures", List.of(),
                    () -> "somemod:main = res:creativeretabbed:textures/box/example.png", Config::isValidBanner);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> BOX_DARKENS = BUILDER
            .comment("Per-section contrast-box image darken overrides, keyed by tab ID.")
            .defineListAllowEmpty("boxDarkens", List.of(), () -> "somemod:main = 0.0", Config::isValidSectionFraction);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> BOX_OPACITIES = BUILDER
            .comment("Per-section contrast-box image opacity overrides, keyed by tab ID.")
            .defineListAllowEmpty("boxOpacities", List.of(), () -> "somemod:main = 1.0", Config::isValidSectionFraction);

    // Saved text looks
    public static final ModConfigSpec.ConfigValue<List<? extends String>> TEXT_COLORS = BUILDER
            .comment("Per-section title text colors, keyed by tab ID. Same format as sectionColors, minus",
                    "the STYLE token.")
            .defineListAllowEmpty("textColors", List.of(), () -> "somemod:main = #FFFFFFFF", Config::isValidTextColorSpecEntry);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TEXT_SECONDARY_COLORS = BUILDER
            .comment("Per-section secondary text color overrides, keyed by tab ID. Only used while",
                    "twoToneText is on.")
            .defineListAllowEmpty("textSecondaryColors", List.of(), () -> "somemod:main = #FFCEA05A", Config::isValidOptionalTextColorEntry);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TEXT_SPLITS = BUILDER
            .comment("Per-section two-tone split overrides, keyed by tab ID. Format: \"<tabId> = <fraction>\".",
                    "Only used while twoToneText is on.")
            .defineListAllowEmpty("textSplits", List.of(), () -> "somemod:main = 0.56", Config::isValidSectionFraction);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> SCROLL_CUTOFFS = BUILDER
            .comment("Per-section scroll cutoff overrides, keyed by tab ID. Managed from the banner editor's",
                    "Primary text panel.")
            .defineListAllowEmpty("scrollCutoffs", List.of(), () -> "somemod:main = 1.0", Config::isValidSectionFraction);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TITLE_TEXT_SHADOW_SECTIONS = BUILDER
            .comment("Per-section drop-shadow on/off overrides, keyed by tab ID. Format: \"<tabId> = true\"",
                    "or \"false\". Managed from the banner editor's Shadow panel.")
            .defineListAllowEmpty("titleTextShadowSections", List.of(), () -> "somemod:main = true", Config::isValidSectionBoolean);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TEXT_BOX_SECTIONS = BUILDER
            .comment("Per-section tinted title box on/off overrides, keyed by tab ID. Format: \"<tabId> = true\"",
                    "or \"false\". A section without an entry follows the global tintedTextBox toggle.")
            .defineListAllowEmpty("textBoxSections", List.of(), () -> "somemod:main = true", Config::isValidSectionBoolean);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TEXT_OUTLINE_COLORS = BUILDER
            .comment("Per-section text outline colors, keyed by tab ID. An entry's presence enables the",
                    "outline for that section. Managed from the banner editor's Outline panel.")
            .defineListAllowEmpty("textOutlineColors", List.of(), () -> "somemod:main = #FF000000", Config::isValidOptionalTextColorEntry);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TEXT_SHADOW_COLORS = BUILDER
            .comment("Per-section custom drop-shadow colors, keyed by tab ID. An entry unlinks that shadow",
                    "from the primary text color. Only drawn while titleTextShadow is on.")
            .defineListAllowEmpty("textShadowColors", List.of(), () -> "somemod:main = #FF000000", Config::isValidOptionalTextColorEntry);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TEXT_OUTLINE_SHAPES = BUILDER
            .comment("Per-section outline shape, keyed by tab ID. Format: \"<tabId> = square\" also fills the",
                    "diagonal corners; sections without an entry use the four-sided outline.")
            .defineListAllowEmpty("textOutlineShapes", List.of(), () -> "somemod:main = square", Config::isValidOutlineShape);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TEXT_SHADOW_OFFSETS = BUILDER
            .comment("Per-section drop-shadow offset in pixels, keyed by tab ID. Format: \"<tabId> = <dx>,<dy>\".",
                    "Sections without an entry use 1,1.")
            .defineListAllowEmpty("textShadowOffsets", List.of(), () -> "somemod:main = 2,2", Config::isValidShadowOffset);

    // Saved highlights, section order and names
    public static final ModConfigSpec.ConfigValue<List<? extends String>> HIGHLIGHT_COLORS = BUILDER
            .comment("Accent color for MAIN tabs only, keyed by tab ID. Config-screen only. Tints that",
                    "tab's row in the section list, no effect in-game.")
            .defineListAllowEmpty("highlightColors", List.of(), () -> "create:base = #4A90D9", Config::isValidSectionColor);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> SECTION_ORDER = BUILDER
            .comment("Sections start alphabetically. After setup, new sections follow the saved order.")
            .defineListAllowEmpty("sectionOrder", List.of(), () -> "somemod:main", Config::isValidTabId);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> SECTION_NAMES = BUILDER
            .comment("Custom display names, keyed by tab ID. Format: \"<tabId> = <name>\". Managed by",
                    "ctrl+click-to-rename in the section list. An entry with a blank name draws no title at",
                    "all; remove the entry to get the tab's own name back.")
            .defineListAllowEmpty("sectionNames", List.of(), () -> "somemod:main = My Custom Name", Config::isValidSectionName);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> COLLAPSED_SECTIONS = BUILDER
            .comment("Sections currently collapsed via the collapse toggle. Only relevant while",
                    "showCollapseToggle is on.")
            .defineListAllowEmpty("collapsedSections", List.of(), () -> "somemod:main", Config::isValidTabId);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> TAB_ORDER = BUILDER
            .comment("Manual order of creative tabs, as tab IDs. Unlisted tabs keep their registry",
                    "order and are appended after. Managed by the Tab Arranger.")
            .defineListAllowEmpty("tabOrder", List.of(), () -> "somemod:main", Config::isValidTabId);

    // Saved flags and hints
    public static final ModConfigSpec.BooleanValue BANNER_DRAW_DIAGNOSTICS = BUILDER
            .comment("Logs one line per section the first time its banner is drawn: which texture was bound,",
                    "how many frames it has, and the colors in play. For chasing a banner that will not show.")
            .define("bannerDrawDiagnostics", false);

    public static final ModConfigSpec.BooleanValue EDITOR_HINT_SEEN = BUILDER
            .comment("Set once the banner editor's preview hint is dismissed. Turn off to show it again.")
            .define("editorHintSeen", false);

    public static final ModConfigSpec.BooleanValue TAB_GROUPS_MIGRATED = BUILDER
            .comment("Set once each tab has its own section on top.")
            .define("tabGroupsMigrated", false);

    public static final ModConfigSpec.BooleanValue TAB_HINT_SEEN = BUILDER
            .comment("Set once the creative-menu hint pointing at the tab editor has been shown. Turn off to",
                    "see it again on the next tab you open.")
            .define("tabHintSeen", false);

    public static final ModConfigSpec.BooleanValue SECTION_HINT_SEEN = BUILDER
            .comment("Set once the creative-menu hint for a tab with sections has been shown. Turn off to see",
                    "it again on the next sectioned tab you open.")
            .define("sectionHintSeen", false);

    // Tour progress
    public enum TourState { NEW, YES, NO }

    public enum Tour { MENU, STUDIO, EDITOR, ARRANGER, BANNER, BANNER_IMAGE, BANNER_COLOR, ADD_SECTION }

    public static final ModConfigSpec.EnumValue<TourState> MENU_TOUR = BUILDER
            .comment("First-run demo of the main menu. NEW plays it on the next open, YES and NO record the",
                    "answer to its welcome. Set back to NEW to see it again.")
            .defineEnum("menuTour", TourState.NEW);

    public static final ModConfigSpec.EnumValue<TourState> STUDIO_TOUR = BUILDER
            .comment("First-run demo of the Creative Tab Studio, same values as menuTour.")
            .defineEnum("studioTour", TourState.NEW);

    public static final ModConfigSpec.EnumValue<TourState> EDITOR_TOUR = BUILDER
            .comment("First-run demo of the tab editor, same values as menuTour. It stays quiet while",
                    "studioTour is NO.")
            .defineEnum("editorTour", TourState.NEW);

    public static final ModConfigSpec.EnumValue<TourState> ARRANGER_TOUR = BUILDER
            .comment("First-run demo of the Tab Arranger, same values as menuTour. It stays quiet while",
                    "studioTour is NO.")
            .defineEnum("arrangerTour", TourState.NEW);

    public static final ModConfigSpec.EnumValue<TourState> BANNER_TOUR = BUILDER
            .comment("First-run demo of the banner editor, same values as menuTour. It skips its welcome",
                    "question when menuTour is YES.")
            .defineEnum("bannerTour", TourState.NEW);

    public static final ModConfigSpec.EnumValue<TourState> BANNER_IMAGE_TOUR = BUILDER
            .comment("Banner editor tip for the image list, shown the first time it opens. Same values as",
                    "menuTour. It waits until bannerTour is YES.")
            .defineEnum("bannerImageTour", TourState.NEW);

    public static final ModConfigSpec.EnumValue<TourState> BANNER_COLOR_TOUR = BUILDER
            .comment("Banner editor tips for colors and gradients, shown the first time the color picker opens.",
                    "Same values as menuTour. They wait until bannerTour is YES.")
            .defineEnum("bannerColorTour", TourState.NEW);

    public static final ModConfigSpec.EnumValue<TourState> ADD_SECTION_TOUR = BUILDER
            .comment("First-run demo of Add Section, same values as menuTour. It skips its welcome question",
                    "when menuTour is YES.")
            .defineEnum("addSectionTour", TourState.NEW);

    // Popups already shown
    public static final ModConfigSpec.BooleanValue WELCOME_SEEN = BUILDER
            .comment("Whether the thank-you popup has been shown. Set to false to see it again.")
            .define("welcomeSeen", false);

    public static final ModConfigSpec.ConfigValue<String> UPDATE_SEEN = BUILDER
            .comment("The last version whose update popup was closed. Newer versions show it again.")
            .define("updateSeen", "");

    // Auto-combine notice counter
    public static final ModConfigSpec.IntValue AUTO_NOTICE_SHOWS = BUILDER
            .comment("How many times the creative-menu notice about combined tabs has been shown. It stops at 3.")
            .defineInRange("autoNoticeShows", 0, 0, AUTO_NOTICE_MAX);

    static {
        BUILDER.pop();
    }

    // Config group: dev mode
    static {
        BUILDER.comment("Switches only the dev-mode overlay exposes. They stay in the file when dev mode is",
                        "off, but nothing reads them until it is unlocked.")
                .push("devmode");
    }

    public static final ModConfigSpec.BooleanValue DEV_FAKE_UPDATE = BUILDER
            .comment("Pretend a newer version is on Modrinth, so the update prompt can be checked without",
                    "waiting for a real release.")
            .define("fakeUpdateAvailable", false);

    public static final ModConfigSpec.BooleanValue DEV_ALL_BANNER_POOLS = BUILDER
            .comment("Show every shipped banner in the picker instead of only the ones a section is allowed.")
            .define("unrestrictedBannerPools", false);

    public static final ModConfigSpec.BooleanValue DEV_TEXT_EDITOR = BUILDER
            .comment("Edit any on-screen wording in place. Hover a line and press the Edit Hovered Text key to",
                    "rewrite it; the overlay key outlines everything the editor can reach. Edits land in the",
                    "mod's own lang file when the game is running from source, otherwise in a config override.")
            .define("textEditor", true);

    public static final ModConfigSpec.BooleanValue DEV_HIDE_ELEMENTS = BUILDER
            .comment("Hide the dev buttons, trays and overlays while keeping dev mode on. This section stays",
                    "visible in All Settings so it can be switched back.")
            .define("hideDevElements", false);

    public static final ModConfigSpec.BooleanValue DEV_LOCAL_TESTING = BUILDER
            .comment("Load community banners, pools and text boxes from the project folder instead of",
                    "the downloaded cache. Only works when the game runs from source.")
            .define("localTesting", false);

    public static final ModConfigSpec.BooleanValue DEV_UNLOCKED = BUILDER
            .comment("Remembers that dev mode was unlocked, so it stays on after a restart.")
            .define("unlocked", false);

    static {
        BUILDER.pop();
    }

    // Config spec
    static final ModConfigSpec SPEC = BUILDER.build();

    public static ModConfigSpec spec() {
        return SPEC;
    }

    // Batched saving
    private static int batchDepth;
    private static boolean batchDirty;

    public static void batch(Runnable work) {
        batchDepth++;
        try {
            work.run();
        } finally {
            batchDepth--;
            if (batchDepth == 0 && batchDirty) {
                batchDirty = false;
                SPEC.save();
            }
        }
    }

    public static void save() {
        if (batchDepth > 0) {
            batchDirty = true;
            return;
        }
        SPEC.save();
    }

    // Update and dev mode accessors
    public static boolean checkForUpdates() {
        return CHECK_FOR_UPDATES.get();
    }

    public static boolean devFakeUpdate() {
        return DEV_FAKE_UPDATE.get();
    }

    public static boolean devAllBannerPools() {
        return DEV_ALL_BANNER_POOLS.get();
    }

    public static boolean devTextEditor() {
        return DEV_TEXT_EDITOR.get();
    }

    public static boolean devHideElements() {
        return DEV_HIDE_ELEMENTS.get();
    }

    public static boolean devLocalTesting() {
        return DEV_LOCAL_TESTING.get();
    }

    public static boolean devUnlocked() {
        return DEV_UNLOCKED.get();
    }

    public static void setDevUnlocked(boolean unlocked) {
        DEV_UNLOCKED.set(unlocked);
        save();
    }

    // Reset to defaults
    public static void resetAllToDefault() {
        batch(Config::resetAllToDefaultNow);
    }

    private static void resetAllToDefaultNow() {
        applyAppearance(DEFAULT_BANNER_COLOR.getDefault(), DEFAULT_BANNER_GRADIENT.getDefault(), SECTION_COLORS.getDefault(),
                BANNERS.getDefault(), ANIMATED_BANNERS.getDefault(), TINTED_TEXT_BOX.getDefault(), DEFAULT_BOX_COLOR.getDefault(),
                BOX_COLORS.getDefault(), BOX_TEXTURES.getDefault(), DEFAULT_TEXT_COLOR.getDefault(), DEFAULT_TEXT_GRADIENT.getDefault(),
                TEXT_COLORS.getDefault(), TWO_TONE_TEXT.getDefault(), DEFAULT_TEXT_SECONDARY_COLOR.getDefault(),
                DEFAULT_TEXT_SECONDARY_GRADIENT.getDefault(), TEXT_SECONDARY_COLORS.getDefault(),
                HIGHLIGHT_COLORS.getDefault(), SHOW_ALL_BANNERS.getDefault(), EXTRA_BANNER_POOL.getDefault());
        applyOrganization(SECTION_ORDER.getDefault(), SECTION_NAMES.getDefault());
        applyAbsorption(FORCE_INCLUDE.getDefault(), FORCE_EXCLUDE.getDefault(), ROUTES.getDefault(),
                EXTRA_MAIN_SECTIONS.getDefault());
        HUB_MOVES.set(HUB_MOVES.getDefault());
        HUBS_OFF.set(HUBS_OFF.getDefault());
        HUBS_ON.set(HUBS_ON.getDefault());
        HUB_PICKS.set(HUB_PICKS.getDefault());
        COLLAPSED_SECTIONS.set(COLLAPSED_SECTIONS.getDefault());
        TAB_ORDER.set(TAB_ORDER.getDefault());
        ALWAYS_ANIMATED_BANNERS.set(ALWAYS_ANIMATED_BANNERS.getDefault());
        DEFAULT_TEXT_OUTLINE_COLOR.set(DEFAULT_TEXT_OUTLINE_COLOR.getDefault());
        DEFAULT_TEXT_OUTLINE_GRADIENT.set(DEFAULT_TEXT_OUTLINE_GRADIENT.getDefault());
        TEXT_OUTLINE_COLORS.set(TEXT_OUTLINE_COLORS.getDefault());
        applyAppearanceExtras(TITLE_TEXT_SHADOW.getDefault(), TITLE_TEXT_SHADOW_SECTIONS.getDefault(),
                DEFAULT_TEXT_SHADOW_COLOR.getDefault(), TEXT_SHADOW_COLORS.getDefault(),
                DEFAULT_SCROLL_CUTOFF.getDefault(), SCROLL_CUTOFFS.getDefault(),
                DEFAULT_TWO_TONE_SPLIT.getDefault(), TEXT_SPLITS.getDefault());
        DEFAULT_BOX_DARKEN.set(DEFAULT_BOX_DARKEN.getDefault());
        BOX_DARKENS.set(BOX_DARKENS.getDefault());
        DEFAULT_BOX_OPACITY.set(DEFAULT_BOX_OPACITY.getDefault());
        BOX_OPACITIES.set(BOX_OPACITIES.getDefault());
        TEXT_BOX_SECTIONS.set(TEXT_BOX_SECTIONS.getDefault());
        TEXT_OUTLINE_SHAPES.set(TEXT_OUTLINE_SHAPES.getDefault());
        TEXT_SHADOW_OFFSETS.set(TEXT_SHADOW_OFFSETS.getDefault());
        save();
    }

    // Title extras
    public static void applyTitleExtras(List<? extends String> outlineShapes, List<? extends String> shadowOffsets) {
        TEXT_OUTLINE_SHAPES.set(outlineShapes);
        TEXT_SHADOW_OFFSETS.set(shadowOffsets);
        save();
    }

    // Resetting to pack defaults
    public static boolean resetToPackDefaults() {
        Set<String> keys = new HashSet<>();
        for (ResourceLocation id : PackDefaults.touchedSections()) {
            keys.add(id.toString());
        }
        boolean changed = false;
        if (!keys.isEmpty()) {
            for (ModConfigSpec.ConfigValue<List<? extends String>> value : keyedSectionValues()) {
                List<String> kept = new ArrayList<>();
                for (String entry : value.get()) {
                    String[] parts = entry.split("=", 2);
                    if (parts.length == 2 && keys.contains(parts[0].trim())) {
                        continue;
                    }
                    kept.add(entry);
                }
                if (kept.size() != value.get().size()) {
                    value.set(kept);
                    changed = true;
                }
            }
            List<String> routes = new ArrayList<>();
            for (String entry : ROUTES.get()) {
                String[] parts = entry.split(">", 2);
                if (parts.length == 2 && keys.contains(parts[0].trim())) {
                    continue;
                }
                routes.add(entry);
            }
            if (routes.size() != ROUTES.get().size()) {
                ROUTES.set(routes);
                changed = true;
            }
            for (ModConfigSpec.ConfigValue<List<? extends String>> value : List.of(FORCE_INCLUDE, FORCE_EXCLUDE)) {
                List<String> kept = new ArrayList<>();
                for (String entry : value.get()) {
                    if (!keys.contains(entry.trim())) {
                        kept.add(entry);
                    }
                }
                if (kept.size() != value.get().size()) {
                    value.set(kept);
                    changed = true;
                }
            }
        }
        if (PackDefaults.hasOrder() && !SECTION_ORDER.get().isEmpty()) {
            SECTION_ORDER.set(List.of());
            changed = true;
        }
        for (ModConfigSpec.ConfigValue<List<? extends String>> value : List.of(HUBS_OFF, HUBS_ON)) {
            List<String> kept = new ArrayList<>();
            for (String modId : value.get()) {
                if (!PackDefaults.setsAutoCombine(modId)) {
                    kept.add(modId);
                }
            }
            if (kept.size() != value.get().size()) {
                value.set(kept);
                changed = true;
            }
        }
        if (changed) {
            save();
        }
        return changed;
    }

    // Bulk setters for config groups
    public static void applyOrganization(List<? extends String> sectionOrder, List<? extends String> sectionNames) {
        SECTION_ORDER.set(sectionOrder);
        SECTION_NAMES.set(sectionNames);
        save();
    }

    public static void applyAbsorption(List<? extends String> forceInclude, List<? extends String> forceExclude,
            List<? extends String> routes, List<? extends String> extraMainSections) {
        FORCE_INCLUDE.set(forceInclude);
        FORCE_EXCLUDE.set(forceExclude);
        ROUTES.set(routes);
        EXTRA_MAIN_SECTIONS.set(extraMainSections);
        save();
    }

    public static void applyHubMoves(List<? extends String> moves) {
        HUB_MOVES.set(moves);
        save();
    }

    public static void applyAppearance(int bannerColor, String bannerGradient, List<? extends String> sectionColors,
            List<? extends String> banners, List<? extends String> animatedBanners, boolean tintedBox, int boxColor,
            List<? extends String> boxColors, List<? extends String> boxTextures, int textColor, String textGradient,
            List<? extends String> textColors, boolean twoTone, int textSecondaryColor, String textSecondaryGradient,
            List<? extends String> textSecondaryColors, List<? extends String> highlightColors,
            boolean showAllBanners, List<? extends String> extraBannerPool) {
        DEFAULT_BANNER_COLOR.set(bannerColor);
        DEFAULT_BANNER_GRADIENT.set(bannerGradient);
        SECTION_COLORS.set(sectionColors);
        BANNERS.set(banners);
        ANIMATED_BANNERS.set(animatedBanners);
        TINTED_TEXT_BOX.set(tintedBox);
        DEFAULT_BOX_COLOR.set(boxColor);
        BOX_COLORS.set(boxColors);
        BOX_TEXTURES.set(boxTextures);
        DEFAULT_TEXT_COLOR.set(textColor);
        DEFAULT_TEXT_GRADIENT.set(textGradient);
        TEXT_COLORS.set(textColors);
        TWO_TONE_TEXT.set(twoTone);
        DEFAULT_TEXT_SECONDARY_COLOR.set(textSecondaryColor);
        DEFAULT_TEXT_SECONDARY_GRADIENT.set(textSecondaryGradient);
        TEXT_SECONDARY_COLORS.set(textSecondaryColors);
        HIGHLIGHT_COLORS.set(highlightColors);
        SHOW_ALL_BANNERS.set(showAllBanners);
        EXTRA_BANNER_POOL.set(extraBannerPool);
        save();
    }

    public static void applyTextOutlineDefaults(int textOutlineColor, String textOutlineGradient,
            List<? extends String> textOutlineColors) {
        DEFAULT_TEXT_OUTLINE_COLOR.set(textOutlineColor);
        DEFAULT_TEXT_OUTLINE_GRADIENT.set(textOutlineGradient);
        TEXT_OUTLINE_COLORS.set(textOutlineColors);
        save();
    }

    public static void applyAppearanceExtras(boolean titleTextShadow, List<? extends String> titleTextShadowSections,
            int textShadowColor, List<? extends String> textShadowColors,
            double scrollCutoff, List<? extends String> scrollCutoffs,
            double twoToneSplit, List<? extends String> textSplits) {
        TITLE_TEXT_SHADOW.set(titleTextShadow);
        TITLE_TEXT_SHADOW_SECTIONS.set(titleTextShadowSections);
        DEFAULT_TEXT_SHADOW_COLOR.set(textShadowColor);
        TEXT_SHADOW_COLORS.set(textShadowColors);
        DEFAULT_SCROLL_CUTOFF.set(scrollCutoff);
        SCROLL_CUTOFFS.set(scrollCutoffs);
        DEFAULT_TWO_TONE_SPLIT.set(twoToneSplit);
        TEXT_SPLITS.set(textSplits);
        save();
    }

    // Section names
    public static String sectionNameOverride(ResourceLocation id) {
        String player = lookupValue(SECTION_NAMES.get(), id);
        return player != null ? player : PackDefaults.nameFor(id);
    }

    public static boolean hasOwnSectionName(ResourceLocation id) {
        return lookupValue(SECTION_NAMES.get(), id) != null;
    }

    public static void setSectionName(ResourceLocation id, String name) {
        List<String> updated = withoutEntry(SECTION_NAMES.get(), id);
        updated.add(id + " = " + name);
        SECTION_NAMES.set(updated);
        save();
    }

    public static void clearSectionName(ResourceLocation id) {
        if (!hasOwnSectionName(id)) {
            return;
        }
        SECTION_NAMES.set(withoutEntry(SECTION_NAMES.get(), id));
        save();
    }

    // Validators
    private static boolean isValidSectionName(final Object obj) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split("=", 2);
        return parts.length == 2 && ResourceLocation.tryParse(parts[0].trim()) != null;
    }

    private static boolean isValidTabId(final Object obj) {
        return obj instanceof String s && ResourceLocation.tryParse(s) != null;
    }

    private static boolean isValidRoute(final Object obj) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split(">", 2);
        return parts.length == 2
                && ResourceLocation.tryParse(parts[0].trim()) != null
                && ResourceLocation.tryParse(parts[1].trim()) != null;
    }

    // Include, exclude and route lookups
    public static boolean isForceIncluded(ResourceLocation id) {
        if (BUILTIN_INCLUDE.contains(id.toString()) || contains(FORCE_INCLUDE.get(), id)) {
            return true;
        }
        return PackDefaults.includes(id) && !contains(FORCE_EXCLUDE.get(), id);
    }

    public static ResourceLocation explicitRouteFor(ResourceLocation id) {
        ResourceLocation route = lookupRoute(ROUTES.get(), id);
        return route == null || route.equals(id) ? null : route;
    }

    public static boolean userAskedFor(ResourceLocation id) {
        return contains(FORCE_INCLUDE.get(), id) || explicitRouteFor(id) != null || HubHosts.isAttachedKey(id);
    }

    public static boolean isAskedForByName(ResourceLocation id) {
        return isAskedForByNameRaw(id) || HubHosts.isAttachedKey(id);
    }

    public static boolean isAskedForByNameRaw(ResourceLocation id) {
        return isForceIncluded(id) || lookupRoute(ROUTES.get(), id) != null
                || PackDefaults.routeFor(id) != null || AddonGroups.isMember(id);
    }

    public static boolean hasUserRoute(ResourceLocation id) {
        return lookupRoute(ROUTES.get(), id) != null;
    }

    public static boolean isForceExcluded(ResourceLocation id) {
        if (isBuiltinExcluded(id) || contains(FORCE_EXCLUDE.get(), id)) {
            return true;
        }
        return PackDefaults.excludes(id) && !contains(FORCE_INCLUDE.get(), id);
    }

    public static boolean isBuiltinExcluded(ResourceLocation id) {
        return BUILTIN_EXCLUDE.contains(id.toString());
    }

    public static boolean isBuiltinRouted(ResourceLocation id) {
        return BUILTIN_ROUTES.containsKey(id.toString());
    }

    public static boolean isBuiltinIncluded(ResourceLocation id) {
        return BUILTIN_INCLUDE.contains(id.toString());
    }

    // Inbound route counts
    public static Map<ResourceLocation, Integer> inboundRouteCounts() {
        Map<ResourceLocation, Integer> out = new HashMap<>();
        for (String entry : ROUTES.get()) {
            String[] parts = entry.split(">", 2);
            ResourceLocation target = parts.length == 2 ? ResourceLocation.tryParse(parts[1].trim()) : null;
            if (target != null) {
                out.merge(target, 1, Integer::sum);
            }
        }
        for (ResourceLocation member : PackDefaults.routedTabs()) {
            ResourceLocation target = PackDefaults.routeFor(member);
            if (target != null) {
                out.merge(target, 1, Integer::sum);
            }
        }
        for (ResourceLocation hub : AddonGroups.hubs()) {
            out.merge(hub, 1, Integer::sum);
        }
        for (String parent : BUILTIN_ROUTES.values()) {
            out.merge(ResourceLocation.parse(parent), 1, Integer::sum);
        }
        return out;
    }

    public static int userRoutesInto(ResourceLocation hub) {
        return subSectionsRoutedTo(hub).size();
    }

    // Validators
    private static boolean isValidModId(final Object obj) {
        return obj instanceof String s && !s.isBlank() && s.trim().matches("[a-z0-9_.-]+");
    }

    // Auto-combine settings
    public static boolean sameModDetection() {
        return SAME_MOD_DETECTION.get();
    }

    public static boolean classicCreateOnlyCombines() {
        return CLASSIC_CREATE_ONLY_COMBINES.get();
    }

    public static Boolean hubOverride(String modId) {
        if (HUBS_ON.get().contains(modId)) {
            return Boolean.TRUE;
        }
        return HUBS_OFF.get().contains(modId) ? Boolean.FALSE : null;
    }

    public static boolean packOn(String modId) {
        if (PackDefaults.familyOff(modId)) {
            return false;
        }
        if (PackDefaults.familyOn(modId)) {
            return true;
        }
        return !PackDefaults.autoCombineOff();
    }

    public static boolean hubOn(String modId) {
        Boolean override = hubOverride(modId);
        return override != null ? override : packOn(modId);
    }

    public static void setHubOn(String modId, boolean on) {
        List<String> off = new ArrayList<>(HUBS_OFF.get());
        List<String> onList = new ArrayList<>(HUBS_ON.get());
        off.remove(modId);
        onList.remove(modId);
        if (on != packOn(modId)) {
            (on ? onList : off).add(modId);
        }
        HUBS_OFF.set(off);
        HUBS_ON.set(onList);
        save();
    }

    public static ResourceLocation hubPick(String modId) {
        for (String entry : HUB_PICKS.get()) {
            String[] parts = entry.split(">", 2);
            if (parts.length == 2 && parts[0].trim().equals(modId)) {
                return ResourceLocation.tryParse(parts[1].trim());
            }
        }
        return null;
    }

    public static void setHubPick(String modId, ResourceLocation tab, ResourceLocation defaultPick) {
        List<String> kept = new ArrayList<>();
        for (String entry : HUB_PICKS.get()) {
            String[] parts = entry.split(">", 2);
            if (parts.length != 2 || !parts[0].trim().equals(modId)) {
                kept.add(entry);
            }
        }
        if (tab != null && !tab.equals(defaultPick)) {
            kept.add(modId + " > " + tab);
        }
        HUB_PICKS.set(kept);
        save();
    }

    public static List<String> hubPickEntries() {
        return List.copyOf(HUB_PICKS.get());
    }

    public static List<String> hubsOffEntries() {
        return List.copyOf(HUBS_OFF.get());
    }

    public static List<String> hubsOnEntries() {
        return List.copyOf(HUBS_ON.get());
    }

    public static void turnOffHubs(Collection<String> modIds) {
        List<String> off = new ArrayList<>(HUBS_OFF.get());
        List<String> on = new ArrayList<>(HUBS_ON.get());
        for (String modId : modIds) {
            on.remove(modId);
            if (!off.contains(modId) && packOn(modId)) {
                off.add(modId);
            }
        }
        HUBS_OFF.set(off);
        HUBS_ON.set(on);
        save();
    }

    public static void setSameModDetection(boolean value) {
        SAME_MOD_DETECTION.set(value);
        save();
    }

    public static int autoNoticeShows() {
        return AUTO_NOTICE_SHOWS.get();
    }

    public static void setAutoNoticeShows(int value) {
        AUTO_NOTICE_SHOWS.set(Math.clamp(value, 0, AUTO_NOTICE_MAX));
        save();
    }

    // Auto-combine fingerprint
    public static long autoFingerprint(Set<String> namespaces, Set<String> hubCandidates) {
        long hash = 17;
        hash = hash * 31 + (SAME_MOD_DETECTION.get() ? 1 : 2);
        hash = hash * 31 + (CLASSIC_CREATE_ONLY_COMBINES.get() ? 1 : 2);
        hash = hash * 31 + HUBS_OFF.get().hashCode();
        hash = hash * 31 + HUBS_ON.get().hashCode();
        hash = hash * 31 + HUB_PICKS.get().hashCode();
        hash = hash * 31 + PackDefaults.autoFingerprint();
        hash = hash * 31 + FamilyProfiles.version();
        hash = hash * 31 + AddonGroups.hubs().hashCode();
        if (namespaces.isEmpty()) {
            return hash;
        }
        for (TabLayout layout : TabLayoutStore.all()) {
            if (namespaces.contains(layout.id().getNamespace()) || touchesNamespace(layout, namespaces)) {
                hash = hash * 31 + layoutShape(layout).hashCode();
            }
        }
        for (List<? extends String> list : List.of(ROUTES.get(), FORCE_INCLUDE.get())) {
            for (String entry : list) {
                for (String part : entry.split(">", 2)) {
                    ResourceLocation id = ResourceLocation.tryParse(part.trim());
                    if (id != null && namespaces.contains(id.getNamespace())) {
                        hash = hash * 31 + entry.hashCode();
                        break;
                    }
                }
            }
        }
        hash = hash * 31 + EXTRA_MAIN_SECTIONS.get().hashCode();
        for (String entry : FORCE_EXCLUDE.get()) {
            if (hubCandidates.contains(entry.trim())) {
                hash = hash * 31 + entry.hashCode();
            }
        }
        return hash;
    }

    private static List<String> layoutShape(TabLayout layout) {
        List<String> shape = new ArrayList<>();
        shape.add(layout.id().toString());
        shape.add(String.valueOf(isMeaningful(layout)));
        shape.add(String.valueOf(layout.safeEntries().isEmpty()));
        for (TabLayout.Entry entry : layout.safeEntries()) {
            if (entry.isSection()) {
                ResourceLocation source = entry.sourceId();
                shape.add(source == null ? "-" : source.toString());
            }
        }
        return shape;
    }

    // Layout checks
    public static boolean isMeaningful(TabLayout layout) {
        return layout != null && (layout.isCustom() || !layout.safeEntries().isEmpty()
                || (layout.name() != null && !layout.name().isBlank()));
    }

    private static boolean touchesNamespace(TabLayout layout, Set<String> namespaces) {
        for (TabLayout.Entry entry : layout.safeEntries()) {
            ResourceLocation source = entry.isSection() ? entry.sourceId() : null;
            if (source != null && namespaces.contains(source.getNamespace())) {
                return true;
            }
        }
        return false;
    }

    // Hubs and parent lookup
    public static boolean isBuiltinHub(ResourceLocation id) {
        return ReTabbed.CREATE_BASE.equals(id) || BUILTIN_ROUTES.containsValue(id.toString())
                || (id != null && id.equals(NativeRegistry.simulatedHubId()));
    }

    public static ResourceLocation parentFor(ResourceLocation id) {
        if (HubHosts.isMovedKey(id) && !hasUserRoute(id)) {
            if (isForceExcluded(id)) {
                return null;
            }
            ResourceLocation host = HubHosts.resolve(id);
            return usableHub(host) ? host : null;
        }
        ResourceLocation userRoute = HubHosts.resolve(lookupRoute(ROUTES.get(), id));
        if (usableHub(userRoute)) {
            return userRoute;
        }
        ResourceLocation packRoute = HubHosts.resolve(PackDefaults.routeFor(id));
        if (usableHub(packRoute)) {
            return packRoute;
        }
        ResourceLocation groupHub = HubHosts.resolve(AddonGroups.hubFor(id));
        if (usableHub(groupHub)) {
            return groupHub;
        }
        String builtin = BUILTIN_ROUTES.get(id.toString());
        if (builtin != null) {
            ResourceLocation builtinParent = HubHosts.resolve(ResourceLocation.parse(builtin));
            if (usableHub(builtinParent)) {
                return builtinParent;
            }
        }
        AutoPlan.Verdict verdict = isAskedForByName(id) || LegacyLane.owns(id) ? null : AutoCombines.verdict(id);
        if (verdict != null) {
            if (isForceExcluded(id) || !verdict.isFold()) {
                return null;
            }
            ResourceLocation hub = HubHosts.resolve(ResourceLocation.tryParse(verdict.hub()));
            return hub != null && usableHub(hub) && BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(hub) ? hub : null;
        }
        return legacyParentFor(id);
    }

    private static ResourceLocation legacyParentFor(ResourceLocation id) {
        ResourceLocation simulatedHub = NativeRegistry.simulatedHubId();
        if (simulatedHub != null && !simulatedHub.equals(id)
                && AddonDetection.dependsOn(id, SimulatedSupport.MOD_ID)
                && (LoconauticsSupport.TAB.equals(id) || !AddonDetection.dependsOn(id, AddonDetection.CREATE))) {
            ResourceLocation simulatedTarget = HubHosts.resolve(simulatedHubTarget(simulatedHub));
            if (simulatedTarget != null) {
                return simulatedTarget;
            }
        }
        ResourceLocation fallback = ReTabbed.defaultHub();
        return usableHub(fallback) ? fallback : null;
    }

    private static boolean usableHub(ResourceLocation hub) {
        return hub != null && !isForceExcluded(hub) && !NativeRegistry.captureFailed(hub);
    }

    private static ResourceLocation simulatedHubTarget(ResourceLocation simulatedHub) {
        if (!usableHub(simulatedHub)) {
            return null;
        }
        if (!AddonDetection.foldsOnRequest(simulatedHub)) {
            return simulatedHub;
        }
        ResourceLocation moved = parentFor(simulatedHub);
        return moved != null && !moved.equals(simulatedHub) && usableHub(moved) ? moved : null;
    }

    // Route targets
    public static Set<ResourceLocation> allRouteTargets() {
        Set<ResourceLocation> targets = new HashSet<>();
        for (ResourceLocation raw : rawRouteTargets()) {
            ResourceLocation target = HubHosts.resolve(raw);
            if (!isForceExcluded(target)) {
                targets.add(target);
            }
        }
        return targets;
    }

    public static Set<ResourceLocation> allRouteTargetsRaw() {
        Set<ResourceLocation> targets = new HashSet<>();
        for (ResourceLocation raw : rawRouteTargets()) {
            if (!isForceExcluded(raw)) {
                targets.add(raw);
            }
        }
        return targets;
    }

    private static Set<ResourceLocation> rawRouteTargets() {
        Set<ResourceLocation> targets = new LinkedHashSet<>();
        for (String entry : ROUTES.get()) {
            String[] parts = entry.split(">", 2);
            if (parts.length == 2) {
                ResourceLocation parent = ResourceLocation.tryParse(parts[1].trim());
                if (parent != null) {
                    targets.add(parent);
                }
            }
        }
        targets.addAll(PackDefaults.routeTargets());
        for (String parent : BUILTIN_ROUTES.values()) {
            targets.add(ResourceLocation.parse(parent));
        }
        return targets;
    }

    // Force include and exclude edits
    public static void addForceInclude(ResourceLocation id) {
        if (contains(FORCE_INCLUDE.get(), id)) {
            return;
        }
        List<String> updated = new ArrayList<>(FORCE_INCLUDE.get());
        updated.add(id.toString());
        FORCE_INCLUDE.set(updated);
        save();
    }

    public static void removeForceInclude(ResourceLocation id) {
        if (!contains(FORCE_INCLUDE.get(), id)) {
            return;
        }
        FORCE_INCLUDE.set(withoutValue(FORCE_INCLUDE.get(), id));
        save();
    }

    public static void addForceExclude(ResourceLocation id) {
        if (contains(FORCE_EXCLUDE.get(), id)) {
            return;
        }
        List<String> updated = new ArrayList<>(FORCE_EXCLUDE.get());
        updated.add(id.toString());
        FORCE_EXCLUDE.set(updated);
        save();
    }

    public static void removeForceExclude(ResourceLocation id) {
        if (!contains(FORCE_EXCLUDE.get(), id)) {
            return;
        }
        FORCE_EXCLUDE.set(withoutValue(FORCE_EXCLUDE.get(), id));
        save();
    }

    // Route edits
    public static void setRoute(ResourceLocation id, ResourceLocation newParent) {
        List<String> updated = withoutRoute(ROUTES.get(), id);
        updated.add(id + " > " + newParent);
        ROUTES.set(updated);
        save();
    }

    public static void routeTo(ResourceLocation id, ResourceLocation hub) {
        if (hub == null) {
            return;
        }
        AutoPlan.Verdict verdict = LegacyLane.owns(id) ? null : AutoCombines.current().verdict(id.toString());
        if (verdict != null) {
            ResourceLocation claimed = verdict.isFold() ? HubHosts.resolve(ResourceLocation.tryParse(verdict.hub()))
                    : null;
            if (hub.equals(claimed) && PackDefaults.routeFor(id) == null && !HubHosts.isMovedKey(id)
                    && !contains(FORCE_INCLUDE.get(), id)) {
                clearRoute(id);
                if (contains(FORCE_EXCLUDE.get(), id)) {
                    removeForceExclude(id);
                }
            } else {
                setRoute(id, hub);
            }
            return;
        }
        if (hub.equals(ReTabbed.defaultHub()) && PackDefaults.routeFor(id) == null
                && !HubHosts.isMovedKey(id)) {
            clearRoute(id);
        } else if (hub != null) {
            setRoute(id, hub);
        }
    }

    public static void clearRoute(ResourceLocation id) {
        if (lookupRoute(ROUTES.get(), id) == null) {
            return;
        }
        ROUTES.set(withoutRoute(ROUTES.get(), id));
        save();
    }

    // Routes into a parent
    public static List<ResourceLocation> subSectionsRoutedTo(ResourceLocation parent) {
        String target = parent.toString();
        List<ResourceLocation> out = new ArrayList<>();
        for (String entry : ROUTES.get()) {
            String[] parts = entry.split(">", 2);
            if (parts.length == 2 && target.equals(parts[1].trim())) {
                ResourceLocation id = ResourceLocation.tryParse(parts[0].trim());
                if (id != null) {
                    out.add(id);
                }
            }
        }
        return out;
    }

    public static void clearRoutesTo(ResourceLocation parent) {
        String target = parent.toString();
        List<String> updated = new ArrayList<>();
        boolean changed = false;
        for (String entry : ROUTES.get()) {
            String[] parts = entry.split(">", 2);
            if (parts.length == 2 && target.equals(parts[1].trim())) {
                changed = true;
                continue;
            }
            updated.add(entry);
        }
        if (changed) {
            ROUTES.set(updated);
            save();
        }
    }

    // Extra main sections
    public static void addExtraMainSection(ResourceLocation id) {
        if (contains(EXTRA_MAIN_SECTIONS.get(), id)) {
            return;
        }
        List<String> updated = new ArrayList<>(EXTRA_MAIN_SECTIONS.get());
        updated.add(id.toString());
        EXTRA_MAIN_SECTIONS.set(updated);
        save();
    }

    public static void removeExtraMainSection(ResourceLocation id) {
        if (!contains(EXTRA_MAIN_SECTIONS.get(), id)) {
            return;
        }
        EXTRA_MAIN_SECTIONS.set(withoutValue(EXTRA_MAIN_SECTIONS.get(), id));
        save();
    }

    public static Set<ResourceLocation> extraMainSections() {
        Set<ResourceLocation> out = new HashSet<>();
        for (String entry : EXTRA_MAIN_SECTIONS.get()) {
            ResourceLocation id = ResourceLocation.tryParse(entry);
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }

    // Section order
    public static void setSectionOrder(List<ResourceLocation> ids) {
        SECTION_ORDER.set(TabOrder.mergeVisible(effectiveSectionOrder(), ids));
        save();
    }

    public static List<ResourceLocation> applyOrderStable(List<ResourceLocation> ids) {
        return TabOrder.sections(ids, effectiveSectionOrder(), null);
    }

    public static boolean bannerDrawDiagnostics() {
        return BANNER_DRAW_DIAGNOSTICS.get();
    }

    private static List<? extends String> effectiveSectionOrder() {
        List<? extends String> order = SECTION_ORDER.get();
        return order.isEmpty() ? PackDefaults.orderStrings() : order;
    }

    public static boolean sectionOrderContains(ResourceLocation id) {
        return effectiveSectionOrder().contains(id.toString());
    }

    public static List<ResourceLocation> applyOrder(List<ResourceLocation> ids, Function<ResourceLocation, String> nameOf) {
        return TabOrder.sections(ids, effectiveSectionOrder(), nameOf);
    }

    // Banner colors
    private static final Map<ResourceLocation, ColorSpec> SAMPLE_COLORS = new HashMap<>();

    public static void sampleColor(ResourceLocation id, int argb) {
        SAMPLE_COLORS.put(id, ColorSpec.solid(argb));
    }

    public static ColorSpec bannerColorFor(ResourceLocation id) {
        ColorSpec sample = SAMPLE_COLORS.get(id);
        if (sample != null) {
            return sample;
        }
        ColorSpec override = lookupColorSpec(SECTION_COLORS.get(), id, true);
        return override != null ? override : bannerColorBaseline(id);
    }

    public static ColorSpec bannerColorBaseline(ResourceLocation id) {
        ColorSpec pack = packColorSpec(id);
        if (pack != null) {
            return pack;
        }
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.bannerColor() != null) {
            return ColorSpec.solid(declared.bannerColor());
        }
        return defaultBannerSpec();
    }

    private static ColorSpec packColorSpec(ResourceLocation id) {
        String raw = PackDefaults.colorFor(id);
        return raw == null ? null : parseColorSpecEntry(raw, true);
    }

    public static ColorSpec defaultBannerSpec() {
        return composeDefaultSpec(DEFAULT_BANNER_COLOR.get(), DEFAULT_BANNER_GRADIENT.get(), true);
    }

    public static boolean hasColorOverride(ResourceLocation id) {
        return lookupColorSpec(SECTION_COLORS.get(), id, true) != null;
    }

    public static void setSectionColor(ResourceLocation id, ColorSpec spec) {
        List<String> updated = withoutEntry(SECTION_COLORS.get(), id);
        updated.add(id + " = " + formatColorSpec(spec, true));
        SECTION_COLORS.set(updated);
        save();
    }

    public static String formatHex(int argb) {
        return String.format(Locale.ROOT, "#%08X", argb);
    }

    // Banner images
    private static final String BANNER_NONE = "none";

    public static String bannerRefFor(ResourceLocation id) {
        String player = lookupValue(BANNERS.get(), id);
        if (player != null) {
            return BANNER_NONE.equals(player) ? null : player;
        }
        String declared = declaredBannerRef(id);
        if (declared != null) {
            return declared;
        }
        return hasColorOverride(id) ? null : SectionArt.curatedRef(id);
    }

    public static String bannerRefBaseline(ResourceLocation id) {
        String declared = declaredBannerRef(id);
        return declared != null ? declared : SectionArt.curatedRef(id);
    }

    private static String declaredBannerRef(ResourceLocation id) {
        String pack = PackDefaults.bannerFor(id);
        if (pack != null) {
            return pack;
        }
        DeclaredLook declared = DeclaredLooks.of(id);
        return declared != null ? declared.bannerRef() : null;
    }

    public static String bannerRefOverride(ResourceLocation id) {
        return lookupValue(BANNERS.get(), id);
    }

    public static boolean hasOwnBanner(ResourceLocation id) {
        return lookupValue(BANNERS.get(), id) != null;
    }

    public static boolean hasBanner(ResourceLocation id) {
        return bannerRefFor(id) != null;
    }

    // Tinted text boxes
    public static boolean tintedTextBoxFor(ResourceLocation id) {
        Boolean override = lookupBoolean(TEXT_BOX_SECTIONS.get(), id);
        return override != null ? override : tintedTextBoxBaseline(id);
    }

    public static boolean tintedTextBoxBaseline(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.boxColor() != null) {
            return (declared.boxColor() >>> 24) != 0;
        }
        return !BannerTextures.hasDetectedTitle(declared) && TINTED_TEXT_BOX.get();
    }

    public static void setTintedTextBoxFor(ResourceLocation id, boolean value) {
        List<String> updated = withoutEntry(TEXT_BOX_SECTIONS.get(), id);
        updated.add(id + " = " + value);
        TEXT_BOX_SECTIONS.set(updated);
        save();
    }

    public static void clearTintedTextBoxFor(ResourceLocation id) {
        if (lookupBoolean(TEXT_BOX_SECTIONS.get(), id) == null) {
            return;
        }
        TEXT_BOX_SECTIONS.set(withoutEntry(TEXT_BOX_SECTIONS.get(), id));
        save();
    }

    public static boolean tintedTextBox() {
        return TINTED_TEXT_BOX.get();
    }

    // Creative menu toggles
    public static boolean showCollapseToggle() {
        return SHOW_COLLAPSE_TOGGLE.get();
    }

    public static boolean gridBridge() {
        return GRID_BRIDGE.get();
    }

    public static boolean stickySectionBanners() {
        return STICKY_SECTION_BANNERS.get();
    }

    // Icon cache
    public enum IconSurface { CREATIVE_GRID, CREATIVE_TABS, TAB_STUDIO, JEI, EMI, REI }

    public static boolean cacheItemIcons() {
        try {
            return !SPEC.isLoaded() || CACHE_ITEM_ICONS.get();
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean cacheIcons(IconSurface surface) {
        try {
            if (!SPEC.isLoaded()) {
                return true;
            }
            return CACHE_ITEM_ICONS.get() && switch (surface) {
                case CREATIVE_GRID -> CACHE_ICONS_CREATIVE.get();
                case CREATIVE_TABS -> CACHE_ICONS_TABS.get();
                case TAB_STUDIO -> CACHE_ICONS_STUDIO.get();
                case JEI -> CACHE_ICONS_JEI.get();
                case EMI -> CACHE_ICONS_EMI.get();
                case REI -> CACHE_ICONS_REI.get();
            };
        } catch (Throwable t) {
            return true;
        }
    }

    // Collapsed sections
    public static boolean isSectionCollapsed(ResourceLocation id) {
        return contains(COLLAPSED_SECTIONS.get(), id);
    }

    public static void setSectionCollapsed(ResourceLocation id, boolean collapsed) {
        if (collapsed == isSectionCollapsed(id)) {
            return;
        }
        List<String> updated;
        if (collapsed) {
            updated = new ArrayList<>(COLLAPSED_SECTIONS.get());
            updated.add(id.toString());
        } else {
            updated = withoutValue(COLLAPSED_SECTIONS.get(), id);
        }
        COLLAPSED_SECTIONS.set(updated);
        save();
    }

    // Menu toggles
    public static boolean classicOrganizerLayout() {
        return CLASSIC_ORGANIZER_LAYOUT.get();
    }

    public static boolean classicSectionListStyle() {
        return CLASSIC_SECTION_LIST_STYLE.get();
    }

    public static boolean classicColorEditor() {
        return CLASSIC_COLOR_EDITOR.get();
    }

    public static TabEditorLayout tabEditorLayout() {
        try {
            return SPEC.isLoaded() ? TAB_EDITOR_LAYOUT.get() : TabEditorLayout.TOP_BAR;
        } catch (Throwable t) {
            return TabEditorLayout.TOP_BAR;
        }
    }

    public static boolean classicTabEditor() {
        try {
            return SPEC.isLoaded() && CLASSIC_TAB_EDITOR.get();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean musicButton() {
        try {
            return !SPEC.isLoaded() || MUSIC_BUTTON.get();
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean libraryGroupByMod() {
        try {
            return !SPEC.isLoaded() || LIBRARY_GROUP_BY_MOD.get();
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setTintedTextBox(boolean value) {
        TINTED_TEXT_BOX.set(value);
        save();
    }

    // Box colors
    public static int boxColorFor(ResourceLocation id) {
        Integer override = lookupColor(BOX_COLORS.get(), id);
        return override != null ? override : boxColorBaseline(id);
    }

    public static int boxColorBaseline(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.boxColor() != null) {
            return declared.boxColor();
        }
        Integer builtin = BuiltinLooks.boxColor(id);
        return builtin != null ? builtin : DEFAULT_BOX_COLOR.get();
    }

    public static void setBoxColor(ResourceLocation id, int argb) {
        List<String> updated = withoutEntry(BOX_COLORS.get(), id);
        updated.add(id + " = " + formatHex(argb));
        BOX_COLORS.set(updated);
        save();
    }

    // Box textures
    public static String boxTextureRefFor(ResourceLocation id) {
        return lookupValue(BOX_TEXTURES.get(), id);
    }

    public static boolean hasBoxTexture(ResourceLocation id) {
        return boxTextureRefFor(id) != null;
    }

    public static void setSectionBoxTexture(ResourceLocation id, String ref) {
        List<String> updated = withoutEntry(BOX_TEXTURES.get(), id);
        updated.add(id + " = " + ref);
        BOX_TEXTURES.set(updated);
        save();
    }

    public static void clearSectionBoxTexture(ResourceLocation id) {
        if (boxTextureRefFor(id) == null) {
            return;
        }
        BOX_TEXTURES.set(withoutEntry(BOX_TEXTURES.get(), id));
        save();
    }

    // Text colors
    public static ColorSpec textColorFor(ResourceLocation id) {
        ColorSpec override = lookupColorSpec(TEXT_COLORS.get(), id, false);
        return override != null ? override : textColorBaseline(id);
    }

    public static ColorSpec textColorBaseline(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.textColor() != null) {
            return ColorSpec.solid(declared.textColor());
        }
        ColorSpec builtin = BuiltinLooks.textColor(id);
        return builtin != null ? builtin : defaultTextSpec();
    }

    public static ColorSpec defaultTextSpec() {
        return composeDefaultSpec(DEFAULT_TEXT_COLOR.get(), DEFAULT_TEXT_GRADIENT.get(), false);
    }

    public static void setTextColor(ResourceLocation id, ColorSpec spec) {
        List<String> updated = withoutEntry(TEXT_COLORS.get(), id);
        updated.add(id + " = " + formatColorSpec(spec, false));
        TEXT_COLORS.set(updated);
        save();
    }

    // Mirrored settings
    public static void mirror(ModConfigSpec.ConfigValue<?> changed) {
        if (changed == INDEX_PANEL_STYLE) {
            CLASSIC_SECTION_SIDEBAR.set(INDEX_PANEL_STYLE.get() == IndexPanelStyle.CLASSIC);
        } else if (changed == CLASSIC_SECTION_SIDEBAR) {
            INDEX_PANEL_STYLE.set(CLASSIC_SECTION_SIDEBAR.get() ? IndexPanelStyle.CLASSIC : IndexPanelStyle.INTEGRATED);
        }
    }

    // Sidebar side
    public static SidebarSide colorsSidebarSide() {
        return COLORS_SIDEBAR_SIDE.get();
    }

    public static void setColorsSidebarSide(SidebarSide side) {
        COLORS_SIDEBAR_SIDE.set(side);
        save();
    }

    // Tab editor tips
    public static boolean tabEditorTips() {
        try {
            return !SPEC.isLoaded() || TAB_EDITOR_TIPS.get();
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setTabEditorTips(boolean show) {
        TAB_EDITOR_TIPS.set(show);
        save();
    }

    // Menu accent
    public static final int MENU_ACCENT_NEUTRAL = -1;
    public static final int MENU_ACCENT_DEFAULT = 205;
    public static final int MENU_ACCENT_UNSET = -1;

    public static int menuAccentHue() {
        return MENU_ACCENT_HUE.get();
    }

    public static int menuAccentSaturation() {
        return MENU_ACCENT_SATURATION_DEFAULT.get();
    }

    public static int menuAccentColor() {
        return MENU_ACCENT_COLOR.get();
    }

    public static void setMenuAccentColorLive(int rgb) {
        MENU_ACCENT_COLOR.set(rgb & 0xFFFFFF);
    }

    public static void saveMenuAccent() {
        save();
    }

    public static void resetMenuAccent() {
        MENU_ACCENT_COLOR.set(MENU_ACCENT_UNSET);
        MENU_ACCENT_HUE.set(MENU_ACCENT_DEFAULT);
        MENU_ACCENT_SATURATION_DEFAULT.set(MENU_SATURATION_DEFAULT);
        save();
    }

    // Sound and animation switches
    public static boolean sfxOn(ModConfigSpec.BooleanValue toggle) {
        return SFX_ENABLED.get() && toggle.get();
    }

    public static boolean animOn(ModConfigSpec.BooleanValue toggle) {
        return ANIM_ENABLED.get() && toggle.get();
    }

    // Tab order
    public static List<ResourceLocation> tabOrder() {
        List<ResourceLocation> out = new ArrayList<>();
        for (String entry : TAB_ORDER.get()) {
            ResourceLocation id = ResourceLocation.tryParse(entry.trim());
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }

    public static void setTabOrder(List<ResourceLocation> ids) {
        List<String> out = new ArrayList<>(ids.size());
        for (ResourceLocation id : ids) {
            out.add(id.toString());
        }
        TAB_ORDER.set(out);
        save();
    }

    // Tour progress access
    private static ModConfigSpec.EnumValue<TourState> tourValue(Tour tour) {
        return switch (tour) {
            case MENU -> MENU_TOUR;
            case STUDIO -> STUDIO_TOUR;
            case EDITOR -> EDITOR_TOUR;
            case ARRANGER -> ARRANGER_TOUR;
            case BANNER -> BANNER_TOUR;
            case BANNER_IMAGE -> BANNER_IMAGE_TOUR;
            case BANNER_COLOR -> BANNER_COLOR_TOUR;
            case ADD_SECTION -> ADD_SECTION_TOUR;
        };
    }

    public static TourState tourState(Tour tour) {
        return tourValue(tour).get();
    }

    public static void setTourState(Tour tour, TourState value) {
        tourValue(tour).set(value);
        save();
    }

    public static void resetTours() {
        for (Tour tour : Tour.values()) {
            tourValue(tour).set(TourState.NEW);
        }
        save();
    }

    // Popup flags
    public static boolean welcomeSeen() {
        return WELCOME_SEEN.get();
    }

    public static void setWelcomeSeen(boolean value) {
        WELCOME_SEEN.set(value);
        save();
    }

    public static String updateSeen() {
        return UPDATE_SEEN.get();
    }

    public static void setUpdateSeen(String version) {
        UPDATE_SEEN.set(version);
        save();
    }

    // Hint flags
    public static boolean editorHintSeen() {
        return EDITOR_HINT_SEEN.get();
    }

    public static void setEditorHintSeen(boolean value) {
        EDITOR_HINT_SEEN.set(value);
        save();
    }

    public static boolean tabHintSeen() {
        return TAB_HINT_SEEN.get();
    }

    public static void setTabHintSeen(boolean value) {
        TAB_HINT_SEEN.set(value);
        save();
    }

    public static boolean sectionHintSeen() {
        return SECTION_HINT_SEEN.get();
    }

    public static void setSectionHintSeen(boolean value) {
        SECTION_HINT_SEEN.set(value);
        save();
    }

    // Simple toggles
    public static boolean bannerEditorPreviewTop() {
        return BANNER_EDITOR_PREVIEW_TOP.get();
    }

    public static boolean creativeSearchButton() {
        return CREATIVE_SEARCH_BUTTON.get();
    }

    public static boolean creativeEditButton() {
        return CREATIVE_EDIT_BUTTON.get();
    }

    public static boolean creativeSectionButton() {
        return CREATIVE_SECTION_BUTTON.get();
    }

    public static boolean smoothCreativeGrid() {
        return SMOOTH_CREATIVE_GRID.get();
    }

    public static boolean recipeViewerSmoothScroll() {
        try {
            return !SPEC.isLoaded() || RECIPE_VIEWER_SMOOTH_SCROLL.get();
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean fabricPageArrows() {
        return FABRIC_PAGE_ARROWS.get();
    }

    public static ToolsLook creativeToolsLook() {
        return CREATIVE_TOOLS_LOOK.get();
    }

    public static boolean classicSectionSidebar() {
        return CLASSIC_SECTION_SIDEBAR.get();
    }

    public static int itemHighlightColor() {
        return ITEM_HIGHLIGHT_COLOR.get();
    }

    public static boolean organizerBannerRows() {
        return ORGANIZER_BANNER_ROWS.get();
    }

    public static boolean seasonalTitles() {
        return SEASONAL_TITLES.get();
    }

    public static int gradientCellSize() {
        return GRADIENT_CELL_SIZE.get();
    }

    public static float itemHighlightFadeInMs() {
        return ITEM_HIGHLIGHT_FADE_IN_MS.get();
    }

    public static float itemHighlightFadeOutMs() {
        return ITEM_HIGHLIGHT_FADE_OUT_MS.get();
    }

    // Secondary text color
    public static ColorSpec textSecondaryColorFor(ResourceLocation id) {
        String own = lookupValue(TEXT_SECONDARY_COLORS.get(), id);
        if (own != null) {
            if (NO_CUSTOM_COLOR.equals(own.trim())) {
                return null;
            }
            ColorSpec override = parseColorSpecEntry(own, false);
            if (override != null) {
                return override;
            }
        }
        return textSecondaryColorBaseline(id);
    }

    private static final String NO_CUSTOM_COLOR = "none";

    public static void hideTextSecondaryColor(ResourceLocation id) {
        if (textSecondaryColorBaseline(id) == null) {
            clearTextSecondaryColor(id);
            return;
        }
        List<String> updated = withoutEntry(TEXT_SECONDARY_COLORS.get(), id);
        updated.add(id + " = " + NO_CUSTOM_COLOR);
        TEXT_SECONDARY_COLORS.set(updated);
        save();
    }

    public static ColorSpec textSecondaryColorBaseline(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.textSecondaryColor() != null) {
            return ColorSpec.solid(declared.textSecondaryColor());
        }
        if (BannerTextures.hasDetectedTitle(declared) || !TWO_TONE_TEXT.get()) {
            return null;
        }
        ColorSpec builtin = BuiltinLooks.textSecondaryColor(id);
        return builtin != null ? builtin : defaultTextSecondarySpec();
    }

    public static ColorSpec defaultTextSecondarySpec() {
        return composeDefaultSpec(DEFAULT_TEXT_SECONDARY_COLOR.get(), DEFAULT_TEXT_SECONDARY_GRADIENT.get(), false);
    }

    public static void setTextSecondaryColor(ResourceLocation id, ColorSpec spec) {
        List<String> updated = withoutEntry(TEXT_SECONDARY_COLORS.get(), id);
        updated.add(id + " = " + formatColorSpec(spec, false));
        TEXT_SECONDARY_COLORS.set(updated);
        save();
    }

    public static void clearTextSecondaryColor(ResourceLocation id) {
        if (lookupValue(TEXT_SECONDARY_COLORS.get(), id) == null) {
            return;
        }
        TEXT_SECONDARY_COLORS.set(withoutEntry(TEXT_SECONDARY_COLORS.get(), id));
        save();
    }

    // Title text shadow
    public static boolean titleTextShadow(ResourceLocation id) {
        Boolean override = lookupBoolean(TITLE_TEXT_SHADOW_SECTIONS.get(), id);
        return override != null ? override : titleTextShadowBaseline(id);
    }

    public static boolean titleTextShadowBaseline(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.textShadow() != null) {
            return declared.textShadow();
        }
        Boolean builtin = BuiltinLooks.textShadow(id);
        return builtin != null ? builtin : TITLE_TEXT_SHADOW.get();
    }

    public static void setTitleTextShadow(ResourceLocation id, boolean shadow) {
        List<String> updated = withoutEntry(TITLE_TEXT_SHADOW_SECTIONS.get(), id);
        updated.add(id + " = " + shadow);
        TITLE_TEXT_SHADOW_SECTIONS.set(updated);
        save();
    }

    // Text outline color
    public static ColorSpec textOutlineColorFor(ResourceLocation id) {
        String own = lookupValue(TEXT_OUTLINE_COLORS.get(), id);
        if (own != null) {
            if (NO_CUSTOM_COLOR.equals(own.trim())) return null;
            ColorSpec override = parseColorSpecEntry(own, false);
            if (override != null) return override;
        }
        return textOutlineColorBaseline(id);
    }

    public static ColorSpec textOutlineColorBaseline(ResourceLocation id) {
        return BuiltinLooks.textOutlineColor(id);
    }

    public static ColorSpec defaultTextOutlineSpec() {
        return composeDefaultSpec(DEFAULT_TEXT_OUTLINE_COLOR.get(), DEFAULT_TEXT_OUTLINE_GRADIENT.get(), false);
    }

    public static void setTextOutlineColor(ResourceLocation id, ColorSpec spec) {
        List<String> updated = withoutEntry(TEXT_OUTLINE_COLORS.get(), id);
        updated.add(id + " = " + formatColorSpec(spec, false));
        TEXT_OUTLINE_COLORS.set(updated);
        save();
    }

    public static void hideTextOutlineColor(ResourceLocation id) {
        if (textOutlineColorBaseline(id) == null) {
            clearTextOutlineColor(id);
            return;
        }
        List<String> updated = withoutEntry(TEXT_OUTLINE_COLORS.get(), id);
        updated.add(id + " = " + NO_CUSTOM_COLOR);
        TEXT_OUTLINE_COLORS.set(updated);
        save();
    }

    public static void clearTextOutlineColor(ResourceLocation id) {
        clearKeyed(TEXT_OUTLINE_COLORS, id);
    }

    // Text shadow color
    public static Integer textShadowColorFor(ResourceLocation id) {
        ColorSpec spec = textShadowSpecFor(id);
        return spec == null ? null : spec.color1();
    }

    public static void useAutoTextShadow(ResourceLocation id) {
        if (textShadowColorBaseline(id) == null) {
            clearTextShadowColor(id);
            return;
        }
        List<String> updated = withoutEntry(TEXT_SHADOW_COLORS.get(), id);
        updated.add(id + " = " + NO_CUSTOM_COLOR);
        TEXT_SHADOW_COLORS.set(updated);
        save();
    }

    public static ColorSpec textShadowSpecFor(ResourceLocation id) {
        String own = lookupValue(TEXT_SHADOW_COLORS.get(), id);
        if (own != null) {
            if (NO_CUSTOM_COLOR.equals(own.trim())) return null;
            ColorSpec override = parseColorSpecEntry(own, false);
            if (override != null) return override;
        }
        Integer baseline = textShadowColorBaseline(id);
        return baseline != null ? ColorSpec.solid(baseline) : null;
    }

    public static void setTextShadowSpec(ResourceLocation id, ColorSpec spec) {
        List<String> updated = withoutEntry(TEXT_SHADOW_COLORS.get(), id);
        updated.add(id + " = " + formatColorSpec(spec, false));
        TEXT_SHADOW_COLORS.set(updated);
        save();
    }

    // Text outline shape
    public static boolean textOutlineSquare(ResourceLocation id) {
        return "square".equalsIgnoreCase(lookupValue(TEXT_OUTLINE_SHAPES.get(), id));
    }

    public static void setTextOutlineSquare(ResourceLocation id, boolean square) {
        if (!square) {
            clearKeyed(TEXT_OUTLINE_SHAPES, id);
            return;
        }
        List<String> updated = withoutEntry(TEXT_OUTLINE_SHAPES.get(), id);
        updated.add(id + " = square");
        TEXT_OUTLINE_SHAPES.set(updated);
        save();
    }

    // Text shadow offset
    public static int[] textShadowOffset(ResourceLocation id) {
        int[] parsed = parseShadowOffset(lookupValue(TEXT_SHADOW_OFFSETS.get(), id));
        return parsed != null ? parsed : new int[] {SHADOW_OFFSET_DEFAULT, SHADOW_OFFSET_DEFAULT};
    }

    public static void setTextShadowOffset(ResourceLocation id, int dx, int dy) {
        if (dx == SHADOW_OFFSET_DEFAULT && dy == SHADOW_OFFSET_DEFAULT) {
            clearKeyed(TEXT_SHADOW_OFFSETS, id);
            return;
        }
        List<String> updated = withoutEntry(TEXT_SHADOW_OFFSETS.get(), id);
        updated.add(id + " = " + dx + "," + dy);
        TEXT_SHADOW_OFFSETS.set(updated);
        save();
    }

    // Shadow offset parsing
    private static int[] parseShadowOffset(String raw) {
        if (raw == null) {
            return null;
        }
        String[] xy = raw.split(",");
        if (xy.length != 2) {
            return null;
        }
        try {
            int dx = Integer.parseInt(xy[0].trim());
            int dy = Integer.parseInt(xy[1].trim());
            if (Math.abs(dx) > SHADOW_OFFSET_MAX || Math.abs(dy) > SHADOW_OFFSET_MAX) {
                return null;
            }
            return new int[] {dx, dy};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // Validators
    private static boolean isValidOutlineShape(final Object obj) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split("=", 2);
        return parts.length == 2 && ResourceLocation.tryParse(parts[0].trim()) != null
                && ("square".equalsIgnoreCase(parts[1].trim()) || "plus".equalsIgnoreCase(parts[1].trim()));
    }

    private static boolean isValidShadowOffset(final Object obj) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split("=", 2);
        return parts.length == 2 && ResourceLocation.tryParse(parts[0].trim()) != null
                && parseShadowOffset(parts[1].trim()) != null;
    }

    // Shadow color edits
    public static Integer textShadowColorBaseline(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        return declared != null ? declared.textShadowColor() : null;
    }

    public static void setTextShadowColor(ResourceLocation id, int argb) {
        List<String> updated = withoutEntry(TEXT_SHADOW_COLORS.get(), id);
        updated.add(id + " = " + formatHex(argb));
        TEXT_SHADOW_COLORS.set(updated);
        save();
    }

    public static void clearTextShadowColor(ResourceLocation id) {
        if (lookupValue(TEXT_SHADOW_COLORS.get(), id) == null) {
            return;
        }
        TEXT_SHADOW_COLORS.set(withoutEntry(TEXT_SHADOW_COLORS.get(), id));
        save();
    }

    // Two-tone split
    public static float twoToneSplitFor(ResourceLocation id) {
        Float override = lookupFraction(TEXT_SPLITS.get(), id);
        return override != null ? override : twoToneSplitBaseline(id);
    }

    public static float twoToneSplitBaseline(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.twoToneSplit() != null) {
            return declared.twoToneSplit();
        }
        return DEFAULT_TWO_TONE_SPLIT.get().floatValue();
    }

    public static void setTwoToneSplit(ResourceLocation id, float fraction) {
        List<String> updated = withoutEntry(TEXT_SPLITS.get(), id);
        updated.add(id + " = " + fraction);
        TEXT_SPLITS.set(updated);
        save();
    }

    public static void clearTwoToneSplit(ResourceLocation id) {
        if (lookupFraction(TEXT_SPLITS.get(), id) == null) {
            return;
        }
        TEXT_SPLITS.set(withoutEntry(TEXT_SPLITS.get(), id));
        save();
    }

    // Scroll cutoff
    public static float scrollCutoffFor(ResourceLocation id) {
        Float override = lookupFraction(SCROLL_CUTOFFS.get(), id);
        return override != null ? override : DEFAULT_SCROLL_CUTOFF.get().floatValue();
    }

    public static void setScrollCutoff(ResourceLocation id, float fraction) {
        List<String> updated = withoutEntry(SCROLL_CUTOFFS.get(), id);
        updated.add(id + " = " + fraction);
        SCROLL_CUTOFFS.set(updated);
        save();
    }

    // Box darken
    public static float boxDarkenFor(ResourceLocation id) {
        Float override = lookupFraction(BOX_DARKENS.get(), id);
        return override != null ? override : boxDarkenBaseline(id);
    }

    public static float boxDarkenBaseline(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.boxColor() != null) {
            return 0f;
        }
        return DEFAULT_BOX_DARKEN.get().floatValue();
    }

    public static void setBoxDarken(ResourceLocation id, float fraction) {
        List<String> updated = withoutEntry(BOX_DARKENS.get(), id);
        updated.add(id + " = " + fraction);
        BOX_DARKENS.set(updated);
        save();
    }

    // Box opacity
    public static float boxOpacityFor(ResourceLocation id) {
        Float override = lookupFraction(BOX_OPACITIES.get(), id);
        return override != null ? override : boxOpacityBaseline(id);
    }

    public static float boxOpacityBaseline(ResourceLocation id) {
        DeclaredLook declared = DeclaredLooks.of(id);
        if (declared != null && declared.boxColor() != null) {
            return 1f;
        }
        return DEFAULT_BOX_OPACITY.get().floatValue();
    }

    public static void setBoxOpacity(ResourceLocation id, float fraction) {
        List<String> updated = withoutEntry(BOX_OPACITIES.get(), id);
        updated.add(id + " = " + fraction);
        BOX_OPACITIES.set(updated);
        save();
    }

    // Highlight color
    public static Integer highlightColorFor(ResourceLocation id) {
        return lookupColor(HIGHLIGHT_COLORS.get(), id);
    }

    public static void setHighlightColor(ResourceLocation id, int argb) {
        List<String> updated = withoutEntry(HIGHLIGHT_COLORS.get(), id);
        updated.add(id + " = " + formatHex(argb));
        HIGHLIGHT_COLORS.set(updated);
        save();
    }

    public static void clearHighlightColor(ResourceLocation id) {
        if (highlightColorFor(id) == null) {
            return;
        }
        HIGHLIGHT_COLORS.set(withoutEntry(HIGHLIGHT_COLORS.get(), id));
        save();
    }

    // Banner gallery settings
    public static boolean showAllBanners() {
        return SHOW_ALL_BANNERS.get();
    }

    public static void setShowAllBanners(boolean value) {
        SHOW_ALL_BANNERS.set(value);
        save();
    }

    public static int bannerGalleryColumns() {
        return BANNER_GALLERY_COLUMNS.get();
    }

    public static void setBannerGalleryColumns(int value) {
        BANNER_GALLERY_COLUMNS.set(Math.clamp(value, 1, GALLERY_COLUMNS_MAX));
        save();
    }

    // Online fetch settings
    public static boolean fetchOnlineBanners() {
        return FETCH_ONLINE_BANNERS.get();
    }

    public static String bannerManifestUrl() {
        return BANNER_MANIFEST_URL.get();
    }

    public static String bannerPoolsManifestUrl() {
        return BANNER_POOLS_MANIFEST_URL.get();
    }

    public static boolean fetchOnlineBoxTextures() {
        return FETCH_ONLINE_BOX_TEXTURES.get();
    }

    public static String boxManifestUrl() {
        return BOX_MANIFEST_URL.get();
    }

    // Extra banner pools
    public static List<String> extraPoolFor(ResourceLocation id) {
        String key = id.toString();
        List<String> out = new ArrayList<>();
        for (String entry : EXTRA_BANNER_POOL.get()) {
            String[] parts = entry.split("=", 2);
            if (parts.length == 2 && key.equals(parts[0].trim())) {
                out.add(parts[1].trim());
            }
        }
        return out;
    }

    public static void addExtraPoolEntry(ResourceLocation id, String ref) {
        if (extraPoolFor(id).contains(ref)) {
            return;
        }
        List<String> updated = new ArrayList<>(EXTRA_BANNER_POOL.get());
        updated.add(id + " = " + ref);
        EXTRA_BANNER_POOL.set(updated);
        save();
    }

    public static void removeBannerReferences(String ref) {
        removeImageReferences(BANNERS, ref);
        removeImageReferences(EXTRA_BANNER_POOL, ref);
    }

    public static void removeBoxReferences(String ref) {
        removeImageReferences(BOX_TEXTURES, ref);
    }

    private static void removeImageReferences(ModConfigSpec.ConfigValue<List<? extends String>> store, String ref) {
        List<String> updated = new ArrayList<>();
        boolean changed = false;
        for (String entry : store.get()) {
            String[] parts = entry.split("=", 2);
            if (parts.length == 2 && ref.equals(parts[1].trim())) {
                changed = true;
                if (store == BANNERS) {
                    updated.add(parts[0].trim() + " = " + BANNER_NONE);
                }
            } else {
                updated.add(entry);
            }
        }
        if (changed) {
            store.set(updated);
            save();
        }
    }

    // Banner image edits
    public static void setSectionBanner(ResourceLocation id, String ref) {
        List<String> updated = withoutEntry(BANNERS.get(), id);
        updated.add(id + " = " + ref);
        BANNERS.set(updated);
        save();
    }

    public static void setSectionBanners(Map<ResourceLocation, String> refs) {
        List<String> updated = new ArrayList<>(BANNERS.get());
        for (Map.Entry<ResourceLocation, String> e : refs.entrySet()) {
            updated = withoutEntry(updated, e.getKey());
            updated.add(e.getKey() + " = " + e.getValue());
        }
        BANNERS.set(updated);
        save();
    }

    public static void revealBannerBaseline(ResourceLocation id) {
        if (declaredBannerRef(id) == null && hasColorOverride(id)) {
            String curated = SectionArt.curatedRef(id);
            if (curated != null) {
                setSectionBanner(id, curated);
                return;
            }
        }
        clearKeyed(BANNERS, id);
    }

    // Clearing saved overrides
    public static void clearSectionColor(ResourceLocation id) {
        clearKeyed(SECTION_COLORS, id);
    }

    public static void clearTextColor(ResourceLocation id) {
        clearKeyed(TEXT_COLORS, id);
    }

    public static void clearBoxColor(ResourceLocation id) {
        clearKeyed(BOX_COLORS, id);
    }

    public static void clearBoxDarken(ResourceLocation id) {
        clearKeyed(BOX_DARKENS, id);
    }

    public static void clearBoxOpacity(ResourceLocation id) {
        clearKeyed(BOX_OPACITIES, id);
    }

    public static void clearTitleTextShadow(ResourceLocation id) {
        clearKeyed(TITLE_TEXT_SHADOW_SECTIONS, id);
    }

    private static void clearKeyed(ModConfigSpec.ConfigValue<List<? extends String>> store, ResourceLocation id) {
        if (lookupValue(store.get(), id) == null) {
            return;
        }
        store.set(withoutEntry(store.get(), id));
        save();
    }

    public static void clearSectionBanner(ResourceLocation id) {
        String own = lookupValue(BANNERS.get(), id);
        if (bannerRefBaseline(id) != null) {
            if (BANNER_NONE.equals(own)) {
                return;
            }
            List<String> updated = withoutEntry(BANNERS.get(), id);
            updated.add(id + " = " + BANNER_NONE);
            BANNERS.set(updated);
            save();
            return;
        }
        if (own == null) {
            return;
        }
        BANNERS.set(withoutEntry(BANNERS.get(), id));
        save();
    }

    // Animated banners
    public static Integer animatedFrameTicks(ResourceLocation texture) {
        String raw = lookupValue(ANIMATED_BANNERS.get(), texture);
        if (raw == null) {
            return null;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static void setAnimatedBanner(ResourceLocation texture, int frameTicks) {
        List<String> updated = withoutEntry(ANIMATED_BANNERS.get(), texture);
        updated.add(texture + " = " + frameTicks);
        ANIMATED_BANNERS.set(updated);
        save();
    }

    public static boolean bannerAlwaysAnimates(ResourceLocation texture) {
        Boolean override = lookupBoolean(ALWAYS_ANIMATED_BANNERS.get(), texture);
        return override != null && override;
    }

    public static void setBannerAlwaysAnimates(ResourceLocation texture, boolean always) {
        List<String> updated = withoutEntry(ALWAYS_ANIMATED_BANNERS.get(), texture);
        if (always) {
            updated.add(texture + " = true");
        }
        ALWAYS_ANIMATED_BANNERS.set(updated);
        save();
    }

    public static void clearAnimatedBanner(ResourceLocation texture) {
        if (animatedFrameTicks(texture) == null) {
            return;
        }
        ANIMATED_BANNERS.set(withoutEntry(ANIMATED_BANNERS.get(), texture));
        save();
    }

    // Validators
    private static boolean isValidBanner(final Object obj) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split("=", 2);
        return parts.length == 2
                && ResourceLocation.tryParse(parts[0].trim()) != null
                && !parts[1].trim().isEmpty();
    }

    private static boolean isValidUrl(final Object obj) {
        if (!(obj instanceof String s) || !(s.startsWith("http://") || s.startsWith("https://"))) {
            return false;
        }
        try {
            return new URI(s).getAuthority() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private static boolean isValidAnimatedBanner(final Object obj) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split("=", 2);
        if (parts.length != 2 || ResourceLocation.tryParse(parts[0].trim()) == null) {
            return false;
        }
        try {
            return Integer.parseInt(parts[1].trim()) >= 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // List entry helpers
    private static List<String> withoutEntry(List<? extends String> list, ResourceLocation id) {
        String key = id.toString();
        List<String> out = new ArrayList<>();
        for (String entry : list) {
            String[] parts = entry.split("=", 2);
            if (parts.length == 2 && key.equals(parts[0].trim())) {
                continue;
            }
            out.add(entry);
        }
        return out;
    }

    // Section store registry
    public enum Shape { KEYED, MULTI, ROUTE, PLAIN }

    public record SectionStore(ModConfigSpec.ConfigValue<List<? extends String>> value, Shape shape,
            boolean purgeWithSection, boolean style) {
        SectionStore(ModConfigSpec.ConfigValue<List<? extends String>> value, Shape shape, boolean purgeWithSection) {
            this(value, shape, purgeWithSection, false);
        }
    }

    private static List<SectionStore> sectionStores() {
        return List.of(
                new SectionStore(SECTION_COLORS, Shape.KEYED, true, true),
                new SectionStore(BANNERS, Shape.KEYED, true, true),
                new SectionStore(BOX_COLORS, Shape.KEYED, true, true),
                new SectionStore(BOX_TEXTURES, Shape.KEYED, true, true),
                new SectionStore(TEXT_COLORS, Shape.KEYED, true, true),
                new SectionStore(TEXT_SECONDARY_COLORS, Shape.KEYED, true, true),
                new SectionStore(TEXT_OUTLINE_COLORS, Shape.KEYED, true, true),
                new SectionStore(HIGHLIGHT_COLORS, Shape.KEYED, true),
                new SectionStore(SECTION_NAMES, Shape.KEYED, true, true),
                new SectionStore(BOX_DARKENS, Shape.KEYED, true, true),
                new SectionStore(BOX_OPACITIES, Shape.KEYED, true, true),
                new SectionStore(TEXT_SPLITS, Shape.KEYED, true, true),
                new SectionStore(SCROLL_CUTOFFS, Shape.KEYED, true),
                new SectionStore(TEXT_SHADOW_COLORS, Shape.KEYED, true, true),
                new SectionStore(TEXT_OUTLINE_SHAPES, Shape.KEYED, true, true),
                new SectionStore(TEXT_SHADOW_OFFSETS, Shape.KEYED, true, true),
                new SectionStore(TITLE_TEXT_SHADOW_SECTIONS, Shape.KEYED, true, true),
                new SectionStore(TEXT_BOX_SECTIONS, Shape.KEYED, true, true),
                new SectionStore(EXTRA_BANNER_POOL, Shape.MULTI, true),
                new SectionStore(ROUTES, Shape.ROUTE, true),
                new SectionStore(SECTION_ORDER, Shape.PLAIN, true),
                new SectionStore(COLLAPSED_SECTIONS, Shape.PLAIN, true),
                new SectionStore(TAB_ORDER, Shape.PLAIN, true),
                new SectionStore(FORCE_INCLUDE, Shape.PLAIN, true),
                new SectionStore(FORCE_EXCLUDE, Shape.PLAIN, true),
                new SectionStore(EXTRA_MAIN_SECTIONS, Shape.PLAIN, true),
                new SectionStore(HUB_MOVES, Shape.ROUTE, true),
                new SectionStore(HUB_PICKS, Shape.ROUTE, true));
    }

    // Stored section entries
    public static List<NativeSeedCleanup.Entry> storedSectionEntries(Collection<String> storeNames) {
        List<NativeSeedCleanup.Entry> out = new ArrayList<>();
        for (SectionStore store : sectionStores()) {
            String name = storeName(store.value());
            if (!storeNames.contains(name) || (store.shape() != Shape.KEYED && store.shape() != Shape.MULTI)) {
                continue;
            }
            for (String entry : store.value().get()) {
                String[] parts = entry.split("=", 2);
                if (parts.length == 2) {
                    out.add(new NativeSeedCleanup.Entry(name, parts[0].trim(), parts[1].trim()));
                }
            }
        }
        return out;
    }

    public static int removeSectionEntries(Collection<NativeSeedCleanup.Entry> drop) {
        if (drop.isEmpty()) {
            return 0;
        }
        Set<NativeSeedCleanup.Entry> wanted = new HashSet<>(drop);
        int[] removed = {0};
        batch(() -> {
            for (SectionStore store : sectionStores()) {
                String name = storeName(store.value());
                List<String> kept = new ArrayList<>();
                for (String entry : store.value().get()) {
                    String[] parts = entry.split("=", 2);
                    if (parts.length == 2 && wanted.contains(
                            new NativeSeedCleanup.Entry(name, parts[0].trim(), parts[1].trim()))) {
                        removed[0]++;
                        continue;
                    }
                    kept.add(entry);
                }
                if (kept.size() != store.value().get().size()) {
                    store.value().set(kept);
                }
            }
            save();
        });
        return removed[0];
    }

    // Removing animation entries
    public static int removeAnimationEntries(java.util.function.Predicate<String> textureKey) {
        int[] removed = {0};
        batch(() -> {
            for (ModConfigSpec.ConfigValue<List<? extends String>> value : List.of(ANIMATED_BANNERS,
                    ALWAYS_ANIMATED_BANNERS)) {
                List<String> kept = new ArrayList<>();
                for (String entry : value.get()) {
                    String[] parts = entry.split("=", 2);
                    if (parts.length == 2 && textureKey.test(parts[0].trim())) {
                        removed[0]++;
                        continue;
                    }
                    kept.add(entry);
                }
                if (kept.size() != value.get().size()) {
                    value.set(kept);
                }
            }
            save();
        });
        return removed[0];
    }

    // Store names and style checks
    private static String storeName(ModConfigSpec.ConfigValue<?> value) {
        List<String> path = value.getPath();
        return path.isEmpty() ? "" : path.get(path.size() - 1);
    }

    public static boolean hasStyleOverride(ResourceLocation id) {
        if (id == null) {
            return false;
        }
        for (SectionStore store : sectionStores()) {
            if (store.style() && lookupValue(store.value().get(), id) != null) {
                return true;
            }
        }
        return false;
    }

    // Store lookups by shape
    private static List<ModConfigSpec.ConfigValue<List<? extends String>>> storesOfShape(Shape... shapes) {
        List<Shape> wanted = List.of(shapes);
        List<ModConfigSpec.ConfigValue<List<? extends String>>> out = new ArrayList<>();
        for (SectionStore store : sectionStores()) {
            if (wanted.contains(store.shape())) {
                out.add(store.value());
            }
        }
        return out;
    }

    private static List<ModConfigSpec.ConfigValue<List<? extends String>>> keyedSectionValues() {
        return storesOfShape(Shape.KEYED);
    }

    // Purging section config
    public static void purgeTabSectionConfig(ResourceLocation tabId) {
        for (ModConfigSpec.ConfigValue<List<? extends String>> value : storesOfShape(Shape.KEYED, Shape.MULTI)) {
            value.set(withoutTabSections(value.get(), tabId, '='));
        }
        for (ModConfigSpec.ConfigValue<List<? extends String>> value : storesOfShape(Shape.PLAIN)) {
            value.set(withoutTabSections(value.get(), tabId, (char) 0));
        }
        save();
    }

    private static List<String> withoutTabSections(List<? extends String> entries, ResourceLocation tabId,
            char separator) {
        List<String> kept = new ArrayList<>();
        for (String entry : entries) {
            int at = separator == 0 ? entry.length() : entry.indexOf(separator);
            ResourceLocation key = at < 0 ? null : ResourceLocation.tryParse(entry.substring(0, at).trim());
            if (key != null && tabId.equals(TabLayout.ownerOfSectionId(key))) {
                continue;
            }
            kept.add(entry);
        }
        return kept;
    }

    public static void purgeSectionConfig(ResourceLocation id) {
        batch(() -> {
            for (SectionStore store : sectionStores()) {
                if (!store.purgeWithSection()) {
                    continue;
                }
                List<? extends String> current = store.value().get();
                switch (store.shape()) {
                    case KEYED, MULTI -> store.value().set(withoutEntry(current, id));
                    case ROUTE -> store.value().set(withoutRouteTouching(current, id));
                    case PLAIN -> store.value().set(withoutValue(current, id));
                }
            }
            save();
        });
    }

    // Stale section ids
    public static List<ResourceLocation> staleSectionIds() {
        Set<ResourceLocation> referenced = new LinkedHashSet<>();
        for (SectionStore store : sectionStores()) {
            if (!store.purgeWithSection()) {
                continue;
            }
            for (String entry : store.value().get()) {
                switch (store.shape()) {
                    case KEYED, MULTI -> addParsed(referenced, entry.split("=", 2)[0]);
                    case ROUTE -> {
                        for (String part : entry.split(">", 2)) {
                            addParsed(referenced, part);
                        }
                    }
                    case PLAIN -> addParsed(referenced, entry);
                }
            }
        }
        List<ResourceLocation> stale = new ArrayList<>();
        for (ResourceLocation id : referenced) {
            if (isMissingTab(id)) {
                stale.add(id);
            }
        }
        return stale;
    }

    private static void addParsed(Set<ResourceLocation> into, String raw) {
        ResourceLocation id = ResourceLocation.tryParse(raw.trim());
        if (id != null) {
            into.add(id);
        }
    }

    private static boolean isMissingTab(ResourceLocation id) {
        if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id)) {
            return false;
        }
        if (TabLayout.ownerOfSectionId(id) != null || TabLayoutStore.byId(id) != null) {
            return false;
        }
        return ModList.get().getModContainerById(id.getNamespace()).isEmpty();
    }

    public static int purgeStaleSections() {
        List<ResourceLocation> stale = staleSectionIds();
        if (stale.isEmpty()) {
            return 0;
        }
        batch(() -> {
            for (ResourceLocation id : stale) {
                purgeSectionConfig(id);
            }
        });
        return stale.size();
    }

    // List filtering helpers
    private static List<String> withoutRouteTouching(List<? extends String> routes, ResourceLocation id) {
        String target = id.toString();
        List<String> out = new ArrayList<>();
        for (String entry : routes) {
            String[] parts = entry.split(">", 2);
            if (parts.length == 2 && (target.equals(parts[0].trim()) || target.equals(parts[1].trim()))) {
                continue;
            }
            out.add(entry);
        }
        return out;
    }

    private static List<String> withoutValue(List<? extends String> list, ResourceLocation id) {
        String target = id.toString();
        List<String> out = new ArrayList<>();
        for (String entry : list) {
            if (!target.equals(entry)) {
                out.add(entry);
            }
        }
        return out;
    }

    private static List<String> withoutRoute(List<? extends String> list, ResourceLocation id) {
        String target = id.toString();
        List<String> out = new ArrayList<>();
        for (String entry : list) {
            String[] parts = entry.split(">", 2);
            if (parts.length == 2 && target.equals(parts[0].trim())) {
                continue;
            }
            out.add(entry);
        }
        return out;
    }

    // Validators
    private static boolean isValidSectionColor(final Object obj) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split("=", 2);
        return parts.length == 2
                && ResourceLocation.tryParse(parts[0].trim()) != null
                && parseColor(parts[1]) != null;
    }

    private static boolean isValidBannerColorSpecEntry(final Object obj) {
        return isValidColorSpecEntry(obj, true);
    }

    private static boolean isValidTextColorSpecEntry(final Object obj) {
        return isValidColorSpecEntry(obj, false);
    }

    private static boolean isValidOptionalTextColorEntry(final Object obj) {
        if (obj instanceof String s) {
            String[] parts = s.split("=", 2);
            if (parts.length == 2 && NO_CUSTOM_COLOR.equals(parts[1].trim())
                    && ResourceLocation.tryParse(parts[0].trim()) != null) {
                return true;
            }
        }
        return isValidColorSpecEntry(obj, false);
    }

    private static boolean isValidColorSpecEntry(final Object obj, boolean supportsStyle) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split("=", 2);
        return parts.length == 2
                && ResourceLocation.tryParse(parts[0].trim()) != null
                && parseColorSpecEntry(parts[1].trim(), supportsStyle) != null;
    }

    private static boolean isValidSectionBoolean(final Object obj) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split("=", 2);
        return parts.length == 2
                && ResourceLocation.tryParse(parts[0].trim()) != null
                && ("true".equalsIgnoreCase(parts[1].trim()) || "false".equalsIgnoreCase(parts[1].trim()));
    }

    private static boolean isValidSectionFraction(final Object obj) {
        if (!(obj instanceof String s)) {
            return false;
        }
        String[] parts = s.split("=", 2);
        if (parts.length != 2 || ResourceLocation.tryParse(parts[0].trim()) == null) {
            return false;
        }
        try {
            float f = Float.parseFloat(parts[1].trim());
            return f >= 0f && f <= 1f;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // Entry index cache
    private static final int INDEX_CACHE_LIMIT = 48;
    private static final Map<List<? extends String>, Map<Character, Map<String, String>>> INDEX_CACHE =
            new IdentityHashMap<>();

    private static synchronized Map<String, String> index(List<? extends String> list, char separator) {
        Map<Character, Map<String, String>> bySeparator = INDEX_CACHE.get(list);
        if (bySeparator != null) {
            Map<String, String> cached = bySeparator.get(separator);
            if (cached != null) {
                return cached;
            }
        }
        Map<String, String> built = new HashMap<>();
        for (String entry : list) {
            int at = entry.indexOf(separator);
            if (at < 0) {
                continue;
            }
            built.putIfAbsent(entry.substring(0, at).trim(), entry.substring(at + 1).trim());
        }
        if (bySeparator == null) {
            if (INDEX_CACHE.size() >= INDEX_CACHE_LIMIT) {
                INDEX_CACHE.clear();
            }
            bySeparator = new HashMap<>(2);
            INDEX_CACHE.put(list, bySeparator);
        }
        bySeparator.put(separator, built);
        return built;
    }

    // Value lookups
    private static String lookupValue(List<? extends String> list, ResourceLocation id) {
        return id == null ? null : index(list, '=').get(id.toString());
    }

    private static Integer lookupColor(List<? extends String> list, ResourceLocation id) {
        String raw = lookupValue(list, id);
        return raw == null ? null : parseColor(raw);
    }

    private static ColorSpec lookupColorSpec(List<? extends String> list, ResourceLocation id, boolean supportsStyle) {
        String raw = lookupValue(list, id);
        return raw == null ? null : parseColorSpecEntry(raw, supportsStyle);
    }

    // Color spec formatting and parsing
    private static ColorSpec composeDefaultSpec(int color1, String gradientSuffix, boolean supportsStyle) {
        if (gradientSuffix == null || gradientSuffix.isEmpty()) {
            return ColorSpec.solid(color1);
        }
        ColorSpec parsed = parseColorSpecEntry(formatHex(color1) + "|" + gradientSuffix, supportsStyle);
        return parsed != null ? parsed : ColorSpec.solid(color1);
    }

    public static String formatColorSpec(ColorSpec spec, boolean includeStyle) {
        if (!spec.isGradient()) {
            return formatHex(spec.color1());
        }
        String out = formatHex(spec.color1()) + "|" + formatHex(spec.color2()) + "|" + spec.direction().name();
        if (includeStyle) {
            out += "|" + spec.style().name();
        }
        if (spec.ext() != null) {
            out += "|" + spec.ext().encode();
        }
        return out;
    }

    public static ColorSpec parseColorSpecEntry(String raw, boolean supportsStyle) {
        // Split off the gradient token
        String[] all = raw.split("\\|");
        GradientSpec ext = null;
        String[] parts = all;
        if (all.length > 1 && GradientSpec.isToken(all[all.length - 1])) {
            ext = GradientSpec.decode(all[all.length - 1]);
            if (ext == null) {
                return null;
            }
            parts = Arrays.copyOf(all, all.length - 1);
        }

        // Gradient token only
        if (ext != null && parts.length < 3) {
            return ext.toColorSpec();
        }

        // Single color
        if (parts.length == 1) {
            Integer color1 = parseColor(parts[0]);
            return color1 != null ? ColorSpec.solid(color1) : null;
        }
        if (parts.length != 3 && parts.length != 4) {
            return null;
        }
        if (parts.length == 4 && !supportsStyle) {
            return null;
        }
        Integer color1 = parseColor(parts[0]);
        Integer color2 = parseColor(parts[1]);
        if (color1 == null || color2 == null) {
            return null;
        }
        ColorSpec.Direction direction;
        try {
            direction = ColorSpec.Direction.valueOf(parts[2].trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
        ColorSpec.Style style = ColorSpec.Style.SMOOTH;
        if (parts.length == 4) {
            try {
                style = ColorSpec.Style.valueOf(parts[3].trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        return new ColorSpec(color1, color2, direction, style, ext);
    }

    // Typed lookups
    private static Boolean lookupBoolean(List<? extends String> list, ResourceLocation id) {
        String raw = lookupValue(list, id);
        return raw == null ? null : Boolean.parseBoolean(raw);
    }

    private static Float lookupFraction(List<? extends String> list, ResourceLocation id) {
        String raw = lookupValue(list, id);
        if (raw == null) {
            return null;
        }
        try {
            return Float.parseFloat(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Integer parseColor(String raw) {
        return ColorUtil.parseHex(raw);
    }

    // Route and list lookups
    private static ResourceLocation lookupRoute(List<? extends String> routes, ResourceLocation id) {
        String raw = index(routes, '>').get(id.toString());
        return raw == null ? null : ResourceLocation.tryParse(raw);
    }

    private static boolean contains(List<? extends String> list, ResourceLocation id) {
        String target = id.toString();
        for (String entry : list) {
            if (target.equals(entry)) {
                return true;
            }
        }
        return false;
    }
}

