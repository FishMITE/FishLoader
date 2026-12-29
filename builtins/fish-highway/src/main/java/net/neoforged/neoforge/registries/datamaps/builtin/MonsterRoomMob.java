/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.registries.datamaps.builtin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Data map value for {@linkplain NeoForgeDataMaps#MONSTER_ROOM_MOBS monster room spawner mobs}.
 *
 * @param weight The weight that will be used for this type when selecting a type for the spawner
 */
public record MonsterRoomMob(int weight) {
    public MonsterRoomMob {
        if (weight < 0) throw new IllegalArgumentException("Negative weight");
    }
    public static final Codec<MonsterRoomMob> WEIGHT_CODEC = Codec.intRange(0, Integer.MAX_VALUE)
            .xmap(MonsterRoomMob::new, MonsterRoomMob::weight);
    public static final Codec<MonsterRoomMob> CODEC = Codec.withAlternative(
            RecordCodecBuilder.create(in -> in.group(
                    Codec.intRange(0, Integer.MAX_VALUE).fieldOf("weight").forGetter(MonsterRoomMob::weight)).apply(in, MonsterRoomMob::new)),
            WEIGHT_CODEC);
}
