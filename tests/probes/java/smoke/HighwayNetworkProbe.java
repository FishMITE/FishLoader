package smoke;

import net.minecraft.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryLayout;

import java.io.*;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;

public final class HighwayNetworkProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.HighwayNetworkProbe$Target", args, "server".equals(args[0]));
    }

    private static final class Ore extends Block {
        Ore() { super(Material.stone, new BlockConstants()); }
        Ore(int slot) { super(slot, Material.stone, new BlockConstants()); }
    }

    private static final class Pick extends ItemPickaxe {
        Pick(int slot) { super(slot - 256, Material.iron); }
    }

    public static final class Target {
        public static void main(String[] args) throws Exception {
            boolean server = args[0].equals("server");
            if (server) ModEntrypoints.initializeServer();
            else ModEntrypoints.initializeClient();
            StatList.nopInit();
            var first = Highway.registerBlock(Identifier.parse(server ? "probe:copper" : "probe:tin"), Ore::new);
            var second = Highway.registerBlock(Identifier.parse(server ? "probe:tin" : "probe:copper"), Ore::new);
            var ore = server ? first : second;
            Registry.register(BuiltInRegistries.BLOCK, "probe:high", new Ore(server ? 4095 : 1024));
            var pick = Registry.register(BuiltInRegistries.ITEM, "probe:pick", new Pick(server ? 5000 : 5001));
            Registry.register(BuiltInRegistries.ITEM, "probe:arrow", new ItemArrow((server ? 5001 : 5000) - 256, Material.iron));
            var award = new Achievement(server ? 400 : 401, "probe:network", 0, 0, pick, null).registerAchievement();
            BuiltInRegistries.freeze();
            var dir = Path.of(args[1]);
            var hello = RegistryHandshake.of(Packet.class);
            var wire = dir.resolve("play.bin");
            if (server) {
                Files.writeString(dir.resolve("hello"), hello.signature());
                try (var out = new DataOutputStream(Files.newOutputStream(wire))) {
                    out.writeInt(ore.blockID);
                    var awards = new HashMap<Achievement, WorldAchievement>();
                    awards.put(award, new WorldAchievement(award, "Alex", 9));
                    Packet.writePacket(new Packet1Login(7, WorldType.DEFAULT, EnumGameType.SURVIVAL, false, 0,
                            1, 128, 8, (byte) 0, awards, 196, 196, false, 1L, 2L), out);
                    Packet.writePacket(new Packet103SetSlot(1, 2, new ItemStack(pick)), out);
                    Packet.writePacket(new Packet103SetSlot(1, 3, new ItemStack(ore)), out);
                    Packet.writePacket(new Packet103SetSlot(1, 4, null), out);
                    var change = new Packet53BlockChange();
                    change.type = ore.blockID;
                    change.metadata = 11;
                    Packet.writePacket(change, out);
                    var arrow = new Packet23VehicleSpawn();
                    arrow.type = 60;
                    arrow.throwerEntityId = 1;
                    arrow.arrow_item_id = 5001;
                    arrow.arrow_in_tile = ore.blockID;
                    arrow.arrow_in_data = 12;
                    Packet.writePacket(arrow, out);
                    Packet.writePacket(new Packet91PlayerStat(StatList.mineBlockStatArray[ore.blockID], 37), out);
                    Packet.writePacket(new Packet93WorldAchievement(award, "Alex", 9), out);
                    out.writeInt(196);
                }
            } else {
                var sig = Files.readString(dir.resolve("hello"));
                check(hello.accepts(List.of("FishModLoader", sig)) && !hello.accepts(List.of(sig, sig))
                        && !hello.accepts(List.of("FishModLoader")) && !hello.accepts(List.of(sig + "0")), "Handshake");
                var connection = new RegistryConnection();
                try (var socket = new Socket(); var in = new DataInputStream(Files.newInputStream(wire))) {
                    int remote = in.readInt();
                    check(remote == first.blockID && remote != ore.blockID, "Expected swapped slots");
                    var login = (Packet1Login) connection.read(null, in, socket);
                    check(login.achievements.containsKey(award), "Login achievement");
                    var stack = (Packet103SetSlot) connection.read(null, in, socket);
                    check(stack.myItemStack.getItem() == pick, "Damageable item");
                    var form = (Packet103SetSlot) connection.read(null, in, socket);
                    check(form.myItemStack.itemID == ore.blockID, "Block item");
                    check(((Packet103SetSlot) connection.read(null, in, socket)).myItemStack == null, "Empty slot");
                    var change = (Packet53BlockChange) connection.read(null, in, socket);
                    check(change.type == ore.blockID && change.metadata == 11, "Block change");
                    var arrow = (Packet23VehicleSpawn) connection.read(null, in, socket);
                    check(arrow.arrow_item_id == 5000 && arrow.arrow_in_tile == ore.blockID && arrow.arrow_in_data == 12,
                            "Arrow spawn");
                    var stat = (Packet91PlayerStat) connection.read(null, in, socket);
                    var bytes = new ByteArrayOutputStream();
                    stat.writePacketData(new DataOutputStream(bytes));
                    var statData = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
                    check(statData.readInt() == StatList.mineBlockStatArray[ore.blockID].statId && statData.readInt() == 37,
                            "Mined statistic");
                    var won = (Packet93WorldAchievement) connection.read(null, in, socket);
                    check(won.achievement == award && won.day == 9 && in.readInt() == 196 && in.read() == -1, "Packet framing");
                    connection.process(new Packet53BlockChange() {
                        @Override public void processPacket(NetHandler unused) {
                            var ids = RegistryConnection.ids();
                            var section = new ExtendedBlockStorage(0, true);
                            section.setExtBlockID(0, 0, 0, remote);
                            section.setExtBlockID(1, 0, 0, 4095);
                            ids.section(section);
                            check(section.getExtBlockID(0, 0, 0) == ore.blockID
                                    && section.getExtBlockID(1, 0, 0) == 1024, "Chunk nibbles");
                            byte[] data = {2, 3, 4, (byte) (remote >>> 8), (byte) remote, 13};
                            int[] received = new int[2];
                            ids.changes(data, 1, 0, 0, (x, y, z, id, meta) -> {
                                received[0] = id;
                                received[1] = meta;
                            });
                            check(received[0] == ore.blockID && received[1] == 13 && data[4] == (byte) remote, "Packet97");
                        }
                    }, null);
                    check(RegistryConnection.ids().block(remote) == remote, "Leaked packet scope");
                    check(reply(connection, stack.myItemStack) == 5000 && stack.myItemStack.itemID == 5001,
                            "Outgoing item");
                    check(reply(new RegistryConnection(), stack.myItemStack) == 5001, "Leaked connection");
                }
                var layout = new ByteArrayOutputStream();
                RegistryLayout.local().write(new DataOutputStream(layout));
                byte[] bad = layout.toByteArray();
                check(bad.length == RegistryLayout.local().size(), "Layout size");
                bad[4] ^= 1;
                reject(bad);
                bad[4] ^= 1;
                bad[36] = bad[37] = 0;
                reject(bad);
            }
            System.out.println("Highway network " + args[0] + " verified");
        }

        private static int reply(RegistryConnection connection, ItemStack stack) throws IOException {
            var bytes = new ByteArrayOutputStream();
            connection.write(new Packet107CreativeSetSlot(3, stack), new DataOutputStream(bytes));
            var in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
            check(in.readUnsignedByte() == 107 && in.readShort() == 3, "Outgoing packet");
            return in.readShort();
        }

        private static void reject(byte[] data) {
            try {
                RegistryLayout.local().read(new DataInputStream(new ByteArrayInputStream(data)));
            } catch (IOException expected) {
                return;
            }
            throw new AssertionError("Invalid login accepted");
        }

        private static void check(boolean ok, String message) {
            if (!ok) throw new AssertionError(message);
        }
    }
}
