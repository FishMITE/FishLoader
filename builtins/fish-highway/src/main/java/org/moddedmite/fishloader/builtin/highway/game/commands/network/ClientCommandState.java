package org.moddedmite.fishloader.builtin.highway.game.commands.network;

import org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender;
import com.mojang.brigadier.suggestion.Suggestions;
import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;

/** Per-connection client command state: synced SuggestionBox and async server-suggestion futures. */
public final class ClientCommandState {
    public interface Holder {
        ClientCommandState fish$commandState();
    }

    private final CommandPayloadCodec.TreeAssembler assembler = new CommandPayloadCodec.TreeAssembler();
    private volatile SuggestionBox suggestionBox = SuggestionBox.EMPTY;
    private int pendingTransactionId = -1;
    @Nullable private CompletableFuture<Suggestions> pendingSuggestions;
    @Nullable private Consumer<SuggestionBox> onTreeUpdated;
    private volatile UnaryOperator<SuggestionBox> treeTransform = UnaryOperator.identity();

    public SuggestionBox suggestionBox() {
        return this.suggestionBox;
    }

    public void setSuggestionBox(SuggestionBox suggestionBox) {
        this.suggestionBox = suggestionBox != null ? suggestionBox : SuggestionBox.EMPTY;
    }

    public void setTreeTransform(@Nullable UnaryOperator<SuggestionBox> transform) {
        this.treeTransform = transform != null ? transform : UnaryOperator.identity();
    }

    public void setOnTreeUpdated(@Nullable Consumer<SuggestionBox> listener) {
        this.onTreeUpdated = listener;
    }

    public synchronized CompletableFuture<Suggestions> requestSuggestions(
            String command,
            Consumer<Packet250CustomPayload> sender
    ) {
        if (this.pendingSuggestions != null) {
            this.pendingSuggestions.cancel(false);
        }
        int id = ++this.pendingTransactionId;
        CompletableFuture<Suggestions> future = new CompletableFuture<>();
        this.pendingSuggestions = future;
        try {
            sender.accept(CommandPayloadCodec.encodeSuggestionRequest(new ServerboundCommandSuggestionPacket(id, command)));
        } catch (IOException e) {
            future.complete(Suggestions.empty().join());
        }
        return future;
    }

    public boolean receive(Packet250CustomPayload packet) {
        if (CommandPayloadCodec.CHANNEL_COMMANDS.equals(packet.channel) || BuiltinPayloadSender.TREE.equals(packet.channel)) {
            try {
                Optional<ClientboundCommandsPacket> tree = BuiltinPayloadSender.TREE.equals(packet.channel)
                        ? Optional.of(CommandPayloadCodec.gzipDecode(packet.data, ClientboundCommandsPacket.STREAM_CODEC))
                        : this.assembler.accept(packet);
                if (tree.isPresent()) {
                    SuggestionBox box = this.treeTransform.apply(SuggestionBox.fromPacket(tree.get()));
                    this.suggestionBox = box;
                    Consumer<SuggestionBox> listener = this.onTreeUpdated;
                    if (listener != null) listener.accept(box);
                }
            } catch (IOException | RuntimeException ignored) {
            }
            return true;
        }
        if (CommandPayloadCodec.CHANNEL_SUGGEST_RES.equals(packet.channel)) {
            try {
                ClientboundCommandSuggestionsPacket response = CommandPayloadCodec.decodeSuggestionResponse(packet);
                completeSuggestions(response);
            } catch (IOException | RuntimeException ignored) {
            }
            return true;
        }
        return false;
    }

    public synchronized void completeSuggestions(ClientboundCommandSuggestionsPacket packet) {
        if (packet.id() == this.pendingTransactionId && this.pendingSuggestions != null) {
            this.pendingSuggestions.complete(packet.toSuggestions());
            this.pendingSuggestions = null;
        }
    }
}
