package net.minecraft.client.resources.sounds;

import java.util.List;

public class SoundEventRegistration {
    private final List<Sound> sounds;
    private final boolean replace;
    // R196 keeps the translation key until chat components are available.
    public final String subtitle;

    public SoundEventRegistration(List<Sound> sounds, boolean replace, String subtitle) {
        this.sounds = sounds;
        this.replace = replace;
        this.subtitle = subtitle;
    }

    public List<Sound> getSounds() {
        return this.sounds;
    }

    public boolean isReplace() {
        return this.replace;
    }
}
