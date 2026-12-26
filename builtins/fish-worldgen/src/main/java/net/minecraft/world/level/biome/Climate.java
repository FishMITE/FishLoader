package net.minecraft.world.level.biome;

import com.mojang.datafixers.util.Pair;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Quantized climate space. The seventh search dimension is the parameter offset. */
public final class Climate {
    private Climate() {}

    public static long quantizeCoord(float v) { return (long) (v * 10000f); }
    public static float unquantizeCoord(long v) { return v / 10000f; }

    public record TargetPoint(long temperature, long humidity, long continentalness, long erosion, long depth, long weirdness) {
        long[] coordinates() { return new long[]{temperature,humidity,continentalness,erosion,depth,weirdness,0}; }
    }

    public static TargetPoint target(float t, float h, float c, float e, float d, float w) {
        return new TargetPoint(quantizeCoord(t), quantizeCoord(h), quantizeCoord(c), quantizeCoord(e),
                quantizeCoord(d), quantizeCoord(w));
    }

    public record Sampler(DensitySampler temperature, DensitySampler humidity, DensitySampler continentalness,
                          DensitySampler erosion, DensitySampler depth, DensitySampler weirdness) {
        public TargetPoint sample(int quartX, int quartY, int quartZ) {
            int x = quartX << 2, y = quartY << 2, z = quartZ << 2;
            return target(temperature.sampleValue(x,y,z), humidity.sampleValue(x,y,z), continentalness.sampleValue(x,y,z),
                    erosion.sampleValue(x,y,z), depth.sampleValue(x,y,z), weirdness.sampleValue(x,y,z));
        }
    }

    public record Parameter(long min, long max) {
        public Parameter {
            if (min > max) throw new IllegalArgumentException("Inverted interval");
        }
        public static Parameter point(float v) { return span(v,v); }
        public static Parameter span(float min, float max) {
            if (!(min <= max)) throw new IllegalArgumentException("Inverted interval");
            return new Parameter(quantizeCoord(min), quantizeCoord(max));
        }

        public long distance(long v) {
            // 26.4 uses an exclusive upper endpoint, even for the point representation.
            return Math.max(0, Math.max(v - max + 1, min - v));
        }

        long center() { return (min + max) / 2; }
    }

    public record ParameterPoint(Parameter temperature, Parameter humidity, Parameter continentalness,
                                 Parameter erosion, Parameter depth, Parameter weirdness, long offset) {
        Parameter[] bounds() {
            return new Parameter[]{temperature,humidity,continentalness,erosion,depth,weirdness,new Parameter(offset,offset)};
        }

        public long fitness(TargetPoint target) {
            return square(temperature.distance(target.temperature)) + square(humidity.distance(target.humidity))
                    + square(continentalness.distance(target.continentalness)) + square(erosion.distance(target.erosion))
                    + square(depth.distance(target.depth)) + square(weirdness.distance(target.weirdness)) + square(offset);
        }

        public boolean overlaps(ParameterPoint other) {
            if (offset != other.offset) return false;
            Parameter[] a = bounds(), b = other.bounds();
            for (int i = 0; i < 6; i++) {
                if (!a[i].equals(b[i]) && Math.max(a[i].min,b[i].min) >= Math.min(a[i].max,b[i].max)) return false;
            }
            return true;
        }
    }

    private static long square(long v) { return v*v; }

    public static ParameterPoint parameters(float t, float h, float c, float e, float d, float w, float offset) {
        return parameters(Parameter.point(t),Parameter.point(h),Parameter.point(c),Parameter.point(e),
                Parameter.point(d),Parameter.point(w),offset);
    }

    public static ParameterPoint parameters(Parameter t, Parameter h, Parameter c, Parameter e, Parameter d, Parameter w, float offset) {
        return new ParameterPoint(t,h,c,e,d,w,quantizeCoord(offset));
    }

    public static final class ParameterList<T> {
        private final List<Pair<ParameterPoint,T>> values;
        private final Node<T> root;
        private final ThreadLocal<Node<T>> previous = new ThreadLocal<>();

