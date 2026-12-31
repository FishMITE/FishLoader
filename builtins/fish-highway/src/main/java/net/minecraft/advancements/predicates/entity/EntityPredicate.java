package net.minecraft.advancements.predicates.entity;

import net.minecraft.advancements.predicates.*;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.Entity;
import net.minecraft.EntityLiving;
import net.minecraft.EntityLivingBase;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Holder;
import java.util.stream.Stream;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;

/** Full 26.4 EntityPredicate. */
public record EntityPredicate(
        Optional<EntityTypePredicate> entityType,
        Optional<DistancePredicate> distanceToPlayer,
        Optional<MovementPredicate> movement,
        Optional<LocationPredicate> location,
        Optional<LocationPredicate> steppingOnLocation,
        Optional<LocationPredicate> movementAffectedBy,
        Optional<MobEffectsPredicate> effects,
        Optional<NbtPredicate> nbt,
        Optional<EntityFlagsPredicate> flags,
        Optional<EntityEquipmentPredicate> equipment,
        Optional<String> team,
        Optional<EntityPredicate> vehicle,
        Optional<EntityPredicate> passenger,
        Optional<EntityPredicate> targetedEntity,
        Optional<Map<String, ItemPredicate>> slots,
        Optional<DataComponentMatchers> components,
        Optional<Integer> periodicTick
) {
    private record Extra(
            Optional<EntityPredicate> vehicle,
            Optional<EntityPredicate> passenger,
            Optional<EntityPredicate> targetedEntity,
            Optional<Map<String, ItemPredicate>> slots,
            Optional<DataComponentMatchers> components,
            Optional<Integer> periodicTick
    ) {}

    public static Holder<LootItemCondition> wrap(EntityPredicate.Builder singlePredicate) {
        return wrap(singlePredicate.build());
    }

    public static Optional<Holder<LootItemCondition>> wrap(Optional<EntityPredicate> singlePredicate) {
        return singlePredicate.map(EntityPredicate::wrap);
    }

    public static List<Holder<LootItemCondition>> wrap(EntityPredicate.Builder... predicates) {
        return Stream.of(predicates).map(EntityPredicate::wrap).toList();
    }

    public static Holder<LootItemCondition> wrap(EntityPredicate singlePredicate) {
        return Holder.direct(new LootItemEntityPropertyCondition(Optional.of(singlePredicate), LootContext.EntityTarget.THIS));
    }

    public static net.minecraft.world.level.storage.loot.LootContext createContext(net.minecraft.ServerPlayer player, Entity entity) {
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(player.worldObj)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, entity)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                        Vec3.createVectorHelper(player.posX, player.posY, player.posZ))
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ADVANCEMENT_ENTITY);
        return new net.minecraft.world.level.storage.loot.LootContext.Builder(params).create(Optional.empty());
    }

    public static final Codec<EntityPredicate> CODEC = Codec.recursive("EntityPredicate", self -> {
        var extraCodec = RecordCodecBuilder.<Extra>mapCodec(e -> e.group(
                self.optionalFieldOf("vehicle").forGetter(Extra::vehicle),
                self.optionalFieldOf("passenger").forGetter(Extra::passenger),
                self.optionalFieldOf("targeted_entity").forGetter(Extra::targetedEntity),
                Codec.unboundedMap(Codec.STRING, ItemPredicate.CODEC).optionalFieldOf("slots").forGetter(Extra::slots),
                DataComponentMatchers.CODEC.xmap(
                        (DataComponentMatchers value) -> value.isEmpty() ? Optional.<DataComponentMatchers>empty() : Optional.of(value),
                        value -> value.orElse(DataComponentMatchers.ANY)).forGetter(Extra::components),
                Codec.INT.optionalFieldOf("periodic_tick").forGetter(Extra::periodicTick)
        ).apply(e, Extra::new));
        return PredicateCodecs.record(i -> i.group(
                EntityTypePredicate.CODEC.optionalFieldOf("type").forGetter(EntityPredicate::entityType),
                DistancePredicate.CODEC.optionalFieldOf("distance").forGetter(EntityPredicate::distanceToPlayer),
                MovementPredicate.CODEC.optionalFieldOf("movement").forGetter(EntityPredicate::movement),
                LocationPredicate.CODEC.optionalFieldOf("location").forGetter(EntityPredicate::location),
                LocationPredicate.CODEC.optionalFieldOf("stepping_on").forGetter(EntityPredicate::steppingOnLocation),
                LocationPredicate.CODEC.optionalFieldOf("movement_affected_by").forGetter(EntityPredicate::movementAffectedBy),
                MobEffectsPredicate.CODEC.optionalFieldOf("effects").forGetter(EntityPredicate::effects),
                NbtPredicate.CODEC.optionalFieldOf("nbt").forGetter(EntityPredicate::nbt),
                EntityFlagsPredicate.CODEC.optionalFieldOf("flags").forGetter(EntityPredicate::flags),
                EntityEquipmentPredicate.CODEC.optionalFieldOf("equipment").forGetter(EntityPredicate::equipment),
                Codec.STRING.optionalFieldOf("team").forGetter(EntityPredicate::team),
                extraCodec.forGetter(p -> new Extra(p.vehicle, p.passenger, p.targetedEntity, p.slots, p.components, p.periodicTick))
        ).apply(i, (t, d, m, l, s, ma, ef, n, fl, eq, tm, ex) ->
                new EntityPredicate(t, d, m, l, s, ma, ef, n, fl, eq, tm,
                        ex.vehicle, ex.passenger, ex.targetedEntity, ex.slots, ex.components, ex.periodicTick)));
    });

    public boolean matches(World world, Vec3 origin, Entity entity, HolderLookup.Provider registries) {
        return entity != null && Runtime.matches(this, world, origin, entity, registries);
    }

    private static final class Runtime {
        static boolean matches(EntityPredicate p, World world, Vec3 origin, Entity entity, HolderLookup.Provider registries) {
            if (p.entityType.isPresent() && !p.entityType.get().matches(entity)) return false;
            if (p.distanceToPlayer.isPresent() && origin != null
                    && !p.distanceToPlayer.get().matches(origin.xCoord, origin.yCoord, origin.zCoord, entity.posX, entity.posY, entity.posZ)) {
                return false;
            }
            if (p.movement.isPresent() && !p.movement.get().matches(entity.motionX, entity.motionY, entity.motionZ, entity.fallDistance)) {
                return false;
            }
            if (p.location.isPresent() && !p.location.get().matches(world, entity.posX, entity.posY, entity.posZ, registries)) {
                return false;
            }
            if (p.steppingOnLocation.isPresent() && !p.steppingOnLocation.get().matches(world, entity.posX, entity.boundingBox.minY - 0.500001, entity.posZ, registries)) {
                return false;
            }
            if (p.movementAffectedBy.isPresent() && !p.movementAffectedBy.get().matches(world, entity.posX, entity.boundingBox.minY - 0.2, entity.posZ, registries)) {
                return false;
            }
            if (p.effects.isPresent() && !p.effects.get().matches(entity)) return false;
            if (p.nbt.isPresent() && !p.nbt.get().matches(entity)) return false;
            if (p.flags.isPresent() && !p.flags.get().matches(entity)) return false;
            if (p.equipment.isPresent() && !p.equipment.get().matches(entity, registries)) return false;
            if (p.team.isPresent()) {
                if (!(entity instanceof EntityLivingBase living) || living.getTeam() == null
                        || !p.team.get().equals(living.getTeam().func_96661_b())) return false;
            }
            if (p.vehicle.isPresent() && !p.vehicle.get().matches(world, origin, entity.ridingEntity, registries)) return false;
            if (p.passenger.isPresent() && !p.passenger.get().matches(world, origin, entity.riddenByEntity, registries)) return false;
            if (p.targetedEntity.isPresent()) {
                Entity target = entity instanceof EntityLiving living ? living.getAttackTarget() : null;
                if (!p.targetedEntity.get().matches(world, origin, target, registries)) return false;
            }
            if (p.slots.isPresent()) {
                for (var entry : p.slots.get().entrySet()) {
                    var stack = resolveSlot(entity, entry.getKey());
                    if (stack == null || !entry.getValue().test(stack, registries)) return false;
                }
            }
            if (p.components.isPresent() && !p.components.get().isEmpty()) {
                if (!p.components.get().test((net.minecraft.core.component.DataComponentHolder)entity, registries)) return false;
            }
            if (p.periodicTick.isPresent()) {
                int period = p.periodicTick.get();
                if (period <= 0 || entity.ticksExisted % period != 0) return false;
            }
            return true;
        }

        private static net.minecraft.ItemStack resolveSlot(Entity entity, String slotName) {
            if (slotName == null) return null;
            if (entity instanceof EntityLivingBase living) {
                switch (slotName) {
                    case "head", "armor.head": return living.getCurrentItemOrArmor(4);
                    case "chest", "armor.chest": return living.getCurrentItemOrArmor(3);
                    case "legs", "armor.legs": return living.getCurrentItemOrArmor(2);
                    case "feet", "armor.feet": return living.getCurrentItemOrArmor(1);
                    case "mainhand", "weapon", "weapon.mainhand": return living.getCurrentItemOrArmor(0);
                    default: break;
                }
            }
            if (entity instanceof net.minecraft.EntityPlayer player && player.inventory != null
                    && player.inventory.mainInventory != null) {
                if (slotName.startsWith("hotbar.")) {
                    try {
                        int idx = Integer.parseInt(slotName.substring("hotbar.".length()));
                        if (idx >= 0 && idx < 9 && idx < player.inventory.mainInventory.length) {
                            return player.inventory.mainInventory[idx];
                        }
                    } catch (NumberFormatException ignored) {}
                } else if (slotName.startsWith("inventory.")) {
                    try {
                        int idx = Integer.parseInt(slotName.substring("inventory.".length()));
                        int slot = idx + 9;
                        if (idx >= 0 && idx < 27 && slot < player.inventory.mainInventory.length) {
                            return player.inventory.mainInventory[slot];
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
            return null;
        }
    }

    public static Builder entity() { return new Builder(); }
    public static class Builder {
        public static Builder entity() { return new Builder(); }
        private Optional<EntityTypePredicate> entityType = Optional.empty();
        private Optional<DistancePredicate> distanceToPlayer = Optional.empty();
        private Optional<MovementPredicate> movement = Optional.empty();
        private Optional<LocationPredicate> location = Optional.empty();
        private Optional<LocationPredicate> steppingOnLocation = Optional.empty();
        private Optional<LocationPredicate> movementAffectedBy = Optional.empty();
        private Optional<MobEffectsPredicate> effects = Optional.empty();
        private Optional<NbtPredicate> nbt = Optional.empty();
        private Optional<EntityFlagsPredicate> flags = Optional.empty();
        private Optional<EntityEquipmentPredicate> equipment = Optional.empty();
        private Optional<String> team = Optional.empty();
        private Optional<EntityPredicate> vehicle = Optional.empty();
        private Optional<EntityPredicate> passenger = Optional.empty();
        private Optional<EntityPredicate> targetedEntity = Optional.empty();
        private Optional<Map<String, ItemPredicate>> slots = Optional.empty();
        private Optional<DataComponentMatchers> components = Optional.empty();
        private Optional<Integer> periodicTick = Optional.empty();

        public Builder entityType(EntityTypePredicate t) { entityType = Optional.of(t); return this; }
        public Builder distance(DistancePredicate d) { distanceToPlayer = Optional.of(d); return this; }
        public Builder moving(MovementPredicate m) { movement = Optional.of(m); return this; }
        public Builder located(LocationPredicate.Builder l) { location = Optional.of(l.build()); return this; }
        public Builder steppingOn(LocationPredicate.Builder l) { steppingOnLocation = Optional.of(l.build()); return this; }
        public Builder movementAffectedBy(LocationPredicate.Builder l) { movementAffectedBy = Optional.of(l.build()); return this; }
        public Builder effects(MobEffectsPredicate.Builder e) { effects = e.build(); return this; }
        public Builder nbt(NbtPredicate n) { nbt = Optional.of(n); return this; }
        public Builder flags(EntityFlagsPredicate.Builder f) { flags = Optional.of(f.build()); return this; }
        public Builder equipment(EntityEquipmentPredicate.Builder e) { equipment = Optional.of(e.build()); return this; }
        public Builder team(String t) { team = Optional.of(t); return this; }
        public Builder vehicle(Builder v) { vehicle = Optional.of(v.build()); return this; }
        public Builder passenger(Builder p) { passenger = Optional.of(p.build()); return this; }
        public Builder targetedEntity(Builder t) { targetedEntity = Optional.of(t.build()); return this; }
        public Builder slots(Map<String, ItemPredicate> s) { slots = Optional.of(Map.copyOf(s)); return this; }
        public Builder components(DataComponentMatchers c) { components = Optional.of(c); return this; }
        public Builder periodicTick(int ticks) { periodicTick = Optional.of(ticks); return this; }

        public EntityPredicate build() {
            return new EntityPredicate(entityType, distanceToPlayer, movement, location, steppingOnLocation,
                    movementAffectedBy, effects, nbt, flags, equipment, team, vehicle, passenger, targetedEntity,
                    slots, components, periodicTick);
        }
    }
}
