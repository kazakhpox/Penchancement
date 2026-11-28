package net.penchancement.client;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.penchancement.ModEnchantments;
import net.penchancement.ability.Ability;
import net.penchancement.ability.AbilityPayload;

/**
 * The movement enchantments on the player's own client, where Minecraft moves the player: every tick, after the player has
 * moved, it reads the keys and the enchantments worn and changes the player's velocity. The server is told of each use
 * ({@link AbilityPayload}) for what only it can do.
 *
 * <ul>
 * <li>Strafe (chestplate): a tap of the chestplate key (Left Shift, as sneaking) launches you the way you are walking. Only a
 * tap: holding it to sneak, or to bridge, does nothing.</li>
 * <li>Dash (leggings): in the air, the leggings key launches you where you look, once until you land.</li>
 * <li>Slide (leggings): holding the leggings key while running slides you along the ground; in the air it slams you down.</li>
 * <li>Gale (leggings): jump again in the air, once per level; hold jump while falling to glide.</li>
 * <li>Bouncy (boots): no fall damage, and a hard landing bounces you back up unless you sneak; crouch to charge a jump.</li>
 * <li>Buoy (boots): stand and walk on water and lava (sneak to go under); in water you sink unless you hold jump, and rise fast
 * when you do.</li>
 * <li>Sticky (boots): slide slowly down walls, and jump off them.</li>
 * <li>Meteor and Thunderstruck (mace): hold use for a second to charge. Meteor launches you up; Thunderstruck launches you
 * forward to hang in the air, and a punch while hanging dashes you down where you look.</li>
 * <li>E-Speed (boots): sprinting fills the E-Meter (the server makes you faster by it); full, hold jump in the air to float
 * while it drains.</li>
 * </ul>
 */
public final class MovementClient {
    public static final KeyMapping CHEST_KEY = new KeyMapping("key.penchancement.chestplate", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_SHIFT, "key.categories.penchancement");
    public static final KeyMapping LEGS_KEY = new KeyMapping("key.penchancement.leggings", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_CONTROL, "key.categories.penchancement");

    private static boolean jumpWas;
    private static boolean chestWas;
    private static int chestHeld;
    private static boolean legsWas;
    private static boolean groundWas = true;
    private static int airTicks;
    private static double lastAirVy;
    private static int strafeCooldown;
    private static int dashCooldown;
    private static boolean dashUsed;
    private static int airJumps;
    private static int wallJumps;
    private static int wallTicks;
    private static boolean sliding;
    private static boolean slamming;
    private static int charge;
    /** A charged jump waiting for the player to leave the ground: vanilla's own jump would overwrite it on the ground. */
    private static double pendingJump;
    private static int reportTicks;
    private static int eMeter;
    private static int maceCharge;
    private static int thunderFloat;
    private static boolean attackWas;
    private static boolean eFloating;

    private MovementClient() {
    }

