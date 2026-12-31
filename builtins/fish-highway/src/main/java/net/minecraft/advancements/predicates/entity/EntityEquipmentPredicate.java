package net.minecraft.advancements.predicates.entity;

import net.minecraft.advancements.predicates.*;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.core.HolderLookup;

/** Full 26.4 EntityEquipmentPredicate. */
public record EntityEquipmentPredicate(
        Optional<ItemPredicate> head,
        Optional<ItemPredicate> chest,
        Optional<ItemPredicate> legs,
        Optional<ItemPredicate> feet,
        Optional<ItemPredicate> body,
        Optional<ItemPredicate> mainhand,
        Optional<ItemPredicate> offhand
) {
    public static final Codec<EntityEquipmentPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            ItemPredicate.CODEC.optionalFieldOf("head").forGetter(EntityEquipmentPredicate::head),
            ItemPredicate.CODEC.optionalFieldOf("chest").forGetter(EntityEquipmentPredicate::chest),
            ItemPredicate.CODEC.optionalFieldOf("legs").forGetter(EntityEquipmentPredicate::legs),
            ItemPredicate.CODEC.optionalFieldOf("feet").forGetter(EntityEquipmentPredicate::feet),
            ItemPredicate.CODEC.optionalFieldOf("body").forGetter(EntityEquipmentPredicate::body),
            ItemPredicate.CODEC.optionalFieldOf("mainhand").forGetter(EntityEquipmentPredicate::mainhand),
            ItemPredicate.CODEC.optionalFieldOf("offhand").forGetter(EntityEquipmentPredicate::offhand)
    ).apply(i, EntityEquipmentPredicate::new));

    public boolean matches(Entity entity, HolderLookup.Provider registries) {
        return entity != null && Runtime.matches(this, entity, registries);
    }

    private static final class Runtime {
        static boolean matches(EntityEquipmentPredicate p, Entity entity, HolderLookup.Provider registries) {
            if (!(entity instanceof EntityLivingBase living)) return false;
            if (p.head.isPresent() && !p.head.get().test(living.getCurrentItemOrArmor(4), registries)) return false;
            if (p.chest.isPresent() && !p.chest.get().test(living.getCurrentItemOrArmor(3), registries)) return false;
            if (p.legs.isPresent() && !p.legs.get().test(living.getCurrentItemOrArmor(2), registries)) return false;
            if (p.feet.isPresent() && !p.feet.get().test(living.getCurrentItemOrArmor(1), registries)) return false;
            if (p.mainhand.isPresent() && !p.mainhand.get().test(living.getCurrentItemOrArmor(0), registries)) return false;
            if (p.body.isPresent()) return false;
            if (p.offhand.isPresent()) return false;
            return true;
        }
    }

    public static Builder equipment() { return new Builder(); }
    public static class Builder {
        public static Builder equipment() { return new Builder(); }
        private Optional<ItemPredicate> head = Optional.empty();
        private Optional<ItemPredicate> chest = Optional.empty();
        private Optional<ItemPredicate> legs = Optional.empty();
        private Optional<ItemPredicate> feet = Optional.empty();
        private Optional<ItemPredicate> body = Optional.empty();
        private Optional<ItemPredicate> mainhand = Optional.empty();
        private Optional<ItemPredicate> offhand = Optional.empty();

        public Builder head(ItemPredicate.Builder b) { head = Optional.of(b.build()); return this; }
        public Builder chest(ItemPredicate.Builder b) { chest = Optional.of(b.build()); return this; }
        public Builder legs(ItemPredicate.Builder b) { legs = Optional.of(b.build()); return this; }
        public Builder feet(ItemPredicate.Builder b) { feet = Optional.of(b.build()); return this; }
        public Builder body(ItemPredicate.Builder b) { body = Optional.of(b.build()); return this; }
        public Builder mainhand(ItemPredicate.Builder b) { mainhand = Optional.of(b.build()); return this; }
        public Builder offhand(ItemPredicate.Builder b) { offhand = Optional.of(b.build()); return this; }
        public EntityEquipmentPredicate build() {
            return new EntityEquipmentPredicate(head, chest, legs, feet, body, mainhand, offhand);
        }
    }
}
