package smoke.live;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Shadow;
import org.moddedmite.fishloader.builtin.highway.game.BlockItemState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.io.IOException;
import java.nio.file.Files;
import static smoke.HighwayLive.*;

@Mixin(Minecraft.class)
public class LiveClient {
    @Shadow private void clickMiddleMouseButton() { throw new AssertionError(); }
    private BlockPos livePos;

    @Inject(method = "runTick", at = @At("RETURN"))
    private void observeLamp(CallbackInfo ci) throws IOException {
        var mc = (Minecraft) (Object) this;
        if (mc.theWorld == null || !Files.exists(DIR.resolve("pos"))) return;
        if (mc.thePlayer == null) return;
        if (!Files.exists(DIR.resolve("initial-components")) && matches(mc.thePlayer.inventory, 3)) {
            Files.createFile(DIR.resolve("initial-components"));
            System.out.println("Live split components verified");
        }
        if (livePos == null) {
            var xyz = Files.readString(DIR.resolve("pos")).split(" ");
            if (xyz.length != 3) return;
            livePos = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
        }
        var state = ((WorldBlockStateAccess) (Object) mc.theWorld).getBlockState(livePos);
        if (state.getBlock() != lamp) return;
        if (!state.is(LAMPS)) throw new AssertionError("Missing client lamp tag");
        int color = state.getValue(COLOR);
        if (color == 3 && state.metadata() == 1 && !Files.exists(DIR.resolve("seen"))) Files.createFile(DIR.resolve("seen"));
        if (color == 23 && state.metadata() == 1 && !Files.exists(DIR.resolve("colored"))) Files.createFile(DIR.resolve("colored"));
        if (color == 23 && state.metadata() == 6) {
            if (!Files.exists(DIR.resolve("picked"))) {
                int x = livePos.getX(), y = livePos.getY(), z = livePos.getZ();
                var previous = mc.objectMouseOver;
                var forms = new java.util.ArrayList<ItemStack>();
                var lampItem = org.moddedmite.fishloader.builtin.highway.game.Highway.getBlockItem(lamp).orElseThrow();
                lampItem.getSubItems(lampItem.itemID, CreativeTabs.tabBlock, forms);
                if (forms.isEmpty() || !(forms.getFirst().getItem() instanceof ItemBlock item) || item.getBlock() != lamp)
                    throw new AssertionError("Creative tab");
                boolean creative = mc.thePlayer.capabilities.isCreativeMode;
                mc.thePlayer.capabilities.isCreativeMode = true;
                mc.objectMouseOver = new RaycastCollision(new Raycast(mc.theWorld), x, y, z, EnumFace.TOP,
                        Vec3.createVectorHelper(x + .5, y + 1, z + .5));
                clickMiddleMouseButton();
                mc.thePlayer.capabilities.isCreativeMode = creative;
                mc.objectMouseOver = previous;
                var stack = mc.thePlayer.inventory.getCurrentItemStack();
                if (stack == null || BlockItemState.restore(lamp, stack, 0).getValue(COLOR) != 23)
                    throw new AssertionError("Pick");
                Files.createFile(DIR.resolve("picked"));
            }
            if (!Files.exists(DIR.resolve("placed")) || !Files.exists(DIR.resolve("sampled"))) return;
            if (renderedColor != 23) {
                // Also exercise the world lookup when the lamp is outside the camera frustum.
                if (lamp.getBlockTexture(mc.theWorld, livePos.getX(), livePos.getY(), livePos.getZ(), 1)
                        != Block.cloth.getIcon(1, 7)) throw new AssertionError("Texture");
                System.out.println("Live direct texture lookup");
            } else System.out.println("Live renderer read color 23");
            if (!matches(mc.thePlayer.inventory, 7)) return;
            System.out.println("Live components verified");
            boolean enabled = net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(
                    mc.getNetHandler().getNetManager(), net.minecraft.resources.Identifier.parse("fish:datamaps"));
            if (enabled == Boolean.getBoolean("probe.legacyPayload")) throw new AssertionError("Wrong payload mode");
            if (!enabled) System.out.println("Live legacy payload fallback verified");
            System.out.println("Live lamp verified");
            mc.theWorld.sendQuittingDisconnectingPacket();
            mc.shutdown();
        }
    }
}
