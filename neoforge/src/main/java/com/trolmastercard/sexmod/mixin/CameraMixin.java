package com.trolmastercard.sexmod.mixin;

import com.trolmastercard.sexmod.client.scene.ScenePov;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts the first-person camera of a scene partner at the girl rig's viewpoint bone. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void sexmod$scenePov(float partialTicks, CallbackInfo ci) {
        if (!this.detached) {
            Vec3 pov = ScenePov.current();
            if (pov != null) {
                this.setPosition(pov);
            }
        }
    }
}
