package com.trolmastercard.sexmod.tribe;

import com.mojang.serialization.Codec;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.item.DragonStaffItem;
import com.trolmastercard.sexmod.network.TribeInfoPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The kobold tribes of one dimension, saved with it (1.12.2's {@code KoboldManager}, which was one
 * static map for every world). Kobolds find their tribe by its id when they first tick, so world
 * generation only has to spawn them.
 */
public final class Tribes extends SavedData {
    private static final Codec<Tribes> CODEC = Tribe.CODEC.listOf().xmap(Tribes::new, tribes -> List.copyOf(tribes.tribes.values()));
    private static final SavedDataType<Tribes> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "tribes"), () -> new Tribes(List.of()), CODEC);
    static final int INTERVAL = 10;

    private final Map<UUID, Tribe> tribes = new LinkedHashMap<>();

    private Tribes(List<Tribe> tribes) {
        tribes.forEach(tribe -> this.tribes.put(tribe.id, tribe));
    }

    public static Tribes of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public static void register(IEventBus bus) {
        bus.addListener(Tribes::onLevelTick);
        bus.addListener(Tribes::onSleep);
        bus.addListener(Tribes::onInteract);
    }

    public Collection<Tribe> all() {
        return List.copyOf(this.tribes.values());
    }

    public @Nullable Tribe get(UUID id) {
        return this.tribes.get(id);
    }

    /** SERVER: the tribe of a kobold that just appeared or loaded. */
    public Tribe join(KoboldEntity kobold) {
        Tribe tribe = this.tribes.computeIfAbsent(kobold.getTribeId(), id -> new Tribe(id, kobold));
        tribe.add(kobold);
        this.setDirty();
        return tribe;
    }

    /** SERVER: the tribe that follows {@code player}, if any. */
    public @Nullable Tribe ownedBy(Player player) {
        for (Tribe tribe : this.tribes.values()) {
            if (player.getUUID().equals(tribe.master())) {
                return tribe;
            }
        }
        return null;
    }

    void remove(Tribe tribe) {
        this.tribes.remove(tribe.id);
        this.setDirty();
    }

    private void tick(ServerLevel level) {
        if (this.tribes.isEmpty()) {
            return;
        }
        for (Tribe tribe : this.all()) {
            tribe.tick(level, this);
        }
        this.setDirty();
    }

    private static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % INTERVAL != 0) {
            return;
        }
        Tribes tribes = of(level);
        tribes.tick(level);
        for (ServerPlayer player : level.players()) {
            if (DragonStaffItem.isHeldBy(player)) {
                sendInfo(player, tribes.ownedBy(player));
            }
        }
    }

    /** What the staff shows: only the holder's own tribe, and only to them. */
    static void sendInfo(ServerPlayer player, @Nullable Tribe tribe) {
        if (player.connection != null && player.connection.hasChannel(TribeInfoPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, tribe == null ? TribeInfoPayload.NONE : tribe.info(player.level()));
        }
    }

    /** A bed a kobold sleeps in is taken. */
    private static void onSleep(CanPlayerSleepEvent event) {
        BlockPos pos = event.getPos();
        List<KoboldEntity> near = event.getEntity().level().getEntitiesOfClass(KoboldEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(2.0), kobold -> pos.equals(kobold.getBedFoot()) || pos.equals(kobold.getBedHead()));
        if (!near.isEmpty() && event.getProblem() == null) {
            event.setProblem(new Player.BedSleepingProblem(Component.translatable("message.sexmod.kobold_bed", near.getFirst().getDisplayName())));
        }
    }

    /** 1.12.2: only her master names a kobold. */
    private static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof KoboldEntity kobold && event.getItemStack().is(Items.NAME_TAG)
                && !event.getEntity().getUUID().equals(kobold.getMaster())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    /** SERVER: a new tribe of four around {@code pos}; the first one leads. */
    public static List<KoboldEntity> spawn(net.minecraft.world.level.ServerLevelAccessor level, net.minecraft.world.phys.Vec3 pos,
                                           net.minecraft.world.entity.EntitySpawnReason reason) {
        UUID id = UUID.randomUUID();
        int color = level.getRandom().nextInt(com.trolmastercard.sexmod.entity.KoboldLook.COLOR_COUNT);
        double[][] offsets = {{0.0, 0.0}, {0.5, 0.0}, {-0.5, 0.0}, {0.0, 0.5}};
        List<KoboldEntity> kobolds = new ArrayList<>();
        for (int i = 0; i < offsets.length; i++) {
            KoboldEntity kobold = com.trolmastercard.sexmod.registry.ModEntities.KOBOLD.get().create(level.getLevel(), reason);
            if (kobold != null) {
                float yaw = level.getRandom().nextFloat() * 360.0F;
                kobold.snapTo(pos.x + offsets[i][0], pos.y, pos.z + offsets[i][1], yaw, 0.0F);
                kobold.setYHeadRot(yaw);
                kobold.setYBodyRot(yaw);
                kobold.founding(id, color, i == 0);
                level.addFreshEntity(kobold);
                kobolds.add(kobold);
            }
        }
        return kobolds;
    }
}
