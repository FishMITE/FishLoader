package net.neoforged.neoforge.registries.datamaps;

public interface IWithData<R> {
    /** Returns null for missing data or holders without a bound registry entry. */
    default <T> T getData(DataMapType<R, T> type) { return null; }
}
