package org.moddedmite.fishloader.builtin.highway.game.worldgen.density;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.*;
import net.minecraft.world.level.levelgen.densityfunction.generator.NoiseFunction;
import net.minecraft.world.level.levelgen.densityfunction.op.*;
import net.minecraft.world.level.levelgen.densityfunction.op.upscale.UpscaleFunction;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.Noise;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.JsonFields.*;

/** Resolves graph edges and seed-dependent generators once, before publishing the graph. */
record DensityDecoder(DensityTypes types, RandomState state, Function<Identifier, DensityFunction> resolve) {
    private static final DensityFunction ZERO = constant(0);
    private static final DensityFunction ONE = constant(1);
    private static final Set<String> GRAPH_TYPES = graphTypes();

    private static Set<String> graphTypes() {
        var names = new HashSet<>(Set.of("noise", "end_outer_islands", "distance_to_point", "shift", "shift_a",
                "shift_b", "blend_alpha", "blend_offset", "beardifier", "pow", "spline", "lerp", "clamp",
                "range_choice", "interval_select", "cache", "blend_density", "upscale", "slice", "find_top_surface",
                "domain_warp", "old_blended_noise"));
        for (Enum<?>[] group : new Enum<?>[][]{BinaryFunction.Type.values(), UnaryFunction.Type.values(), RoundFunction.Type.values()}) {
            for (var type : group) names.add(type.name().toLowerCase(Locale.ROOT));
        }
        return Set.copyOf(names);
    }

    static boolean reserved(Identifier type) {
        return type.getNamespace().equals("minecraft") && GRAPH_TYPES.contains(type.getPath());
    }

    private static DensityFunction constant(float value) {
        return new DensityFunction.Leaf(new DensityFunctions.Constant(value));
    }

