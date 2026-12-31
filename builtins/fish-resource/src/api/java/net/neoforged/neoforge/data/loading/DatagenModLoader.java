package net.neoforged.neoforge.data.loading;

public abstract class DatagenModLoader {
    private static volatile boolean runningDataGen;

    public static boolean isRunningDataGen() {
        return runningDataGen;
    }

    /** Called once by the loader, before mod construction in a dedicated generation process. */
    public static synchronized void beginDataGeneration() {
        if (runningDataGen) throw new IllegalStateException("Data generation already started");
        runningDataGen = true;
    }
}
