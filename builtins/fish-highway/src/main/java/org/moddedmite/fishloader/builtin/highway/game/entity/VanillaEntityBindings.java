package org.moddedmite.fishloader.builtin.highway.game.entity;

import org.moddedmite.fishloader.builtin.highway.game.Highway;

import net.minecraft.*;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import static net.minecraft.core.registries.BuiltInRegistries.*;
import static net.minecraft.world.entity.MobCategory.*;

/** R196 class literals and constructor references keep legacy static registration lazy. */
public final class VanillaEntityBindings {
    private static final Map<Class<? extends Entity>, EntityType<?>> ENTITIES = new HashMap<>();
    private static final Map<EntityType<?>, Integer> IDS = new HashMap<>();
    private static final Map<Class<? extends TileEntity>, BlockEntityType<?>> TILES = new HashMap<>();

    public static void collectBindings(Map<Object, Class<?>> bindings) {
        ENTITIES.forEach((clazz, type) -> bindings.put(type, clazz));
        TILES.forEach((clazz, type) -> bindings.put(type, clazz));
    }

    private VanillaEntityBindings() {}

    static EntityType<?> entity(Class<? extends Entity> type) {
        return ENTITIES.get(type);
    }

    static BlockEntityType<?> blockEntity(Class<? extends TileEntity> type) {
        return TILES.get(type);
    }

    public static int runtimeId(EntityType<?> type) {
        return IDS.getOrDefault(type, -1);
    }

    private static <T extends Entity> void entity(int id, String name, Class<T> clazz,
                                                  Function<World, T> factory, MobCategory category) {
        var key = Highway.entityTypeKey(Identifier.parse(name));
        var type = EntityType.Builder.<T>of((self, world) -> factory.apply(world), category).build(key);
        if (ENTITIES.putIfAbsent(clazz, type) != null) throw new IllegalStateException("Duplicate " + clazz);
        IDS.put(type, id);
        Registry.register(ENTITY_TYPE, key, type);
    }

    private static <T extends TileEntity> void tile(String name, Class<T> clazz, Supplier<T> factory, Block... blocks) {
        var key = Highway.blockEntityTypeKey(Identifier.parse(name));
        var type = BlockEntityType.Builder.of(factory, blocks).build(key);
        if (TILES.putIfAbsent(clazz, type) != null) throw new IllegalStateException("Duplicate " + clazz);
        Registry.register(BLOCK_ENTITY_TYPE, key, type);
        EntityBindings.bindBlocks(type);
    }

