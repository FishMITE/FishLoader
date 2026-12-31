package org.moddedmite.fishloader.builtin.highway.game.client.sound;

import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.Music;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.*;
import net.neoforged.neoforge.common.extensions.ILevelExtension;
import paulscode.sound.SoundSystem;
import static net.minecraft.world.attribute.EnvironmentAttributes.*;

/** R196 Paulscode sources owned by the current world and sound bank. */
public final class EnvironmentAudio {
    public interface Access { void highway$audio(Minecraft mc); }

    private final RandomSource random = RandomSource.create();
    private final Map<Identifier, Integer> fades = new HashMap<>();
    private final Map<Identifier, Float> volumes = new HashMap<>();
    private SoundSystem system;
    private World world;
    private float moodiness;
    private Music current;
    private int delay = 100;
    private float musicGain;
    private static final String MUSIC = "HighwayMusic";

    public void reset() {
        if (system != null) {
            for (var id : fades.keySet()) system.removeSource("HighwayLoop/" + id);
            if (current != null) system.removeSource(MUSIC);
        }
        fades.clear();
        volumes.clear();
        current = null;
        delay = 100;
        moodiness = 0;
        world = null;
        system = null;
    }

    public void tick(Minecraft mc, SoundSystem engine) {
        if (world != mc.theWorld || system != engine || mc.thePlayer == null) reset();
        if (engine == null || mc.theWorld == null || mc.thePlayer == null || mc.thePlayer.worldObj != mc.theWorld) return;
        world = mc.theWorld;
        system = engine;
        var player = mc.thePlayer;
        var pos = Vec3.createVectorHelper(player.posX, player.posY, player.posZ);
        var env = ((ILevelExtension)world).environmentAttributes();
        var sounds = env.getValue(AMBIENT_SOUNDS, pos);
        float volume = mc.gameSettings.soundVolume;
        updateLoops(volume > 0 ? sounds.loop().map(h -> h.value().location()).orElse(null) : null, volume);
        if (volume > 0) {
            for (var addition : sounds.additions()) {
                if (random.nextDouble() < addition.tickChance())
                    mc.sndManager.playSoundFX(addition.soundEvent().value().location().toString(), 1, 1);
            }
            sounds.mood().ifPresent(mood -> updateMood(mc, mood));
        }
        var music = env.getValue(BACKGROUND_MUSIC, pos).select(player.capabilities.isCreativeMode,
                player.isInsideOfMaterial(Material.water)).orElse(null);
        updateMusic(music, mc.gameSettings.musicVolume * env.getValue(MUSIC_VOLUME, pos));
    }

    private void updateLoops(Identifier desired, float volume) {
        if (desired != null && !fades.containsKey(desired)) {
            var clip = ClientSounds.select(desired, random);
            if (clip != null) {
                String name = "HighwayLoop/" + desired;
                var entry = clip.entry();
                if (clip.sound().shouldStream())
                    system.newStreamingSource(false, name, entry.getSoundUrl(), entry.getSoundName(), true, 0,0,0,0,0);
                else system.newSource(false, name, entry.getSoundUrl(), entry.getSoundName(), true, 0,0,0,0,0);
                system.setPitch(name, clip.pitch());
                system.setVolume(name, 0);
                system.play(name);
                fades.put(desired, 0);
                volumes.put(desired, clip.volume());
            }
        }
        fades.entrySet().removeIf(entry -> {
            var id = entry.getKey();
            int fade = Math.min(40, entry.getValue() + (id.equals(desired) ? 1 : -1));
            String name = "HighwayLoop/" + id;
            if (fade <= 0) {
                system.removeSource(name);
                volumes.remove(id);
                return true;
            }
            entry.setValue(fade);
            system.setVolume(name, volumes.get(id) * volume * fade / 40f);
            return false;
        });
    }

    private void updateMood(Minecraft mc, AmbientMoodSettings mood) {
        // Native cave ambience already runs in R196.
        if (mood.equals(AmbientMoodSettings.LEGACY_CAVE_SETTINGS)) return;
        int radius = mood.blockSearchExtent();
        if (radius < 0 || radius > Integer.MAX_VALUE / 2 || mood.tickDelay() <= 0) return;
        int span = radius * 2 + 1;
        var p = mc.thePlayer;
        double eye = p.posY + p.getEyeHeight();
        int x = (int)Math.floor(p.posX) + random.nextInt(span) - radius;
        int y = (int)Math.floor(eye) + random.nextInt(span) - radius;
        int z = (int)Math.floor(p.posZ) + random.nextInt(span) - radius;
        if (!world.blockExists(x,y,z)) return;
        int sky = world.getSavedLightValue(EnumSkyBlock.Sky,x,y,z);
        moodiness -= sky > 0 ? sky / 15f * .001f : (world.getSavedLightValue(EnumSkyBlock.Block,x,y,z) - 1f) / mood.tickDelay();
        moodiness = Math.max(0, moodiness);
        if (moodiness < 1) return;
        double dx = x + .5 - p.posX, dy = y + .5 - eye, dz = z + .5 - p.posZ;
        double length = Math.sqrt(dx*dx + dy*dy + dz*dz);
        double scale = length == 0 ? 1 : 1 + mood.soundPositionOffset() / length;
        mc.sndManager.playSound(mood.soundEvent().value().location().toString(),
                (float)(p.posX + dx*scale), (float)(eye + dy*scale), (float)(p.posZ + dz*scale), 1, 1);
        moodiness = 0;
    }

    private void updateMusic(Music next, float volume) {
        if (current != null) {
            boolean replace = next != null && next.replaceCurrentMusic()
                    && !current.sound().value().equals(next.sound().value());
            if (replace || !system.playing(MUSIC)) {
                system.removeSource(MUSIC);
                delay = replace ? random.nextInt(next.minDelay()/2 + 1)
                        : current.minDelay() + (int)(random.nextDouble() * Math.max(1L, current.maxDelay() - (long)current.minDelay() + 1));
                current = null;
            } else {
                system.setVolume(MUSIC, musicGain * volume);
                return;
            }
        }
        if (next == null || volume <= 0 || system.playing("streaming") || system.playing("BgMusic")) return;
        delay = Math.min(delay, next.maxDelay());
        if (--delay > 0) return;
        var clip = ClientSounds.select(next.sound().value().location(), random);
        if (clip == null) { delay = 100; return; }
        current = next;
        musicGain = clip.volume();
        system.backgroundMusic(MUSIC, clip.entry().getSoundUrl(), clip.entry().getSoundName(), false);
        system.setPitch(MUSIC, clip.pitch());
        system.setVolume(MUSIC, musicGain * volume);
        system.play(MUSIC);
    }
}
