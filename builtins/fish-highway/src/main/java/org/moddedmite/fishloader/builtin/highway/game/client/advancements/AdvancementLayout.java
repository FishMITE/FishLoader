package org.moddedmite.fishloader.builtin.highway.game.client.advancements;

import java.util.*;

/** Compact a forest by comparing sibling contours at each shared depth. */
final class AdvancementLayout {
    record Cell<T>(T key, int x, int y) {}

    // Store the root last so that adding a parent to a long chain is constant time.
    private record Span(double top, double bottom) {}
    private static final class Contour {
        final List<Span> columns = new ArrayList<>();
        double shift;

        Span column(int depth) {
            return columns.get(columns.size() - 1 - depth);
        }

        // Place a subtree below its preceding siblings, leaving at least one row per cell.
        double separation(Contour next) {
            double gap = 0;
            for (int d = 0; d < Math.min(columns.size(), next.columns.size()); d++)
                gap = Math.max(gap, column(d).bottom + shift + 27 - next.column(d).top - next.shift);
            return gap;
        }

        Contour merge(Contour next) {
            Contour result = columns.size() >= next.columns.size() ? this : next;
            for (int d = 0; d < Math.min(columns.size(), next.columns.size()); d++) {
                double top = column(d).top + shift - result.shift;
                double bottom = next.column(d).bottom + next.shift - result.shift;
                result.columns.set(result.columns.size() - 1 - d, new Span(top, bottom));
            }
            return result;
        }
    }

    private static <T> Contour pack(List<T> children, Map<T,Contour> contours, Map<T,Double> offsets) {
        Contour combined = new Contour();
        double last = 0;
        for (T child : children) {
            var branch = contours.remove(child);
            last = combined.separation(branch);
            offsets.put(child, last);
            branch.shift += last;
            combined = combined.merge(branch);
        }
        // Keep fractional rows until all ancestor offsets have been applied.
        for (T child : children) offsets.put(child, offsets.get(child) - last / 2);
        combined.shift -= last / 2;
        combined.columns.add(new Span(-combined.shift, -combined.shift));
        return combined;
    }

    static <T> List<Cell<T>> layout(List<T> roots, Map<T,List<T>> children) {
        // Iterative passes also work for deep data-pack trees.
        var order = new ArrayList<>(roots);
        for (int i = 0; i < order.size(); i++) order.addAll(children.getOrDefault(order.get(i), List.of()));
        var contours = new HashMap<T,Contour>();
        var rows = new HashMap<T,Double>();
        for (T key : order.reversed()) contours.put(key, pack(children.getOrDefault(key, List.of()), contours, rows));
        pack(roots, contours, rows);
        var columns = new HashMap<T,Integer>();
        double min = 0;
        for (T key : order) {
            double y = rows.get(key);
            min = Math.min(min, y);
            for (T child : children.getOrDefault(key, List.of())) {
                rows.put(child, rows.get(child) + y);
                columns.put(child, columns.getOrDefault(key, 0) + 28);
            }
        }
        var result = new ArrayList<Cell<T>>(order.size());
        for (T key : order) result.add(new Cell<>(key, columns.getOrDefault(key, 0), (int)(rows.get(key) - min)));
        return result;
    }
}
