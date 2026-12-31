package example;

import net.minecraft.Block;
import static net.neoforged.neoforge.common.world.BiomeModifiers.checkSpawnCosts;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.*;
import net.neoforged.neoforge.registries.DeferredRegister;
import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.testframework.*;
import net.neoforged.testframework.gametest.*;
import net.neoforged.testframework.annotation.*;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class GameTests implements net.fabricmc.api.ModInitializer {
    public void onInitialize() {
        new TestFramework("game_example").register(GameTests.class);
        var bus=ModEvents.get("game_example");
        var effects = DeferredRegister.create(Registries.ENCHANTMENT_VALUE_EFFECT_TYPE, "game_example");
        effects.register("measure", () -> Measure.TYPE);
        effects.register(bus);
        var locations = DeferredRegister.create(Registries.ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE, "game_example");
        locations.register("track", () -> Track.TYPE);
        locations.register(bus);
        var entities = DeferredRegister.create(Registries.ENCHANTMENT_ENTITY_EFFECT_TYPE, "game_example");
        entities.register("record_target", () -> RecordTarget.TYPE);
        entities.register(bus);
        bus.addListener(RegisterGameTestsEvent.class,e->e.registerTest(Identifier.parse("game_example:stone"),
            new TestData(GameTestTemplate.empty(3,3,3,true),40),h->{
                h.setBlock(1,1,1,Block.stone);
                h.startSequence().thenIdle(2).thenExecute(()->h.assertBlockPresent(Block.stone,1,1,1)).thenSucceed();
            }));
    }

    private static net.minecraft.EntityZombie nested;
    private static int defenses, hits, activated, retained, removed;

    private static net.minecraft.Entity affected;

    private record RecordTarget() implements EnchantmentEntityEffect {
        static final MapCodec<RecordTarget> TYPE = MapCodec.unit(new RecordTarget());
        public MapCodec<RecordTarget> codec() { return TYPE; }
        public void apply(EnchantmentContext context, net.minecraft.Entity target) { affected = target; }
    }

    private record Track() implements EnchantmentLocationBasedEffect {
        static final MapCodec<Track> TYPE = MapCodec.unit(new Track());
        public MapCodec<Track> codec() { return TYPE; }
        public void onChanged(EnchantmentContext context, boolean active) {
            if (active) retained++;
            else activated++;
        }
        public void onDeactivated(EnchantmentContext context) { removed++; }
    }

    private record Measure(LevelBasedValue value) implements EnchantmentValueEffect {
        static final MapCodec<Measure> TYPE = LevelBasedValue.CODEC.fieldOf("value").xmap(Measure::new, Measure::value);
        public MapCodec<Measure> codec() { return TYPE; }
        public float process(EnchantmentContext context, float input) {
            if (value.calculate(1) == 0) defenses++;
            else if (context.target().isPresent()) {
                hits++;
                if (nested != null) {
                    var other = nested;
                    nested = null;
                    other.attackEntityFrom(new net.minecraft.Damage(net.minecraft.DamageSource
                            .causePlayerDamage((net.minecraft.EntityPlayer)context.owner()), 2));
                }
            }
            return input + value.calculate(context.level()) * context.level();
        }
    }

    @TestHolder(value="native_enchantments",groups="enchantments")
    @GameTest @EmptyTemplate(floor=true)
    static void nativeEnchantments(GameTestHelper h) {
        var lookup = EnchantmentHelper.registries();
        var definitions = lookup.registryOrThrow(Registries.ENCHANTMENT);
        for (var id : net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT.keySet()) {
            h.assertTrue(definitions.getValueOrThrow(id).effects().size() > 0, "Missing native effects for " + id);
        }
        var player = h.makeMockPlayer();
        var sword = new ItemStack(Item.swordIron);
        sword.addEnchantment(net.minecraft.Enchantment.sharpness, 2);
        player.setHeldItemStack(sword);
        var victim = new net.minecraft.EntityZombie(h.getLevel());
        var hit = new net.minecraft.Damage(net.minecraft.DamageSource.causePlayerDamage(player), 4);
        victim.attackEntityFrom(hit);
        h.assertTrue(hit.getAmount() == 6, "Sharpness II damage " + hit.getAmount());
        h.assertTrue(net.minecraft.EnchantmentDamage.getDamageModifiers(sword, victim) == 0,
                "Host melee calculation must not add sharpness twice");
        var tool = new ItemStack(Item.pickaxeIron);
        tool.addEnchantment(net.minecraft.Enchantment.fortune, 2);
        player.setHeldItemStack(tool);
        h.assertTrue(net.minecraft.EnchantmentHelper.getFortuneModifier(player) == 2, "Fortune host level");
        var boots = new ItemStack(Item.bootsIron);
        boots.addEnchantment(net.minecraft.Enchantment.speed, 2);
        player.setCurrentItemOrArmor(1, boots);
        h.assertTrue(Math.abs(net.minecraft.EnchantmentHelper.getSpeedModifier(player) - 1.1F) < 0.0001F,
                "Speed II multiplier");
        var bow = new ItemStack(Item.bow);
        player.setHeldItemStack(bow);
        player.inventory.mainInventory[1] = new ItemStack(Item.arrowFlint, 3);
        double base = shootArrow(h, player, bow, false);
        bow.addEnchantment(net.minecraft.Enchantment.power, 2);
        bow.addEnchantment(net.minecraft.Enchantment.flame, 1);
        double bonus = shootArrow(h, player, bow, true) - base;
        h.assertTrue(bonus == 1.5, "Power II bonus " + bonus);
        h.succeed();
    }

    private static double shootArrow(GameTestHelper h, net.minecraft.EntityPlayer player, ItemStack bow, boolean burning) {
        var world = h.getLevel();
        Item.bow.onPlayerStoppedUsing(bow, world, player, 0);
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof net.minecraft.EntityArrow arrow && arrow.shootingEntity == player && !arrow.isDead) {
                h.assertTrue(arrow.isBurning() == burning, "Flame");
                arrow.setDead();
                return arrow.getDamage();
            }
        }
        throw new AssertionError("Missing arrow");
    }

    @TestHolder(value="enchantments",groups="enchantments")
    @GameTest @EmptyTemplate(floor=true)
    static void enchantments(GameTestHelper h) {
        var lookup = EnchantmentHelper.registries();
        var id = Identifier.parse("game_example:probe");
        var def = lookup.registryOrThrow(Registries.ENCHANTMENT).getValueOrThrow(id);
        var sword = new ItemStack(Item.swordIron);
        var book = new ItemStack(Item.enchantedBook);
        h.assertTrue(EnchantmentHelper.apply(lookup, book, id, 1), "Store enchantment on book");
        h.assertTrue(EnchantmentHelper.apply(lookup, sword, id, 1), "Apply to sword");
        h.assertTrue(!EnchantmentHelper.apply(lookup, new ItemStack(Item.ingotIron), id, 1), "Wrong item");
        var upgraded = EnchantmentHelper.mergeBook(lookup, sword, book, null);
        h.assertTrue(upgraded != null && upgraded.getEnchantmentLevel(lookup, id) == 2
                && sword.getEnchantmentLevel(lookup, id) == 1, "Anvil upgrade preview");
        var incompatible = new ItemStack(Item.swordIron);
        incompatible.addEnchantment(net.minecraft.Enchantment.sharpness, 1);
        h.assertTrue(!EnchantmentHelper.apply(lookup, incompatible, id, 1), "Native conflict");
        var random = new java.util.Random() {
            @Override public float nextFloat() { return 0.5F; }
            @Override public int nextInt(int bound) { return bound - 1; }
            @Override public long nextLong(long bound) { return 0; }
        };
        var plain = new ItemStack(Item.book);
        var marker = net.minecraft.core.component.DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT).build();
        ((net.minecraft.core.component.MutableDataComponentHolder)(Object)plain).set(marker, 42);
        var rolled = EnchantmentHelper.rollTable(lookup, plain, 3, random);
        h.assertTrue(rolled != null && ((net.minecraft.core.component.MutableDataComponentHolder)(Object)rolled)
                .getOrDefault(marker, 0) == 42, "Book component preservation");
        var mixed = EnchantmentHelper.rollTable(lookup, new ItemStack(Item.swordIron), 100, random);
        h.assertTrue(mixed != null && mixed.getEnchantmentLevel(lookup, id) == 3
                && mixed.getEnchantmentTagList() != null && mixed.getEnchantmentLevel(net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT.wrapAsHolder(net.minecraft.Enchantment.sharpness)) == 0,
                "Mixed rolls respect exclusions");
        h.assertTrue(rolled != null && rolled.getItem() == Item.enchantedBook
                && EnchantmentHelper.getDataEnchantments(rolled, true).level(id) == 3, "Table book");
        var player = h.makeMockPlayer();
        var grid = new net.minecraft.InventoryCrafting(player.inventoryContainer, 2, 2);
        grid.setInventorySlotContents(0, new ItemStack(Item.swordIron).setItemDamage(50));
        grid.setInventorySlotContents(1, new ItemStack(Item.swordIron).setItemDamage(50));
        var crafting = net.minecraft.CraftingManager.getInstance();
        h.assertTrue(crafting.findMatchingRecipe(grid, h.getLevel(), player) != null, "Native repair control");
        grid.setInventorySlotContents(1, sword.copy().setItemDamage(50));
        h.assertTrue(crafting.findMatchingRecipe(grid, h.getLevel(), player) == null, "Protect data enchantments during repair");
        var context = new EnchantmentContext(lookup, id, 2, h.getLevel(), upgraded,
                net.minecraft.world.entity.EquipmentSlot.MAINHAND, player, java.util.Optional.empty(), player.getRNG(),
                java.util.Optional.empty(), java.util.Optional.empty(), player);
        h.assertTrue(EnchantmentEffectComponents.process(def.effects(), EnchantmentEffectComponents.DAMAGE,
                context, 4) == 10, "Registered effect");
        h.setBlock(1, 1, 1, Block.anvil);
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        var anvil = new net.minecraft.ContainerRepair(player, pos.getX(), pos.getY(), pos.getZ());
        player.openContainer = anvil;
        anvil.getSlot(0).putStack(sword.copy());
        anvil.getSlot(1).putStack(book.copy());
        anvil.updateRepairOutput();
        var preview = anvil.getSlot(2).getStack();
        h.assertTrue(preview != null && preview.getEnchantmentLevel(lookup, id) == 2, "Anvil menu output");
        var nativeBook = Item.enchantedBook.getEnchantedItemStack(new net.minecraft.EnchantmentData(net.minecraft.Enchantment.sharpness, 1));
        anvil.getSlot(1).putStack(nativeBook);
        anvil.updateRepairOutput();
        h.assertTrue(anvil.getSlot(2).getStack() == null, "Native book conflict");
        anvil.getSlot(1).putStack(Item.enchantedBook.getEnchantedItemStack(
                new net.minecraft.EnchantmentData(net.minecraft.Enchantment.baneOfArthropods, 1)));
        anvil.updateRepairOutput();
        var combined = anvil.getSlot(2).getStack();
        h.assertTrue(combined != null && combined.getEnchantmentLevel(lookup, id) == 1
                && combined.getEnchantmentLevel(net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT.wrapAsHolder(net.minecraft.Enchantment.baneOfArthropods)) == 1, "Native book on data sword");
        var manager = h.getLevel().getMinecraftServer().getCommandManager();
        manager.executeCommand(player, "reload", true);
        h.assertTrue(EnchantmentHelper.registries() != lookup, "Full reload with an open anvil");
        anvil.detectAndSendChanges();
        h.assertTrue(anvil.getSlot(2).getStack() != combined && ItemStack.areItemStacksEqual(combined,
                anvil.getSlot(2).getStack()), "Rebuilt anvil preview after reload");
        anvil.slotClick(2, 0, 0, false, player);
        h.assertTrue(anvil.getSlot(0).getStack() == null && anvil.getSlot(1).getStack() == null
                && player.inventory.getItemStack() != null, "Take output and consume both inputs");
        player.inventory.setItemStack(null);
        player.openContainer = player.inventoryContainer;
        player.setHeldItemStack(new ItemStack(Item.swordIron));
        var commands = h.getLevel().getMinecraftServer().getCommandManager();
        h.assertTrue(commands.executeCommand(player, "enchant @s game_example:probe 2", true) == 1
                && player.getHeldItemStack().getEnchantmentLevel(lookup, id) == 2, "Data enchant command");
        player.setHeldItemStack(new ItemStack(Item.enchantedBook));
        h.assertTrue(commands.executeCommand(player, "enchant @s minecraft:sharpness 1", true) == 1
                && player.getHeldItemStack().getStoredEnchantmentTagList().tagCount() == 1
                && !player.getHeldItemStack().isItemEnchanted(), "Native book command");
        player.setHeldItemStack(upgraded);
        var victim = new net.minecraft.EntityZombie(h.getLevel());
        nested = new net.minecraft.EntityZombie(h.getLevel());
        nested.setHeldItemStack(upgraded.copy());
        int before = hits;
        defenses = 0;
        affected = null;
        victim.attackEntityFrom(new net.minecraft.Damage(net.minecraft.DamageSource.causePlayerDamage(player), 4));
        h.assertTrue(hits == before + 1, "Exactly one attack effect");
        h.assertTrue(defenses == 1, "Nested attack keeps the other entity's defense");
        h.assertTrue(affected == player, "Victim-side post_attack targets the attacker");
        var speed = player.getActivePotionEffect(net.minecraft.Potion.moveSpeed);
        h.assertTrue(speed != null && speed.getDuration() == 60 && speed.getAmplifier() == 1, "Post attack potion");
        affected = null;
        activated = retained = removed = 0;
        victim.setPosition(player.posX, player.posY, player.posZ);
        float baseHealth = victim.getMaxHealth();
        victim.setHeldItemStack(upgraded.copy());
        victim.onUpdate();
        victim.onUpdate();
        h.assertTrue(victim.getMaxHealth() == baseHealth + 5, "Passive and conditional modifiers apply once");
        var lower = new ItemStack(Item.swordIron);
        h.assertTrue(EnchantmentHelper.apply(lookup, lower, id, 1), "Create lower rank");
        victim.setHeldItemStack(lower);
        victim.onUpdate();
        h.assertTrue(victim.getMaxHealth() == baseHealth + 3, "Rank change replaces modifiers");
        victim.setHeldItemStack(null);
        victim.onUpdate();
        h.assertTrue(victim.getMaxHealth() == baseHealth, "Remove both modifiers on unequip");
        h.assertTrue(activated == 2 && retained == 1 && removed == 2, "Location activation and cleanup");
        h.setBlock(1, 1, 1, Block.enchantmentTable);
        var table = new net.minecraft.ContainerEnchantment(player, h.getLevel(), pos.getX(), pos.getY(), pos.getZ());
        player.openContainer = table;
        table.tableInventory.setInventorySlotContents(0, new ItemStack(Item.book));
        table.enchantLevels[0] = 3;
        // Make the first eligible data entry win independently of the vanilla weights.
        try {
            var field = net.minecraft.ContainerEnchantment.class.getDeclaredField("rand");
            field.setAccessible(true);
            field.set(table, random);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
        player.addExperience(1000);
        int xp = player.experience;
        h.assertTrue(table.enchantItem(player, 0)
                && EnchantmentHelper.getDataEnchantments(table.tableInventory.getStackInSlot(0), true).level(id) == 3
                && xp - player.experience == net.minecraft.Enchantment.getExperienceCost(3), "Table payment and output");
        player.openContainer = player.inventoryContainer;
        var output = new net.minecraft.data.PackOutput(java.nio.file.Path.of("generated"));
        var files = new java.util.HashMap<java.nio.file.Path, byte[]>();
        new net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider(output, lookup, java.util.Set.of("game_example"))
                .addEnchantments().run((path, bytes, hash) -> files.put(path, bytes)).join();
        var path = output.getOutputFolder().resolve("data/game_example/enchantment/probe.json");
        h.assertTrue(files.containsKey(path), "Enchantment data generation path");
        var json = com.google.gson.JsonParser.parseString(new String(files.get(path), java.nio.charset.StandardCharsets.UTF_8));
        var generated = EnchantmentDefinition.CODEC.parse(lookup.jsonOps(), json).getOrThrow();
        var entityEffect = EnchantmentEntityEffect.CODEC.parse(lookup.jsonOps(), com.google.gson.JsonParser.parseString("""
                {"type":"minecraft:all_of","effects":[
                  {"type":"minecraft:damage_entity","damage_type":"minecraft:magic","min_damage":3,"max_damage":3},
                  {"type":"minecraft:ignite","duration":2},
                  {"type":"minecraft:apply_impulse","direction":[0,1,0],"coordinate_scale":[1,2,1],"magnitude":1}
                ]}
                """)).getOrThrow();
        for (String invalid : java.util.List.of(
                "{\"type\":\"minecraft:apply_impulse\",\"direction\":[0,1],\"coordinate_scale\":[1,1,1],\"magnitude\":1}",
                "{\"type\":\"minecraft:play_sound\",\"sound\":[],\"volume\":1,\"pitch\":1}",
                "{\"type\":\"minecraft:damage_entity\",\"damage_type\":\"game_example:missing\",\"min_damage\":1,\"max_damage\":1}")) {
            h.assertTrue(EnchantmentEntityEffect.CODEC.parse(lookup.jsonOps(),
                    com.google.gson.JsonParser.parseString(invalid)).error().isPresent(), "Reject invalid effect " + invalid);
        }
        var dummy = new net.minecraft.EntityZombie(h.getLevel());
        float health = dummy.getHealth();
        dummy.rotationPitch = 0;
        player.setHeldItemStack(null);
        entityEffect.apply(context, dummy);
        h.assertTrue(dummy.getHealth() < health && dummy.isBurning(), "Damage and ignite affected entity");
        h.assertTrue(dummy.motionY >= 2 && dummy.velocityChanged, "Scaled impulse");
        var damage = generated.effects().get(EnchantmentEffectComponents.DAMAGE);
        h.assertTrue(damage.getFirst().effect().process(context, 4) == 7, "Built-in damage after data generation");
        h.assertTrue(EnchantmentEffectComponents.process(generated.effects(), EnchantmentEffectComponents.DAMAGE,
                context, 4) == 10, "Built-in and mod effects compose");
        var set = EnchantmentValueEffect.CODEC.parse(lookup.jsonOps(), com.google.gson.JsonParser.parseString("""
                {"type":"minecraft:set","value":{"type":"minecraft:lookup","values":[2,5],"fallback":1}}
                """)).getOrThrow();
        h.assertTrue(set.process(context, 99) == 5, "Set uses level-based value");
        h.assertTrue(EnchantmentValueEffect.CODEC.parse(lookup.jsonOps(), com.google.gson.JsonParser.parseString("""
                {"type":"minecraft:all_of","effects":[{"type":"minecraft:multiply","value":2}]}
                """)).error().isPresent(), "Nested multiply requires factor");
        h.succeed();
    }

    @TestHolder(value="fieldwork",groups="enchantments")
    @GameTest @EmptyTemplate(floor=true)
    static void fieldwork(GameTestHelper h) {
        var world = h.getLevel();
        var player = h.makeMockPlayer();
        var lookup = EnchantmentHelper.registries();
        var id = Identifier.parse("game_example:fieldwork");
        var tool = new ItemStack(Item.pickaxeIron);
        var bow = new ItemStack(Item.bow);
        h.assertTrue(EnchantmentHelper.apply(lookup, tool, id, 2) && EnchantmentHelper.apply(lookup, bow, id, 1),
                "Apply fieldwork enchantment");
        player.setHeldItemStack(tool);
        tool.tryDamageItem(net.minecraft.DamageSource.generic, 4, player);
        h.assertTrue(tool.getItemDamage() == 3, "Owner-aware wear applies once");
        tool.tryDamageItem(world, 1, false);
        h.assertTrue(tool.getItemDamage() == 3, "Direct wear can reach zero");

        h.setBlock(1, 1, 1, Block.oreCoal);
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        player.onGround = true;
        float before = player.getDamageVsBlock(x, y, z, true);
        player.tick();
        player.onGround = true;
        float after = player.getDamageVsBlock(x, y, z, true);
        h.assertTrue(before > 0 && after > before * 2, "Mining efficiency and break speed " + before + " -> " + after);
        h.assertTrue(player.harvest(pos), "Harvest coal");
        int xp = 0;
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof net.minecraft.EntityXPOrb orb && orb.getDistanceSq(x+.5, y+.5, z+.5) < 1) {
                xp += orb.getXpValue();
                orb.setDead();
            }
        }
        h.assertTrue(xp == 13, "Block experience " + xp);

        class Victim extends net.minecraft.EntityZombie {
            Victim() { super(h.getLevel()); }
            void simulateDeath() {
                attackingPlayer = player;
                recentlyHit = 40;
                onDeath(net.minecraft.DamageSource.causePlayerDamage(player));
                deathTime = 19;
                onDeathUpdate();
            }
        }
        var mob = new Victim();
        mob.setPosition(player.posX, player.posY, player.posZ);
        mob.setCurrentItemOrArmor(4, new ItemStack(Item.helmetIron));
        mob.setEquipmentDropChance(4, 0);
        mob.setHeldItemStack(tool.copy());
        mob.setEquipmentDropChance(0, 2);
        int[] reward = {-1};
        h.addTemporaryListener(net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent.class, event -> {
            if (event.getEntity() == mob) reward[0] = event.getDroppedExperience();
        });
        mob.simulateDeath();
        h.assertTrue(reward[0] == 11, "Killer experience " + reward[0]);
        h.assertTrue(mob.getCurrentItemOrArmor(4) == null, "Attacker modifies armor drop chance");
        h.assertTrue(mob.getHeldItemStack() != null, "Prevent equipment drop overrides guaranteed drop");

        player.setHeldItemStack(bow);
        var ammo = new ItemStack(Item.arrowFlint, 3);
        player.inventory.mainInventory[1] = ammo;
        Item.bow.onPlayerStoppedUsing(bow, world, player, 0);
        int arrows = 0;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof net.minecraft.EntityArrow arrow && arrow.shootingEntity == player) {
                arrows++;
                h.assertTrue(arrow.isBurning() && arrow.canBePickedUp == 2, "Spawn effect and non-recoverable arrows");
                min = Math.min(min, arrow.motionX);
                max = Math.max(max, arrow.motionX);
                arrow.setDead();
            }
        }
        h.assertTrue(ammo.stackSize == 3 && arrows == 3 && max > min, "Free multishot " + arrows + "/" + ammo.stackSize);
        var iron = new ItemStack(Item.arrowIron, 3);
        player.inventory.mainInventory[1] = iron;
        Item.bow.onPlayerStoppedUsing(bow, world, player, 0);
        h.assertTrue(iron.stackSize == 2, "Non-matching ammo pays once per volley");
        int recoverable = 0;
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof net.minecraft.EntityArrow arrow && !arrow.isDead && arrow.shootingEntity == player) {
                if (arrow.canBePickedUp == 1) recoverable++;
                arrow.setDead();
            }
        }
        h.assertTrue(recoverable == 1, "Only paid primary arrow can be picked up");
        h.succeed();
    }

    @TestHolder(value="harvest",groups="interaction")
    @GameTest @EmptyTemplate(floor=true)
    static void harvest(DynamicTest test) {
        test.onGameTest(h->{
            var player=h.makeMockPlayer();
            int[] breaks={0}, checks={0};
            h.addTemporaryListener(BreakBlockEvent.class,e->{
                if (e.getPlayer() != player) return;
                h.assertTrue(!e.shouldNotifyClient(),"Break notification must be opt-in");
                breaks[0]++;
            });
            h.addTemporaryListener(PlayerEvent.HarvestCheck.class,e->{
                if (e.getEntity() == player) {
                    checks[0]++;
                    e.setCanHarvest(false);
                }
            });
            h.addTemporaryListener(PlayerEvent.BreakSpeed.class,e->{
                if (e.getEntity() == player) e.setNewSpeed(256);
            });
            h.setBlock(0,0,0,Block.dirt);
            var pos=h.absolutePos(new BlockPos(0,0,0));
            h.assertTrue(player.getDamageVsBlock(pos.getX(),pos.getY(),pos.getZ(),true)==0.5f,"Break speed");
            h.assertTrue(player.harvest(pos) && breaks[0]==1 && checks[0]==1,"Expected one harvest event and check");
            h.succeed();
        });
    }

    @TestHolder(value="teleport_veto",groups="interaction")
    @GameTest
    static void teleportVeto(GameTestHelper h) {
        var player = h.makeMockPlayer();
        var commands = h.getLevel().getMinecraftServer().getCommandManager();
        double x = player.posX, y = player.posY, z = player.posZ;
        int[] calls = {0, 0};
        String input = "teleport 42 75 84 in minecraft:the_nether";
        h.addTemporaryListener(CommandEvent.class, e -> {
            if (e.getExecutionContext().getSender() != player) return;
            if (++calls[0] == 1) {
                e.setCanceled(true);
            } else if (e.getParseResults().commandString().equals("test_alias")) {
                h.assertTrue(e.getParseResults().isEmpty(), "Legacy root should be unresolved");
                e.setParseResults(e.getParseResults().reparse(input));
            }
        });
        h.addTemporaryListener(EntityTravelToDimensionEvent.class, e -> {
            if (e.getEntity() == player) {
                calls[1]++;
                e.setCanceled(true);
            }
        });
        h.assertTrue(commands.executeCommand(player, input, true) == 0 && calls[1] == 0, "Command veto");
        h.assertTrue(commands.executeCommand(player, input, true) == 0 && calls[0] == 2 && calls[1] == 1, "Travel veto");
        h.assertTrue(commands.executeCommand(player, "/test_alias", true) == 0 && calls[0] == 3 && calls[1] == 2,
                "Legacy root did not switch to the selected Brigadier parse exactly once");
        h.assertTrue(player.worldObj == h.getLevel() && player.posX == x && player.posY == y && player.posZ == z,
                "Canceled teleport moved the player");
        h.succeed();
    }

    private static boolean leaked;
    private static int runs;
    @TestHolder(value="retry_cleanup")
    @GameTest(timeoutTicks=3,attempts=2)
    static void retry(GameTestHelper h) {
        if(++runs==1) {
            h.addTemporaryListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Pre.class,e->{
                if(runs>1) leaked=true;
            });
            h.runAfterDelay(4,()->leaked=true);
        } else h.startSequence().thenIdle(1).thenExecute(()->h.assertTrue(!leaked,"Leaked callback")).thenSucceed();
    }

    @TestHolder("sequence")
    @GameTest @EmptyTemplate(floor=true)
    static void sequence(ExtendedGameTestHelper h) {
        var player = h.makeTickingMockServerPlayerInCorner(net.minecraft.EnumGameType.SURVIVAL);
        h.pulseRedstone(1, 0, 1, 2);
        h.startSequence(() -> player)
                .thenWaitUntil(2, p -> h.assertTrue(p.ticksExisted >= 2, "Player must tick"))
                .thenExecute(p -> h.assertBlock(new BlockPos(1, 0, 1), b -> b == null, "Pulse still active"))
                .thenMap(p -> p.ticksExisted)
                .thenIdle(2)
                .thenExecute(ticks -> h.assertValueEqual(player.ticksExisted, ticks + 2, "Tick delta"))
                .thenSucceed();
    }

    @TestHolder("costs")
    @GameTest @EmptyTemplate(floor=true)
    static void costs(GameTestHelper h) {
        var source = h.spawn(new net.minecraft.EntityCow(h.getLevel()), 0, 0, 0);
        var attributes = ((net.neoforged.neoforge.common.extensions.ILevelExtension) h.getLevel()).environmentAttributes();
        var settings = attributes.getValue(net.minecraft.world.attribute.EnvironmentAttributes.NATURAL_MOB_SPAWNS,
                net.minecraft.Vec3.createVectorHelper(source.posX, source.posY, source.posZ));
        var types = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
        var cost = settings.getMobSpawnCost(types.getValueOrThrow(Identifier.parse("minecraft:cow")));
        h.assertTrue(cost != null && cost.energyBudget() == 0.75 && cost.charge() == 1, "Biome spawn cost");
        h.assertTrue(settings.getMobSpawnCost(types.getValueOrThrow(Identifier.parse("minecraft:pig"))) == null, "Removed cost");
        var cow = new net.minecraft.EntityCow(h.getLevel());
        cow.setPosition(source.posX + 1, source.posY, source.posZ);
        h.assertTrue(!checkSpawnCosts(cow), "Near cow exceeds biome budget");
        cow.setPosition(source.posX + 2, source.posY, source.posZ);
        h.assertTrue(checkSpawnCosts(cow), "Distant cow fits biome budget");
        var pig = new net.minecraft.EntityPig(h.getLevel());
        pig.setPosition(source.posX, source.posY, source.posZ);
        h.assertTrue(checkSpawnCosts(pig), "Removed pig cost");

        var level = (net.neoforged.neoforge.common.extensions.ILevelExtension) h.getLevel();
        var provider = h.getLevel().getChunkProvider();
        int x = (int) Math.floor(source.posX), y = (int) Math.floor(source.posY), z = (int) Math.floor(source.posZ);
        var monsters = net.minecraft.EnumCreatureType.monster;
        var animals = net.minecraft.EnumCreatureType.animal;
        var before = provider.getPossibleCreatures(monsters, x, y, z);
        h.assertTrue(!before.isEmpty(), "Expected native monsters before timeline");
        level.bindTimelines(java.util.List.of(Identifier.parse("game_example:spawns")));
        try {
            var entries = provider.getPossibleCreatures(animals, x, y, z);
            h.assertTrue(entries.size() == 1 && entries.get(0) instanceof net.minecraft.SpawnListEntry spawn
                    && spawn.entityClass == net.minecraft.EntityPig.class && spawn.minGroupCount == 2
                    && spawn.maxGroupCount == 2, "Timeline did not replace native animals");
            h.assertTrue(provider.getPossibleCreatures(monsters, x, y, z).isEmpty(), "Explicitly empty monster list");
            cow.setPosition(source.posX + 1, source.posY, source.posZ);
            h.assertTrue(!checkSpawnCosts(cow), "Timeline lost inherited biome budget");
        } finally {
            level.bindTimelines(java.util.List.of());
        }
        h.assertTrue(provider.getPossibleCreatures(monsters, x, y, z).size() == before.size(), "Stale timeline list");
        h.succeed();
    }
}
