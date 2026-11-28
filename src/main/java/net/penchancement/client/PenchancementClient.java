package net.penchancement.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.penchancement.Penchancement;

@Mod(value = Penchancement.MOD_ID, dist = Dist.CLIENT)
public final class PenchancementClient {
    public PenchancementClient(IEventBus modBus) {
        MovementClient.register(modBus, NeoForge.EVENT_BUS);
        EMeterHud.register(modBus);
    }
}
