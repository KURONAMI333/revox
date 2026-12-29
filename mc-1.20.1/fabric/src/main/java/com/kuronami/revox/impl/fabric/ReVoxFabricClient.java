package com.kuronami.revox.impl.fabric;

import com.kuronami.revox.impl.ReVoxConstants;
import com.kuronami.revox.impl.client.CompatModDetector;
import com.kuronami.revox.impl.texture.TextureSamplerUtil;
import fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry;
import fuzs.forgeconfigapiport.api.config.v2.ModConfigEvents;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.fml.config.ModConfig;

/**
 * Client-only Fabric entrypoint for ReVox (MC 1.20.1).
 */
public final class ReVoxFabricClient implements ClientModInitializer {

    private static final ResourceLocation TEXTURE_RELOAD_ID =
        new ResourceLocation(ReVoxConstants.MOD_ID, "texture_cache");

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
        ForgeConfigRegistry.INSTANCE.register(ReVoxConstants.MOD_ID, ModConfig.Type.CLIENT, ReVoxFabricConfig.SPEC);
        if (ReVoxFabricConfig.SPEC.isLoaded()) {
            ReVoxFabricConfig.syncToState();
        }

        CompatModDetector.resolve(id -> FabricLoader.getInstance().isModLoaded(id));

        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
            new SimpleSynchronousResourceReloadListener() {
                @Override
                public ResourceLocation getFabricId() {
                    return TEXTURE_RELOAD_ID;
                }

                @Override
                public void onResourceManagerReload(ResourceManager resourceManager) {
                    TextureSamplerUtil.clearCache();
                }
            }
        );
    }
}
