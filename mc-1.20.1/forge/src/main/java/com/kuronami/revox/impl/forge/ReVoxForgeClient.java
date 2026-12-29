package com.kuronami.revox.impl.forge;

import com.kuronami.revox.impl.client.CompatModDetector;
import com.kuronami.revox.impl.texture.TextureSamplerUtil;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Client-only initialization isolated from {@link ReVoxForgeMod} for dedicated server safety.
 */
public final class ReVoxForgeClient {

    private ReVoxForgeClient() {
    }

    static void init() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ReVoxForgeConfig.SPEC);

        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        modEventBus.addListener(ReVoxForgeClient::onClientSetup);
        modEventBus.addListener(ReVoxForgeClient::onRegisterReloadListeners);
        modEventBus.addListener(ReVoxForgeClient::onConfigLoading);
        modEventBus.addListener(ReVoxForgeClient::onConfigReloading);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        CompatModDetector.resolve(id -> ModList.get().isLoaded(id));
    }

    private static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resourceManager -> TextureSamplerUtil.clearCache());
    }

    private static void onConfigLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == ReVoxForgeConfig.SPEC) {
            ReVoxForgeConfig.syncToState();
        }
    }

    private static void onConfigReloading(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == ReVoxForgeConfig.SPEC) {
            ReVoxForgeConfig.syncToState();
        }
    }
}
