package org.moddedmite.fishloader.builtin.highway.game.advancements;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AdvancementLayoutTest {
    @Test void compactUnrelatedColumns() {
        var cells = AdvancementLayout.layout(List.of("root"), Map.of(
                "root", List.of("a", "b", "c"), "a", List.of("x", "y"), "c", List.of("z")));
        assertEquals(List.of(27, 0, 27, 54, -13, 14, 54),
                cells.stream().map(cell -> cell.y() - cells.get(1).y()).toList());
        assertEquals(List.of(0, 28, 28, 28, 56, 56, 56), cells.stream().map(AdvancementLayout.Cell::x).toList());
    }

    @Test void separateBranchesAtEverySharedDepth() {
        var cells = AdvancementLayout.layout(List.of(0, 1), Map.of(0, List.of(2, 3, 4), 1, List.of(5, 6, 7)));
        assertEquals(List.of(27, 108, 0, 27, 54, 81, 108, 135), cells.stream().map(AdvancementLayout.Cell::y).toList());
    }

    @Test void longChainsUseOneRow() {
        Map<Integer,List<Integer>> children = new HashMap<>();
        for (int i = 0; i < 10000; i++) children.put(i, List.of(i + 1));
        var cells = AdvancementLayout.layout(List.of(0), children);
        assertEquals(10001, cells.size());
        assertEquals(new AdvancementLayout.Cell<>(10000, 280000, 0), cells.getLast());
    }
}
