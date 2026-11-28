package net.penchancement.effect;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.penchancement.ModEnchantments;

/**
 * Molten (swords and tools, in place of Fire Aspect): sets what it hits alight for 2 seconds per level (Fire Aspect's 4), smelts
 * what it mines (iron ore drops iron, sand drops glass), and, sneaking, lights fires as flint and steel does.
 */
public final class MoltenEffects {
    private MoltenEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(LivingDamageEvent.Post.class, MoltenEffects::ignite);
        bus.addListener(BlockDropsEvent.class, MoltenEffects::smelt);
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, MoltenEffects::light);
    }

    private static void ignite(LivingDamageEvent.Post event) {
        if (event.getSource().getEntity() instanceof Player player && event.getSource().getDirectEntity() == player) {
            int level = ModEnchantments.MOLTEN.level(player);
            LivingEntity target = event.getEntity();
            if (level > 0 && !target.fireImmune()) {
                target.igniteForSeconds(2.0F * level);
            }
        }
    }

    private static void smelt(BlockDropsEvent event) {
        ItemStack tool = event.getTool();
        if (!(event.getBreaker() instanceof Player player) || tool.isEmpty()
                || tool.getEnchantmentLevel(ModEnchantments.MOLTEN.holder(player)) <= 0) {
            return;
        }
        ServerLevel level = event.getLevel();
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(stack), level).ifPresent(recipe -> {
                ItemStack result = recipe.value().getResultItem(level.registryAccess());
                if (!result.isEmpty()) {
                    drop.setItem(result.copyWithCount(result.getCount() * stack.getCount()));
                }
            });
        }
    }

    private static void light(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack tool = event.getItemStack();
        if (!player.isShiftKeyDown() || tool.isEmpty() || tool.getEnchantmentLevel(ModEnchantments.MOLTEN.holder(player)) <= 0) {
            return;
        }
        BlockPos fire = event.getPos().relative(event.getFace() == null ? net.minecraft.core.Direction.UP : event.getFace());
        if (!BaseFireBlock.canBePlacedAt(event.getLevel(), fire, player.getDirection())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (event.getLevel().isClientSide) {
            return;
        }
        event.getLevel().playSound(null, fire, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        event.getLevel().setBlock(fire, BaseFireBlock.getState(event.getLevel(), fire), 11);
        event.getLevel().gameEvent(player, GameEvent.BLOCK_PLACE, fire);
        tool.hurtAndBreak(1, player, event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }
}
