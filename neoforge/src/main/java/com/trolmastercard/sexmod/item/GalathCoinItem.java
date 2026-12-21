package com.trolmastercard.sexmod.item;

import com.geckolib.animatable.GeoItem;
import com.geckolib.animatable.client.GeoRenderProvider;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import com.trolmastercard.sexmod.entity.GalathEntity;
import com.trolmastercard.sexmod.registry.ModDataComponents;
import com.trolmastercard.sexmod.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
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

import java.util.UUID;
import java.util.function.Consumer;

/**
 * The coin Galath gives to a player she made peace with. Holding use for four seconds calls her; using
 * it on her sends her away. It works for one player only: an unbound coin (creative) binds to the first
 * one who uses it. 1.12.2 kept the timing in the player's NBT on both sides.
 */
public class GalathCoinItem extends Item implements GeoItem {
    public static final int SUMMON_TICKS = 80;
    private static final int STREAM_START = 20, STREAM_END = 60;
    private static final RawAnimation SPIN = RawAnimation.begin().thenPlayAndHold("animation.galath_coin.summon");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public GalathCoinItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static ItemStack boundTo(ItemStack coin, UUID owner) {
        coin.set(ModDataComponents.COIN_OWNER.get(), owner);
        return coin;
    }

    /** Why {@code player} cannot call her with this coin, or null. */
    private static @Nullable Component refusal(ItemStack coin, ServerPlayer player) {
        UUID owner = coin.get(ModDataComponents.COIN_OWNER.get());
        if (owner != null && !owner.equals(player.getUUID())) {
            return Component.translatable("item.sexmod.galath_coin.not_yours");
        }
        return GalathEntity.ownedBy(player) != null ? Component.translatable("item.sexmod.galath_coin.busy") : null;
    }

    private static Vec3 spot(LivingEntity user) {
        Vec3 look = user.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        return user.position().add((flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize()).scale(2.0));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            Component refusal = refusal(player.getItemInHand(hand), serverPlayer);
            if (refusal != null) {
                player.sendOverlayMessage(refusal);
                play(level, player, "misc.beew", 0);
                return InteractionResult.FAIL;
            }
            play(level, player, "misc.weoweo", 1);
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    private static void play(Level level, Player player, String group, int index) {
        SoundEvent sound = ModSounds.get(group, index);
        if (sound != null) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return SUMMON_TICKS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.NONE;
    }

    /** SERVER: a stream of breath from the coin to where she will stand. */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        int ticks = SUMMON_TICKS - remaining;
        if (level instanceof ServerLevel server && ticks >= STREAM_START && ticks <= STREAM_END) {
            Vec3 at = entity.getEyePosition().add(0.0, -0.3, 0.0)
                    .lerp(spot(entity).add(0.0, 1.0, 0.0), (ticks - STREAM_START) / (double) (STREAM_END - STREAM_START));
            server.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F), at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.0);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player && refusal(stack, player) == null) {
            boundTo(stack, player.getUUID());
            GalathEntity.summon(player, spot(player));
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.sexmod.galath_coin.use").withStyle(ChatFormatting.GRAY));
    }

    // ------------------------------------------------------------------ rendering (client)

    public static @Nullable GeoRenderProvider renderProvider;
    /** Set by the client: whether the local player is calling her right now. */
    public static java.util.function.@Nullable BooleanSupplier calling;

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        if (renderProvider != null) {
            consumer.accept(renderProvider);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<GalathCoinItem>("controller", 0, test -> {
            if (calling != null && calling.getAsBoolean()) {
                return test.setAndContinue(SPIN);
            }
            test.controller().reset();
            return PlayState.STOP;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
