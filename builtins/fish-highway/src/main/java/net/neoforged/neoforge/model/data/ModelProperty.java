package net.neoforged.neoforge.model.data;

import java.util.Objects;
import java.util.function.Predicate;

/** Keys are compared by identity. */
public class ModelProperty<T> implements Predicate<T> {
    private final Predicate<T> validator;
    public ModelProperty() { this(value -> true); }
    public ModelProperty(Predicate<T> validator) { this.validator = Objects.requireNonNull(validator); }
    @Override public boolean test(T value) { return validator.test(value); }
}
