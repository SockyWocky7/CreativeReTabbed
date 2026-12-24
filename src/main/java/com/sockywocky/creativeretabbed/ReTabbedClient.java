package com.sockywocky.creativeretabbed;

import com.sockywocky.creativeretabbed.client.MenuTour;
import com.sockywocky.creativeretabbed.client.TourMirror;
import com.sockywocky.creativeretabbed.client.CreativePageButton;
import com.sockywocky.creativeretabbed.client.CreativeTabTools;
import com.sockywocky.creativeretabbed.client.SectionIndexPanel;
import com.sockywocky.creativeretabbed.client.ScreenNav;
import com.sockywocky.creativeretabbed.client.nativesections.ForeignSections;
import com.sockywocky.creativeretabbed.client.nativesections.NativeRegistry;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLooks;
import com.mojang.blaze3d.platform.InputConstants;
import com.sockywocky.creativeretabbed.client.ClearCacheCooldown;
import com.sockywocky.creativeretabbed.client.ClientRegistries;
import com.sockywocky.creativeretabbed.client.ColorEditorScreen;
import com.sockywocky.creativeretabbed.client.DevMode;
import com.sockywocky.creativeretabbed.client.DevPage;
import com.sockywocky.creativeretabbed.client.GradientTextures;
import com.sockywocky.creativeretabbed.client.IconAtlas;
import com.sockywocky.creativeretabbed.client.CollapseSync;
import com.sockywocky.creativeretabbed.client.FastSectionRows;
import com.sockywocky.creativeretabbed.client.ItemLibrary;
import com.sockywocky.creativeretabbed.client.BannerTextures;
import com.sockywocky.creativeretabbed.client.LegacyKeybinds;
import com.sockywocky.creativeretabbed.client.LoadingSpinner;
import com.sockywocky.creativeretabbed.client.LoadingWork;
import com.sockywocky.creativeretabbed.client.MenuPixels;
import com.sockywocky.creativeretabbed.client.MenuSkin;
import com.sockywocky.creativeretabbed.client.ScreenSwoosh;
import com.sockywocky.creativeretabbed.client.TextEditScreen;
import com.sockywocky.creativeretabbed.client.TextEditorOverlay;
import com.sockywocky.creativeretabbed.client.ModBannerCatalog;
import com.sockywocky.creativeretabbed.client.Notice;
import com.sockywocky.creativeretabbed.client.RemoteBannerPools;
import com.sockywocky.creativeretabbed.client.RemoteBanners;
import com.sockywocky.creativeretabbed.client.RemoteBoxTextures;
import com.sockywocky.creativeretabbed.client.RemoteCache;
import com.sockywocky.creativeretabbed.client.SectionColorsScreen;
import com.sockywocky.creativeretabbed.client.ShippedBanners;
import com.sockywocky.creativeretabbed.client.TabEditorScreen;
import com.sockywocky.creativeretabbed.client.TitleThemes;
import com.sockywocky.creativeretabbed.client.UpdateCheck;
import com.sockywocky.creativeretabbed.client.WhiteTooltip;
import com.sockywocky.creativeretabbed.mixin.CreativeModeInventoryScreenAccessor;
import com.sockywocky.creativeretabbed.perf.PerfLog;

import java.util.List;

import net.minecraft.ChatFormatting;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

import javax.swing.*;

@Mod(value = ReTabbed.MODID, dist = Dist.CLIENT)
public class ReTabbedClient {

    // Constants
    private static final int REQUIRED_STABLE_TICKS = 5;

    private static final int ARROW_W = 16;
    private static final int ARROW_H = 28;
    private static final int ARROW_MARGIN = 8;
    private static final int CLEAR_CACHE_W = 100;
    private static final int CLEAR_CACHE_H = 20;
    private static final int CLEAR_CACHE_MARGIN = 6;

    private static final int MAX_ORGANIZE_ATTEMPTS = 10;

