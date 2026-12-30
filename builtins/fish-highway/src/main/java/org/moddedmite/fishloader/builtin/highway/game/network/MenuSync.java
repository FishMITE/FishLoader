package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.*;
import net.minecraft.world.inventory.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.io.IOException;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.resources.Identifier;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.MenuProvider;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.network.PacketDistributor;
import org.moddedmite.fishloader.builtin.highway.game.mixin.MenuPlayer;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import static net.minecraft.core.registries.BuiltInRegistries.MENU;

public final class MenuSync {
    private static final AtomicLong SERIAL = new AtomicLong();
    record Open(int id, long serial, Identifier key, String title, int slots, int count, byte[] extra) implements CustomPacketPayload {
        static final Type<Open> ID = new Type<>(Identifier.parse("fish:menu_open"));
        public Type<Open> type() { return ID; }
    }
    private record Data(int id, long serial, int[] values) implements CustomPacketPayload {
        static final Type<Data> ID = new Type<>(Identifier.parse("fish:menu_data"));
        public Type<Data> type() { return ID; }
    }
    private record Button(int id, long serial, int button) implements CustomPacketPayload {
        static final Type<Button> ID = new Type<>(Identifier.parse("fish:menu_button"));
        public Type<Button> type() { return ID; }
    }

    private static int checked(int value, int max) throws IOException {
        if (value < 0 || value > max) throw new IOException("Invalid menu field " + value);
        return value;
    }

    static void register(PayloadRegistrar registrar) {
        if (MENU.keySet().isEmpty()) return;
        StreamCodec<StreamCodec.IO, Open> open = StreamCodec.ofIO((out, msg) -> {
            out.writeInt(msg.id);
            out.writeLong(msg.serial);
            out.writeUTF(msg.key.toString());
            out.writeUTF(msg.title);
            out.writeInt(msg.slots);
            out.writeInt(msg.count);
            out.writeInt(msg.extra.length);
            out.write(msg.extra);
        }, in -> {
            int id = checked(in.readInt(), 100);
            long serial = in.readLong();
            var key = Identifier.parse(in.readUTF());
            String title = in.readUTF();
            checked(title.getBytes(java.nio.charset.StandardCharsets.UTF_8).length, 512);
            int slots = checked(in.readInt(), 256), count = checked(in.readInt(), 256);
            byte[] bytes = new byte[checked(in.readInt(), 8192)];
            in.readFully(bytes);
            if (id == 0) throw new IOException("Inventory window");
            return new Open(id, serial, key, title, slots, count, bytes);
        });
        registrar.playToClient(Open.ID, open, (msg, ctx) -> Client.install(msg, MENU.getValue(msg.key), ctx.connectionType()));
        StreamCodec<StreamCodec.IO, Data> data = StreamCodec.ofIO((out, msg) -> {
            out.writeInt(msg.id);
            out.writeLong(msg.serial);
            out.writeInt(msg.values.length / 2);
            for (int value : msg.values) out.writeInt(value);
        }, in -> {
            int id = in.readInt();
            long serial = in.readLong();
            int[] values = new int[checked(in.readInt(), 256) * 2];
            for (int j = 0; j < values.length; j++) values[j] = in.readInt();
            return new Data(id, serial, values);
        });
        registrar.playToClient(Data.ID, data, (msg, ctx) -> {
            if (!(ctx.player().openContainer instanceof AbstractContainerMenu menu)
                    || menu.windowId != msg.id || menu.sequence() != msg.serial) return;
            var seen = new BitSet();
            for (int j = 0; j < msg.values.length; j += 2) {
                int index = Objects.checkIndex(msg.values[j], menu.dataCount());
                if (seen.get(index)) throw new IllegalArgumentException("Duplicate menu index");
                seen.set(index);
            }
            for (int j = 0; j < msg.values.length; j += 2) menu.setData(msg.values[j], msg.values[j + 1]);
        });
        StreamCodec<StreamCodec.IO, Button> buttons = StreamCodec.ofIO((out, msg) -> {
            out.writeInt(msg.id);
            out.writeLong(msg.serial);
            out.writeInt(msg.button);
        }, in -> new Button(in.readInt(), in.readLong(), in.readInt()));
        registrar.playToServer(Button.ID, buttons, (msg, ctx) -> {
            var viewer = ctx.player();
            if (viewer.openContainer instanceof AbstractContainerMenu menu && menu.windowId == msg.id
                    && menu.sequence() == msg.serial && msg.button >= 0 && menu.isPlayerNotUsingContainer(viewer)
                    && menu.canInteractWith(viewer) && menu.clickMenuButton(viewer, msg.button)
                    && viewer.openContainer == menu) menu.detectAndSendChanges();
        });
    }

