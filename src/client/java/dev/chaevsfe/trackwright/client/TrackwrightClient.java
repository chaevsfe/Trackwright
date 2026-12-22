package dev.chaevsfe.trackwright.client;

import dev.chaevsfe.trackwright.Trackwright;
import com.zurrtum.create.AllBlockEntityTypes;
import com.zurrtum.create.client.AllBlockEntityBehaviours;
import dev.chaevsfe.trackwright.client.actors.RollerTerrainScroll;
import dev.chaevsfe.trackwright.client.config.ClientConfig;
import dev.chaevsfe.trackwright.client.controls.TrainControlKeys;
import dev.chaevsfe.trackwright.client.guide.ActionBarHold;
import dev.chaevsfe.trackwright.client.guide.BoreShaping;
import dev.chaevsfe.trackwright.client.guide.ClearBedPreview;
import dev.chaevsfe.trackwright.client.guide.PickupPreview;
import dev.chaevsfe.trackwright.client.guide.RadiusLock;
import dev.chaevsfe.trackwright.client.guide.RailSplitPreview;
import dev.chaevsfe.trackwright.client.guide.TrackGuide;
import dev.chaevsfe.trackwright.client.guide.TrackGuideHud;
import dev.chaevsfe.trackwright.client.guide.UndoKey;
import dev.chaevsfe.trackwright.client.guide.WidestTurnLock;
import dev.chaevsfe.trackwright.client.markers.ClientMarkers;
import dev.chaevsfe.trackwright.client.schedule.ActorStepsClient;
import dev.chaevsfe.trackwright.client.track.FarEnd;
import dev.chaevsfe.trackwright.config.RemoteSettings;
import dev.chaevsfe.trackwright.markers.Markers;
import dev.chaevsfe.trackwright.network.MarkersPayload;
import dev.chaevsfe.trackwright.network.SettingsPayload;
import dev.chaevsfe.trackwright.network.UndoStatePayload;
import dev.chaevsfe.trackwright.track.BoreProfiles;
import dev.chaevsfe.trackwright.track.Messages;
import dev.chaevsfe.trackwright.track.PickupMessages;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class TrackwrightClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Trackwright.loadHookedClasses(
            "com.zurrtum.create.client.content.trains.schedule.ScheduleScreen",
            "com.zurrtum.create.client.foundation.blockEntity.behaviour.ValueSettingsInputHandler",
            "com.zurrtum.create.client.foundation.blockEntity.behaviour.scrollValue.ScrollValueRenderer",
            "com.zurrtum.create.client.content.trains.track.TrackPlacementClient",
            "com.zurrtum.create.client.content.trains.track.TrackPlacementOverlay",
            "com.zurrtum.create.client.content.trains.track.TrackRenderer",
            "com.zurrtum.create.client.content.trains.track.TrackVisual",
            "com.zurrtum.create.client.flywheel.lib.visual.AbstractVisual",
            "com.zurrtum.create.client.foundation.gui.widget.ScrollInput",
            "com.zurrtum.create.content.trains.graph.TrackGraph",
            "net.minecraft.client.renderer.extract.LevelExtractor",
            "net.minecraft.client.MouseHandler",
            "net.minecraft.client.renderer.ScreenEffectRenderer",
            "net.minecraft.client.Minecraft",
            "com.zurrtum.create.client.content.contraptions.ContraptionHandlerClient"
        );
        ClientConfig.load();
        AllBlockEntityBehaviours.add(AllBlockEntityTypes.MECHANICAL_ROLLER, RollerTerrainScroll::new);
        ActorStepsClient.register();
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(Trackwright.MOD_ID, "trackwright"));
        WidestTurnLock.register(category);
        RadiusLock.register(category);
        UndoKey.register(category);
        BoreShaping.register(category);
        TrainControlKeys.register(category);
        BoreProfiles.setClientSource(BoreShaping::request);
        Markers.setClientSource(ClientMarkers::contains);
        Markers.setClientCoverage(ClientMarkers::covers);
        ClientPlayNetworking.registerGlobalReceiver(SettingsPayload.TYPE, (payload, context) -> receiveSettings(payload));
        ClientPlayNetworking.registerGlobalReceiver(UndoStatePayload.TYPE, (payload, context) -> UndoKey.receive(payload));
        ClientPlayNetworking.registerGlobalReceiver(MarkersPayload.TYPE, (payload, context) -> ClientMarkers.receive(payload));
        ClientPlayConnectionEvents.INIT.register((handler, client) -> {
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
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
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
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay && (Messages.isOwnOverlay(message) || PickupMessages.isOwn(message))) {
                ActionBarHold.start();
            }
        });
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> FarEnd.endLoaded(blockEntity));
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> FarEnd.endUnloaded(blockEntity));
        ClientTickEvents.END_CLIENT_TICK.register(FarEnd::refresh);
        UseBlockCallback.EVENT.register(WidestTurnLock::beforeBlockUse);
        UseBlockCallback.EVENT.register(BoreShaping::beforeBlockUse);
        ClientTickEvents.END_CLIENT_TICK.register(WidestTurnLock::tick);
        ClientTickEvents.END_CLIENT_TICK.register(RadiusLock::tick);
        ClientTickEvents.END_CLIENT_TICK.register(UndoKey::tick);
        ClientTickEvents.END_CLIENT_TICK.register(BoreShaping::tick);
        ClientTickEvents.END_CLIENT_TICK.register(ClearBedPreview::tick);
        ClientTickEvents.END_CLIENT_TICK.register(PickupPreview::tick);
        ClientTickEvents.END_CLIENT_TICK.register(RailSplitPreview::tick);
        ClientTickEvents.END_CLIENT_TICK.register(TrainControlKeys::tick);
        ClientTickEvents.END_CLIENT_TICK.register(ClientMarkers::tick);
        ItemTooltipCallback.EVENT.register(ClientMarkers::tooltip);
        HudElementRegistry.attachElementBefore(
            VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath(Trackwright.MOD_ID, "track_guide"),
            TrackGuideHud::extract
        );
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
