package org.moddedmite.fishloader.builtin.highway.game.commands.client;

import java.util.function.BiFunction;
import javax.annotation.Nullable;

public interface TextFieldHooks {
    void fish$setFormatter(@Nullable BiFunction<String, Integer, String> formatter);

    void fish$setSuggestion(@Nullable String suggestion);

    int fish$getScreenX(int charIndex);

    int fish$getInnerWidth();
}
