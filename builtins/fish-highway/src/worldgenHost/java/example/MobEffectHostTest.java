package example;

import java.io.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.predicates.PotionsPredicate;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.PotionContents;
import net.minecraft.world.item.crafting.BrewingRecipe;
import net.minecraft.world.item.crafting.PotionIngredient;
import net.minecraft.world.item.crafting.RecipeManager;
import org.moddedmite.fishloader.builtin.highway.game.crafting.BrewingBatch;
import net.minecraft.*;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers.Operation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.ILivingEntityExtension;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class MobEffectHostTest {
    static final class Target extends EntityLiving {
        Target(WorldServer world) { super(world); }
        void advance() { updatePotionEffects(); }
        @Override public float getResistanceToPoison() { return 0.5F; }
    }
    static final class Pulse extends MobEffect {
        int ticks, starts, adds, hurt;
        Pulse() {
            super(MobEffectCategory.BENEFICIAL, 0x559933);
            addAttributeModifier(Attributes.MOVEMENT_SPEED, Identifier.parse("worldgen_probe:pulse"), 1, Operation.ADD_VALUE);
        }
        @Override public boolean shouldApplyEffectTickThisTick(int time, int amplifier) { return true; }
        @Override public boolean applyEffectTick(WorldServer level, EntityLivingBase mob, int amplifier) {
            ticks++;
            return true;
        }
        @Override public void onMobHurt(WorldServer level, EntityLivingBase mob, int amplifier, DamageSource damage, float amount) {
            hurt++;
        }
        @Override public void onEffectStarted(EntityLivingBase mob, int amplifier) { starts++; }
        @Override public void onEffectAdded(EntityLivingBase mob, int amplifier) { adds++; }
    }
    static Holder<MobEffect> pulse;
    static void register() {
        var effects = DeferredRegister.create(Registries.MOB_EFFECT, "worldgen_probe");
        pulse = effects.register("pulse", Pulse::new);
        effects.register(org.moddedmite.fishloader.api.event.ModEvents.container("worldgen_probe").getEventBus());
    }
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void verifyPackets() throws IOException {
        for (int amplifier : new int[]{127, 128, 255}) for (int duration : new int[]{40000, -1}) {
            var effect = new MobEffectInstance(pulse, duration, amplifier, true, false, false);
            var update = new Packet41EntityEffect(300, effect);
            var access = (net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket.Access)(Object)update;
            check(!access.highway$update().shouldBlend(), "initial synchronization");
            access.highway$startBlending();
            var remove = new Packet42RemoveEntityEffect(300, effect);
            var bytes = new ByteArrayOutputStream();
            var out = new DataOutputStream(bytes);
            update.writePacketData(out);
            remove.writePacketData(out);
            check(bytes.size() == update.getPacketSize() + remove.getPacketSize(), "packet length");
            var in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
            var received = new Packet41EntityEffect();
            received.readPacketData(in);
            var snapshot = ((net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket.Access)(Object)received).highway$update();
            check(snapshot.entityId() == 300 && snapshot.instance().equals(effect) && snapshot.flags() == 9, "visible layer");
            var removed = new Packet42RemoveEntityEffect();
            removed.readPacketData(in);
            check(removed.entityId == 300 && (removed.effectId & 255) == effect.getPotionID() && in.available() == 0, "remove packet");
        }
    }

    static void verify(WorldServer world) throws IOException {
        var mob = new Target(world);
        var api = (ILivingEntityExtension)(Object)mob;
        var attribute = mob.getEntityAttribute(Attributes.MOVEMENT_SPEED.value());
        double baseline = attribute.getAttributeValue();
        var source = new Target(world);
        boolean[] seen = {false};
        NeoForge.EVENT_BUS.addListener(MobEffectEvent.Added.class, event -> {
            if (event.getEntity() == mob && event.getEffectSource() == source) {
                check(event.getOldEffectInstance() == null && !api.hasEffect(pulse), "Added must precede insertion");
                seen[0] = true;
            }
        });
        check(api.addEffect(new MobEffectInstance(pulse, 2400, 0, true, false, false), source) && seen[0], "source");
        api.addEffect(new MobEffectInstance(pulse, 200, 1));
        check(attribute.getAttributeValue() == baseline + 2, "strong modifier");
        var lookup = HolderLookup.Provider.builtins();
        var ops = RegistryOps.forLookup(lookup);
        verifyPackets();
        var contents = new net.minecraft.world.item.component.PotionContents(net.minecraft.world.item.alchemy.Potions.TURTLE_MASTER)
                .withEffectAdded(new MobEffectInstance(pulse, -1, 1, false, false, false));
        var codec = net.minecraft.world.item.component.PotionContents.CODEC;
        var decoded = codec.parse(ops, codec.encodeStart(ops, contents).getOrThrow()).getOrThrow();
        check(decoded.equals(contents) && decoded.potion().orElseThrow().value().getEffects().size() == 2
                && !decoded.customEffects().getFirst().showIcon(), "multi-effect potion contents");
        var data = MobEffectInstance.CODEC.encodeStart(ops, api.getEffect(pulse)).getOrThrow();
        var parsed = MobEffectInstance.CODEC.parse(ops, data).getOrThrow();
        var bytes = new ByteArrayOutputStream();
        MobEffectInstance.STREAM_CODEC.encode(new RegistryFriendlyByteBuf(new DataOutputStream(bytes), lookup), parsed);
        var received = MobEffectInstance.STREAM_CODEC.decode(new RegistryFriendlyByteBuf(
                new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())), lookup));
        var saved = new NBTTagCompound();
        mob.writeEntityToNBT(saved);
        var reloaded = new Target(world);
        reloaded.readEntityFromNBT(saved);
        var loaded = (ILivingEntityExtension)(Object)reloaded;
        check(loaded.getEffect(pulse).equals(parsed), "named entity effect");
        for (int i = 0; i < 200; i++) {
            mob.advance();
            received.tickClient();
        }
        var restored = api.getEffect(pulse);
        for (int i = 0; i < 200; i++) loaded.getEffect(pulse).tickClient();
        check(restored.equals(loaded.getEffect(pulse)), "saved hidden effect");
        check(MobEffects.SATURATION.is(MobEffectIds.SATURATION)
                && net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getValueOrThrow(
                        Identifier.parse("mite:saturation")) == MobEffects.SATURATION.value(), "saved saturation key");
        check(received.equals(restored) && restored.getDuration() == 2200 && restored.getAmplifier() == 0
                && restored.isAmbient() && !restored.isVisible() && !restored.showIcon(), "hidden effect rollback");
        var type = (Pulse)pulse.value();
        check(type.ticks == 200 && type.starts == 2 && type.adds == 1, "server-only callbacks");
        check(attribute.getAttributeValue() == baseline + 1, "restored modifier");
        mob.addPotionEffect(new PotionEffect(Potion.poison.id, 100));
        check(api.getEffect(MobEffects.POISON).getDuration() == 50, "poison resistance");
        NeoForge.EVENT_BUS.addListener(MobEffectEvent.Remove.class, event -> {
            if (event.getEntity() == mob && event.getEffect().is(MobEffectIds.POISON)) event.setCanceled(true);
        });
        api.removeAllEffects();
        check(api.hasEffect(MobEffects.POISON) && !api.hasEffect(pulse) && attribute.getAttributeValue() == baseline, "clear");
        api.addEffect(new MobEffectInstance(pulse, -1));
        mob.advance();
        check(api.getEffect(pulse).isInfiniteDuration(), "infinite duration");
        api.removeEffect(pulse);
        api.addEffect(new MobEffectInstance(pulse, 1));
        mob.advance();
        check(!api.hasEffect(pulse) && attribute.getAttributeValue() == baseline, "expiration");
        api.forceAddEffect(new MobEffectInstance(pulse, 40, 2), null);
        api.forceAddEffect(new MobEffectInstance(pulse, 20, 0), null);
        check(attribute.getAttributeValue() == baseline + 1, "forced replacement");
        mob.attackEntityFrom(new Damage(DamageSource.absolute, 1));
        check(type.hurt == 1, "damage callback");
        api.removeEffect(pulse);
        NeoForge.EVENT_BUS.addListener(MobEffectEvent.Applicable.class, event -> {
            if (event.getEntity() == mob && event.getEffectInstance().is(pulse))
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        });
        check(!api.addEffect(new MobEffectInstance(pulse, 5)) && !api.hasEffect(pulse), "application veto");
        var healing = new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1);
        float injured = mob.getHealth();
        net.minecraft.world.item.component.PotionContents.applyToLivingEntity(mob, healing);
        check(mob.getHealth() > injured && !api.hasEffect(MobEffects.INSTANT_HEALTH), "instant effect");
        var template = new ItemStackTemplate(Item.potion, DataComponentPatch.builder()
                .set(DataComponents.POTION_CONTENTS, contents).build());
        var recipe = new BrewingRecipe(PotionIngredient.of(Item.potion, PotionsPredicate.ofPotion(Potions.WATER)),
                PotionIngredient.of(Item.stick), template);
        var wire = new ByteArrayOutputStream();
        BrewingRecipe.STREAM_CODEC.encode(new RegistryFriendlyByteBuf(new DataOutputStream(wire), lookup), recipe);
        var brew = BrewingRecipe.STREAM_CODEC.decode(new RegistryFriendlyByteBuf(
                new DataInputStream(new ByteArrayInputStream(wire.toByteArray())), lookup));
        var manager = new RecipeManager(java.util.Map.of(Identifier.parse("example:brew"), brew));
        var bottle = new ItemStack(Item.potion, 1, 0);
        var batch = BrewingBatch.plan(manager, new ItemStack[]{bottle, bottle.copy(), bottle.copy(), new ItemStack(Item.stick)}, world);
        check(batch != null && batch.outputs()[3] == null, "one reagent per batch");
        for (int i = 0; i < 3; i++) {
            var product = batch.outputs()[i];
            check(contents.equals(product.get(DataComponents.POTION_CONTENTS)), "brewing output components");
            check(contents.equals(product.copy().get(DataComponents.POTION_CONTENTS)), "brewing copy");
            check(contents.equals(ItemStack.loadItemStackFromNBT(product.writeToNBT(new NBTTagCompound()))
                    .get(DataComponents.POTION_CONTENTS)), "brewing persistence");
        }
        var flying = new Target(world);
        flying.setPosition(0, 200, 0);
        var movement = (ILivingEntityExtension)(Object)flying;
        movement.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100));
        flying.moveEntityWithHeading(0, 0);
        check(Math.abs(flying.motionY + 0.0098) < 1e-5, "slow falling");
        movement.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 100));
        flying.moveEntityWithHeading(0, 0);
        check(flying.motionY > 0, "levitation");
        var cow = new EntityCow(world);
        cow.setPosition(0, 200, 0);
        check(world.spawnEntityInWorld(cow), "splash target");
        try {
            var splash = new ItemStack(Item.potion, 1, 0x4000);
            splash.set(DataComponents.POTION_CONTENTS, PotionContents.EMPTY.withEffectAdded(
                    new MobEffectInstance(pulse, -1, 2, true, false, false)));
            class Splash extends EntityPotion {
                Splash(World level) { super(level, 0, 200, 0, splash); }
                void hit() { onImpact(new RaycastCollision(cow)); }
            }
            new Splash(world).hit();
            var applied = ((ILivingEntityExtension)(Object)cow).getEffect(pulse);
            check(applied != null && applied.isInfiniteDuration() && applied.getAmplifier() == 2
                    && applied.isAmbient() && !applied.isVisible() && !applied.showIcon(), "splash flags");
        } finally {
            cow.setDead();
        }
        System.out.println("Mob effect lifecycle verified");
    }
}
