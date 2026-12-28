package example;

import java.util.List;
import com.google.gson.JsonParser;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityLibrary;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;

public final class SamplerMod implements ModInitializer {
    public void onInitialize() {
        var id = Identifier.parse("example:layer");
        var snapshot = new DensityTypes().build().reload(17,WorldgenRandom.Algorithm.LEGACY,List.of(),
                List.of(new DensityLibrary.Source(id,"sample",JsonParser.parseString("0.625"))));
        if (snapshot.get(id).sampleValue(4,3,4) != 0.625f) throw new AssertionError("Sampler");
        System.out.println("Sampler verified");
    }
}
