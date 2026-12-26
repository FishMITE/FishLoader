package net.neoforged.neoforge.common.data;

import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;

import java.util.ArrayList;
import java.util.List;

public final class RecipeContextBuilder {
    String mod;
    final List<ICondition> conditions = new ArrayList<>();

    RecipeContextBuilder(String mod) { this.mod = mod; }

    public RecipeContextBuilder forMod(String id) {
        if (id != null && (id.isEmpty() || !Identifier.isValidNamespace(id)))
            throw new IllegalArgumentException("Invalid recipe namespace " + id);
        mod = id;
        return this;
    }

    public RecipeContextBuilder withConditions(ICondition... values) {
        conditions.addAll(List.of(values));
        return this;
    }
}
