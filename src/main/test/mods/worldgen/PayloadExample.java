package example;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.moddedmite.fishloader.api.event.ModEvents;

/** Public API only. Zero or positive values are requests, negative values are replies. */
public record PayloadExample(int sequence) implements CustomPacketPayload {
    public static final Type<PayloadExample> TYPE = new Type<>(Identifier.parse("worldgen_example:ping"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PayloadExample> CODEC =
            StreamCodec.composite(ByteBufCodecs.IO_VAR_INT, PayloadExample::sequence, PayloadExample::new);

    public Type<PayloadExample> type() { return TYPE; }

    static void register() {
        ModEvents.get("worldgen_example").addListener(RegisterPayloadHandlersEvent.class, event ->
                event.registrar("1").playBidirectional(TYPE, CODEC, (request, context) -> {
                    if (request.sequence >= 0) context.reply(new PayloadExample(~request.sequence));
                }, (response, context) -> {
                    if (response.sequence >= 0) throw new IllegalArgumentException("Invalid reply");
                    System.out.println("Pong " + ~response.sequence);
                }));
    }

    public static void ping(int sequence) {
        ClientPacketDistributor.sendToServer(new PayloadExample(sequence));
    }
}
