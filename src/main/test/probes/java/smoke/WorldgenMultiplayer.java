package smoke;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class WorldgenMultiplayer {
    private final Path root;
    private final List<Process> children = new ArrayList<>();
    private final int port;

    private WorldgenMultiplayer() throws IOException {
        var runs = Files.createDirectories(Path.of(System.getProperty("probe.root")));
        root = Files.createTempDirectory(runs,"run-");
        System.out.println("Worldgen multiplayer "+root);
        try (var socket = new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) {
            port=socket.getLocalPort();
        }
    }

    public static void main(String[] args) throws Exception {
        var test = new WorldgenMultiplayer();
        var cleanup = new Thread(test::close);
        Runtime.getRuntime().addShutdownHook(cleanup);
        try {
            if (Arrays.asList(args).contains("integrated")) {
                test.start("LocalTags", "opengl");
                var client = test.children.getFirst();
                if (!client.waitFor(120, TimeUnit.SECONDS) || client.exitValue() != 0
                        || !Files.isRegularFile(test.root.resolve("LocalTags/tags-passed")))
                    throw new AssertionError("Integrated tag check failed in " + test.root);
                System.out.println("Integrated tag login and reload verified");
                return;
            }
            test.start("server",null);
            test.await("ready",60);
            test.start("GridOne","opengl");
            test.start("GridTwo","vulkan");
            var first = test.children.get(1);
            long deadline = System.nanoTime()+TimeUnit.SECONDS.toNanos(75);
            while (!first.waitFor(200,TimeUnit.MILLISECONDS)) {
                if (Files.exists(test.root.resolve("stop")) || System.nanoTime()>deadline
                        || test.children.stream().anyMatch(p -> p!=first && !p.isAlive()))
                    throw new AssertionError("Missing first disconnect in "+test.root);
            }
            if (first.exitValue()!=0)
                throw new AssertionError("First login failed in "+test.root);
            test.children.remove(first);
            test.await("reconnect",30);
            test.start("GridOne","opengl");
            test.await("passed",150);
            for (var process : test.children)
                if (!process.waitFor(30,TimeUnit.SECONDS) || process.exitValue()!=0)
                    throw new AssertionError("Unclean shutdown in "+test.root);
            for (String client : List.of("GridOne","GridTwo")) {
                try (var images = Files.list(test.root.resolve(client).resolve("screenshots"))) {
                    if (images.filter(f -> f.toString().endsWith(".png")).count()<6)
                        throw new AssertionError("Missing snapshots for "+client);
                }
            }
            System.out.println("Two clients verified extended worlds and return");
        } finally {
            test.close();
            Runtime.getRuntime().removeShutdownHook(cleanup);
        }
    }

    private void close() {
        for (var process : children.reversed()) if (process.isAlive()) process.destroy();
        for (var process : children) try {
            if (!process.waitFor(5,TimeUnit.SECONDS)) process.destroyForcibly();
        } catch (InterruptedException ex) { process.destroyForcibly(); }
    }

    private void await(String name,int seconds) throws InterruptedException {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds);
        while (!Files.isRegularFile(root.resolve("server").resolve(name))) {
            if (Files.exists(root.resolve("stop")) || System.nanoTime()>end || children.stream().anyMatch(p -> !p.isAlive()))
                throw new AssertionError("Missing "+name+" in "+root);
            Thread.sleep(200);
        }
    }

    private void start(String name,String mode) throws IOException {
        var dir = root.resolve(name);
        boolean reconnect = Files.exists(dir);
        if (!reconnect) Files.createDirectory(dir);
        else Files.move(dir.resolve("probe.log"),dir.resolve("first.log"));
        boolean client = mode!=null;
        var command = new ArrayList<>(List.of(ProcessHandle.current().info().command().orElseThrow(),
                "-Xmx2G","-Djava.awt.headless=true","-Dfabric.development=true","-Dworldgen.pass=live",
                "-Dworldgen.pack="+System.getProperty("probe.pack"),"-Dfabric.addMods="+System.getProperty("probe.mod"),
                "-Dminecraft.client.jar="+System.getProperty("probe.game")));
        String accelerator = System.getProperty("probe.accelerator");
        if (accelerator!=null && !reconnect) {
            Path jar = Path.of(accelerator);
            Files.copy(jar,Files.createDirectories(dir.resolve("mods")).resolve(jar.getFileName()));
        }
        if (client) {
            if (System.getProperty("os.name").startsWith("Mac")) command.add("-XstartOnFirstThread");
            var pack = Path.of(System.getProperty("probe.resources"));
            if (reconnect) command.add("-Dprobe.reconnect=true");
            else Files.copy(pack,Files.createDirectory(dir.resolve("resourcepacks")).resolve(pack.getFileName()));
            command.addAll(List.of("-Dhttp.proxyHost=127.0.0.1","-Dhttp.proxyPort=1","-Dhttps.proxyHost=127.0.0.1","-Dhttps.proxyPort=1"));
            Files.writeString(dir.resolve("options.txt"),"music:0.0\nsound:0.0\nrenderDistance:3\npauseOnLostFocus:false\nguiScale:2\n");
            command.addAll(List.of("--enable-native-access=ALL-UNNAMED","-Dprobe.client=true","-Dfish.renderer="+mode,
                    "-cp",System.getProperty("probe.clients"),"net.xiaoyu233.fml.relaunch.client.Main",
                    "--version","1.6.4","--gameDir",dir.toString(),"--assetsDir",System.getProperty("probe.assets"),
                    "--accessToken","0","--userProperties","{}","--username",name,"--session","a.a.a.a",
                    "--width","640","--height","360"));
            if (name.equals("LocalTags")) command.add(1, "-Dprobe.integrated=true");
            else command.addAll(List.of("--server","127.0.0.1","--port",String.valueOf(port)));
        } else {
            Files.writeString(dir.resolve("server.properties"),"server-ip=127.0.0.1\nserver-port="+port+
                    "\nonline-mode=false\nallow-flight=true\nview-distance=3\nlevel-seed=196\nspawn-monsters=false\n");
            command.addAll(List.of("-cp",System.getProperty("probe.servers"),
                    "net.xiaoyu233.fml.relaunch.server.Main","nogui"));
        }
        children.add(new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true)
                .redirectOutput(dir.resolve("probe.log").toFile()).start());
    }
}
