package net.xiaoyu233.fml.reload.event;

import net.minecraft.Enchantment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** @deprecated Register effects with the Highway registry API during common initialization. */
@Deprecated(since = "4.2.0", forRemoval = false)
public class EnchantmentRegistryEvent {
    private final List<Enchantment> enchantmentList = new ArrayList<>();

    public void registerEnchantment(Enchantment enchantment) {
        enchantmentList.add(enchantment);
    }

    public void registerEnchantment(Enchantment... enchantments) {
        Collections.addAll(enchantmentList, enchantments);
    }

    public List<Enchantment> getEnchantmentList() {
        return enchantmentList;
    }
}
