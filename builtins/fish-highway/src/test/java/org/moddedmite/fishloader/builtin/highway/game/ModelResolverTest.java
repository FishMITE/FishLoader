package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModelResolverTest {
    private static JsonObject json(String text) { return JsonParser.parseString(text).getAsJsonObject(); }
    private static final List<Map<String,String>> STATES = List.of(Map.of("lit","false"), Map.of("lit","true"));
    private static final JsonObject ITEM = json("{model:{type:'minecraft:model',model:'test:block/a'}}");

    @Test void parentAndAliasesUseChildOverrides() {
        var resolver = new ModelResolver(id -> switch (id.getPath()) {
            case "block/a" -> json("{parent:'test:block/base', textures:{material:'test:block/child'}}");
            default -> json("{parent:'block/cube_all',textures:{all:'#material',material:'test:block/base'}}");
        });
        assertEquals(Collections.nCopies(6, Identifier.parse("test:block/child")), resolver.item(ITEM, true));
        assertThrows(IllegalArgumentException.class, () -> resolver.item(ITEM, false));
        assertThrows(IllegalArgumentException.class, () -> resolver.item(json("{model:{type:'range_dispatch'}}"), false));
    }

    @Test void cyclesAndUnresolvedAliases() {
        for (var model : List.of("{parent:'test:block/a'}", "{parent:'block/cube_all',textures:{all:'#a',a:'#all'}}",
                "{parent:'block/cube_all',textures:{all:'#missing'}}", "{parent:'../escape'}")) {
            var resolver = new ModelResolver(id -> json(model));
            assertThrows(IllegalArgumentException.class, () -> resolver.item(ITEM, true));
        }
    }

    @Test void selectorsMustPartitionStates() {
        var resolver = new ModelResolver(id -> json("{parent:'block/cube_all',textures:{all:'test:block/a'}}"));
        for (var choices : List.of("'lit=true':{model:'a'}", "'':{model:'a'},'lit=true':{model:'b'}",
                "'lit=true,lit=false':{model:'a'}", "'bad=false':{model:'a'}", "'':{model:'a',y:45}")) {
            assertThrows(IllegalArgumentException.class, () -> resolver.variants(json("{variants:{" + choices + "}}"), STATES));
        }
    }

    @Test void rotateHorizontalFaces() {
        var resolver = new ModelResolver(id -> json("{parent:'block/orientable',textures:{front:'block/f',side:'block/s',top:'block/t'}}"));
        for (int turns = 0; turns < 4; turns++) {
            var rows = resolver.variants(json("{variants:{'':{model:'a',y:" + turns * 90 + "}}}"), STATES);
            assertEquals(List.of(2,5,3,4).get(turns).intValue(), rows.getFirst().indexOf(Identifier.parse("block/f")));
            assertEquals(rows.getFirst(), rows.getLast());
        }
    }
}
