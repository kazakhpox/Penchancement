package net.penchancement.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TridentItem;
import net.penchancement.effect.WaterMemory;

/** Amphibious: Riptide's "in water or rain" asks {@link WaterMemory}, which remembers the water for a while after leaving it. */
@Mixin(TridentItem.class)
public abstract class TridentItemMixin {
    @WrapOperation(method = {"use", "releaseUsing"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"))
    private boolean penchancement$amphibious(Player player, Operation<Boolean> original) {
        return original.call(player) || WaterMemory.wetEnough(player);
    }
}
