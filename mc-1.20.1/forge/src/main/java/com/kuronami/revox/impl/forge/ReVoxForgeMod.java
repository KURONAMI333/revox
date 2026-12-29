package com.kuronami.revox.impl.forge;

import com.kuronami.revox.impl.ReVoxConstants;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;

/**
 * Forge mod entrypoint for ReVox (MC 1.20.1). Delegates client setup exclusively on {@link Dist#CLIENT}.
 */
@Mod(ReVoxConstants.MOD_ID)
public final class ReVoxForgeMod {

    public ReVoxForgeMod() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ReVoxForgeClient.init());
    }
}
