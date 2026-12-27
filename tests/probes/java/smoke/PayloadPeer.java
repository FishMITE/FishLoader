package smoke;

import net.fabricmc.api.ModInitializer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.moddedmite.fishloader.api.event.ModEvents;

/** A second mod with the same path as dimension_live:notice, missing on one client. */
public final class PayloadPeer implements ModInitializer {
    public record Notice(int value) implements CustomPacketPayload {
        public static final Type<Notice> TYPE = new Type<>(Identifier.parse("payload_peer:notice"));
        public Type<Notice> type() { return TYPE; }
    }

    private static boolean received;

    public void onInitialize() {
        if (Boolean.getBoolean("probe.observer")) return;
        ModEvents.get("payload_peer").addListener(RegisterPayloadHandlersEvent.class, event ->
                event.registrar("peer-1").optional().playToClient(Notice.TYPE,
                        ByteBufCodecs.VAR_INT.map(Notice::new, Notice::value), (message, context) -> {
                            if (received || message.value() != 721) throw new AssertionError("Invalid optional notice");
                            received = true;
                            System.out.println("Optional payload verified");
                        }));
    }
}
