package org.moddedmite.fishloader.builtin.resource.game.mixin;

import net.minecraft.ResourcePackRepository;
import net.minecraft.server.packs.repository.PackRepository;
import org.moddedmite.fishloader.builtin.resource.api.ClientPackRepository;
import org.moddedmite.fishloader.builtin.resource.game.ClientPacks;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ResourcePackRepository.class)
public abstract class ClientRepositoryMixin implements ClientPackRepository {
    @Override
    public PackRepository fishloader$createPackRepository() {
        return ClientPacks.create((ResourcePackRepository) (Object) this);
    }
}
