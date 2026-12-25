package io.github.aplite36.tactile.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The game's own sound files, decoded to mono for the grip converter. They're read from the
 * game's resources (so resource packs change the feel too) and never shipped with the mod.
 */
final class SoundFiles {
    /** Decoded sounds kept around, oldest dropped first. A typical sound is 20 to 200 KB of floats. */
    private static final int KEEP = 160;

    /** Seconds of a file to read. A resource pack can put a whole song behind an effect, 40 MB when decoded. */
    private static final int LONGEST_S = 30;

    /** A decoded sound: mono samples at their own rate. */
    record Pcm(float[] mono, int rate) {
    }

    private final RandomSource random = RandomSource.create();
    private final Map<Identifier, Pcm> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Identifier, Pcm> eldest) {
            return size() > KEEP;
        }
    };

    /** One of the event's recordings, chosen like the game chooses. Null if the event is unknown. */
    Sound pick(Identifier event) {
        WeighedSoundEvents w = Minecraft.getInstance().getSoundManager().getSoundEvent(event);
        if (w == null) return null;
        Sound s = w.getSound(random);
        return s;
    }

    /** The file's samples, decoded and averaged to mono. Null if it can't be read. Any thread. */
    Pcm load(Sound sound) {
        Identifier path = sound.getPath();
        synchronized (cache) {
            // A file that can't be read is kept as null, so it isn't tried again for every sound.
            if (cache.containsKey(path)) return cache.get(path);
        }
        Pcm pcm = decode(path);
        synchronized (cache) {
            cache.put(path, pcm);
        }
        return pcm;
    }

    void clear() {
        synchronized (cache) {
            cache.clear();
        }
    }

    private static Pcm decode(Identifier path) {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(path);
             JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
            int channels = Math.max(1, ogg.getFormat().getChannels());
            int rate = Math.round(ogg.getFormat().getSampleRate());
            FloatList all = new FloatList();
            int most = LONGEST_S * rate * channels;
            while (all.size < most && ogg.readChunk(all::add)) {
                // readChunk hands over one decoded block at a time
            }
            int frames = all.size / channels;
            float[] mono = new float[frames];
            for (int i = 0; i < frames; i++) {
                float sum = 0;
                for (int c = 0; c < channels; c++) sum += all.data[i * channels + c];
                mono[i] = sum / channels;
            }
            return new Pcm(mono, rate);
        } catch (Exception e) {
            TactileClient.LOG.debug("Tactile: couldn't decode {} for haptics", path, e);
            return null;
        }
    }

    /** A growable float array, so decoding doesn't box every sample. */
    private static final class FloatList {
        float[] data = new float[1 << 15];
        int size;

        void add(float v) {
            if (size == data.length) data = java.util.Arrays.copyOf(data, size * 2);
            data[size++] = v;
        }
    }
}