    public static void update(ServerPlayer viewer, AbstractContainerMenu menu, int[] delta) {
        PacketDistributor.sendToPlayer(viewer, new Data(menu.windowId, menu.sequence(), delta));
    }

    public static void button(AbstractContainerMenu menu, int id) {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new Button(menu.windowId, menu.sequence(), id));
    }

    public static OptionalInt open(ServerPlayer viewer, MenuProvider provider) {
        org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.requireServerThread();
        var session = PayloadSession.of(viewer.playerNetServerHandler.getNetManager());
        if (provider == null || !session.hasChannel(Open.ID.id()))
            return OptionalInt.empty();
        if (viewer.worldObj.provider instanceof org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.Provider) {
            if (!session.hasAppliedColumn(viewer.dimension,viewer.getBlockPosX()>>4,viewer.getBlockPosZ()>>4))
                return OptionalInt.empty();
            if (provider instanceof TileEntity tile && (tile.getWorldObj()!=viewer.worldObj
                    || !session.hasAppliedColumn(viewer.dimension,tile.xCoord>>4,tile.zCoord>>4)))
                return OptionalInt.empty();
        }
        var counter = (MenuPlayer)(Object)viewer;
        counter.highway$next();
        int id = counter.highway$id();
        var menu = provider.createMenu(id, viewer.inventory, viewer);
        if (menu == null || !menu.canInteractWith(viewer)) return OptionalInt.empty();
        var key = MENU.getResourceKeyOrThrow(menu.getType()).identifier();
        var bytes = new ByteArrayOutputStream();
        try {
            provider.writeClientSideData(viewer, menu, new RegistryFriendlyByteBuf(
                    new DataOutputStream(bytes), HighwayResourceReload.currentRegistries(), session.connectionType()));
        } catch (IOException e) { throw new UncheckedIOException(e); }
        String title = provider.getDisplayName();
        if (menu.windowId != id || menu.containerId != id || menu.inventorySlots.size() > 256
                || bytes.size() > 8192 || (!menu.getType().extended() && bytes.size() != 0)
                || title.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 512)
            throw new IllegalArgumentException("Invalid menu " + key);
        menu.bindWindow(SERIAL.incrementAndGet());
        if (viewer.openContainer != viewer.inventoryContainer) {
            if (provider.shouldTriggerClientSideContainerClosingOnOpen()) viewer.closeScreen();
            else viewer.closeContainer();
        }
        PacketDistributor.sendToPlayer(viewer, new Open(id, menu.sequence(), key, title,
                menu.inventorySlots.size(), menu.dataCount(), bytes.toByteArray()));
        viewer.openContainer = menu;
        menu.addCraftingToCrafters(viewer);
        return OptionalInt.of(id);
    }

    private static final class Client {
        static <M extends AbstractContainerMenu> void install(Open msg, MenuType<M> type, ConnectionType connectionType) {
            var mc = Minecraft.getMinecraft();
            var viewer = mc.thePlayer;
            var input = new ByteArrayInputStream(msg.extra);
            M menu;
            try {
                menu = type.create(msg.id, viewer.inventory, new RegistryFriendlyByteBuf(
                        new DataInputStream(input), HighwayResourceReload.clientRegistries(), connectionType));
            } catch (IOException e) { throw new UncheckedIOException(e); }
            if (menu.containerId != msg.id || menu.player != viewer || menu.windowId != msg.id || menu.getType() != type || input.available() != 0
                    || menu.inventorySlots.size() != msg.slots || menu.dataCount() != msg.count)
                throw new IllegalArgumentException("Menu layout mismatch " + msg.key);
            menu.bindWindow(msg.serial);
            var screen = net.minecraft.client.gui.screens.MenuScreens.getConstructor(type).create(menu, viewer.inventory, msg.title);
            if (screen.inventorySlots != menu) throw new IllegalArgumentException("Wrong screen " + msg.key);
            mc.displayGuiScreen(screen);
            if (!(mc.currentScreen instanceof GuiContainer gui) || gui.inventorySlots != menu || viewer.openContainer != menu) {
                if (viewer.openContainer == menu) viewer.openContainer = viewer.inventoryContainer;
                viewer.sendQueue.addToSendQueue(new Packet101CloseWindow(msg.id));
            }
        }
    }
}
