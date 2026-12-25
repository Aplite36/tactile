//? if <26.4 {
/*package io.github.aplite36.tactile.fabric.mixin.old;

import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/^* Where the lines of a sign are: the screen draws them itself, around a fixed height. ^/
@Mixin(AbstractSignEditScreen.class)
public interface SignScreenAccessor {
    @Accessor("sign")
    SignBlockEntity tactile$getSign();

    //? if >=1.21.9 {
    @Invoker("getSignYOffset")
    float tactile$getMiddle();
    //?}
}
*///?}
