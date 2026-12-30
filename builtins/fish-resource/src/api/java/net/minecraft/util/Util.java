package net.minecraft.util;

import com.mojang.serialization.DataResult;
import java.util.HashMap;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.function.Supplier;

public class Util {
    public static <T> ToIntFunction<T> createIndexLookup(List<T> values) {
        int size = values.size();
        if (size < 8) {
            return values::indexOf;
        }

        var lookup = HashMap.<T, Integer>newHashMap(size);

        for (int i = 0; i < size; i++) {
            lookup.put(values.get(i), i);
        }

        return value -> lookup.getOrDefault(value, -1);
    }

    public static <T> T make(T t, java.util.function.Consumer<? super T> consumer) {
        consumer.accept(t);
        return t;
    }

    public static <T> DataResult<List<T>> fixedSize(List<T> list, int size) {
        if (list.size() != size) {
            Supplier<String> message = () -> "Input is not a list of " + size + " elements";
            return list.size() >= size ? DataResult.error(message, list.subList(0, size)) : DataResult.error(message);
        } else {
            return DataResult.success(list);
        }
    }
}
