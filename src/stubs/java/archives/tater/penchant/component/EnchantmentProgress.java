// Compile-only stub: the signature of the one Penchant method this mod calls, with no code. Never shipped; the real class is
// there at run time (Penchant is a required dependency).
package archives.tater.penchant.component;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class EnchantmentProgress {
    private EnchantmentProgress() {
    }

    /** Adds progress to every enchantment on the stack, levelling them up as their progress fills. */
    public static void addToProgress(ItemStack stack, int increase, @Nullable LivingEntity user) {
        throw new AssertionError();
    }
}