    DensityFunction decode(JsonElement json) {
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
            return resolve.apply(Identifier.parse(json.getAsString()));
        }
        if (json.isJsonObject() && json.getAsJsonObject().has("type")) {
            var o = json.getAsJsonObject();
            Identifier type = Identifier.parse(string(o.get("type"), "type"));
            if (reserved(type)) return graph(type.getPath(), o);
        }
        return new DensityFunction.Leaf(types.decode(json));
    }

    DensityFunction child(JsonObject o, String name) {
        try {
            return decode(field(o,name));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("$." + name + " " + e.getMessage(), e);
        }
    }

    private DensityFunction optional(JsonObject o, String name) {
        return o.has(name) ? child(o,name) : ZERO;
    }

    private Noise noise(JsonObject o) {
        try {
            return state.noise(Identifier.parse(string(field(o,"noise"),"noise")));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("$.noise " + e.getMessage(), e);
        }
    }

    private DensityFunction graph(String type, JsonObject o) {
        return switch (type) {
            case "blend_alpha" -> (c,x,y,z) -> c.inputs().alpha().sampleValue(x,y,z);
            case "blend_offset" -> (c,x,y,z) -> c.inputs().offset().sampleValue(x,y,z);
            case "beardifier" -> (c,x,y,z) -> c.inputs().beardifier().sampleValue(x,y,z);
            case "end_outer_islands" -> new DensityFunction.Leaf(state.outerIslands());
            case "old_blended_noise" -> new DensityFunction.Leaf(state.blended(new BlendedNoise(
                    number(o,"xz_scale"), number(o,"y_scale"), number(o,"xz_factor"),
                    number(o,"y_factor"), number(o,"smear_scale_multiplier"))));
            case "noise" -> new NoiseFunction(noise(o), number(o,"xz_scale"), number(o,"y_scale"),
                    optional(o,"shift_x"), optional(o,"shift_y"), optional(o,"shift_z"));
            case "shift", "shift_a", "shift_b" -> {
                Noise n = noise(o);
                yield switch (type) {
                    case "shift_a" -> (c,x,y,z) -> n.get(x*0.25,0,z*0.25)*4;
                    case "shift_b" -> (c,x,y,z) -> n.get(z*0.25,x*0.25,0)*4;
                    default -> (c,x,y,z) -> n.get(x*0.25,y*0.25,z*0.25)*4;
                };
            }
            case "distance_to_point" -> {
                var p = array(o,"point");
                if (p.size() != 3) throw new IllegalArgumentException("Expected three $.point coordinates");
                int a = integer(p.get(0),"point[0]"), b = integer(p.get(1),"point[1]"), d = integer(p.get(2),"point[2]");
                var metric = choice(o,"metric",DistanceMetric.class);
                yield (c,x,y,z) -> metric.compute(a-x,b-y,d-z);
            }
            case "add", "sub", "mul", "div", "min", "max" -> new BinaryFunction(
                    BinaryFunction.Type.valueOf(type.toUpperCase(Locale.ROOT)), child(o,"left"), child(o,"right"));
            case "round", "floor", "ceil", "truncate" -> new RoundFunction(
                    RoundFunction.Type.valueOf(type.toUpperCase(Locale.ROOT)), child(o,"input"),
                    o.has("multiple") ? child(o,"multiple") : ONE);
            case "pow" -> {
                var base = child(o,"base");
                var exponent = child(o,"exponent");
                yield DensityFunctions.pow(base, exponent);
            }
            case "spline" -> spline(field(o,"spline"));
            case "lerp" -> {
                var alpha = child(o,"alpha");
                var first = child(o,"first");
                var second = child(o,"second");
                yield (c,x,y,z) -> {
                    float t = alpha.sampleValue(c,x,y,z);
                    if (t == 1) return second.sampleValue(c,x,y,z);
                    float a = first.sampleValue(c,x,y,z);
                    return t == 0 ? a : a + t * (second.sampleValue(c,x,y,z) - a);
                };
            }
            case "clamp" -> {
                var input = child(o,"input");
                float lo = value(o,"min"), hi = value(o,"max");
                if (lo > hi) throw new IllegalArgumentException("$.min exceeds $.max");
                yield DensityFunctions.clamp(input,lo,hi);
            }
            case "range_choice" -> {
                var input = child(o,"input");
                float lo = value(o,"min_inclusive"), hi = value(o,"max_exclusive");
                var inside = child(o,"when_in_range");
                var outside = child(o,"when_out_of_range");
                yield (c,x,y,z) -> {
                    float v = input.sampleValue(c,x,y,z);
                    return (v >= lo && v < hi ? inside : outside).sampleValue(c,x,y,z);
                };
            }
            case "interval_select" -> intervals(o);
            case "cache" -> child(o,"input").cached();
            case "blend_density" -> {
                var input = child(o,"input");
                yield (c,x,y,z) -> c.inputs().blender().blend(x,y,z,input.sampleValue(c,x,y,z));
            }
            case "upscale" -> new UpscaleFunction(child(o,"input"), axis(o,"x"), axis(o,"y"), axis(o,"z"));
            case "slice" -> {
                var input = child(o,"input");
                int k = integer(o,"coordinate");
                yield switch (choice(o,"axis",DensityFunctions.Axis.class)) {
                    case X -> (c,x,y,z) -> input.sampleValue(c,k,y,z);
                    case Y -> (c,x,y,z) -> input.sampleValue(c,x,k,z);
                    case Z -> (c,x,y,z) -> input.sampleValue(c,x,y,k);
                };
            }
            case "domain_warp" -> {
                var input = child(o,"input");
                var dx = optional(o,"offset_x");
                var dy = optional(o,"offset_y");
                var dz = optional(o,"offset_z");
                if (dx.equals(ZERO) && dy.equals(ZERO) && dz.equals(ZERO)) {
                    throw new IllegalArgumentException("Expected nonzero $.offset_x, $.offset_y or $.offset_z");
                }
                yield (c,x,y,z) -> input.sampleValue(c,x+(int)dx.sampleValue(c,x,y,z),
                        y+(int)dy.sampleValue(c,x,y,z),z+(int)dz.sampleValue(c,x,y,z));
            }
            case "find_top_surface" -> surface(o);
            default -> new UnaryFunction(UnaryFunction.Type.valueOf(type.toUpperCase(Locale.ROOT)), child(o,"input"));
        };
    }

    private UpscaleFunction.Axis axis(JsonObject o, String key) {
        JsonObject axis = field(o,key).getAsJsonObject();
        return new UpscaleFunction.Axis(choice(axis,"mode",UpscaleFunction.Mode.class), integer(axis,"cell_size"));
    }

    private DensityFunction surface(JsonObject o) {
        var density = child(o,"density");
        var upper = child(o,"upper_bound");
        int lower = integer(o,"lower_bound"), step = integer(o,"cell_height");
        if (lower < -4064 || lower > 4062) throw new IllegalArgumentException("Invalid $.lower_bound");
        if (step < 1) throw new IllegalArgumentException("Expected positive $.cell_height");
        return (c,x,y,z) -> {
            int top = (int) Math.floor(upper.sampleValue(c,x,y,z) / step) * step;
            for (long h = top; h > lower; h -= step) {
                if (density.sampleValue(c,x,(int)h,z) > 0) return h;
            }
            return lower;
        };
    }

    private DensityFunction intervals(JsonObject o) {
        var input = child(o,"input");
        var bounds = array(o,"thresholds");
        var functions = array(o,"functions");
        if (bounds.isEmpty() || functions.size() != bounds.size() + 1) {
            throw new IllegalArgumentException("Expected one more $.functions entry than $.thresholds");
        }
        float[] limits = new float[bounds.size()];
        DensityFunction[] options = new DensityFunction[functions.size()];
        for (int i = 0; i < limits.length; i++) {
            limits[i] = value(bounds.get(i),"thresholds[" + i + "]");
            if (i > 0 && limits[i] < limits[i-1]) throw new IllegalArgumentException("Unsorted $.thresholds");
        }
        for (int i = 0; i < options.length; i++) options[i] = decode(functions.get(i));
        return (c,x,y,z) -> {
            float v = input.sampleValue(c,x,y,z);
            int i = 0;
            while (i < limits.length && !(v < limits[i])) i++;
            return options[i].sampleValue(c,x,y,z);
        };
    }

    private DensityFunction spline(JsonElement element) {
        if (element.isJsonPrimitive()) return constant(value(element,"spline"));
        JsonObject spline = element.getAsJsonObject();
        var coordinate = child(spline,"coordinate");
        var points = new ArrayList<SplineFunction.Point>();
        for (var point : array(spline,"points")) {
            var p = point.getAsJsonObject();
            points.add(new SplineFunction.Point(value(p,"location"), spline(field(p,"value")), value(p,"derivative")));
        }
        return new SplineFunction(coordinate, points);
    }
}
