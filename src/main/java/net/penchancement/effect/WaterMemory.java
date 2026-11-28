package net.penchancement.effect;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.penchancement.ModEnchantments;

/**
 * Amphibious: a Riptide trident still works for a while after the player leaves water or rain (2 seconds, plus 1 per level).
 * Kept on both sides, as the trident asks on both ({@code TridentItemMixin}).
 */
public final class WaterMemory {
    private static final Map<Player, Integer> LAST_WET = new WeakHashMap<>();

    private WaterMemory() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(PlayerTickEvent.Post.class, event -> {
            Player player = event.getEntity();
            if (player.isInWaterOrRain()) {
                LAST_WET.put(player, player.tickCount);
            }
        });
    }

    /** Whether the player counts as wet for Riptide: in water or rain, or out of it for less than Amphibious's grace. */
    public static boolean wetEnough(Player player) {
        if (player.isInWaterOrRain()) {
            return true;
        }
        int level = ModEnchantments.AMPHIBIOUS.level(player);
        Integer last = LAST_WET.get(player);
        return level > 0 && last != null && player.tickCount - last <= 20 * (2 + level);
    }
}
