package io.github.aplite36.tactile.fabric.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets a controller button count as one press of a key binding, like a real key does. */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    @Accessor("clickCount")
    int tactile$getClickCount();

    @Accessor("clickCount")
    void tactile$setClickCount(int count);

    //? if <1.21.9 {
    /*@Accessor("ALL")
    static java.util.Map<String, KeyMapping> tactile$all() {
        throw new AssertionError();
    }
    *///?}
}
