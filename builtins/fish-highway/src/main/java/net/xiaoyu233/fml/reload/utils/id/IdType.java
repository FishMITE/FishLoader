package net.xiaoyu233.fml.reload.utils.id;

import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;

public enum IdType {
	BLOCK(2024, RuntimeSlots.BLOCK_COUNT - 1),
	ITEM(RuntimeSlots.BLOCK_COUNT - RuntimeSlots.ITEM_OFFSET, RuntimeSlots.ITEM_COUNT - 1),
	ENTITY(200, 32766),
	ENCHANTMENT(96, 255),
	POTION(24, 255),
	ACHIEVEMENT(136, 32766),
	BIOME(27, 255),
	DIMENSION(2, 127),
	WORLD_TYPE(3, 255),
	PACKET(134, 255),
	VILLAGER_PROFESSION(5, 255);
	
	public final int initial;
	public final int max;

	// getItemId adds one offset. Passing its result directly to Item adds a second.
	int maxRaw() {
		return this == ITEM ? max - 2 * RuntimeSlots.ITEM_OFFSET : max;
	}
	
	IdType(int start, int max) {
		this.initial = start;
		this.max = max;
	}
}
