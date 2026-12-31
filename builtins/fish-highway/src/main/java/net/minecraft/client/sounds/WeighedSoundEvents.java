package net.minecraft.client.sounds;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.util.RandomSource;

public class WeighedSoundEvents implements Weighted<Sound> {
    private final List<Weighted<Sound>> list = new ArrayList<>();

    @Override
    public int getWeight() {
        int sum = 0;

        for (Weighted<Sound> sound : this.list) {
            sum += sound.getWeight();
        }

        return sum;
    }

    public Sound getSound(RandomSource random) {
        int weight = this.getWeight();
        if (!this.list.isEmpty() && weight != 0) {
            int index = random.nextInt(weight);

            for (Weighted<Sound> weighted : this.list) {
                index -= weighted.getWeight();
                if (index < 0) {
                    return weighted.getSound(random);
                }
            }

            return null;
        } else {
            return null;
        }
    }

    public void addSound(Weighted<Sound> sound) {
        this.list.add(sound);
    }

}
