package com.kuronami.revox.impl.texture;

import com.kuronami.revox.impl.ReVoxConstants;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;

/**
 * Loads and caches ARGB pixel buffers from resource packs and dynamic textures (MC 1.20.1).
 */
public final class TextureSamplerUtil {

    private static final int MAX_CACHE_ENTRIES = 256;
    private static final int MAX_GPU_TEXTURE_DIM = 4096;

    private static final Map<ResourceLocation, PixelBuffer> CACHE = Collections.synchronizedMap(
        new LinkedHashMap<ResourceLocation, PixelBuffer>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<ResourceLocation, PixelBuffer> eldest) {
                return size() > MAX_CACHE_ENTRIES;
            }
        }
    );

    /**
     * Immutable ARGB pixel buffer in row-major order ({@code y * width + x}).
     */
    public record PixelBuffer(int width, int height, int[] argb) {
    }

    private TextureSamplerUtil() {
    }

    /**
     * Loads ARGB pixels from {@link ResourceManager} with LRU caching.
     */
    public static PixelBuffer loadResourceArgb(ResourceLocation loc) {
        if (loc == null) {
            return null;
        }
        PixelBuffer cached = CACHE.get(loc);
        if (cached != null) {
            return cached;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return null;
        }
        ResourceManager rm = mc.getResourceManager();
        if (rm == null) {
            return null;
        }

        Optional<Resource> resource = rm.getResource(loc);
        if (resource.isEmpty()) {
            return null;
        }

        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
            PixelBuffer buffer = extractArgb(image);
            if (buffer != null) {
                CACHE.put(loc, buffer);
            }
            return buffer;
        } catch (Throwable t) {
            ReVoxConstants.LOGGER.debug("Failed to read resource texture {}: {}", loc, t.getMessage());
            return null;
        }
    }

    /**
     * Samples ARGB pixels from cache, resource manager, dynamic texture, or GPU download.
     */
    public static PixelBuffer sampleDynamicTexture(ResourceLocation loc) {
        if (loc == null) {
            return null;
        }
        PixelBuffer cached = CACHE.get(loc);
        if (cached != null) {
            return cached;
        }

        PixelBuffer fromResource = loadResourceArgb(loc);
        if (fromResource != null) {
            return fromResource;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return null;
        }
        TextureManager tm = mc.getTextureManager();
        if (tm == null) {
            return null;
        }

        AbstractTexture texture = tm.getTexture(loc, null);
        if (texture instanceof DynamicTexture dynamicTexture) {
            NativeImage pixels = dynamicTexture.getPixels();
            PixelBuffer buffer = extractArgb(pixels);
            if (buffer != null) {
                CACHE.put(loc, buffer);
            }
            return buffer;
        }

        if (texture == null || !RenderSystem.isOnRenderThread()) {
            return null;
        }

        int texId = texture.getId();
        if (texId <= 0) {
            return null;
        }

        int prevBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GlStateManager._bindTexture(texId);
            int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (width <= 0 || height <= 0 || width > MAX_GPU_TEXTURE_DIM || height > MAX_GPU_TEXTURE_DIM) {
                return null;
            }
            try (NativeImage downloaded = new NativeImage(width, height, false)) {
                downloaded.downloadTexture(0, false);
                PixelBuffer buffer = extractArgb(downloaded);
                if (buffer != null) {
                    CACHE.put(loc, buffer);
                }
                return buffer;
            }
        } catch (Throwable t) {
            ReVoxConstants.LOGGER.debug("Failed to download GPU texture {}: {}", loc, t.getMessage());
            return null;
        } finally {
            GlStateManager._bindTexture(prevBinding);
        }
    }

    /**
     * Clears all cached pixel buffers on resource reload.
     */
    public static void clearCache() {
        CACHE.clear();
    }

    private static PixelBuffer extractArgb(NativeImage image) {
        if (image == null || image.format() != NativeImage.Format.RGBA) {
            return null;
        }
        int width = image.getWidth();
        int height = image.getHeight();
        if (width <= 0 || height <= 0) {
            return null;
        }
        int[] argb = new int[width * height];
        for (int y = 0; y < height; y++) {
            int rowOffset = y * width;
            for (int x = 0; x < width; x++) {
                argb[rowOffset + x] = abgrToArgb(image.getPixelRGBA(x, y));
            }
        }
        return new PixelBuffer(width, height, argb);
    }

    private static int abgrToArgb(int abgr) {
        return (abgr & 0xFF00FF00) | ((abgr & 0xFF) << 16) | ((abgr >>> 16) & 0xFF);
    }
}
