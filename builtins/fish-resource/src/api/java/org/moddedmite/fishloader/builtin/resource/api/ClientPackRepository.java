package org.moddedmite.fishloader.builtin.resource.api;

import net.minecraft.server.packs.repository.PackRepository;

/** Each screen edits its own selection without changing the mounted R196 packs. */
public interface ClientPackRepository {
    PackRepository fishloader$createPackRepository();
}
