package com.kuronami.revox.impl.texture;

import com.kuronami.revox.impl.ReVoxConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Loads and caches ARGB pixel buffers from resource packs and dynamic textures (MC 26.3).
 */
public final class TextureSamplerUtil {

    private static final int MAX_CACHE_ENTRIES = 256;

    private static final Map<Identifier, PixelBuffer> CACHE = Collections.synchronizedMap(
        new LinkedHashMap<Identifier, PixelBuffer>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Identifier, PixelBuffer> eldest) {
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
    public static PixelBuffer loadResourceArgb(Identifier loc) {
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
     * Samples ARGB pixels from cache, resource manager, or {@link DynamicTexture#getPixels()}.
     */
    public static PixelBuffer sampleDynamicTexture(Identifier loc) {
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

        try {
            AbstractTexture texture = tm.getTexture(loc);
            if (texture instanceof DynamicTexture dynamicTexture) {
                NativeImage pixels = dynamicTexture.getPixels();
                PixelBuffer buffer = extractArgb(pixels);
                if (buffer != null) {
                    CACHE.put(loc, buffer);
                }
                return buffer;
            }
        } catch (Throwable t) {
            ReVoxConstants.LOGGER.debug("Failed to sample dynamic texture {}: {}", loc, t.getMessage());
        }
        return null;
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
                argb[rowOffset + x] = image.getPixel(x, y);
            }
        }
        return new PixelBuffer(width, height, argb);
    }
}