        public ParameterList(List<Pair<ParameterPoint,T>> values) {
            this.values = List.copyOf(values);
            if (values.isEmpty()) throw new IllegalArgumentException("Empty climate parameter list");
            var leaves = new ArrayList<Node<T>>();
            for (var entry : this.values) {
                leaves.add(new Node<>(entry.getFirst().bounds(), List.of(), Objects.requireNonNull(entry.getSecond())));
            }
            root = Node.build(leaves);
        }

        public List<Pair<ParameterPoint,T>> values() { return values; }

        public T findValueBruteForce(TargetPoint target) {
            return values.stream().min(Comparator.comparingLong(e -> e.getFirst().fitness(target))).orElseThrow().getSecond();
        }

        /** Ties keep the previous candidate on this thread, then use the R-tree traversal order. */
        public T findValue(TargetPoint target) {
            Node<T> winner = root.search(target.coordinates(),previous.get());
            previous.set(winner);
            return winner.value;
        }
    }

    private record Node<T>(Parameter[] bounds, List<Node<T>> children, T value) {
        private static final int FANOUT = 19;

        long distance(long[] target) {
            long total = 0;
            for (int i = 0; i < bounds.length; i++) total += square(bounds[i].distance(target[i]));
            return total;
        }

        Node<T> search(long[] target, Node<T> best) {
            if (children.isEmpty()) return this;
            long limit = best == null ? Long.MAX_VALUE : best.distance(target);
            for (var child : children) {
                long d = child.distance(target);
                if (d >= limit) continue;
                var candidate = child.search(target,best);
                long score = child == candidate ? d : candidate.distance(target);
                if (score < limit) {
                    best = candidate;
                    limit = score;
                }
            }
            return best;
        }

        static <T> Node<T> group(List<Node<T>> nodes) {
            Parameter[] box = nodes.getFirst().bounds.clone();
            for (var n : nodes) for (int i = 0; i < box.length; i++) {
                box[i] = new Parameter(Math.min(box[i].min,n.bounds[i].min), Math.max(box[i].max,n.bounds[i].max));
            }
            return new Node<>(box,List.copyOf(nodes),null);
        }

        static <T> void sort(List<Node<T>> nodes, int axis, boolean absolute) {
            nodes.sort((a,b) -> {
                for (int i = 0; i < 7; i++) {
                    int d = (axis+i)%7;
                    long x = a.bounds[d].center(), y = b.bounds[d].center();
                    int order = absolute ? Long.compare(Math.abs(x),Math.abs(y)) : Long.compare(x,y);
                    if (order != 0) return order;
                }
                return 0;
            });
        }

        static <T> Node<T> build(List<Node<T>> leaves) {
            if (leaves.size() == 1) return leaves.getFirst();
            if (leaves.size() <= FANOUT) {
                leaves.sort(Comparator.comparingLong(n -> Arrays.stream(n.bounds).mapToLong(p -> Math.abs(p.center())).sum()));
                return group(leaves);
            }
            int size = FANOUT;
            while ((long) size * FANOUT < leaves.size()) size *= FANOUT;
            long bestCost = Long.MAX_VALUE;
            int bestAxis = 0;
            List<Node<T>> groups = new ArrayList<>();
            for (int d = 0; d < 7; d++) {
                sort(leaves,d,false);
                var split = new ArrayList<Node<T>>();
                long cost = 0;
                for (int i = 0; i < leaves.size(); i += size) {
                    var bucket = group(leaves.subList(i,Math.min(i+size,leaves.size())));
                    split.add(bucket);
                    for (var p : bucket.bounds) cost += p.max-p.min;
                }
                if (cost < bestCost) {
                    groups = split;
                    bestCost = cost;
                    bestAxis = d;
                }
            }
            sort(groups,bestAxis,true);
            groups.replaceAll(n -> build(new ArrayList<>(n.children)));
            return group(groups);
        }
    }
}
