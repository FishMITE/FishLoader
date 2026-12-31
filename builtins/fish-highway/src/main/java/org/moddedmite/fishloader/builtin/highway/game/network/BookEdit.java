package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import java.util.*;
import net.minecraft.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.*;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import static net.minecraft.core.component.DataComponents.*;

/** One bounded draft per connection. Only the final part can modify the inventory. */
public record BookEdit(int slot, int offset, List<String> pages, boolean last, String title) implements CustomPacketPayload {
    public static final int PART = 25;
    private static final Type<BookEdit> ID = new Type<>(Identifier.parse("fish:book_edit"));
    @Override public Type<BookEdit> type() { return ID; }

    public BookEdit {
        pages = List.copyOf(pages);
        if (slot < 0 || slot >= 9 || offset < 0 || offset % PART != 0 || offset + pages.size() > 100
                || pages.isEmpty() || pages.size() > PART || !last && (pages.size() != PART || offset + PART >= 100)
                || pages.stream().anyMatch(page -> page.length() > 1024)
                || title != null && (!last || title.isBlank() || title.length() > 32))
            throw new IllegalArgumentException("Invalid book edit");
    }

    static void register(PayloadRegistrar registrar) {
        StreamCodec<StreamCodec.IO, BookEdit> codec = StreamCodec.ofIO((out, edit) -> {
            out.writeByte(edit.slot);
            out.writeByte(edit.offset);
            out.writeBoolean(edit.last);
            out.writeBoolean(edit.title != null);
            if (edit.title != null) out.writeUTF(edit.title);
            out.writeByte(edit.pages.size());
            for (var page : edit.pages) out.writeUTF(page);
        }, in -> {
            int slot = in.readUnsignedByte(), offset = in.readUnsignedByte();
            boolean last = in.readBoolean();
            var title = in.readBoolean() ? in.readUTF() : null;
            int count = in.readUnsignedByte();
            if (count > PART) throw new java.io.IOException("Too many pages");
            var pages = new ArrayList<String>(count);
            for (int i = 0; i < count; i++) pages.add(in.readUTF());
            return new BookEdit(slot, offset, pages, last, title);
        });
        registrar.playToServer(ID, codec, (edit, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player && player.playerNetServerHandler == ctx.listener())
                PayloadSession.of(player.playerNetServerHandler.netManager).books.accept(player, edit);
        });
    }

    static final class Draft {
        private ItemStack original;
        private int slot;
        private final List<String> pages = new ArrayList<>();

        void accept(ServerPlayer player, BookEdit edit) {
            var held = player.getHeldItemStack();
            if (edit.offset == 0) {
                original = held;
                slot = edit.slot;
                pages.clear();
            }
            if (held == null || held != original || held.getItem() != Item.writableBook || held.stackSize != 1
                    || !player.isEntityAlive() || slot != edit.slot || slot != player.inventory.currentItem
                    || pages.size() != edit.offset) {
                original = null;
                pages.clear();
                return;
            }
            pages.addAll(edit.pages);
            if (!edit.last) return;
            original = null;
            try {
                var result = edited(held, player.getCommandSenderName(), pages, edit.title);
                player.setHeldItemStack(result);
            } catch (IllegalArgumentException | java.io.UncheckedIOException invalid) {
                player.addChatMessage("Book exceeds the item component limit.");
            } finally {
                pages.clear();
                player.sendContainerToPlayer(player.inventoryContainer);
            }
        }
    }

    public static ItemStack edited(ItemStack held, String author, List<String> pages, String title) {
        var result = held.copy();
        if (title == null) result.set(WRITABLE_BOOK_CONTENT, new WritableBookContent(pages.stream().map(Filterable::passThrough).toList()));
        else {
            result = new ItemStack(Item.writtenBook);
            result.applyComponents(held.getComponentsPatch().without(WRITABLE_BOOK_CONTENT).without(WRITTEN_BOOK_CONTENT));
            result.set(WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title), author, 0, pages.stream().map(Component::literal).map(Filterable::passThrough).toList(), false));
        }
        // Validate the complete outgoing patch, including server-only edits made while the GUI was open.
        Packet.getPacketSizeOfItemStack(result);
        return result;
    }
}
