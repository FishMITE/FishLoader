package net.minecraft.world.item.enchantment;

import java.util.Random;
import org.junit.jupiter.api.Test;
import static net.minecraft.world.item.enchantment.EnchantmentValueEffect.RemoveBinomial.sample;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RemoveBinomialTest {
    @Test void smallCountsUseOneDrawPerUnit() {
        var rng = new Random(42);
        var control = new Random(42);
        int kept = 0;
        for (int i = 0; i < 15; i++) if (control.nextFloat() >= 0.4F) kept++;
        assertEquals((float)kept, sample(rng, 15, 0.4F));
        assertEquals(control.nextLong(), rng.nextLong());
        assertEquals(0F, sample(rng, 12, 1));
        assertEquals(12F, sample(rng, 12, 0));
        assertEquals(-2F, sample(rng, -2, 1));
    }

    @Test void largeCountsUseGaussianOnlyAwayFromTheTails() {
        var rng = new Random() {
            public double nextGaussian() { return 1; }
            public float nextFloat() { return 0.5F; }
            public double nextDouble() { return 0.99; }
        };
        assertEquals(128F, sample(rng, 128, 0.5F));
        assertEquals(93F, sample(rng, 200, 0.5F)); // 200 - round(100 + sqrt(50))
        assertEquals(200F, sample(rng, 200, 0.01F));
        assertEquals(100000F, sample(rng, 100000, 0.00001F));
        assertEquals(0F, sample(rng, 100000, 0.99999F));
    }
}