    public static void register(IEventBus modBus, IEventBus gameBus) {
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            event.register(CHEST_KEY);
            event.register(LEGS_KEY);
        });
        gameBus.addListener(ClientTickEvent.Post.class, event -> tick());
        // Delay: a punch at the air sends the player's waiting arrows off (the server holds them).
        gameBus.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickEmpty.class, event -> {
            if (Minecraft.getInstance().player != null && ModEnchantments.DELAY.level(Minecraft.getInstance().player) > 0) {
                tell(Ability.DELAY_LAUNCH);
            }
        });
    }

    /**
     * Whether a key is held, read from the keyboard itself: the defaults share keys with sprint and others, and Minecraft hands
     * a key press to one mapping only.
     */
    private static boolean held(KeyMapping key) {
        InputConstants.Key bound = key.getKey();
        if (bound.getType() == InputConstants.Type.KEYSYM && bound.getValue() != InputConstants.UNKNOWN.getValue()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null && InputConstants.isKeyDown(mc.getWindow().getWindow(), bound.getValue())) {
                return true;
            }
        }
        return key.isDown();
    }

    private static void tell(Ability ability) {
        PacketDistributor.sendToServer(new AbilityPayload(ability));
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused()) {
            return;
        }
        boolean jump = mc.options.keyJump.isDown() && mc.screen == null;
        boolean chest = held(CHEST_KEY);
        boolean legs = held(LEGS_KEY);
        boolean jumpPressed = jump && !jumpWas;
        // Strafe goes on a tap: the key released after at most 6 ticks down.
        boolean chestPressed = !chest && chestWas && chestHeld <= 6;
        chestHeld = chest ? chestHeld + 1 : 0;
        boolean legsPressed = legs && !legsWas;
        jumpWas = jump;
        chestWas = chest;
        legsWas = legs;

        boolean ground = player.onGround();
        boolean free = !player.getAbilities().flying && !player.isSpectator() && !player.isPassenger() && !player.isFallFlying();
        boolean water = player.isInWater();
        boolean sneak = player.isShiftKeyDown();
        strafeCooldown = Math.max(0, strafeCooldown - 1);
        dashCooldown = Math.max(0, dashCooldown - 1);
        wallTicks = Math.max(0, wallTicks - 1);
        reportTicks++;
        if (ground || water || player.onClimbable()) {
            airJumps = 0;
            wallJumps = 0;
            dashUsed = false;
        }
        airTicks = ground ? 0 : airTicks + 1;
        if (free) {
            strafe(player, chestPressed, ground, water);
            leggings(player, legs, legsPressed, ground, water);
            boots(player, jump, jumpPressed, ground, water, sneak);
            gale(player, jump, jumpPressed, ground, water);
            eSpeed(player, jump, ground, water);
            mace(mc, player, ground);
        } else {
            sliding = false;
            slamming = false;
            charge = 0;
        }
        if (!ground) {
            lastAirVy = player.getDeltaMovement().y;
        }
        groundWas = ground;
    }

    /** The way the player is walking, on the ground plane: from the movement keys, turned to where they face. */
    private static Vec3 walkDirection(LocalPlayer player) {
        float strafe = player.input.leftImpulse;
        float forward = player.input.forwardImpulse;
        if (Math.abs(strafe) < 0.01F && Math.abs(forward) < 0.01F) {
            forward = -1.0F;
        }
        double yaw = Math.toRadians(player.getYRot());
        double x = strafe * Math.cos(yaw) - forward * Math.sin(yaw);
        double z = forward * Math.cos(yaw) + strafe * Math.sin(yaw);
        return new Vec3(x, 0.0, z).normalize();
    }

    private static void strafe(LocalPlayer player, boolean pressed, boolean ground, boolean water) {
        int level = ModEnchantments.STRAFE.level(player);
        if (level <= 0 || !pressed || strafeCooldown > 0 || water) {
            return;
        }
        if (Math.abs(player.input.leftImpulse) < 0.01F && Math.abs(player.input.forwardImpulse) < 0.01F) {
            return;
        }
        Vec3 direction = walkDirection(player).scale(0.8 + 0.2 * (level - 1));
        double vy = ground ? 0.2 : Math.max(player.getDeltaMovement().y, 0.1);
        player.setDeltaMovement(direction.x, vy, direction.z);
        strafeCooldown = 28 - 6 * (level - 1);
        puff(player, ParticleTypes.POOF, 8);
        sound(player, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.5F, 1.4F);
        tell(Ability.STRAFE);
    }

    /** The leggings key: Dash in the air, or Slide on the ground and its slam in the air (Dash and Slide never share leggings). */
    private static void leggings(LocalPlayer player, boolean held, boolean pressed, boolean ground, boolean water) {
        int dash = ModEnchantments.DASH.level(player);
        if (dash > 0 && pressed && !ground && !water && !dashUsed && dashCooldown <= 0) {
            Vec3 look = player.getLookAngle().scale(1.0 + 0.2 * (dash - 1));
            player.setDeltaMovement(look.x, look.y + 0.1, look.z);
            dashUsed = true;
            dashCooldown = 10;
            puff(player, ParticleTypes.CLOUD, 10);
            sound(player, SoundEvents.BREEZE_JUMP, 0.6F, 1.2F);
            tell(Ability.DASH);
        }
        int slide = ModEnchantments.SLIDE.level(player);
        if (slide <= 0) {
            sliding = false;
            slamming = false;
            return;
        }
        if (slamming && ground) {
            slamming = false;
            puff(player, ParticleTypes.EXPLOSION, 1);
        }
        if (pressed && !ground && !water && !slamming && airTicks > 2) {
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x * 0.3, -2.0 - 0.2 * slide, v.z * 0.3);
            slamming = true;
            sliding = false;
            tell(Ability.SLAM);
            return;
        }
        if (held && ground && !water && (sliding || player.input.forwardImpulse > 0.0F)) {
            if (!sliding) {
                sliding = true;
                reportTicks = Ability.SLIDE.interval;
            }
            double yaw = Math.toRadians(player.getYRot());
            double speed = 0.5 + 0.1 * (slide - 1);
            Vec3 v = player.getDeltaMovement();
            Vec3 along = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw)).scale(speed);
            player.setDeltaMovement(along.x, v.y, along.z);
            if (player.tickCount % 3 == 0) {
                puff(player, ParticleTypes.CLOUD, 1);
            }
            report(Ability.SLIDE);
        } else if (!held) {
            sliding = false;
        }
    }

    private static void gale(LocalPlayer player, boolean jump, boolean jumpPressed, boolean ground, boolean water) {
        int level = ModEnchantments.GALE.level(player);
        if (level <= 0 || ground || water || player.onClimbable()) {
            return;
        }
        if (jumpPressed && airTicks > 1 && airJumps < level && wallTicks == 0) {
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x, 0.5, v.z);
            airJumps++;
            puff(player, ParticleTypes.CLOUD, 10);
            sound(player, SoundEvents.BREEZE_JUMP, 0.5F, 1.5F);
            tell(Ability.AIR_JUMP);
            return;
        }
        Vec3 v = player.getDeltaMovement();
        double floor = -0.1 + 0.03 * (level - 1);
        if (jump && !jumpPressed && v.y < floor) {
            player.setDeltaMovement(v.x, floor, v.z);
            player.resetFallDistance();
            if (player.tickCount % 4 == 0) {
                puff(player, ParticleTypes.CLOUD, 1);
            }
            report(Ability.GLIDE);
        }
    }

    private static void boots(LocalPlayer player, boolean jump, boolean jumpPressed, boolean ground, boolean water, boolean sneak) {
        int bouncy = ModEnchantments.BOUNCY.level(player);
        if (bouncy > 0) {
            if (ground && !groundWas && !sneak && lastAirVy < -0.6) {
                Vec3 v = player.getDeltaMovement();
                double up = Math.min(1.6, -lastAirVy * (0.55 + 0.1 * (bouncy - 1)));
                player.setDeltaMovement(v.x, up, v.z);
                sound(player, SoundEvents.SLIME_JUMP, 0.8F, 1.0F);
                tell(Ability.BOUNCE);
            }
            if (sneak && (ground || charge > 0) && !water) {
                if (ground && charge < 40) {
                    charge++;
                    if (charge == 40) {
                        sound(player, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6F, 1.6F);
                    }
                }
                if (jumpPressed && charge > 8) {
                    pendingJump = 0.42 + charge / 40.0 * (0.5 + 0.2 * (bouncy - 1));
                    puff(player, ParticleTypes.POOF, 12);
                    sound(player, SoundEvents.SLIME_JUMP, 1.0F, 0.7F);
                    tell(Ability.CHARGED_JUMP);
                    charge = 0;
                }
            } else {
                charge = 0;
            }
        }
        if (pendingJump > 0 && !ground) {
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x, pendingJump, v.z);
            pendingJump = 0;
        } else if (pendingJump > 0 && player.tickCount % 20 == 0) {
            pendingJump = 0;
        }
        int sticky = ModEnchantments.STICKY.level(player);
        if (sticky > 0 && !ground && !water && player.horizontalCollision) {
            wallTicks = 3;
            Vec3 v = player.getDeltaMovement();
            double slide = -0.12 / sticky;
            if (v.y < slide) {
                player.setDeltaMovement(v.x, slide, v.z);
                player.resetFallDistance();
                report(Ability.WALL_SLIDE);
            }
        }
        if (sticky > 0 && jumpPressed && !ground && wallTicks > 0 && wallJumps < 2 * sticky) {
            Vec3 away = awayFromWall(player);
            player.setDeltaMovement(away.x * 0.45, 0.55, away.z * 0.45);
            wallJumps++;
            wallTicks = 0;
            sound(player, SoundEvents.HONEY_BLOCK_STEP, 1.0F, 1.2F);
            tell(Ability.WALL_JUMP);
        }
        int buoy = ModEnchantments.BUOY.level(player);
        if (buoy > 0) {
            if (water && jump && !sneak) {
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x, Math.max(v.y, 0.22 + 0.06 * buoy), v.z);
            } else if (water && !ground) {
                // No floating: under water the player sinks, and walks along the bottom.
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x, Math.min(v.y, -0.08), v.z);
            }
            if (ground && !player.level().getFluidState(player.blockPosition().below()).isEmpty()) {
                report(Ability.SURFACE);
            }
        }
    }

    /** E-Speed: the meter as the client sees it (the server keeps its own for the speed), and floating on a full one. */
    private static void eSpeed(LocalPlayer player, boolean jump, boolean ground, boolean water) {
        int level = ModEnchantments.E_SPEED.level(player);
        if (level <= 0) {
            eMeter = 0;
            eFloating = false;
            return;
        }
        if (jump && !ground && !water && (eMeter >= net.penchancement.effect.ArmorEffects.E_METER_FULL || eFloating) && eMeter > 0) {
            eFloating = true;
            eMeter = Math.max(0, eMeter - (3 - level));
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x, Math.max(v.y, 0.0), v.z);
            player.resetFallDistance();
            if (player.tickCount % 3 == 0) {
                puff(player, ParticleTypes.ELECTRIC_SPARK, 2);
            }
            report(Ability.E_FLOAT);
            return;
        }
        eFloating = false;
        eMeter = player.isSprinting() ? Math.min(net.penchancement.effect.ArmorEffects.E_METER_FULL, eMeter + 1) : Math.max(0, eMeter - 3);
    }

    /** The mace's charge: use held for a second while holding it. */
    private static void mace(Minecraft mc, LocalPlayer player, boolean ground) {
        boolean attack = mc.options.keyAttack.isDown() && mc.screen == null;
        boolean attackPressed = attack && !attackWas;
        attackWas = attack;
        if (thunderFloat > 0) {
            thunderFloat--;
            if (ground) {
                thunderFloat = 0;
            } else if (attackPressed) {
                Vec3 dash = player.getLookAngle().scale(2.0);
                player.setDeltaMovement(dash.x, Math.min(dash.y, -0.6), dash.z);
                thunderFloat = 0;
                puff(player, ParticleTypes.ELECTRIC_SPARK, 12);
                tell(Ability.THUNDER_DASH);
                return;
            } else {
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x * 0.9, Math.max(v.y, 0.0), v.z * 0.9);
                player.resetFallDistance();
            }
        }
        net.minecraft.world.item.ItemStack mace = player.getMainHandItem();
        int meteor = ModEnchantments.METEOR.levelOn(mace);
        int thunder = ModEnchantments.THUNDERSTRUCK.levelOn(mace);
        if ((meteor <= 0 && thunder <= 0) || !mc.options.keyUse.isDown() || mc.screen != null) {
            maceCharge = 0;
            return;
        }
        if (++maceCharge == 20) {
            if (meteor > 0) {
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x, 1.3 + 0.2 * (meteor - 1), v.z);
                puff(player, ParticleTypes.FLAME, 16);
                sound(player, SoundEvents.FIRECHARGE_USE, 0.8F, 0.8F);
                tell(Ability.METEOR_LAUNCH);
            } else {
                Vec3 launch = player.getLookAngle().multiply(1, 0, 1).normalize().scale(1.2 + 0.2 * (thunder - 1));
                player.setDeltaMovement(launch.x, 0.6, launch.z);
                thunderFloat = 40 + 20 * thunder;
                puff(player, ParticleTypes.ELECTRIC_SPARK, 16);
                tell(Ability.THUNDER_LAUNCH);
            }
        }
    }

    /** For the dev tools. */
    public static boolean thunderFloating() {
        return thunderFloat > 0;
    }

    /** E-Speed's meter, 0 to {@code ArmorEffects.E_METER_FULL}, for the HUD. */
    public static int eMeter() {
        return eMeter;
    }

    /** The direction away from the wall the player touches, on the ground plane. */
    private static Vec3 awayFromWall(LocalPlayer player) {
        Vec3 away = Vec3.ZERO;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (!player.level().noCollision(player, player.getBoundingBox().move(side.getStepX() * 0.1, 0, side.getStepZ() * 0.1))) {
                away = away.add(-side.getStepX(), 0, -side.getStepZ());
            }
        }
        return away.lengthSqr() < 1.0E-4 ? player.getLookAngle().multiply(-1, 0, -1).normalize() : away.normalize();
    }

    /** Tells the server of an ability held over time, once per its interval. */
    private static void report(Ability ability) {
        if (reportTicks >= ability.interval) {
            reportTicks = 0;
            tell(ability);
        }
    }

    private static void puff(LocalPlayer player, net.minecraft.core.particles.SimpleParticleType type, int count) {
        for (int i = 0; i < count; i++) {
            player.level().addParticle(type, player.getX() + (player.getRandom().nextDouble() - 0.5) * 0.6, player.getY() + 0.1,
                    player.getZ() + (player.getRandom().nextDouble() - 0.5) * 0.6, 0.0, 0.02, 0.0);
        }
    }

    private static void sound(LocalPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound, player.getSoundSource(), volume, pitch, false);
    }

    /** For the dev tools. */
    public static int airJumps() {
        return airJumps;
    }
}
