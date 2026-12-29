package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.DistanceMetric;
import net.minecraft.world.level.levelgen.densityfunction.op.BinaryFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.RoundFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.UnaryFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.upscale.UpscaleFunction;

/** Strongly-typed bidirectional Codec data model for density functions. */
public sealed interface DensityFunctionData {
    record Constant(float value) implements DensityFunctionData {}
    record Ref(Identifier id) implements DensityFunctionData {
        public Ref { Objects.requireNonNull(id, "id"); }
    }
    record Noise(Identifier noise, double xzScale, double yScale,
                 Optional<DensityFunctionData> shiftX,
                 Optional<DensityFunctionData> shiftY,
                 Optional<DensityFunctionData> shiftZ) implements DensityFunctionData {
        public Noise {
            Objects.requireNonNull(noise, "noise");
            Objects.requireNonNull(shiftX, "shiftX");
            Objects.requireNonNull(shiftY, "shiftY");
            Objects.requireNonNull(shiftZ, "shiftZ");
        }
    }
    record OldBlendedNoise(double xzScale, double yScale, double xzFactor, double yFactor,
                           double smearScaleMultiplier) implements DensityFunctionData {}
    record Shift(Identifier noise) implements DensityFunctionData {
        public Shift { Objects.requireNonNull(noise, "noise"); }
    }
    record ShiftA(Identifier noise) implements DensityFunctionData {
        public ShiftA { Objects.requireNonNull(noise, "noise"); }
    }
    record ShiftB(Identifier noise) implements DensityFunctionData {
        public ShiftB { Objects.requireNonNull(noise, "noise"); }
    }
    record EndOuterIslands() implements DensityFunctionData {}
    record BlendAlpha() implements DensityFunctionData {}
    record BlendOffset() implements DensityFunctionData {}
    record Beardifier() implements DensityFunctionData {}
    record DistanceToPoint(int x, int y, int z, DistanceMetric metric) implements DensityFunctionData {
        public DistanceToPoint { Objects.requireNonNull(metric, "metric"); }
    }
    record Gradient(DensityFunctions.Axis axis, DensityFunctions.Tiling tiling,
                    Either<Integer, VerticalAnchor> fromCoordinate, Either<Integer, VerticalAnchor> toCoordinate,
                    float fromValue, float toValue) implements DensityFunctionData {
        public Gradient {
            Objects.requireNonNull(axis, "axis");
            Objects.requireNonNull(tiling, "tiling");
            Objects.requireNonNull(fromCoordinate, "fromCoordinate");
            Objects.requireNonNull(toCoordinate, "toCoordinate");
        }
    }
    record Binary(BinaryFunction.Type op, DensityFunctionData left, DensityFunctionData right) implements DensityFunctionData {
        public Binary {
            Objects.requireNonNull(op, "op");
            Objects.requireNonNull(left, "left");
            Objects.requireNonNull(right, "right");
        }
    }
    record Unary(UnaryFunction.Type op, DensityFunctionData input) implements DensityFunctionData {
        public Unary {
            Objects.requireNonNull(op, "op");
            Objects.requireNonNull(input, "input");
        }
    }
    record Round(RoundFunction.Type op, DensityFunctionData input,
                 Optional<DensityFunctionData> multiple) implements DensityFunctionData {
        public Round {
            Objects.requireNonNull(op, "op");
            Objects.requireNonNull(input, "input");
            Objects.requireNonNull(multiple, "multiple");
        }
    }
    record Pow(DensityFunctionData base, DensityFunctionData exponent) implements DensityFunctionData {
        public Pow {
            Objects.requireNonNull(base, "base");
            Objects.requireNonNull(exponent, "exponent");
        }
    }
    record Lerp(DensityFunctionData alpha, DensityFunctionData first, DensityFunctionData second) implements DensityFunctionData {
        public Lerp {
            Objects.requireNonNull(alpha, "alpha");
            Objects.requireNonNull(first, "first");
            Objects.requireNonNull(second, "second");
        }
    }
    record Clamp(DensityFunctionData input, float min, float max) implements DensityFunctionData {
        public Clamp {
            Objects.requireNonNull(input, "input");
            if (min > max) throw new IllegalArgumentException("min exceeds max");
        }
    }
    record RangeChoice(DensityFunctionData input, float minInclusive, float maxExclusive,
                       DensityFunctionData whenInRange, DensityFunctionData whenOutOfRange) implements DensityFunctionData {
        public RangeChoice {
            Objects.requireNonNull(input, "input");
            Objects.requireNonNull(whenInRange, "whenInRange");
            Objects.requireNonNull(whenOutOfRange, "whenOutOfRange");
        }
    }
    record IntervalSelect(DensityFunctionData input, List<Float> thresholds,
                          List<DensityFunctionData> functions) implements DensityFunctionData {
        public IntervalSelect {
            Objects.requireNonNull(input, "input");
            thresholds = List.copyOf(thresholds);
            functions = List.copyOf(functions);
            if (thresholds.isEmpty() || functions.size() != thresholds.size() + 1)
                throw new IllegalArgumentException("Expected one more function than thresholds");
        }
    }
    sealed interface SplineNode {
        record Constant(float value) implements SplineNode {}
        record Multipoint(DensityFunctionData coordinate, List<SplinePoint> points) implements SplineNode {
            public Multipoint {
                Objects.requireNonNull(coordinate, "coordinate");
                points = List.copyOf(points);
            }
        }
    }
    record SplinePoint(float location, SplineNode value, float derivative) {
        public SplinePoint { Objects.requireNonNull(value, "value"); }
    }
    record Spline(SplineNode spline) implements DensityFunctionData {
        public Spline { Objects.requireNonNull(spline, "spline"); }
    }
    record Cache(DensityFunctionData input) implements DensityFunctionData {
        public Cache { Objects.requireNonNull(input, "input"); }
    }
    record BlendDensity(DensityFunctionData input) implements DensityFunctionData {
        public BlendDensity { Objects.requireNonNull(input, "input"); }
    }
    record Upscale(DensityFunctionData input, UpscaleFunction.Axis x, UpscaleFunction.Axis y,
                   UpscaleFunction.Axis z) implements DensityFunctionData {
        public Upscale {
            Objects.requireNonNull(input, "input");
            Objects.requireNonNull(x, "x");
            Objects.requireNonNull(y, "y");
            Objects.requireNonNull(z, "z");
        }
    }
    record Slice(DensityFunctions.Axis axis, int coordinate, DensityFunctionData input) implements DensityFunctionData {
        public Slice {
            Objects.requireNonNull(axis, "axis");
            Objects.requireNonNull(input, "input");
        }
    }
    record DomainWarp(DensityFunctionData input,
                      Optional<DensityFunctionData> offsetX,
                      Optional<DensityFunctionData> offsetY,
                      Optional<DensityFunctionData> offsetZ) implements DensityFunctionData {
        public DomainWarp {
            Objects.requireNonNull(input, "input");
            Objects.requireNonNull(offsetX, "offsetX");
            Objects.requireNonNull(offsetY, "offsetY");
            Objects.requireNonNull(offsetZ, "offsetZ");
        }
    }
    record FindTopSurface(DensityFunctionData density, DensityFunctionData upperBound,
                          int lowerBound, int cellHeight) implements DensityFunctionData {
        public FindTopSurface {
            Objects.requireNonNull(density, "density");
            Objects.requireNonNull(upperBound, "upperBound");
        }
    }
    record Custom(Identifier type, JsonObject raw) implements DensityFunctionData {
        public Custom {
            Objects.requireNonNull(type, "type");
            raw = raw.deepCopy();
            raw.addProperty("type", type.toString());
        }
        @Override public JsonObject raw() { return raw.deepCopy(); }
    }

