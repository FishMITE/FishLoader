package net.minecraft.util;

import com.mojang.serialization.DataResult;
import java.util.HashMap;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.function.Supplier;

public class FishUtil {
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
    public static <T> boolean isSymmetrical(int width, int height, List<T> ingredients) {
        if (width == 1) {
            return true;
        }

        int centerX = width / 2;

        for (int y = 0; y < height; y++) {
            for (int leftX = 0; leftX < centerX; leftX++) {
                int rightX = width - 1 - leftX;
                T left = ingredients.get(leftX + y * width);
                T right = ingredients.get(rightX + y * width);
                if (!left.equals(right)) {
                    return false;
                }
            }
        }

        return true;
    }

    public static <T> Predicate<T> allOf() {
        return context -> true;
    }

    public static <T> Predicate<T> allOf(Predicate<? super T> condition) {
        return (Predicate<T>)condition;
    }

    public static <T> Predicate<T> allOf(Predicate<? super T> condition1, Predicate<? super T> condition2) {
        return context -> condition1.test(context) && condition2.test(context);
    }

    public static <T> Predicate<T> allOf(Predicate<? super T> condition1, Predicate<? super T> condition2, Predicate<? super T> condition3) {
        return context -> condition1.test(context) && condition2.test(context) && condition3.test(context);
    }

    public static <T> Predicate<T> allOf(
        Predicate<? super T> condition1, Predicate<? super T> condition2, Predicate<? super T> condition3, Predicate<? super T> condition4
    ) {
        return context -> condition1.test(context) && condition2.test(context) && condition3.test(context) && condition4.test(context);
    }

    public static <T> Predicate<T> allOf(
        Predicate<? super T> condition1,
        Predicate<? super T> condition2,
        Predicate<? super T> condition3,
        Predicate<? super T> condition4,
        Predicate<? super T> condition5
    ) {
        return context -> condition1.test(context)
            && condition2.test(context)
            && condition3.test(context)
            && condition4.test(context)
            && condition5.test(context);
    }

    @SafeVarargs
    public static <T> Predicate<T> allOf(Predicate<? super T>... conditions) {
        return context -> {
            for (Predicate<? super T> entry : conditions) {
                if (!entry.test(context)) {
                    return false;
                }
            }

            return true;
        };
    }

    public static <T> Predicate<T> allOf(List<? extends Predicate<? super T>> conditions) {
        return switch (conditions.size()) {
            case 0 -> allOf();
            case 1 -> allOf((Predicate<? super T>)conditions.get(0));
            case 2 -> allOf((Predicate<? super T>)conditions.get(0), (Predicate<? super T>)conditions.get(1));
            case 3 -> allOf((Predicate<? super T>)conditions.get(0), (Predicate<? super T>)conditions.get(1), (Predicate<? super T>)conditions.get(2));
            case 4 -> allOf(
                (Predicate<? super T>)conditions.get(0),
                (Predicate<? super T>)conditions.get(1),
                (Predicate<? super T>)conditions.get(2),
                (Predicate<? super T>)conditions.get(3)
            );
            case 5 -> allOf(
                (Predicate<? super T>)conditions.get(0),
                (Predicate<? super T>)conditions.get(1),
                (Predicate<? super T>)conditions.get(2),
                (Predicate<? super T>)conditions.get(3),
                (Predicate<? super T>)conditions.get(4)
            );
            default -> {
                Predicate<? super T>[] conditionsCopy = conditions.toArray(Predicate[]::new);
                yield allOf(conditionsCopy);
            }
        };
    }

    public static <T> Predicate<T> anyOf() {
        return context -> false;
    }

    public static <T> Predicate<T> anyOf(Predicate<? super T> condition1) {
        return (Predicate<T>)condition1;
    }

    public static <T> Predicate<T> anyOf(Predicate<? super T> condition1, Predicate<? super T> condition2) {
        return context -> condition1.test(context) || condition2.test(context);
    }

    public static <T> Predicate<T> anyOf(Predicate<? super T> condition1, Predicate<? super T> condition2, Predicate<? super T> condition3) {
        return context -> condition1.test(context) || condition2.test(context) || condition3.test(context);
    }

    public static <T> Predicate<T> anyOf(
        Predicate<? super T> condition1, Predicate<? super T> condition2, Predicate<? super T> condition3, Predicate<? super T> condition4
    ) {
        return context -> condition1.test(context) || condition2.test(context) || condition3.test(context) || condition4.test(context);
    }

    public static <T> Predicate<T> anyOf(
        Predicate<? super T> condition1,
        Predicate<? super T> condition2,
        Predicate<? super T> condition3,
        Predicate<? super T> condition4,
        Predicate<? super T> condition5
    ) {
        return context -> condition1.test(context)
            || condition2.test(context)
            || condition3.test(context)
            || condition4.test(context)
            || condition5.test(context);
    }

    @SafeVarargs
    public static <T> Predicate<T> anyOf(Predicate<? super T>... conditions) {
        return context -> {
            for (Predicate<? super T> entry : conditions) {
                if (entry.test(context)) {
                    return true;
                }
            }

            return false;
        };
    }

    public static <T> Predicate<T> anyOf(List<? extends Predicate<? super T>> conditions) {
        return switch (conditions.size()) {
            case 0 -> anyOf();
            case 1 -> anyOf((Predicate<? super T>)conditions.get(0));
            case 2 -> anyOf((Predicate<? super T>)conditions.get(0), (Predicate<? super T>)conditions.get(1));
            case 3 -> anyOf((Predicate<? super T>)conditions.get(0), (Predicate<? super T>)conditions.get(1), (Predicate<? super T>)conditions.get(2));
            case 4 -> anyOf(
                (Predicate<? super T>)conditions.get(0),
                (Predicate<? super T>)conditions.get(1),
                (Predicate<? super T>)conditions.get(2),
                (Predicate<? super T>)conditions.get(3)
            );
            case 5 -> anyOf(
                (Predicate<? super T>)conditions.get(0),
                (Predicate<? super T>)conditions.get(1),
                (Predicate<? super T>)conditions.get(2),
                (Predicate<? super T>)conditions.get(3),
                (Predicate<? super T>)conditions.get(4)
            );
            default -> {
                Predicate<? super T>[] conditionsCopy = conditions.toArray(Predicate[]::new);
                yield anyOf(conditionsCopy);
            }
        };
    }
}
