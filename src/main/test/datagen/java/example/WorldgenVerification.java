package example;

import net.xiaoyu233.fml.relaunch.Bootstrap;

/** Decode the fixture with the same entity and attribute registries as the data worker. */
public final class WorldgenVerification {
    public static void main(String[] args) throws Exception {
        Bootstrap.launchData(args[0], java.util.Arrays.copyOfRange(args, 1, args.length), true);
    }
}