    Codec<DensityFunctionData> CODEC = Codec.lazyInitialized(() -> Codec.PASSTHROUGH.flatXmap(
            dynamic -> decode(dynamic.convert(JsonOps.INSTANCE).getValue()),
            value -> encode(value).map(json -> new Dynamic<>(JsonOps.INSTANCE, json))));

    private static DataResult<DensityFunctionData> decode(JsonElement json) {
        try {
            if (json.isJsonPrimitive()) {
                var p = json.getAsJsonPrimitive();
                if (p.isNumber()) return DataResult.success(new Constant(p.getAsFloat()));
                if (p.isString()) return DataResult.success(new Ref(Identifier.parse(p.getAsString())));
                throw new IllegalArgumentException("Expected density number, string ref, or object");
            }
            var o = json.getAsJsonObject();
            var id = Identifier.parse(o.get("type").getAsString());
            if (!id.getNamespace().equals("minecraft")) {
                return DataResult.success(new Custom(id, o));
            }
            String path = id.getPath();
            return DataResult.success(switch (path) {
                case "constant" -> new Constant(o.get("value").getAsFloat());
                case "blend_alpha" -> new BlendAlpha();
                case "blend_offset" -> new BlendOffset();
                case "beardifier" -> new Beardifier();
                case "end_outer_islands" -> new EndOuterIslands();
                case "old_blended_noise" -> new OldBlendedNoise(
                        o.get("xz_scale").getAsDouble(), o.get("y_scale").getAsDouble(),
                        o.get("xz_factor").getAsDouble(), o.get("y_factor").getAsDouble(),
                        o.get("smear_scale_multiplier").getAsDouble());
                case "noise" -> new Noise(
                        Identifier.parse(o.get("noise").getAsString()),
                        o.get("xz_scale").getAsDouble(), o.get("y_scale").getAsDouble(),
                        optChild(o, "shift_x"), optChild(o, "shift_y"), optChild(o, "shift_z"));
                case "shift" -> new Shift(Identifier.parse(o.get("noise").getAsString()));
                case "shift_a" -> new ShiftA(Identifier.parse(o.get("noise").getAsString()));
                case "shift_b" -> new ShiftB(Identifier.parse(o.get("noise").getAsString()));
                case "distance_to_point" -> {
                    var p = o.getAsJsonArray("point");
                    yield new DistanceToPoint(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt(),
                            enumVal(DistanceMetric.class, o.get("metric").getAsString()));
                }
                case "gradient" -> new Gradient(
                        enumVal(DensityFunctions.Axis.class, o.get("axis").getAsString()),
                        o.has("tiling") ? enumVal(DensityFunctions.Tiling.class, o.get("tiling").getAsString()) : DensityFunctions.Tiling.CLAMP_TO_EDGE,
                        coord(o.get("from_coordinate")), coord(o.get("to_coordinate")),
                        o.get("from_value").getAsFloat(), o.get("to_value").getAsFloat());
                case "add", "sub", "mul", "div", "min", "max" -> new Binary(
                        BinaryFunction.Type.valueOf(path.toUpperCase(Locale.ROOT)),
                        child(o, "left"), child(o, "right"));
                case "round", "floor", "ceil", "truncate" -> new Round(
                        RoundFunction.Type.valueOf(path.toUpperCase(Locale.ROOT)),
                        child(o, "input"), optChild(o, "multiple"));
                case "pow" -> new Pow(child(o, "base"), child(o, "exponent"));
                case "lerp" -> new Lerp(child(o, "alpha"), child(o, "first"), child(o, "second"));
                case "clamp" -> new Clamp(child(o, "input"), o.get("min").getAsFloat(), o.get("max").getAsFloat());
                case "range_choice" -> new RangeChoice(
                        child(o, "input"), o.get("min_inclusive").getAsFloat(), o.get("max_exclusive").getAsFloat(),
                        child(o, "when_in_range"), child(o, "when_out_of_range"));
                case "interval_select" -> {
                    var thresholds = new ArrayList<Float>();
                    for (var el : o.getAsJsonArray("thresholds")) thresholds.add(el.getAsFloat());
                    var functions = new ArrayList<DensityFunctionData>();
                    for (var el : o.getAsJsonArray("functions")) functions.add(decode(el).getOrThrow(IllegalArgumentException::new));
                    yield new IntervalSelect(child(o, "input"), thresholds, functions);
                }
                case "spline" -> new Spline(decodeSpline(o.get("spline")));
                case "cache" -> new Cache(child(o, "input"));
                case "blend_density" -> new BlendDensity(child(o, "input"));
                case "upscale" -> new Upscale(child(o, "input"), axis(o.getAsJsonObject("x")),
                        axis(o.getAsJsonObject("y")), axis(o.getAsJsonObject("z")));
                case "slice" -> new Slice(enumVal(DensityFunctions.Axis.class, o.get("axis").getAsString()),
                        o.get("coordinate").getAsInt(), child(o, "input"));
                case "domain_warp" -> new DomainWarp(child(o, "input"),
                        optChild(o, "offset_x"), optChild(o, "offset_y"), optChild(o, "offset_z"));
                case "find_top_surface" -> new FindTopSurface(child(o, "density"), child(o, "upper_bound"),
                        o.get("lower_bound").getAsInt(), o.get("cell_height").getAsInt());
                default -> {
                    var unary = tryEnum(UnaryFunction.Type.class, path);
                    yield unary != null ? new Unary(unary, child(o, "input")) : new Custom(id, o);
                }
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static Either<Integer, VerticalAnchor> coord(JsonElement el) {
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) return Either.left(el.getAsInt());
        return Either.right(VerticalAnchor.CODEC.parse(JsonOps.INSTANCE, el).getOrThrow(IllegalArgumentException::new));
    }

    private static JsonElement encodeCoord(Either<Integer, VerticalAnchor> c) {
        return c.map(JsonPrimitive::new,
                anchor -> VerticalAnchor.CODEC.encodeStart(JsonOps.INSTANCE, anchor).getOrThrow(IllegalArgumentException::new));
    }

    private static DensityFunctionData child(JsonObject o, String key) {
        return decode(o.get(key)).getOrThrow(IllegalArgumentException::new);
    }

    private static Optional<DensityFunctionData> optChild(JsonObject o, String key) {
        return o.has(key) ? Optional.of(child(o, key)) : Optional.empty();
    }

    private static UpscaleFunction.Axis axis(JsonObject o) {
        return new UpscaleFunction.Axis(enumVal(UpscaleFunction.Mode.class, o.get("mode").getAsString()),
                o.get("cell_size").getAsInt());
    }

    private static JsonObject encodeAxis(UpscaleFunction.Axis axis) {
        var o = new JsonObject();
        o.addProperty("mode", axis.mode().name().toLowerCase(Locale.ROOT));
        o.addProperty("cell_size", axis.cellSize());
        return o;
    }

    private static SplineNode decodeSpline(JsonElement el) {
        if (el.isJsonPrimitive()) return new SplineNode.Constant(el.getAsFloat());
        var o = el.getAsJsonObject();
        var points = new ArrayList<SplinePoint>();
        for (var pt : o.getAsJsonArray("points")) {
            var po = pt.getAsJsonObject();
            points.add(new SplinePoint(po.get("location").getAsFloat(), decodeSpline(po.get("value")),
                    po.get("derivative").getAsFloat()));
        }
        return new SplineNode.Multipoint(child(o, "coordinate"), points);
    }

    private static JsonElement encodeSpline(SplineNode node) {
        return switch (node) {
            case SplineNode.Constant c -> new JsonPrimitive(c.value);
            case SplineNode.Multipoint m -> {
                var o = new JsonObject();
                o.add("coordinate", m.coordinate.toJson());
                var arr = new JsonArray();
                for (var pt : m.points) {
                    var po = new JsonObject();
                    po.addProperty("location", pt.location);
                    po.add("value", encodeSpline(pt.value));
                    po.addProperty("derivative", pt.derivative);
                    arr.add(po);
                }
                o.add("points", arr);
                yield o;
            }
        };
    }

    private static <E extends Enum<E>> E enumVal(Class<E> type, String name) {
        return Enum.valueOf(type, name.toUpperCase(Locale.ROOT));
    }

    private static <E extends Enum<E>> E tryEnum(Class<E> type, String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        for (E e : type.getEnumConstants()) if (e.name().equals(upper)) return e;
        return null;
    }

    private static DataResult<JsonElement> encode(DensityFunctionData value) {
        try {
            return DataResult.success(switch (value) {
                case Constant c -> new JsonPrimitive(c.value);
                case Ref r -> new JsonPrimitive(r.id.toString());
                case Custom c -> c.raw();
                case BlendAlpha ignored -> typed("minecraft:blend_alpha");
                case BlendOffset ignored -> typed("minecraft:blend_offset");
                case Beardifier ignored -> typed("minecraft:beardifier");
                case EndOuterIslands ignored -> typed("minecraft:end_outer_islands");
                case OldBlendedNoise n -> {
                    var o = typed("minecraft:old_blended_noise");
                    o.addProperty("xz_scale", n.xzScale);
                    o.addProperty("y_scale", n.yScale);
                    o.addProperty("xz_factor", n.xzFactor);
                    o.addProperty("y_factor", n.yFactor);
                    o.addProperty("smear_scale_multiplier", n.smearScaleMultiplier);
                    yield o;
                }
                case Noise n -> {
                    var o = typed("minecraft:noise");
                    o.addProperty("noise", n.noise.toString());
                    o.addProperty("xz_scale", n.xzScale);
                    o.addProperty("y_scale", n.yScale);
                    n.shiftX.ifPresent(s -> o.add("shift_x", s.toJson()));
                    n.shiftY.ifPresent(s -> o.add("shift_y", s.toJson()));
                    n.shiftZ.ifPresent(s -> o.add("shift_z", s.toJson()));
                    yield o;
                }
                case Shift s -> {
                    var o = typed("minecraft:shift");
                    o.addProperty("noise", s.noise.toString());
                    yield o;
                }
                case ShiftA s -> {
                    var o = typed("minecraft:shift_a");
                    o.addProperty("noise", s.noise.toString());
                    yield o;
                }
                case ShiftB s -> {
                    var o = typed("minecraft:shift_b");
                    o.addProperty("noise", s.noise.toString());
                    yield o;
                }
                case DistanceToPoint d -> {
                    var o = typed("minecraft:distance_to_point");
                    var arr = new JsonArray();
                    arr.add(d.x); arr.add(d.y); arr.add(d.z);
                    o.add("point", arr);
                    o.addProperty("metric", d.metric.name().toLowerCase(Locale.ROOT));
                    yield o;
                }
                case Gradient g -> {
                    var o = typed("minecraft:gradient");
                    o.addProperty("axis", g.axis.name().toLowerCase(Locale.ROOT));
                    if (g.tiling != DensityFunctions.Tiling.CLAMP_TO_EDGE)
                        o.addProperty("tiling", g.tiling.name().toLowerCase(Locale.ROOT));
                    o.add("from_coordinate", encodeCoord(g.fromCoordinate));
                    o.add("to_coordinate", encodeCoord(g.toCoordinate));
                    o.addProperty("from_value", g.fromValue);
                    o.addProperty("to_value", g.toValue);
                    yield o;
                }
                case Binary b -> {
                    var o = typed("minecraft:" + b.op.name().toLowerCase(Locale.ROOT));
                    o.add("left", b.left.toJson());
                    o.add("right", b.right.toJson());
                    yield o;
                }
                case Unary u -> {
                    var o = typed("minecraft:" + u.op.name().toLowerCase(Locale.ROOT));
                    o.add("input", u.input.toJson());
                    yield o;
                }
                case Round r -> {
                    var o = typed("minecraft:" + r.op.name().toLowerCase(Locale.ROOT));
                    o.add("input", r.input.toJson());
                    r.multiple.ifPresent(m -> o.add("multiple", m.toJson()));
                    yield o;
                }
                case Pow p -> {
                    var o = typed("minecraft:pow");
                    o.add("base", p.base.toJson());
                    o.add("exponent", p.exponent.toJson());
                    yield o;
                }
                case Lerp l -> {
                    var o = typed("minecraft:lerp");
                    o.add("alpha", l.alpha.toJson());
                    o.add("first", l.first.toJson());
                    o.add("second", l.second.toJson());
                    yield o;
                }
                case Clamp c -> {
                    var o = typed("minecraft:clamp");
                    o.add("input", c.input.toJson());
                    o.addProperty("min", c.min);
                    o.addProperty("max", c.max);
                    yield o;
                }
                case RangeChoice rc -> {
                    var o = typed("minecraft:range_choice");
                    o.add("input", rc.input.toJson());
                    o.addProperty("min_inclusive", rc.minInclusive);
                    o.addProperty("max_exclusive", rc.maxExclusive);
                    o.add("when_in_range", rc.whenInRange.toJson());
                    o.add("when_out_of_range", rc.whenOutOfRange.toJson());
                    yield o;
                }
                case IntervalSelect is -> {
                    var o = typed("minecraft:interval_select");
                    o.add("input", is.input.toJson());
                    var th = new JsonArray();
                    for (float f : is.thresholds) th.add(f);
                    o.add("thresholds", th);
                    var fn = new JsonArray();
                    for (var f : is.functions) fn.add(f.toJson());
                    o.add("functions", fn);
                    yield o;
                }
                case Spline s -> {
                    var o = typed("minecraft:spline");
                    o.add("spline", encodeSpline(s.spline));
                    yield o;
                }
                case Cache c -> {
                    var o = typed("minecraft:cache");
                    o.add("input", c.input.toJson());
                    yield o;
                }
                case BlendDensity b -> {
                    var o = typed("minecraft:blend_density");
                    o.add("input", b.input.toJson());
                    yield o;
                }
                case Upscale u -> {
                    var o = typed("minecraft:upscale");
                    o.add("input", u.input.toJson());
                    o.add("x", encodeAxis(u.x));
                    o.add("y", encodeAxis(u.y));
                    o.add("z", encodeAxis(u.z));
                    yield o;
                }
                case Slice s -> {
                    var o = typed("minecraft:slice");
                    o.addProperty("axis", s.axis.name().toLowerCase(Locale.ROOT));
                    o.addProperty("coordinate", s.coordinate);
                    o.add("input", s.input.toJson());
                    yield o;
                }
                case DomainWarp dw -> {
                    var o = typed("minecraft:domain_warp");
                    o.add("input", dw.input.toJson());
                    dw.offsetX.ifPresent(v -> o.add("offset_x", v.toJson()));
                    dw.offsetY.ifPresent(v -> o.add("offset_y", v.toJson()));
                    dw.offsetZ.ifPresent(v -> o.add("offset_z", v.toJson()));
                    yield o;
                }
                case FindTopSurface f -> {
                    var o = typed("minecraft:find_top_surface");
                    o.add("density", f.density.toJson());
                    o.add("upper_bound", f.upperBound.toJson());
                    o.addProperty("lower_bound", f.lowerBound);
                    o.addProperty("cell_height", f.cellHeight);
                    yield o;
                }
            });
        } catch (RuntimeException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static JsonObject typed(String type) {
        var o = new JsonObject();
        o.addProperty("type", type);
        return o;
    }

    default JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }

    static Constant constant(float value) { return new Constant(value); }
    static Ref ref(Identifier id) { return new Ref(id); }
    static Noise noise(Identifier noise, double xzScale, double yScale) {
        return new Noise(noise, xzScale, yScale, Optional.empty(), Optional.empty(), Optional.empty());
    }
    static Noise noise(Identifier noise, double xzScale, double yScale,
                       DensityFunctionData shiftX, DensityFunctionData shiftY, DensityFunctionData shiftZ) {
        return new Noise(noise, xzScale, yScale, Optional.ofNullable(shiftX), Optional.ofNullable(shiftY), Optional.ofNullable(shiftZ));
    }
    static OldBlendedNoise oldBlendedNoise(double xzScale, double yScale, double xzFactor, double yFactor, double smear) {
        return new OldBlendedNoise(xzScale, yScale, xzFactor, yFactor, smear);
    }
    static Shift shift(Identifier noise) { return new Shift(noise); }
    static ShiftA shiftA(Identifier noise) { return new ShiftA(noise); }
    static ShiftB shiftB(Identifier noise) { return new ShiftB(noise); }
    static EndOuterIslands endOuterIslands() { return new EndOuterIslands(); }
    static BlendAlpha blendAlpha() { return new BlendAlpha(); }
    static BlendOffset blendOffset() { return new BlendOffset(); }
    static Beardifier beardifier() { return new Beardifier(); }
    static DistanceToPoint distanceToPoint(int x, int y, int z, DistanceMetric metric) { return new DistanceToPoint(x, y, z, metric); }
    static Gradient gradient(DensityFunctions.Axis axis, int fromCoord, int toCoord, float fromValue, float toValue) {
        return new Gradient(axis, DensityFunctions.Tiling.CLAMP_TO_EDGE, Either.left(fromCoord), Either.left(toCoord), fromValue, toValue);
    }
    static Gradient gradient(DensityFunctions.Axis axis, VerticalAnchor fromCoord, VerticalAnchor toCoord, float fromValue, float toValue) {
        return new Gradient(axis, DensityFunctions.Tiling.CLAMP_TO_EDGE, Either.right(fromCoord), Either.right(toCoord), fromValue, toValue);
    }
    static Binary add(DensityFunctionData l, DensityFunctionData r) { return new Binary(BinaryFunction.Type.ADD, l, r); }
    static Binary sub(DensityFunctionData l, DensityFunctionData r) { return new Binary(BinaryFunction.Type.SUB, l, r); }
    static Binary mul(DensityFunctionData l, DensityFunctionData r) { return new Binary(BinaryFunction.Type.MUL, l, r); }
    static Binary div(DensityFunctionData l, DensityFunctionData r) { return new Binary(BinaryFunction.Type.DIV, l, r); }
    static Binary min(DensityFunctionData l, DensityFunctionData r) { return new Binary(BinaryFunction.Type.MIN, l, r); }
    static Binary max(DensityFunctionData l, DensityFunctionData r) { return new Binary(BinaryFunction.Type.MAX, l, r); }
    static Unary unary(UnaryFunction.Type op, DensityFunctionData input) { return new Unary(op, input); }
    static Round round(RoundFunction.Type op, DensityFunctionData input) { return new Round(op, input, Optional.empty()); }
    static Round round(RoundFunction.Type op, DensityFunctionData input, DensityFunctionData multiple) { return new Round(op, input, Optional.of(multiple)); }
    static Pow pow(DensityFunctionData base, DensityFunctionData exp) { return new Pow(base, exp); }
    static Lerp lerp(DensityFunctionData alpha, DensityFunctionData first, DensityFunctionData second) { return new Lerp(alpha, first, second); }
    static Clamp clamp(DensityFunctionData input, float min, float max) { return new Clamp(input, min, max); }
    static RangeChoice rangeChoice(DensityFunctionData input, float minInc, float maxExc, DensityFunctionData inRange, DensityFunctionData outRange) {
        return new RangeChoice(input, minInc, maxExc, inRange, outRange);
    }
    static IntervalSelect intervalSelect(DensityFunctionData input, List<Float> thresholds, List<DensityFunctionData> functions) {
        return new IntervalSelect(input, thresholds, functions);
    }
    static Spline spline(SplineNode node) { return new Spline(node); }
    static Cache cache(DensityFunctionData input) { return new Cache(input); }
    static BlendDensity blendDensity(DensityFunctionData input) { return new BlendDensity(input); }
    static Upscale upscale(DensityFunctionData input, UpscaleFunction.Axis x, UpscaleFunction.Axis y, UpscaleFunction.Axis z) {
        return new Upscale(input, x, y, z);
    }
    static Slice slice(DensityFunctions.Axis axis, int coord, DensityFunctionData input) { return new Slice(axis, coord, input); }
    static DomainWarp domainWarp(DensityFunctionData input, DensityFunctionData ox, DensityFunctionData oy, DensityFunctionData oz) {
        return new DomainWarp(input, Optional.ofNullable(ox), Optional.ofNullable(oy), Optional.ofNullable(oz));
    }
    static FindTopSurface findTopSurface(DensityFunctionData density, DensityFunctionData upper, int lower, int cellHeight) {
        return new FindTopSurface(density, upper, lower, cellHeight);
    }
    static <T> Custom custom(Identifier type, Codec<T> codec, T value) {
        var json = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
        return new Custom(type, json);
    }
}
