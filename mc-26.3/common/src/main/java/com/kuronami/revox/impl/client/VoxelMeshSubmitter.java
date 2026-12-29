package com.kuronami.revox.impl.client;

import com.kuronami.revox.api.VoxelMeshView;
import com.kuronami.revox.core.grid.VoxelColor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;

/**
 * Submits {@link VoxelMeshView} geometry via {@link SubmitNodeCollector} and {@link VertexConsumer} (MC 26.3).
 */
public final class VoxelMeshSubmitter {

    public static final Identifier WHITE_16X16 =
        Identifier.fromNamespaceAndPath("revox", "textures/misc/white_16x16.png");

    private static final float[] FACE_SHADE = { 0.6f, 0.6f, 1.0f, 0.5f, 0.8f, 0.8f };
    private static final float NETHER_SHADE_SCALE = 0.885f;
    private static final float[] NORMAL_X = { 1.0f, -1.0f, 0.0f, 0.0f, 0.0f, 0.0f };
    private static final float[] NORMAL_Y = { 0.0f, 0.0f, 1.0f, -1.0f, 0.0f, 0.0f };
    private static final float[] NORMAL_Z = { 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, -1.0f };

    private VoxelMeshSubmitter() {
    }

    /**
     * Submits a voxel mesh to {@link SubmitNodeCollector} with {@code isNether = false}.
     */
    public static void submit(
        VoxelMeshView mesh,
        PoseStack poseStack,
        SubmitNodeCollector collector,
        int packedLight,
        boolean forceEmissive,
        float offsetX,
        float offsetY,
        float offsetZ
    ) {
        submit(mesh, poseStack, collector, packedLight, forceEmissive, false, offsetX, offsetY, offsetZ);
    }

    /**
     * Submits a voxel mesh to {@link SubmitNodeCollector} using {@link RenderTypes#entitySolid(Identifier)}.
     */
    public static void submit(
        VoxelMeshView mesh,
        PoseStack poseStack,
        SubmitNodeCollector collector,
        int packedLight,
        boolean forceEmissive,
        boolean isNether,
        float offsetX,
        float offsetY,
        float offsetZ
    ) {
        if (mesh == null || poseStack == null || collector == null || mesh.quadCount() <= 0) {
            return;
        }
        collector.submitCustomGeometry(
            poseStack,
            RenderTypes.entitySolid(WHITE_16X16),
            (pose, vc) -> emitToConsumer(mesh, pose, vc, packedLight, forceEmissive, isNether, offsetX, offsetY, offsetZ)
        );
    }

    /**
     * Submits a monochrome shadow silhouette mesh to {@link SubmitNodeCollector}.
     */
    public static void submitShadow(
        VoxelMeshView shadowMesh,
        PoseStack poseStack,
        SubmitNodeCollector collector,
        int packedLight,
        float offsetX,
        float offsetY,
        float offsetZ
    ) {
        if (shadowMesh == null || poseStack == null || collector == null || shadowMesh.quadCount() <= 0) {
            return;
        }
        collector.submitCustomGeometry(
            poseStack,
            RenderTypes.entitySolid(WHITE_16X16),
            (pose, vc) -> emitShadowToConsumer(shadowMesh, pose, vc, packedLight, offsetX, offsetY, offsetZ)
        );
    }

    /**
     * Emits voxel mesh quads directly to a {@link VertexConsumer} with {@code isNether = false}.
     */
    public static void emitToConsumer(
        VoxelMeshView mesh,
        PoseStack.Pose pose,
        VertexConsumer vc,
        int packedLight,
        boolean forceEmissive,
        float offsetX,
        float offsetY,
        float offsetZ
    ) {
        emitToConsumer(mesh, pose, vc, packedLight, forceEmissive, false, offsetX, offsetY, offsetZ);
    }

