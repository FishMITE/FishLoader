package example;

import net.minecraft.Block;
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
        bus.addListener(RegisterGameTestsEvent.class,e->e.registerTest(Identifier.parse("game_example:stone"),
            new TestData(GameTestTemplate.empty(3,3,3,true),40),h->{
                h.setBlock(1,1,1,Block.stone);
                h.startSequence().thenIdle(2).thenExecute(()->h.assertBlockPresent(Block.stone,1,1,1)).thenSucceed();
            }));
    }

    private static int hits, activated, retained, removed;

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
            if (context.target().isPresent()) hits++;
            return input + value.calculate(context.level()) * context.level();
        }
    }

    @TestHolder(value="enchantments",groups="enchantments")
    @GameTest @EmptyTemplate(floor=true)
    static void enchantments(GameTestHelper h) {
        var lookup = EnchantmentHelper.registries();
        var id = Identifier.parse("game_example:probe");
        var def = lookup.registryOrThrow(Registries.ENCHANTMENT_DEFINITION).getValueOrThrow(id);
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
        var rolled = EnchantmentHelper.rollTable(lookup, new ItemStack(Item.book), 3, new java.util.Random() {
            @Override public long nextLong(long bound) { return 0; }
        });
        h.assertTrue(rolled != null && rolled.getItem() == Item.enchantedBook
                && EnchantmentHelper.getDataEnchantments(rolled, true).level(id) == 3, "Table book");
        var player = h.makeMockPlayer();
        var context = new EnchantmentContext(lookup, id, 2, h.getLevel(), upgraded,
                net.minecraft.world.entity.EquipmentSlot.MAINHAND, player, java.util.Optional.empty(), player.getRNG());
        h.assertTrue(EnchantmentEffectComponents.process(def.effects(), EnchantmentEffectComponents.DAMAGE,
                context, 4) == 7, "Registered effect");
        h.setBlock(1, 1, 1, Block.anvil);
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        var anvil = new net.minecraft.ContainerRepair(player, pos.getX(), pos.getY(), pos.getZ());
        player.openContainer = anvil;
        anvil.getSlot(0).putStack(sword.copy());
        anvil.getSlot(1).putStack(book.copy());
        anvil.updateRepairOutput();
        var preview = anvil.getSlot(2).getStack();
        h.assertTrue(preview != null && preview.getEnchantmentLevel(lookup, id) == 2, "Anvil menu output");
        player.openContainer = player.inventoryContainer;
        player.setHeldItemStack(new ItemStack(Item.swordIron));
        var commands = h.getLevel().getMinecraftServer().getCommandManager();
        h.assertTrue(commands.executeCommand(player, "enchant @s game_example:probe 2", true) == 1
                && player.getHeldItemStack().getEnchantmentLevel(lookup, id) == 2, "Data enchant command");
        player.setHeldItemStack(upgraded);
        var victim = new net.minecraft.EntityZombie(h.getLevel());
        int before = hits;
        victim.attackEntityFrom(new net.minecraft.Damage(net.minecraft.DamageSource.causePlayerDamage(player), 4));
        h.assertTrue(hits == before + 1, "Exactly one attack effect");
        activated = retained = removed = 0;
        victim.setPosition(player.posX, player.posY, player.posZ);
        victim.setHeldItemStack(upgraded.copy());
        victim.onUpdate();
        victim.onUpdate();
        victim.setHeldItemStack(null);
        victim.onUpdate();
        h.assertTrue(activated == 1 && retained == 1 && removed == 1, "Location activation and cleanup");
        h.setBlock(1, 1, 1, Block.enchantmentTable);
        var table = new net.minecraft.ContainerEnchantment(player, h.getLevel(), pos.getX(), pos.getY(), pos.getZ());
        player.openContainer = table;
        table.tableInventory.setInventorySlotContents(0, new ItemStack(Item.book));
        table.enchantLevels[0] = 3;
        // Make the first eligible data entry win independently of the vanilla weights.
        try {
            var field = net.minecraft.ContainerEnchantment.class.getDeclaredField("rand");
            field.setAccessible(true);
            field.set(table, new java.util.Random() {
                @Override public long nextLong(long bound) { return 0; }
            });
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
        new net.neoforged.neoforge.data.DatapackBuiltinEntriesProvider(output, lookup, java.util.Set.of("game_example"))
                .addEnchantments().run(files::put).join();
        var path = output.root().resolve("data/game_example/fish/enchantment/probe.json");
        h.assertTrue(files.containsKey(path), "Enchantment data generation path");
        var json = com.google.gson.JsonParser.parseString(new String(files.get(path), java.nio.charset.StandardCharsets.UTF_8));
        var generated = EnchantmentDefinition.CODEC.parse(lookup.jsonOps(), json).getOrThrow();
        h.assertTrue(generated.effects().has(EnchantmentEffectComponents.DAMAGE), "Generated effect");
        h.succeed();
    }

    @TestHolder(value="harvest",groups="interaction")
    @GameTest @EmptyTemplate(floor=true)
    static void harvest(DynamicTest test) {
        test.onGameTest(h->{
            var player=h.makeMockPlayer();
            int[] breaks={0};
            h.addTemporaryListener(BreakBlockEvent.class,e->{ if(e.getPlayer()==player) breaks[0]++; });
            h.setBlock(0,0,0,Block.dirt);
            var pos=h.absolutePos(new BlockPos(0,0,0));
            h.assertTrue(player.harvest(pos) && breaks[0]==1,"Expected one harvest event");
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
        h.addTemporaryListener(CommandEvent.class, e -> {
            if (e.getSender() != player) return;
            if (++calls[0] == 1) {
                e.setResult(196);
                e.setCanceled(true);
            }
        });
        h.addTemporaryListener(EntityTravelToDimensionEvent.class, e -> {
            if (e.getEntity() == player) {
                calls[1]++;
                e.setCanceled(true);
            }
        });
        String input = "teleport 42 75 84 in minecraft:the_nether";
        h.assertTrue(commands.executeCommand(player, input, true) == 196 && calls[1] == 0, "Command veto");
        h.assertTrue(commands.executeCommand(player, input, true) == 0 && calls[0] == 2 && calls[1] == 1, "Travel veto");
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
}
