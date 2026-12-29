package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.CraftingPlan;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync;
import java.util.concurrent.atomic.AtomicLong;

/** One pending operation per crafting menu. No transaction survives a tick. */
public final class CraftingSession {
    public interface Access { CraftingSession highway$crafting(); }
    private record Pickup(SlotCrafting slot, CraftingPlan plan) {}
    private static final ScopedValue<Pickup> PICKUP = ScopedValue.newInstance();
    public static CraftingPlan pickup(SlotCrafting slot) {
        return PICKUP.isBound() && PICKUP.get().slot == slot ? PICKUP.get().plan : null;
    }
    private static final AtomicLong NEXT = new AtomicLong();
    public static final int START = 1, CANCEL = 2, FINISH = 3, ACCEPT = 4, DONE = 5, REJECT = 6;
    public record Message(int window, long request, long operation, int action, int ticks, int cost) implements CustomPacketPayload {
        static final Type<Message> ID = new Type<>(Identifier.parse("fish:crafting"));
        public Type<Message> type() { return ID; }
    }
    static void register(PayloadRegistrar registrar) {
        StreamCodec<StreamCodec.IO,Message> codec = StreamCodec.ofIO((out,m) -> {
            out.writeInt(m.window);
            out.writeLong(m.request);
            out.writeLong(m.operation);
            out.writeByte(m.action);
            out.writeInt(m.ticks);
            out.writeInt(m.cost);
        }, in -> new Message(in.readInt(),in.readLong(),in.readLong(),in.readUnsignedByte(),in.readInt(),in.readInt()));
        registrar.playBidirectional(Message.ID,codec,(msg,ctx) -> {
            if (ctx.player() instanceof ServerPlayer player && player.openContainer instanceof MITEContainerCrafting menu
                    && menu.windowId == msg.window) session(menu).receive(player,menu,msg);
        },(msg,ctx) -> {
            if (ctx.player().openContainer instanceof MITEContainerCrafting menu && menu.windowId == msg.window)
                Client.receive(menu,msg);
        });
    }
    private static CraftingSession session(MITEContainerCrafting menu) { return ((Access)menu).highway$crafting(); }
    private long request, operation, lastTick;
    public long operation() { return operation; }
    private int elapsed, confirmedTicks, confirmedCost;
    private boolean finished;
    private CraftingPlan plan;
    private World world;

    public void reset() {
        request = operation = elapsed = 0;
        finished = false;
        plan = null;
        world = null;
    }

    private void receive(ServerPlayer player, MITEContainerCrafting menu, Message msg) {
        if (msg.request <= 0) return;
        if (msg.action == START) {
            if (msg.request == request) return;
            if (request != 0) end(player,menu,REJECT);
            request = msg.request;
            operation = NEXT.incrementAndGet();
            world = player.worldObj;
            lastTick = world.getTotalWorldTime();
            menu.onCraftMatrixChanged(null);
            plan = CraftingPlan.menu(menu);
            if (!valid(player,menu) || plan.experience() > 0 && player.experience < plan.experience()) {
                end(player,menu,REJECT);
                return;
            }
            PacketDistributor.sendToPlayer(player,new Message(menu.windowId,request,operation,ACCEPT,plan.period(),plan.experience()));
        } else if (request == msg.request) {
            if (msg.action == CANCEL) reset();
            else if (msg.action == FINISH && operation == msg.operation) finished = true;
        }
    }

    private boolean valid(ServerPlayer player,MITEContainerCrafting menu) {
        return plan != null && player.isEntityAlive() && player.worldObj == world && player.openContainer == menu
                && !ReloadSync.waiting(player.playerNetServerHandler.netManager)
                && plan.matches(menu.craft_matrix) && plan.matchesResult(menu.getSlot(0).getStack());
    }

    public void tick(MITEContainerCrafting menu) {
        if (plan == null || !(menu.player instanceof ServerPlayer player)) return;
        if (!valid(player,menu)) {
            end(player,menu,REJECT);
            return;
        }
        long now = world.getTotalWorldTime();
        if (lastTick == now) return;
        lastTick = now;
        if (!player.hasFoodEnergy()) return;
        if (++elapsed < plan.period() || !finished && elapsed < plan.period()+600) return;
        var current = CraftingPlan.menu(menu);
        if (!finished || !plan.equivalent(current) || current.experience()>0 && player.experience<current.experience()) {
            end(player,menu,REJECT);
            return;
        }
        var slot = (SlotCrafting)menu.getSlot(0);
        slot.crafting_result = menu.current_crafting_result;
        plan = null;
        finished = false;
        ScopedValue.where(PICKUP,new Pickup(slot,current)).run(() -> slot.onPickupFromSlot(player,current.result()));
        if (current.experience()>0) player.addExperience(-current.experience());
        end(player,menu,DONE);
    }

    private void end(ServerPlayer player,MITEContainerCrafting menu,int action) {
        var reply = new Message(menu.windowId,request,operation,action,0,plan == null ? 0 : plan.experience());
        reset();
        if (player.openContainer != menu) return;
        menu.onCraftMatrixChanged(null);
        player.sendContainerToPlayer(menu);
        PacketDistributor.sendToPlayer(player,reply);
    }

    public static final class Client {
        private static void send(MITEContainerCrafting menu,CraftingSession state,int action) {
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                    new Message(menu.windowId,state.request,state.operation,action,0,0));
        }
        public static void tick(MITEContainerCrafting menu) {
            var player = (EntityClientPlayerMP)menu.player;
            var state = session(menu);
            if (!player.crafting_proceed) {
                if (state.request!=0) send(menu,state,CANCEL);
                state.reset();
            } else if (state.request==0) {
                state.request = NEXT.incrementAndGet();
                player.crafting_ticks = 0;
                send(menu,state,START);
            } else if (state.operation!=0) {
                player.crafting_period = state.confirmedTicks;
                player.crafting_experience_cost = state.confirmedCost;
                if (!state.finished && player.hasFoodEnergy() && ++player.crafting_ticks >= state.confirmedTicks) {
                    state.finished = true;
                    send(menu,state,FINISH);
                }
            }
        }
        private static void receive(MITEContainerCrafting menu,Message msg) {
            var state = session(menu);
            if (msg.request!=state.request) return;
            var player = (EntityClientPlayerMP)menu.player;
            if (msg.action==ACCEPT) {
                state.operation = msg.operation;
                state.confirmedTicks = player.crafting_period = msg.ticks;
                state.confirmedCost = player.crafting_experience_cost = msg.cost;
            } else if (msg.action==REJECT || msg.action==DONE && state.operation==msg.operation) {
                if (msg.action==REJECT || state.confirmedCost>0) player.crafting_proceed=false;
                player.crafting_ticks=0;
                state.reset();
            }
        }
    }
}
