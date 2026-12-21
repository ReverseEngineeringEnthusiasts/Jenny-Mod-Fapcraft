package com.trolmastercard.sexmod.item;

import com.geckolib.animatable.GeoItem;
import com.geckolib.animatable.client.GeoRenderProvider;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.util.GeckoLibUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The Dragon Staff: claims a wild kobold tribe and commands it. Using it opens the command wheel on
 * the client; the picked command goes to the server
 * ({@link com.trolmastercard.sexmod.network.StaffCommandPayload}).
 */
public class DragonStaffItem extends Item implements GeoItem {
    /** Set by the client entry point; opens the command wheel. */
    public static Runnable openWheel = () -> {};
    /** Set by the client to draw the staff with its GeckoLib model. */
    public static @Nullable GeoRenderProvider renderProvider;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public DragonStaffItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static boolean isHeldBy(Player player) {
        return player.getMainHandItem().getItem() instanceof DragonStaffItem || player.getOffhandItem().getItem() instanceof DragonStaffItem;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            openWheel.run();
        }
        return InteractionResult.CONSUME;
    }

    /** Before the block is used, so that marking a chest or a bed does not open it or lie down in it. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getLevel().isClientSide()) {
            openWheel.run();
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.sexmod.dragon_staff.use").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        if (renderProvider != null) {
            consumer.accept(renderProvider);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
