package com.trolmastercard.sexmod.item;

import com.geckolib.animatable.GeoItem;
import com.geckolib.animatable.client.GeoRenderProvider;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import com.trolmastercard.sexmod.entity.AllieEntity;
import com.trolmastercard.sexmod.registry.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Allie's lamp (1.12.2 {@code AlliesLampItem}). Rubbing it (holding use for {@link #RUB_TICKS})
 * summons Allie for the player, three times per lamp. The rub is vanilla item use, so the server
 * times it and the player can stop by letting go; 1.12.2 counted it in the player's NBT and locked
 * their movement.
 */
public class AlliesLampItem extends Item implements GeoItem {
    public static final int WISHES = 3;
    /** 1.12.2 {@code SUMMON_TICK}. */
    public static final int RUB_TICKS = 95;
    /** 1.12.2 {@code PARTICLE_START_TICK}: sparkles rise from here on. */
    public static final int SPARKLE_TICK = 50;

    private static final RawAnimation RUB = RawAnimation.begin().thenPlayAndHold("animation.lamp.rub");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public AlliesLampItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static int wishesLeft(ItemStack stack) {
        return Math.max(0, WISHES - stack.getOrDefault(ModDataComponents.LAMP_USES.get(), 0));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (wishesLeft(stack) <= 0) {
            player.sendOverlayMessage(Component.translatable("item.sexmod.allies_lamp.empty"));
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer serverPlayer && AllieEntity.summonedFor(serverPlayer) != null) {
            player.sendOverlayMessage(Component.translatable("item.sexmod.allies_lamp.busy"));
            return InteractionResult.FAIL;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return RUB_TICKS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.NONE;
    }

    /** SERVER: the sparkles rise from the player's eyes to the lamp, as in 1.12.2. */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        int ticks = RUB_TICKS - remaining;
        if (!(level instanceof ServerLevel server) || ticks <= SPARKLE_TICK) {
            return;
        }
        double progress = easeInOutQuad((ticks - SPARKLE_TICK) / (double) (RUB_TICKS - SPARKLE_TICK));
        Vec3 at = AllieEntity.summonSpot(entity).add(0.0, entity.getEyeHeight() * (1.0 - progress), 0.0);
        double spread = progress * 0.75;
        server.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, (int) (progress * 150.0) / 10 + 1,
                spread, spread, spread, progress);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player && wishesLeft(stack) > 0 && AllieEntity.summonedFor(player) == null) {
            int uses = stack.getOrDefault(ModDataComponents.LAMP_USES.get(), 0) + 1;
            stack.set(ModDataComponents.LAMP_USES.get(), uses);
            Vec3 at = AllieEntity.summonSpot(player);
            ((ServerLevel) level).sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 150, 0.75, 0.75, 0.75, 2.0);
            AllieEntity.summon(player, uses);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        int left = wishesLeft(stack);
        tooltip.accept(Component.translatable(left == 1 ? "item.sexmod.allies_lamp.wish" : "item.sexmod.allies_lamp.wishes", left)
                .withStyle(ChatFormatting.GRAY));
    }

    private static double easeInOutQuad(double t) {
        return t < 0.5 ? 2.0 * t * t : 1.0 - Math.pow(-2.0 * t + 2.0, 2.0) / 2.0;
    }

    // ------------------------------------------------------------------ rendering (client)

    /** Set by the client to draw the lamp with its GeckoLib model. */
    public static @Nullable GeoRenderProvider renderProvider;

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        if (renderProvider != null) {
            consumer.accept(renderProvider);
        }
    }

    /** 1.12.2: the rub animation plays while the local player rubs the lamp. */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<AlliesLampItem>("controller", 2, test -> {
            if (rubbing != null && rubbing.getAsBoolean()) {
                return test.setAndContinue(RUB);
            }
            test.controller().reset();
            return PlayState.STOP;
        }));
    }

    /** Set by the client: whether the local player is rubbing a lamp right now. */
    public static java.util.function.@Nullable BooleanSupplier rubbing;

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
