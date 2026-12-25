package net.xiaoyu233.fml.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import org.moddedmite.fishloader.config.VideoSettings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Only register the extra category on Windows, before the video registry's first load.
 * Keep startup overrides distinct from properties published by the loader itself. */
public enum RtxOption {
    SPP("path","spp","2","1","2","3","4","6","8"),
    DEPTH("path","depth","8","1","2","4","6","8","12","16"),
    ENTITIES("path","entities"), HAND("path","hand"), LIGHTS("path","lights"), MOVING("path","dynamicLights"),
    DI("path","restir"), GI("path","giReuse"), FILTER("path","denoise"), MOTION("path","motion"),
    STREAM("scene","streaming"), BUILDS("scene","builds","8","2","4","8","16","32"),
    MEMORY("scene","sceneMiB","512","128","256","512","1024","2048"),
    LOD("scene","lod","96","48","64","96","128","192","256"),
    PBR("scene","pbr"), DETAIL("scene","materialResolution","64","32","64","128"),
    PARALLAX("scene","parallax"), WEATHER("scene","weather"), GLASS("scene","glass"), WATER("scene","water"), CAUSTICS("scene","caustics"),
    AIR("scene","atmosphere"), CLOUDS("scene","clouds"), SHAFTS("scene","shafts"), FOG("scene","localFog"),
    WET("scene","wetness"), TRANSMISSION("scene","transmission"),
    DLSS("sdk","dlss","off","off","quality","balanced","performance","dlaa"),
    RR("sdk","rr",false), NRD("sdk","nrd",false), SPEC("sdk","nrdSpecular"),
    REFLEX("sdk","reflex"), FG("sdk","frameGeneration",false),
    POST("image","post"), EXPOSURE("image","autoExposure"), BLOOM("image","bloom"),
    GRADE("image","grade"), HDR("image","hdr10",false),
    EV("image","ev","0","-2","-1","-0.5","0","0.5","1","2"),
    MODE("image","preset","extreme","extreme","photo"),
    CAPTURE("image","captureSamples","256","64","128","256","512","1024","2048","4096"),
    APERTURE("image","aperture","0","0","0.015","0.03","0.06","0.12","0.2"),
    FOCUS("image","focus","6","1","2","4","6","8","12","16","32","64");

    public static final boolean WINDOWS = System.getProperty("os.name","").startsWith("Windows");
    // Resolve once at startup. The optional Streamline SDK is not required for NRD.
    public static final boolean INSTALLED = WINDOWS && installed(System.getProperty("os.arch", ""),
            System.getProperty("fish.rtx.library"), System.getProperty("fish.rtx.installedSha256"));

    static boolean installed(String arch, String library, String expected) {
        if (!("amd64".equalsIgnoreCase(arch) || "x86_64".equalsIgnoreCase(arch))
                || library == null || expected == null || !expected.matches("[0-9a-f]{64}")) return false;
        try {
            Path dll = Path.of(library);
            if (!dll.isAbsolute() || !Files.isRegularFile(dll) || Files.size(dll) == 0) return false;
            var digest = MessageDigest.getInstance("SHA-256");
            try (var in = Files.newInputStream(dll)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) != -1;) digest.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(digest.digest()).equals(expected);
        } catch (IOException | InvalidPathException | NoSuchAlgorithmException e) {
            return false;
        }
    }

    private final String group, key, property, override, initial;
    private final List<String> choices;
    private final ConfigValue<String> setting;

    RtxOption(String group,String key) { this(group,key,true); }
    RtxOption(String group,String key,boolean value) { this(group,key,Boolean.toString(value),"false","true"); }

    RtxOption(String group,String key,String initial,String... choices) {
        this.group = group;
        this.key = key;
        this.initial = initial;
        this.choices = List.of(choices);
        property = "fish.rtx." + key;
        override = System.getProperty(property);
        setting = System.getProperty("os.name","").startsWith("Windows")
                ? VideoSettings.VIDEO.define("rtx."+key,initial,ValueCodec.STRING).requiresRestart() : null;
    }

    public String group() { return group; }
    public String key() { return key; }
    public boolean locked() { return override != null; }
    private String valid(String value) { return choices.contains(value) ? value : initial; }
    public String cycle(String value, boolean reverse) {
        return choices.get(Math.floorMod(choices.indexOf(valid(value))+(reverse ? -1 : 1),choices.size()));
    }

    public static EnumMap<RtxOption,String> selection(boolean defaults) {
        var draft = new EnumMap<RtxOption,String>(RtxOption.class);
        for (var option : values()) draft.put(option,option.locked() ? option.override :
                defaults || option.setting==null ? option.initial : option.valid(option.setting.savedValue()));
        return draft;
    }

    public static boolean changed(Map<RtxOption,String> draft, boolean running) {
        for (var option : values()) {
            if (option.locked() || option.setting==null) continue;
            String base = running ? option.setting.get() : option.setting.savedValue();
            if (!option.valid(base).equals(draft.get(option))) return true;
        }
        return false;
    }

    static void publish() {
        if (!WINDOWS) return;
        for (var option : values()) {
            if (option.locked()) continue;
            String value = option.valid(option.setting.get());
            // Leave the engine's original defaults alone for JVM-only photo launches.
            if (!value.equals(option.initial) || option == DEPTH && "photo".equals(MODE.setting.get()) && !MODE.locked())
                System.setProperty(option.property,value);
        }
    }

    static void edits(Map<RtxOption,String> draft, Map<ConfigEntry<?>,JsonElement> edits) {
        if (!WINDOWS) return;
        for (var option : values()) {
            String value = option.valid(draft.getOrDefault(option,option.initial));
            if (!option.locked() && !option.setting.savedValue().equals(value))
                edits.put(option.setting.entry,new JsonPrimitive(value));
        }
    }

    public boolean available(Map<RtxOption,String> d) {
        boolean real = !"photo".equals(d.get(MODE));
        boolean dlss = real && !on(d,NRD) && !"off".equals(d.get(DLSS));
        return !locked() && switch (this) {
            case PARALLAX, DETAIL -> on(d,PBR);
            case WET -> on(d,WEATHER);
            case STREAM -> real;
            case DLSS -> real && !on(d,NRD);
            case NRD, MOTION, GI -> real;
            case RR, REFLEX -> dlss;
            case FG -> dlss && on(d,REFLEX) && !on(d,HDR);
            case SPEC -> real && on(d,NRD);
            case DI -> real && on(d,LIGHTS);
            case MOVING -> on(d,LIGHTS);
            case FOG -> on(d,LIGHTS) && on(d,AIR);
            case TRANSMISSION -> on(d,WATER) || on(d,GLASS);
            case CAUSTICS -> on(d,WATER);
            case BUILDS, MEMORY, LOD -> real && on(d,STREAM);
            case BLOOM, GRADE, EV -> on(d,POST);
            case CAPTURE, APERTURE -> !real;
            case FOCUS -> !real && !"0".equals(d.get(APERTURE));
            default -> true;
        };
    }

    private static boolean on(Map<RtxOption,String> draft,RtxOption key) {
        return Boolean.parseBoolean(draft.get(key));
    }
}
