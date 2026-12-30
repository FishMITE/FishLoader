package net.xiaoyu233.fml.relaunch;

/** Launch a registration check in a fresh Knot loader without resolving any game class here. */
public final class DataRegistration {
    private DataRegistration() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || !("server".equals(args[0]) || "client".equals(args[0])))
            throw new IllegalArgumentException("Expected server or client followed by the required mod IDs");
        if (System.getProperty("minecraft.path") == null)
            throw new IllegalArgumentException("Data registration requires -Dminecraft.path pointing at the game JAR");
        Bootstrap.launchData("org.moddedmite.fishloader.builtin.highway.game.datagen.DataRegistrationCheck",
                args, "server".equals(args[0]));
    }
}