    // Key mappings
    private static final KeyMapping OPEN_CONFIG_KEY = new KeyMapping("key.creativeretabbed.openConfig",
            InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.creativeretabbed");

    private static final KeyMapping EDIT_TAB_KEY = new KeyMapping("key.creativeretabbed.editTab",
            InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.creativeretabbed");

    private static final KeyMapping EDIT_TEXT_KEY = new KeyMapping("key.creativeretabbed.editText",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, "key.categories.creativeretabbed");

    private static final KeyMapping TEXT_OVERLAY_KEY = new KeyMapping("key.creativeretabbed.textOverlay",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, "key.categories.creativeretabbed");

    private static final KeyMapping SCREENSHOT_KEY = new KeyMapping("key.creativeretabbed.screenshot",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.creativeretabbed");

    private static final KeyMapping SCREENSHOT_TEXT_KEY = new KeyMapping("key.creativeretabbed.screenshotText",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9, "key.categories.creativeretabbed");

    private static final KeyMapping DEV_PAGE_KEY = new KeyMapping("key.creativeretabbed.devPage",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F10, "key.categories.creativeretabbed");

    private static final List<KeyMapping> KEY_MAPPINGS = List.of(OPEN_CONFIG_KEY, EDIT_TAB_KEY, EDIT_TEXT_KEY,
            TEXT_OVERLAY_KEY, SCREENSHOT_KEY, SCREENSHOT_TEXT_KEY, DEV_PAGE_KEY);

    private static final List<KeyMapping> DEV_KEY_MAPPINGS = List.of(EDIT_TEXT_KEY, TEXT_OVERLAY_KEY,
            SCREENSHOT_KEY, SCREENSHOT_TEXT_KEY, DEV_PAGE_KEY);

    // State
    private static boolean keybindsChecked = false;

    private static Button clearCacheButton;
    private static String clearCacheLabel;

    private static boolean done = false;
    private static boolean remoteSyncStarted = false;
    private static boolean bannersEnabled;
    private static boolean boxesEnabled;
    private static ClientLevel lastSeenLevel;
    private static Object organizedFor;
    private static int stableTicks = 0;
    private static int organizeAttempts = 0;

    // Setup and event registration
    public ReTabbedClient(ModContainer container, IEventBus modEventBus) {
        LegacyRename.run();
        LegacyKeybinds.capture();
        RebuildLogFilter.install();
        DeclaredLooks.install(NativeRegistry::lookFor);
        NativeHostHooks.install(NativeRegistry::isConvertedHost, NativeRegistry::isBareForeignHost,
                NativeRegistry::searchOnly, ForeignSections::originalOf);

        container.registerExtensionPoint(IConfigScreenFactory.class,
                (modContainer, parent) -> {
                    ScreenSwoosh.reveal();
                    return new SectionColorsScreen(parent, modContainer);
                });

        modEventBus.addListener((RegisterKeyMappingsEvent event) -> {
            KEY_MAPPINGS.stream()
                    .filter(k -> DevMode.ENABLED || !DEV_KEY_MAPPINGS.contains(k))
                    .forEach(event::register);
        });
        modEventBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) manager -> {
                    ItemLibrary.invalidate();
                    ClientRegistries.resetPrime();
                    IconAtlas.invalidate();
                    GradientTextures.invalidate();
                    AddonGroups.invalidate();
                    FamilyProfiles.invalidate();
                    MenuPixels.invalidate();
                    ModBannerCatalog.invalidate();
                    ShippedBanners.invalidate();
                    NativeRegistry.invalidateLooks();
                    BannerTextures.reloadResources();
                    if (done) {
                        done = false;
                        stableTicks = 0;
                        organizeAttempts = 0;
                    }
                    CreativePageButton.invalidate();
                    CreativeTabTools.invalidate();
                    SectionIndexPanel.invalidate();
                }));

        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.TagsUpdatedEvent event) ->
                ItemLibrary.invalidate());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn event) -> {
            ItemLibrary.invalidate();
            ClientRegistries.resetPrime();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) -> {
            CollapseSync.disconnect();
            ReTabbed.resetSearch();
            ItemLibrary.invalidate();
            ClientRegistries.resetPrime();
            done = false;
            organizedFor = null;
            lastSeenLevel = null;
            organizeAttempts = 0;
        });
        NeoForge.EVENT_BUS.addListener(ReTabbedClient::onClientTick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) ->
                LoadingWork.runPending());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Pre event) -> {
            BannerTextures.beginFrame();
            IconAtlas.uploadPending(event.getGuiGraphics());
        });
        NeoForge.EVENT_BUS.addListener(ReTabbedClient::onScreenRender);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post event) ->
                ScreenSwoosh.crossfadeFrame(event.getGuiGraphics()));
        NeoForge.EVENT_BUS.addListener(ReTabbedClient::onHudRender);
        NeoForge.EVENT_BUS.addListener(ReTabbedClient::onScreenInit);
        NeoForge.EVENT_BUS.addListener((ScreenEvent.MouseScrolled.Pre event) ->
                MenuTour.scrolled(event.getScrollDeltaY()));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing event) -> {
            CreativePageButton.releaseCursor();
            if (event.getScreen() instanceof SectionColorsScreen
                    || event.getScreen() instanceof com.sockywocky.creativeretabbed.client.TabStudioScreen) {
                ClientRegistries.closePrimeScreen();
            }
            if (event.getScreen() instanceof CreativeModeInventoryScreen) {
                CreativeTabTools.onMenuClosed();
                FastSectionRows.invalidate();
                CollapseSync.tick();
            }
        });
        NeoForge.EVENT_BUS.addListener(ReTabbedClient::onScreenKeyPressed);
        WhiteTooltip.register();
    }

    // Screen setup
    private static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (TourMirror.active()) {
            return;
        }
        if (screen instanceof CreativeModeInventoryScreen creative) {
            CreativePageButton.install(event, creative);
            CreativeTabTools.install(event, creative);
        }
        clearCacheButton = null;
        clearCacheLabel = null;
        if (!MenuSkin.isModConfigScreen(screen)) {
            return;
        }
        boolean root = screen instanceof ConfigurationScreen || DevMode.isTopConfigSection(screen);
        if (root) {
            clearCacheButton = Button.builder(
                            Component.translatable("creativeretabbed.colors.credits.clearCache"),
                            b -> RemoteCache.clearAllReporting())
                    .bounds(CLEAR_CACHE_MARGIN, CLEAR_CACHE_MARGIN, CLEAR_CACHE_W, CLEAR_CACHE_H)
                    .build();
            refreshClearCacheButton();
            event.addListener(clearCacheButton);
        }
        event.addListener(edgeButton(screen, root
                ? Component.translatable("creativeretabbed.colors.title")
                : Component.translatable("gui.back")));
    }

    private static Button edgeButton(Screen screen, Component tooltip) {
        int hitW = ARROW_W + ARROW_MARGIN * 2;
        int hitH = Math.max(ARROW_H, Math.round(screen.height * 0.7f));
        Button button = new Button(screen.width - hitW, (screen.height - hitH) / 2, hitW, hitH,
                Component.literal(">"), b -> screen.onClose(), supplier -> supplier.get()) {
            @Override
            protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
                int x = getX();
                int y = getY();
                setPosition(x + ARROW_MARGIN, y + (hitH - ARROW_H) / 2);
                width = ARROW_W;
                height = ARROW_H;
                super.renderWidget(g, mouseX, mouseY, delta);
                setPosition(x, y);
                width = hitW;
                height = hitH;
            }
        };
        button.setTooltip(Tooltip.create(tooltip));
        return button;
    }

    // Key input
    private static void onScreenKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (handleTextEditorKey(event.getScreen(), event.getKeyCode(), event.getScanCode())) {
            event.setCanceled(true);
            return;
        }
        if (handleScreenshotKey(event.getScreen(), event.getKeyCode(), event.getScanCode())) {
            event.setCanceled(true);
            return;
        }
        if (DEV_PAGE_KEY.isActiveAndMatches(InputConstants.getKey(event.getKeyCode(), event.getScanCode()))
                && DevPage.open(event.getScreen())) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getScreen() instanceof CreativeModeInventoryScreen screen)) {
            return;
        }
        if (screen.getFocused() instanceof EditBox box && box.canConsumeInput()) {
            return;
        }
        if (!EDIT_TAB_KEY.isActiveAndMatches(InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) {
            return;
        }
        CreativeModeTab tab = CreativeModeInventoryScreenAccessor.getSelectedTab();
        ResourceLocation tabId = tab == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        if (tabId == null) {
            return;
        }
        ScreenNav.push(screen, () -> new TabEditorScreen(tabId));
        event.setCanceled(true);
    }

    private static boolean handleTextEditorKey(Screen screen, int keyCode, int scanCode) {
        if (screen instanceof TextEditScreen || !TextEditorOverlay.enabled()) {
            return false;
        }
        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        if (EDIT_TEXT_KEY.isActiveAndMatches(key)) {
            TextEditorOverlay.editHovered();
            return true;
        }
        if (TEXT_OVERLAY_KEY.isActiveAndMatches(key)) {
            TextEditorOverlay.toggleBoxes();
            return true;
        }
        return false;
    }

    private static boolean handleScreenshotKey(Screen screen, int keyCode, int scanCode) {
        if (!DevMode.isUnlocked()) {
            return false;
        }
        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        boolean full = SCREENSHOT_KEY.isActiveAndMatches(key);
        boolean text = !full && SCREENSHOT_TEXT_KEY.isActiveAndMatches(key);
        if (!full && !text) {
            return false;
        }
        if (screen instanceof SectionColorsScreen colors) {
            colors.quickScreenshot(text);
            return true;
        }
        if (screen instanceof ColorEditorScreen picker) {
            picker.quickScreenshot(text);
            return true;
        }
        return false;
    }

    // Clear cache button
    private static void refreshClearCacheButton() {
        if (clearCacheButton == null) {
            return;
        }
        boolean ready = ClearCacheCooldown.ready();
        String label = ready ? "" : ClearCacheCooldown.remainingLabel();
        if (label.equals(clearCacheLabel)) {
            return;
        }
        clearCacheLabel = label;
        clearCacheButton.active = ready;
        clearCacheButton.setTooltip(Tooltip.create(ready
                ? Component.translatable("creativeretabbed.colors.credits.clearCache.tooltip")
                : Component.translatable("creativeretabbed.colors.credits.clearCache.cooldown",
                        ClearCacheCooldown.remainingLabel())));
    }

    // Rendering
    private static void onScreenRender(ScreenEvent.Render.Post event) {
        Minecraft mc = Minecraft.getInstance();
        refreshClearCacheButton();
        LoadingSpinner.renderPreview(event.getGuiGraphics(), mc);
        Notice.render(event.getGuiGraphics(), mc);
        TextEditorOverlay.render(event.getGuiGraphics(), mc);
    }

    private static void onHudRender(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) {
            TextEditorOverlay.render(event.getGuiGraphics(), mc);
        }
    }

    // Client tick
    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();

        if (!keybindsChecked && mc.getOverlay() == null) {
            keybindsChecked = true;
            LegacyKeybinds.migrate(mc, KEY_MAPPINGS);
        }

        if (TabLayoutStore.consumeSaveFailure()) {
            com.sockywocky.creativeretabbed.client.Feedback.error(
                    Component.translatable("creativeretabbed.bannerStudio.saveFailed"));
        }

        // Open settings key
        while (OPEN_CONFIG_KEY.consumeClick()) {
            ModList.get().getModContainerById(ReTabbed.MODID)
                    .ifPresent(modContainer -> {
                        ScreenSwoosh.reveal();
                        mc.setScreen(new SectionColorsScreen(mc.screen, modContainer));
                    });
        }

        CollapseSync.tick();
        ReTabbed.flushSearch();
        RemoteCache.tick();

        // Per-tick updates
        ScreenSwoosh.update();
        DevMode.tick(mc);
        TextEditorOverlay.tick();
        while (EDIT_TEXT_KEY.consumeClick()) {
            TextEditorOverlay.editHovered();
        }
        while (TEXT_OVERLAY_KEY.consumeClick()) {
            TextEditorOverlay.toggleBoxes();
        }
        while (DEV_PAGE_KEY.consumeClick()) {
            DevPage.open(null);
        }

        // Start remote data sync
        if (!remoteSyncStarted) {
            remoteSyncStarted = true;
            RemoteBanners.loadCacheFromDisk();
            RemoteBannerPools.loadCacheFromDisk();
            RemoteBoxTextures.loadCacheFromDisk();
            TitleThemes.loadCacheFromDisk();
            UpdateCheck.syncAsync();
        }
        boolean banners = Config.fetchOnlineBanners();
        boolean boxes = Config.fetchOnlineBoxTextures();
        if (banners && !bannersEnabled) {
            RemoteBanners.syncAsync();
            RemoteBannerPools.syncAsync();
            TitleThemes.syncAsync();
        }
        if (boxes && !boxesEnabled) {
            RemoteBoxTextures.syncAsync();
        }
        bannersEnabled = banners;
        boxesEnabled = boxes;

        // Wait for the world to settle
        if (mc.level == null || mc.player == null) {
            lastSeenLevel = null;
            stableTicks = 0;
            return;
        }
        if (done) {
            if (mc.level.registryAccess() == organizedFor) {
                return;
            }
            done = false;
            organizeAttempts = 0;
            stableTicks = 0;
        }
        if (mc.level == lastSeenLevel) {
            stableTicks++;
        } else {
            lastSeenLevel = mc.level;
            stableTicks = 1;
        }
        if (stableTicks < REQUIRED_STABLE_TICKS) {
            return;
        }

        // Organize the creative tabs
        organizeAttempts++;
        boolean succeeded;
        try {
            succeeded = PerfLog.time("organize", PerfLog::registeredItems,
                    () -> ReTabbed.organize(ClientRegistries.displayParams()));
        } catch (RuntimeException | LinkageError e) {
            GuardLog.report("organizing the creative tabs failed; trying again shortly", e);
            succeeded = false;
        }
        if (succeeded) {
            EmiPlusPlusCompat.refreshTabs();
        }
        boolean reachedLimit = organizeAttempts >= MAX_ORGANIZE_ATTEMPTS;
        if (shouldWarnPlayer(succeeded, reachedLimit)) {
            mc.player.displayClientMessage(
                    Component.translatable("creativeretabbed.organize.failed")
                        .withStyle(ChatFormatting.RED),
                    false
            );
        }
        if (succeeded || reachedLimit) {
            done = true;
            organizedFor = mc.level.registryAccess();
        } else {
            stableTicks = 0;
        }
    }
    static boolean shouldWarnPlayer(boolean succeeded, boolean reachedLimit) {
        return !succeeded && reachedLimit;
    }
}
