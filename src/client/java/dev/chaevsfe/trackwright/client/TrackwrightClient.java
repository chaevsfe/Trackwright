package dev.chaevsfe.trackwright.client;

import dev.chaevsfe.trackwright.Trackwright;
import dev.chaevsfe.trackwright.actors.RollerTerrainBehaviour;
import dev.chaevsfe.trackwright.client.actors.RollerTerrainSlot;
import dev.chaevsfe.trackwright.client.config.ClientConfig;
import dev.chaevsfe.trackwright.client.controls.TrainControlKeys;
import dev.chaevsfe.trackwright.client.guide.ActionBarHold;
import dev.chaevsfe.trackwright.client.guide.BoreShaping;
import dev.chaevsfe.trackwright.client.guide.ClearBedPreview;
import dev.chaevsfe.trackwright.client.guide.PickupPreview;
import dev.chaevsfe.trackwright.client.guide.PickupPreview;
import dev.chaevsfe.trackwright.client.guide.RadiusLock;
import dev.chaevsfe.trackwright.client.guide.RailSplitPreview;
import dev.chaevsfe.trackwright.client.guide.TrackGuide;
import dev.chaevsfe.trackwright.client.guide.TrackGuideHud;
import dev.chaevsfe.trackwright.client.guide.UndoKey;
import dev.chaevsfe.trackwright.client.guide.WidestTurnLock;
import dev.chaevsfe.trackwright.client.markers.ClientMarkers;
import dev.chaevsfe.trackwright.client.input.RailClick;
import dev.chaevsfe.trackwright.client.input.UseItemHooks;
import dev.chaevsfe.trackwright.client.track.FarEnd;
import dev.chaevsfe.trackwright.config.RemoteSettings;
import dev.chaevsfe.trackwright.markers.Markers;
import dev.chaevsfe.trackwright.network.SettingsPayload;
import dev.chaevsfe.trackwright.network.TrackwrightNetwork;
import dev.chaevsfe.trackwright.track.BoreProfiles;
import dev.chaevsfe.trackwright.track.Messages;
import dev.chaevsfe.trackwright.track.PassengerProtection;
import dev.chaevsfe.trackwright.track.PickupMessages;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@Mod(value = Trackwright.MOD_ID, dist = Dist.CLIENT)
public final class TrackwrightClient {
    public static final String KEY_CATEGORY = "key.category.trackwright.trackwright";
    public static final ResourceLocation GUIDE_LAYER = ResourceLocation.fromNamespaceAndPath(Trackwright.MOD_ID, "track_guide");

    public TrackwrightClient(IEventBus modBus) {
        ClientConfig.load();
        RollerTerrainBehaviour.slots(RollerTerrainSlot::new);
        BoreProfiles.setClientSource(BoreShaping::request);
        TrackwrightNetwork.receiveOnClient(TrackwrightClient::receiveSettings, UndoKey::receive);
        Markers.setClientSource(ClientMarkers::contains);
        Markers.setClientCoverage(ClientMarkers::covers);
        TrackwrightNetwork.receiveMarkersOnClient(ClientMarkers::receive);
        modBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(TrackwrightClient::loadHookedClasses));
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            event.register(WidestTurnLock.create());
            event.register(RadiusLock.create());
            event.register(UndoKey.create());
            event.register(BoreShaping.create());
            TrainControlKeys.create().forEach(event::register);
        });
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerBelow(VanillaGuiLayers.CHAT, GUIDE_LAYER, TrackGuideHud::render));
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener(ClientPlayerNetworkEvent.LoggingIn.class, event -> reset());
        game.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> reset());
        game.addListener(EventPriority.LOWEST, false, ClientChatReceivedEvent.System.class, event -> {
            if (event.isOverlay() && (Messages.isOwnOverlay(event.getMessage()) || PickupMessages.isOwn(event.getMessage()))) {
                ActionBarHold.start();
            }
        });
        game.addListener(ClientTickEvent.Post.class, event -> {
            Minecraft mc = Minecraft.getInstance();
            FarEnd.refresh(mc);
            WidestTurnLock.tick(mc);
            RadiusLock.tick(mc);
            UndoKey.tick(mc);
            BoreShaping.tick(mc);
            ClearBedPreview.tick(mc);
            PickupPreview.tick(mc);
            RailSplitPreview.tick(mc);
            TrainControlKeys.tick(mc);
            ClientMarkers.tick(mc);
        });
        game.addListener(ItemTooltipEvent.class, event -> ClientMarkers.tooltip(event.getItemStack(), event.getToolTip()));
        game.addListener(EventPriority.LOWEST, false, PlayerInteractEvent.RightClickBlock.class, WidestTurnLock::beforeBlockUse);
        game.addListener(EventPriority.LOWEST, false, PlayerInteractEvent.RightClickBlock.class, BoreShaping::beforeBlockUse);
        game.addListener(EventPriority.HIGH, false, InputEvent.InteractionKeyMappingTriggered.class, PickupPreview::onUseKey);
        game.addListener(EventPriority.HIGH, true, InputEvent.InteractionKeyMappingTriggered.class, RailClick::onUseKey);
        game.addListener(EventPriority.LOWEST, false, InputEvent.InteractionKeyMappingTriggered.class, UseItemHooks::onUseKey);
        game.addListener(InputEvent.MouseScrollingEvent.class, event -> {
            double wheel = event.getScrollDeltaY() != 0 ? event.getScrollDeltaY() : -event.getScrollDeltaX();
            int step = (int) Math.signum(wheel);
            if (RadiusLock.onScroll(step) || BoreShaping.onScroll(step)) {
                event.setCanceled(true);
            }
        });
        game.addListener(RenderBlockScreenEffectEvent.class, event -> {
            if (event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.BLOCK && PassengerProtection.isProtectedOnClient(event.getPlayer())) {
                event.setCanceled(true);
            }
        });
    }

    private static void loadHookedClasses() {
        Trackwright.loadHookedClasses(
            "com.simibubi.create.content.trains.schedule.ScheduleScreen",
            "com.simibubi.create.content.trains.track.TrackPlacement",
            "com.simibubi.create.content.trains.track.TrackPlacementOverlay",
            "com.simibubi.create.content.trains.track.TrackRenderer",
            "com.simibubi.create.content.trains.track.TrackVisual",
            "dev.engine_room.flywheel.lib.visual.AbstractVisual",
            "com.simibubi.create.foundation.gui.widget.ScrollInput",
            "com.simibubi.create.content.trains.graph.TrackGraph",
            "net.minecraft.client.renderer.LevelRenderer",
            "net.minecraft.client.multiplayer.ClientChunkCache",
            "net.minecraft.world.level.chunk.LevelChunk",
            "com.simibubi.create.content.contraptions.ContraptionHandlerClient"
        );
    }

    private static void reset() {
        RemoteSettings.clear();
        UndoKey.reset();
        ActionBarHold.reset();
        TrackGuide.reset();
        FarEnd.reset();
        BoreShaping.reset();
        RadiusLock.reset();
        ClearBedPreview.reset();
        PickupPreview.reset();
        RailSplitPreview.reset();
        TrainControlKeys.reset();
        ClientMarkers.reset();
    }

    private static void receiveSettings(SettingsPayload payload) {
        if (!payload.sameVersion()) {
            Trackwright.LOGGER.info("This server's Trackwright sends settings format {} and this client reads format {}; only the settings both know are used",
                payload.version(), SettingsPayload.VERSION);
        }
        RemoteSettings.set(payload.settings(), payload.version());
        TrackGuide.forgetPlan();
    }
}
