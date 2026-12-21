package com.trolmastercard.sexmod.world;

import com.trolmastercard.sexmod.ModConfig;
import com.trolmastercard.sexmod.tribe.Tribes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.phys.Vec3;

/** A wild kobold tribe on dry land, in 0.4 % of the chunks as in 1.12.2. */
public class KoboldTribeFeature extends Feature<NoneFeatureConfiguration> {
    public KoboldTribeFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        BlockPos pos = context.origin();
        if (!ModConfig.WORLD_GENERATION.get()) {
            return false;
        }
        if (!context.level().getFluidState(pos.below()).isEmpty() || !context.level().getBlockState(pos).getCollisionShape(context.level(), pos).isEmpty()) {
            return false;
        }
        return !Tribes.spawn(context.level(), Vec3.atBottomCenterOf(pos), EntitySpawnReason.CHUNK_GENERATION).isEmpty();
    }
}
