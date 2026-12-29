package com.kuronami.revox.impl.fabric;

import com.kuronami.revox.impl.ReVoxConstants;
import com.kuronami.revox.impl.client.CompatModDetector;
import com.kuronami.revox.impl.texture.TextureSamplerUtil;
import fuzs.forgeconfigapiport.fabric.api.v5.ConfigRegistry;
import fuzs.forgeconfigapiport.fabric.api.v5.ModConfigEvents;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.fml.config.ModConfig;

/**
 * Client-only Fabric entrypoint for ReVox (MC 26.3).
 */
public final class ReVoxFabricClient implements ClientModInitializer {

    private static final Identifier TEXTURE_RELOAD_ID =
        Identifier.fromNamespaceAndPath(ReVoxConstants.MOD_ID, "texture_cache");

    @Override
    public void onInitializeClient() {
        ModConfigEvents.loading(ReVoxConstants.MOD_ID).register(config -> {
            if (config.getSpec() == ReVoxFabricConfig.SPEC) {
                ReVoxFabricConfig.syncToState();
            }
        });
        ModConfigEvents.reloading(ReVoxConstants.MOD_ID).register(config -> {
            if (config.getSpec() == ReVoxFabricConfig.SPEC) {
                ReVoxFabricConfig.syncToState();
            }
        });
        ConfigRegistry.INSTANCE.register(ReVoxConstants.MOD_ID, ModConfig.Type.CLIENT, ReVoxFabricConfig.SPEC);
        if (ReVoxFabricConfig.SPEC.isLoaded()) {
            ReVoxFabricConfig.syncToState();
        }

        CompatModDetector.resolve(id -> FabricLoader.getInstance().isModLoaded(id));

        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
            TEXTURE_RELOAD_ID,
            (ResourceManagerReloadListener) resourceManager -> TextureSamplerUtil.clearCache()
        );
    }
}
