package smoke.live;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.BlockItemState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.nio.file.Files;
import java.io.IOException;
import static smoke.HighwayLive.*;

@Mixin(MinecraftServer.class)
public class LiveServer {
    private long liveStart, liveTotal;
    private int liveTicks;
    private boolean liveReloadChecked;
    private BlockPos livePos;

    @Inject(method = "tick", at = @At("HEAD"))
    private void startSample(CallbackInfo ci) { liveStart = System.nanoTime(); }

    @Inject(method = "tick", at = @At("RETURN"))
    private void endSample(CallbackInfo ci) throws IOException {
        var server = (MinecraftServer) (Object) this;
        if (Files.exists(DIR.resolve("stop"))) { server.initiateShutdown(); return; }
        if (Boolean.getBoolean("probe.reload") && !liveReloadChecked) {
            var xyz = Files.readString(DIR.resolve("pos")).split(" ");
            var pos = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
            var world = (WorldBlockStateAccess) (Object) server.worldServers[0];
            var state = world.getBlockState(pos);
            if (state.getBlock() != lamp || !state.is(LAMPS) || state.metadata() != 6 || state.getValue(COLOR) != 23
                    || world.getBlockState(pos.above()).getBlock() != Block.stone)
                throw new AssertionError("Reload failed at " + pos);
            System.out.println("Live reload verified");
            livePos = pos;
            liveReloadChecked = true;
            return;
        }
        var players = server.getConfigurationManager().playerEntityList;
        if (players.isEmpty()) return;
        var player = (EntityPlayer) players.get(0);
        if (liveReloadChecked) {
            if (!matches(player.inventory, 7)) throw new AssertionError("Lost components across server restart");
            if (liveTicks++ == 0) System.out.println("Live persisted components verified");
            return;
        }
        liveTotal += System.nanoTime() - liveStart;
        if (++liveTicks % 40 == 0) {
            System.out.println("Live 40 ticks MSPT=" + liveTotal / 40e6);
            liveTotal = 0;
            if (liveTicks == 80) Files.createFile(DIR.resolve("sampled"));
        }
        var world = (WorldBlockStateAccess) player.worldObj;
        if (livePos != null && Files.exists(DIR.resolve("initial-components"))
                && !Files.exists(DIR.resolve("updated-components"))) {
            if (!matches(player.inventory, 3)) throw new AssertionError("Initial components");
            player.inventory.getStackInSlot(12).set(LEVEL, 7);
            Files.createFile(DIR.resolve("updated-components"));
            System.out.println("Live component-only change sent");
        }
        if (livePos == null) {
            var stack = new ItemStack(chip, 6);
            stack.set(OWNER, "铜片");
            stack.set(LEVEL, 3);
            player.inventory.setInventorySlotContents(12, stack);
            var part = player.inventory.decrStackSize(12, 2);
            part.remove(LEVEL);
            player.inventory.setInventorySlotContents(13, part);
            if (!matches(player.inventory, 3)) throw new AssertionError("Inventory split");
            int x = (int) player.posX + 2, y = (int) player.posY + 1, z = (int) player.posZ;
            livePos = new BlockPos(x, y, z);
            world.setBlock(livePos, BlockState.of(lamp, 1).setValue(COLOR, 3), 3);
            Files.writeString(DIR.resolve("pos"), x + " " + y + " " + z);
            System.out.println("Live placed " + livePos);
        } else if (Files.exists(DIR.resolve("picked")) && !Files.exists(DIR.resolve("placed"))) {
            int x = livePos.getX(), y = livePos.getY() + 1, z = livePos.getZ();
            var level = player.worldObj;
            world.setBlock(livePos.above(), BlockState.of(lamp, 0).setValue(COLOR, 23), 3);
            level.destroyBlock(new BlockBreakInfo(level, x, y, z), true);
            for (Object entity : level.loadedEntityList) {
                if (!(entity instanceof EntityItem drop)) continue;
                var stack = drop.getEntityItem();
                if (!(stack.getItem() instanceof ItemBlock form) || form.getBlock() != lamp) continue;
                if (BlockItemState.restore(lamp, stack, 0).getValue(COLOR) != 23) throw new AssertionError("Drop");
                drop.setDead();
                player.inventory.setInventorySlotContents(player.inventory.currentItem, stack);
                if (!lamp.tryPlaceFromHeldItem(x, y, z, EnumFace.TOP, stack, player, .5f, 1, .5f, false, false)
                        || world.getBlockState(livePos.above()).getValue(COLOR) != 23) throw new AssertionError("Place");
                world.setBlock(livePos.above(), BlockState.of(Block.stone, 0), 3);
                if (!world.getBlockState(livePos.above()).equals(BlockState.of(Block.stone, 0)))
                    throw new AssertionError("Stone");
                Files.createFile(DIR.resolve("placed"));
                System.out.println("Live drop, placement and replacement verified");
                return;
            }
            throw new AssertionError("Missing lamp drop");
        } else if (Files.exists(DIR.resolve("seen"))) {
            var state = world.getBlockState(livePos);
            if (state.getValue(COLOR) == 3) world.setBlock(livePos, state.setValue(COLOR, 23), 3);
            else if (state.metadata() == 1 && Files.exists(DIR.resolve("colored")))
                world.setBlock(livePos, BlockState.of(lamp, 6).setValue(COLOR, 23), 3);
        }
    }
}
