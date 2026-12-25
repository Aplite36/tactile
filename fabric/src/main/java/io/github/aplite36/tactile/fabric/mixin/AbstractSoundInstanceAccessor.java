package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The pitch a sound was asked for, readable before the game has picked which sound file to play. */
@Mixin(AbstractSoundInstance.class)
public interface AbstractSoundInstanceAccessor {
    @Accessor("pitch")
    float tactile$rawPitch();

    @Accessor("volume")
    float tactile$rawVolume();
}
