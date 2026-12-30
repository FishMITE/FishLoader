package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.ArrayList;
import net.minecraft.*;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.moddedmite.fishloader.builtin.highway.game.network.BookEdit;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiScreenBook.class)
abstract class BookEditor {
    @Shadow @Final private EntityPlayer editingPlayer;
    @Shadow @Final private ItemStack itemstackBook;
    @Shadow @Final private boolean bookIsUnsigned;
    @Shadow private boolean bookModified;
    @Shadow private NBTTagList bookPages;
    @Shadow private String bookTitle;
    @Unique private int highway$slot;

    @Inject(method="<init>", at=@At("RETURN"))
    private void highway$open(CallbackInfo ci) {
        highway$slot = editingPlayer.inventory.currentItem;
    }

    @ModifyConstant(method="addNewPage", constant=@Constant(intValue=50))
    private int highway$pages(int vanilla) { return 100; }

    @Inject(method="sendBookToServer", at=@At("HEAD"), cancellable=true)
    private void highway$submit(boolean sign, CallbackInfo ci) {
        if (!bookIsUnsigned || itemstackBook.getItem() != Item.writableBook) return;
        ci.cancel();
        if (!bookModified || bookPages == null || editingPlayer.inventory.currentItem != highway$slot
                || editingPlayer.getHeldItemStack() != itemstackBook) return;
        var pages = new ArrayList<String>();
        for (int i = 0; i < bookPages.tagCount(); i++) pages.add(((NBTTagString)bookPages.tagAt(i)).data);
        while (pages.size() > 1 && pages.getLast().isEmpty()) pages.removeLast();
        if (pages.isEmpty()) pages.add("");
        var title = sign ? bookTitle.trim() : null;
        if (sign && title.isBlank()) return;
        try {
            BookEdit.edited(itemstackBook, editingPlayer.getCommandSenderName(), pages, title);
        } catch (IllegalArgumentException | java.io.UncheckedIOException invalid) {
            editingPlayer.addChatMessage("Book exceeds the item component limit.");
            return;
        }
        for (int i = 0; i < pages.size(); i += BookEdit.PART) {
            int end = Math.min(pages.size(), i + BookEdit.PART);
            boolean last = end == pages.size();
            ClientPacketDistributor.sendToServer(new BookEdit(highway$slot, i, pages.subList(i, end), last, last ? title : null));
        }
        bookModified = false;
    }
}
