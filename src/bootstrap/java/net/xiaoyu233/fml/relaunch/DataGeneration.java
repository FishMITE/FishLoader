package net.xiaoyu233.fml.relaunch;

/** Bootstrap the data worker before loading providers or game classes. */
public final class DataGeneration {
    private DataGeneration() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || !("--server".equals(args[0]) || "--client".equals(args[0])))
            throw new IllegalArgumentException("Expected --server or --client as first argument");
        Bootstrap.launchData("org.moddedmite.fishloader.builtin.highway.game.datagen.DataMain$Registered",
                args, "--server".equals(args[0]));
    }
}