    public static void bootstrap() {
        entity(1, "minecraft:item", EntityItem.class, EntityItem::new, MISC);
        entity(2, "minecraft:experience_orb", EntityXPOrb.class, EntityXPOrb::new, MISC);
        entity(8, "minecraft:leash_knot", EntityLeashKnot.class, EntityLeashKnot::new, MISC);
        entity(9, "minecraft:painting", EntityPainting.class, EntityPainting::new, MISC);
        entity(10, "minecraft:arrow", EntityArrow.class, EntityArrow::new, MISC);
        entity(11, "minecraft:snowball", EntitySnowball.class, EntitySnowball::new, MISC);
        entity(12, "minecraft:fireball", EntityLargeFireball.class, EntityLargeFireball::new, MISC);
        entity(13, "minecraft:small_fireball", EntitySmallFireball.class, EntitySmallFireball::new, MISC);
        entity(14, "minecraft:ender_pearl", EntityEnderPearl.class, EntityEnderPearl::new, MISC);
        entity(15, "minecraft:eye_of_ender", EntityEnderEye.class, EntityEnderEye::new, MISC);
        entity(16, "minecraft:potion", EntityPotion.class, EntityPotion::new, MISC);
        entity(17, "minecraft:experience_bottle", EntityExpBottle.class, EntityExpBottle::new, MISC);
        entity(18, "minecraft:item_frame", EntityItemFrame.class, EntityItemFrame::new, MISC);
        entity(19, "minecraft:wither_skull", EntityWitherSkull.class, EntityWitherSkull::new, MISC);
        entity(20, "minecraft:tnt", EntityTNTPrimed.class, EntityTNTPrimed::new, MISC);
        entity(21, "minecraft:falling_block", EntityFallingSand.class, EntityFallingSand::new, MISC);
        entity(22, "minecraft:firework_rocket", EntityFireworkRocket.class, EntityFireworkRocket::new, MISC);
        entity(41, "minecraft:boat", EntityBoat.class, EntityBoat::new, MISC);
        entity(42, "minecraft:minecart", EntityMinecartEmpty.class, EntityMinecartEmpty::new, MISC);
        entity(43, "minecraft:chest_minecart", EntityMinecartChest.class, EntityMinecartChest::new, MISC);
        entity(44, "minecraft:furnace_minecart", EntityMinecartFurnace.class, EntityMinecartFurnace::new, MISC);
        entity(45, "minecraft:tnt_minecart", EntityMinecartTNT.class, EntityMinecartTNT::new, MISC);
        entity(46, "minecraft:hopper_minecart", EntityMinecartHopper.class, EntityMinecartHopper::new, MISC);
        entity(47, "minecraft:spawner_minecart", EntityMinecartMobSpawner.class, EntityMinecartMobSpawner::new, MISC);
        entity(48, "minecraft:mob", EntityLiving.class, world -> { throw new UnsupportedOperationException("Abstract type minecraft:mob"); }, MISC);
        entity(49, "minecraft:monster", EntityMob.class, world -> { throw new UnsupportedOperationException("Abstract type minecraft:monster"); }, MONSTER);
        entity(50, "minecraft:creeper", EntityCreeper.class, EntityCreeper::new, MONSTER);
        entity(51, "minecraft:skeleton", EntitySkeleton.class, EntitySkeleton::new, MONSTER);
        entity(52, "minecraft:spider", EntitySpider.class, EntitySpider::new, MONSTER);
        entity(53, "minecraft:giant", EntityGiantZombie.class, EntityGiantZombie::new, MONSTER);
        entity(54, "minecraft:zombie", EntityZombie.class, EntityZombie::new, MONSTER);
        entity(55, "minecraft:slime", EntitySlime.class, EntitySlime::new, MONSTER);
        entity(56, "minecraft:ghast", EntityGhast.class, EntityGhast::new, MONSTER);
        entity(57, "minecraft:zombified_piglin", EntityPigZombie.class, EntityPigZombie::new, MONSTER);
        entity(58, "minecraft:enderman", EntityEnderman.class, EntityEnderman::new, MONSTER);
        entity(59, "minecraft:cave_spider", EntityCaveSpider.class, EntityCaveSpider::new, MONSTER);
        entity(60, "minecraft:silverfish", EntitySilverfish.class, EntitySilverfish::new, MONSTER);
        entity(61, "minecraft:blaze", EntityBlaze.class, EntityBlaze::new, MONSTER);
        entity(62, "minecraft:magma_cube", EntityMagmaCube.class, EntityMagmaCube::new, MONSTER);
        entity(63, "minecraft:ender_dragon", EntityDragon.class, EntityDragon::new, MONSTER);
        entity(64, "minecraft:wither", EntityWither.class, EntityWither::new, MONSTER);
        entity(65, "minecraft:bat", EntityBat.class, EntityBat::new, AMBIENT);
        entity(66, "minecraft:witch", EntityWitch.class, EntityWitch::new, MONSTER);
        entity(90, "minecraft:pig", EntityPig.class, EntityPig::new, CREATURE);
        entity(91, "minecraft:sheep", EntitySheep.class, EntitySheep::new, CREATURE);
        entity(92, "minecraft:cow", EntityCow.class, EntityCow::new, CREATURE);
        entity(93, "minecraft:chicken", EntityChicken.class, EntityChicken::new, CREATURE);
        entity(94, "minecraft:squid", EntitySquid.class, EntitySquid::new, WATER_CREATURE);
        entity(95, "minecraft:wolf", EntityWolf.class, EntityWolf::new, CREATURE);
        entity(96, "minecraft:mooshroom", EntityMooshroom.class, EntityMooshroom::new, CREATURE);
        entity(97, "minecraft:snow_golem", EntitySnowman.class, EntitySnowman::new, MISC);
        entity(98, "minecraft:ocelot", EntityOcelot.class, EntityOcelot::new, CREATURE);
        entity(99, "minecraft:iron_golem", EntityIronGolem.class, EntityIronGolem::new, MISC);
        entity(100, "minecraft:horse", EntityHorse.class, EntityHorse::new, CREATURE);
        entity(512, "mite:ghoul", EntityGhoul.class, EntityGhoul::new, MONSTER);
        entity(513, "mite:wight", EntityWight.class, EntityWight::new, MONSTER);
        entity(514, "mite:invisible_stalker", EntityInvisibleStalker.class, EntityInvisibleStalker::new, MONSTER);
        entity(515, "mite:demon_spider", EntityDemonSpider.class, EntityDemonSpider::new, MONSTER);
        entity(516, "mite:hellhound", EntityHellhound.class, EntityHellhound::new, MONSTER);
        entity(517, "mite:dire_wolf", EntityDireWolf.class, EntityDireWolf::new, MONSTER);
        entity(518, "mite:wood_spider", EntityWoodSpider.class, EntityWoodSpider::new, MONSTER);
        entity(519, "mite:infernal_creeper", EntityInfernalCreeper.class, EntityInfernalCreeper::new, MONSTER);
        entity(520, "mite:shadow", EntityShadow.class, EntityShadow::new, MONSTER);
        entity(521, "mite:fire_elemental", EntityFireElemental.class, EntityFireElemental::new, MONSTER);
        entity(522, "mite:black_widow_spider", EntityBlackWidowSpider.class, EntityBlackWidowSpider::new, MONSTER);
        entity(523, "mite:revenant", EntityRevenant.class, EntityRevenant::new, MONSTER);
        entity(524, "mite:earth_elemental", EntityEarthElemental.class, EntityEarthElemental::new, MONSTER);
        entity(525, "mite:jelly", EntityJelly.class, EntityJelly::new, MONSTER);
        entity(526, "mite:blob", EntityBlob.class, EntityBlob::new, MONSTER);
        entity(527, "mite:ooze", EntityOoze.class, EntityOoze::new, MONSTER);
        entity(528, "mite:pudding", EntityPudding.class, EntityPudding::new, MONSTER);
        entity(529, "mite:vampire_bat", EntityVampireBat.class, EntityVampireBat::new, MONSTER);
        entity(530, "mite:giant_vampire_bat", EntityGiantVampireBat.class, EntityGiantVampireBat::new, MONSTER);
        entity(531, "mite:longdead", EntityLongdead.class, EntityLongdead::new, MONSTER);
        entity(532, "mite:longdead_guardian", EntityLongdeadGuardian.class, EntityLongdeadGuardian::new, MONSTER);
        entity(533, "mite:nightwing", EntityNightwing.class, EntityNightwing::new, MONSTER);
        entity(534, "mite:netherspawn", EntityNetherspawn.class, EntityNetherspawn::new, MONSTER);
        entity(535, "mite:copperspine", EntityCopperspine.class, EntityCopperspine::new, MONSTER);
        entity(536, "mite:hoary_silverfish", EntityHoarySilverfish.class, EntityHoarySilverfish::new, MONSTER);
        entity(537, "mite:clay_golem", EntityClayGolem.class, EntityClayGolem::new, MONSTER);
        entity(538, "mite:bone_lord", EntityBoneLord.class, EntityBoneLord::new, MONSTER);
        entity(539, "mite:ancient_bone_lord", EntityAncientBoneLord.class, EntityAncientBoneLord::new, MONSTER);
        entity(540, "mite:phase_spider", EntityPhaseSpider.class, EntityPhaseSpider::new, MONSTER);
        entity(120, "minecraft:villager", EntityVillager.class, EntityVillager::new, MISC);
        entity(200, "minecraft:end_crystal", EntityEnderCrystal.class, EntityEnderCrystal::new, MISC);

        tile("minecraft:furnace", TileEntityFurnace.class, TileEntityFurnace::new,
                Block.furnaceIdle, Block.furnaceBurning, Block.furnaceClayIdle,
                Block.furnaceClayBurning, Block.furnaceSandstoneIdle, Block.furnaceSandstoneBurning,
                Block.furnaceObsidianIdle, Block.furnaceObsidianBurning, Block.furnaceNetherrackIdle,
                Block.furnaceNetherrackBurning, Block.furnaceHardenedClayIdle, Block.furnaceHardenedClayBurning);
        tile("minecraft:chest", TileEntityChest.class, TileEntityChest::new,
                Block.chest, Block.chestTrapped);
        tile("mite:strongbox", TileEntityStrongbox.class, TileEntityStrongbox::new,
                Block.chestCopper, Block.chestSilver, Block.chestGold,
                Block.chestIron, Block.chestMithril, Block.chestAdamantium,
                Block.chestAncientMetal);
        tile("minecraft:ender_chest", TileEntityEnderChest.class, TileEntityEnderChest::new,
                Block.enderChest);
        tile("minecraft:jukebox", TileEntityRecordPlayer.class, TileEntityRecordPlayer::new,
                Block.jukebox);
        tile("minecraft:dispenser", TileEntityDispenser.class, TileEntityDispenser::new,
                Block.dispenser);
        tile("minecraft:dropper", TileEntityDropper.class, TileEntityDropper::new,
                Block.dropper);
        tile("minecraft:sign", TileEntitySign.class, TileEntitySign::new,
                Block.signPost, Block.signWall);
        tile("minecraft:mob_spawner", TileEntityMobSpawner.class, TileEntityMobSpawner::new,
                Block.mobSpawner);
        tile("minecraft:note_block", TileEntityNote.class, TileEntityNote::new,
                Block.music);
        tile("minecraft:piston", TileEntityPiston.class, TileEntityPiston::new,
                Block.pistonMoving);
        tile("minecraft:brewing_stand", TileEntityBrewingStand.class, TileEntityBrewingStand::new,
                Block.brewingStand);
        tile("minecraft:enchanting_table", TileEntityEnchantmentTable.class, TileEntityEnchantmentTable::new,
                Block.enchantmentTable, Block.enchantmentTableEmerald);
        tile("minecraft:end_portal", TileEntityEndPortal.class, TileEntityEndPortal::new,
                Block.endPortal);
        tile("minecraft:command_block", TileEntityCommandBlock.class, TileEntityCommandBlock::new,
                Block.commandBlock);
        tile("minecraft:beacon", TileEntityBeacon.class, TileEntityBeacon::new,
                Block.beacon);
        tile("minecraft:skull", TileEntitySkull.class, TileEntitySkull::new,
                Block.skull);
        tile("minecraft:daylight_detector", TileEntityDaylightDetector.class, TileEntityDaylightDetector::new,
                Block.daylightSensor);
        tile("minecraft:hopper", TileEntityHopper.class, TileEntityHopper::new,
                Block.hopperBlock);
        tile("minecraft:comparator", TileEntityComparator.class, TileEntityComparator::new,
                Block.redstoneComparatorIdle, Block.redstoneComparatorActive);
        tile("mite:anvil", TileEntityAnvil.class, TileEntityAnvil::new,
                Block.anvil, Block.anvilCopper, Block.anvilSilver,
                Block.anvilGold, Block.anvilMithril, Block.anvilAdamantium,
                Block.anvilAncientMetal);
    }
}
