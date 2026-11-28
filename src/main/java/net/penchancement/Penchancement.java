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
 * system they live in ({@link ModEnchantments}): for getting about (Strafe, Amphibious, Dash, Slide, Gale, Bouncy, Buoy, Sticky),
 * helmets (Perception, Veil, Assimilation), weapons (Berserk, Frostbite, Beheading, Apex) and tools (Burrowing, Extracting,
 * Lumberjack). Each use of one counts towards its next level.
 */
@Mod(Penchancement.MOD_ID)
public final class Penchancement {
    public static final String MOD_ID = "penchancement";

    public Penchancement(IEventBus modBus) {
        modBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar("1")
                .playToServer(AbilityPayload.TYPE, AbilityPayload.CODEC, ServerAbilities::handle));
        ServerAbilities.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.HelmetEffects.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.WeaponEffects.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.ToolEffects.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.WaterMemory.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.HoneyTrail.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.IceStatues.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.ArmorEffects.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.MoltenEffects.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.BowEffects.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.CrossbowEffects.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.TridentEffects.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.MaceEffects.register(NeoForge.EVENT_BUS);
        net.penchancement.effect.ShovelRodEffects.register(NeoForge.EVENT_BUS);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
