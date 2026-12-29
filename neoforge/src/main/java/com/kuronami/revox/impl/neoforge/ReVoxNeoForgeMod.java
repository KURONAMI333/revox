package com.kuronami.revox.impl.neoforge;

import com.kuronami.revox.impl.ReVoxConstants;
import com.kuronami.revox.impl.client.CompatModDetector;
import com.kuronami.revox.impl.texture.TextureSamplerUtil;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client-only NeoForge entrypoint for ReVox (MC 1.21.1).
 */
@Mod(value = ReVoxConstants.MOD_ID, dist = Dist.CLIENT)
public final class ReVoxNeoForgeMod {

    public ReVoxNeoForgeMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, ReVoxNeoForgeConfig.SPEC);
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        modEventBus.addListener(ReVoxNeoForgeMod::onClientSetup);
        modEventBus.addListener(ReVoxNeoForgeMod::onRegisterReloadListeners);
        modEventBus.addListener(ReVoxNeoForgeMod::onConfigLoading);
        modEventBus.addListener(ReVoxNeoForgeMod::onConfigReloading);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        CompatModDetector.resolve(id -> ModList.get().isLoaded(id));
    }

    private static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resourceManager -> TextureSamplerUtil.clearCache());
    }

    private static void onConfigLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == ReVoxNeoForgeConfig.SPEC) {
            ReVoxNeoForgeConfig.syncToState();
        }
    }

    private static void onConfigReloading(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == ReVoxNeoForgeConfig.SPEC) {
            ReVoxNeoForgeConfig.syncToState();
        }
    }
}
