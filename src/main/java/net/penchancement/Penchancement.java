package net.penchancement;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.penchancement.ability.AbilityPayload;
import net.penchancement.ability.ServerAbilities;

/**
 * Penchancement: new enchantments for Penchant (WoXayZ's NeoForge port), Penchant's leveling and enchanting table being the
 * system they live in. The first are for getting about: Strafe and Amphibious on chestplates, Dash, Slide and Gale on leggings,
 * Bouncy, Buoy and Sticky on boots ({@link ModEnchantments}). Each use of one counts towards its next level.
 */
@Mod(Penchancement.MOD_ID)
public final class Penchancement {
    public static final String MOD_ID = "penchancement";

    public Penchancement(IEventBus modBus) {
        modBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar("1")
                .playToServer(AbilityPayload.TYPE, AbilityPayload.CODEC, ServerAbilities::handle));
        ServerAbilities.register(NeoForge.EVENT_BUS);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
