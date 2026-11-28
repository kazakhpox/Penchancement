package net.penchancement.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.penchancement.ModEnchantments;

/**
 * Buoy: the top of water is solid underfoot for a player wearing it, at the surface itself, so they walk on the water rather
 * than wade in it (vanilla's floor for striders sits half a block down). Sneaking lets them through.
 */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockMixin {
    @Unique
    private static final VoxelShape PENCHANCEMENT_SURFACE = Block.box(0, 0, 0, 16, 15, 16);

    @Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
    private void penchancement$buoy(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
                                    CallbackInfoReturnable<VoxelShape> cir) {
        if (context instanceof EntityCollisionContext entityContext && entityContext.getEntity() instanceof Player player
                && state.getFluidState().is(FluidTags.WATER) && !level.getFluidState(pos.above()).is(FluidTags.WATER)
                && !player.isShiftKeyDown() && context.isAbove(PENCHANCEMENT_SURFACE, pos, true) && ModEnchantments.BUOY.level(player) > 0) {
            cir.setReturnValue(PENCHANCEMENT_SURFACE);
        }
    }
}
