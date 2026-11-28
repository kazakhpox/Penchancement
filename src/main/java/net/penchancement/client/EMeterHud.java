package net.penchancement.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.penchancement.Penchancement;
import net.penchancement.effect.ArmorEffects;

/** E-Speed's meter: a thin bar under the crosshair while it holds anything, gold when full. */
public final class EMeterHud {
    private EMeterHud() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                Penchancement.id("e_meter"), EMeterHud::render));
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        int meter = MovementClient.eMeter();
        if (meter <= 0 || mc.options.hideGui || mc.player == null) {
            return;
        }
        int width = 32;
        int x = (graphics.guiWidth() - width) / 2;
        int y = graphics.guiHeight() / 2 + 9;
        graphics.fill(x - 1, y - 1, x + width + 1, y + 3, 0xA0000000);
        int filled = Math.round(width * meter / (float) ArmorEffects.E_METER_FULL);
        graphics.fill(x, y, x + filled, y + 2, meter >= ArmorEffects.E_METER_FULL ? 0xFFFFD24A : 0xFF4AD8FF);
    }
}