    /**
     * Emits voxel mesh quads directly to a {@link VertexConsumer}.
     */
    public static void emitToConsumer(
        VoxelMeshView mesh,
        PoseStack.Pose pose,
        VertexConsumer vc,
        int packedLight,
        boolean forceEmissive,
        boolean isNether,
        float offsetX,
        float offsetY,
        float offsetZ
    ) {
        if (mesh == null || vc == null || pose == null) {
            return;
        }
        int quadCount = mesh.quadCount();
        if (quadCount <= 0) {
            return;
        }
        float[] positions = mesh.positions();
        int[] colors = mesh.colors();
        byte[] faceDirs = mesh.faceDirs();
        if (positions == null || colors == null || faceDirs == null) {
            return;
        }

        boolean useVanillaShade = !IrisCompat.isShaderPackInUse() && ReVoxEngine.vanillaShadeMode() == 1;

        for (int q = 0; q < quadCount; q++) {
            int pBase = q * 12;
            int color = colors[q];
            int dir = faceDirs[q] & 0xFF;
            if (dir > 5) {
                dir = 2;
            }

            int r = VoxelColor.r(color);
            int g = VoxelColor.g(color);
            int b = VoxelColor.b(color);

            float nx;
            float ny;
            float nz;
            if (useVanillaShade) {
                float shade = FACE_SHADE[dir];
                if (isNether) {
                    shade *= NETHER_SHADE_SCALE;
                }
                r = clampColor(Math.round(r * shade));
                g = clampColor(Math.round(g * shade));
                b = clampColor(Math.round(b * shade));
                nx = 0.0f;
                ny = 1.0f;
                nz = 0.0f;
            } else {
                nx = NORMAL_X[dir];
                ny = NORMAL_Y[dir];
                nz = NORMAL_Z[dir];
            }

            boolean emissive = forceEmissive || VoxelColor.isEmissive(color);
            int light = emissive ? LightCoordsUtil.FULL_BRIGHT : packedLight;

            emitVertex(vc, pose, positions[pBase] + offsetX, positions[pBase + 1] + offsetY, positions[pBase + 2] + offsetZ, r, g, b, 0.0f, 0.0f, light, nx, ny, nz);
            emitVertex(vc, pose, positions[pBase + 3] + offsetX, positions[pBase + 4] + offsetY, positions[pBase + 5] + offsetZ, r, g, b, 0.0f, 1.0f, light, nx, ny, nz);
            emitVertex(vc, pose, positions[pBase + 6] + offsetX, positions[pBase + 7] + offsetY, positions[pBase + 8] + offsetZ, r, g, b, 1.0f, 1.0f, light, nx, ny, nz);
            emitVertex(vc, pose, positions[pBase + 9] + offsetX, positions[pBase + 10] + offsetY, positions[pBase + 11] + offsetZ, r, g, b, 1.0f, 0.0f, light, nx, ny, nz);
        }
    }

    /**
     * Emits a monochrome silhouette mesh directly to a {@link VertexConsumer}.
     */
    public static void emitShadowToConsumer(
        VoxelMeshView shadowMesh,
        PoseStack.Pose pose,
        VertexConsumer vc,
        int packedLight,
        float offsetX,
        float offsetY,
        float offsetZ
    ) {
        if (shadowMesh == null || vc == null || pose == null) {
            return;
        }
        int quadCount = shadowMesh.quadCount();
        if (quadCount <= 0) {
            return;
        }
        float[] positions = shadowMesh.positions();
        byte[] faceDirs = shadowMesh.faceDirs();
        if (positions == null || faceDirs == null) {
            return;
        }

        for (int q = 0; q < quadCount; q++) {
            int pBase = q * 12;
            int dir = faceDirs[q] & 0xFF;
            if (dir > 5) {
                dir = 2;
            }
            float nx = NORMAL_X[dir];
            float ny = NORMAL_Y[dir];
            float nz = NORMAL_Z[dir];

            emitVertex(vc, pose, positions[pBase] + offsetX, positions[pBase + 1] + offsetY, positions[pBase + 2] + offsetZ, 255, 255, 255, 0.0f, 0.0f, packedLight, nx, ny, nz);
            emitVertex(vc, pose, positions[pBase + 3] + offsetX, positions[pBase + 4] + offsetY, positions[pBase + 5] + offsetZ, 255, 255, 255, 0.0f, 1.0f, packedLight, nx, ny, nz);
            emitVertex(vc, pose, positions[pBase + 6] + offsetX, positions[pBase + 7] + offsetY, positions[pBase + 8] + offsetZ, 255, 255, 255, 1.0f, 1.0f, packedLight, nx, ny, nz);
            emitVertex(vc, pose, positions[pBase + 9] + offsetX, positions[pBase + 10] + offsetY, positions[pBase + 11] + offsetZ, 255, 255, 255, 1.0f, 0.0f, packedLight, nx, ny, nz);
        }
    }

    private static void emitVertex(
        VertexConsumer vc,
        PoseStack.Pose pose,
        float x,
        float y,
        float z,
        int r,
        int g,
        int b,
        float u,
        float v,
        int light,
        float nx,
        float ny,
        float nz
    ) {
        vc.addVertex(pose, x, y, z)
            .setColor(r, g, b, 255)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light)
            .setNormal(pose, nx, ny, nz);
    }

    private static int clampColor(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
