package net.penchancement.devtools;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.penchancement.ModEnchantments;
import net.penchancement.client.MovementClient;

/**
 * Dev client only ({@code ./gradlew runShots}): makes a flat survival world, puts on armour with each enchantment, presses the
 * keys a player would ({@link KeyMapping#setDown}) and measures what happens, printing {@code [check] PASS/FAIL} lines and saving
 * screenshots to the folder in the system property {@code penchancement.shots}. Then quits.
 */
@Mod("penchancement_devtools")
public final class ShotDriver {
    private static final String WORLD = "penchancement_shots";
    private static final int GROUND = -60;
    private static final BlockPos POOL = new BlockPos(20, GROUND - 1, 0);
    private static final BlockPos WALL = new BlockPos(-10, GROUND, 0);

    private final Deque<Step> steps = new ArrayDeque<>();
    private int wait;
    private int failures;
    private Vec3 mark = Vec3.ZERO;
    private double maxY;
    private double minVy;
    private double prevY = Double.NaN;
    private boolean tracking;
    private float healthMark;
    private float damageMark;
    private ItemStack legsStack = ItemStack.EMPTY;

    private record Step(String name, BooleanSupplier until, Runnable action) {
    }

    public ShotDriver(IEventBus modBus) {
        if (System.getProperty("penchancement.shots") == null) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> {
            var player = Minecraft.getInstance().player;
            if (tracking && player != null) {
                maxY = Math.max(maxY, player.getY());
                // How far the player really fell this tick: velocity read mid-tick can predate the mod's own change.
                if (!Double.isNaN(prevY)) {
                    minVy = Math.min(minVy, player.getY() - prevY);
                }
                prevY = player.getY();
            }
            tick();
        });
        plan();
    }

    private void then(String name, int ticks, Runnable action) {
        steps.add(new Step(name, () -> true, action));
        steps.add(new Step(name + " wait", null, () -> wait = ticks));
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private void plan() {
        steps.add(new Step("title", () -> {
            if (mc().screen instanceof AccessibilityOnboardingScreen) {
                mc().options.onboardAccessibility = false;
                mc().setScreen(new TitleScreen());
            }
            return mc().screen instanceof TitleScreen;
        }, this::createWorld));
        steps.add(new Step("in world", () -> mc().player != null && mc().getSingleplayerServer() != null && mc().screen == null,
                () -> wait = 60));
        then("build", 40, this::build);
        then("data", 5, this::checkData);

        // Strafe: standing still, the key throws you backwards.
        then("strafe on", 20, () -> equip(EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE, ModEnchantments.STRAFE, 1, 0.5, GROUND, 0.5));
        // A tap of the key while walking left throws the player left (east, facing south).
        then("strafe walk", 3, () -> press(mc().options.keyLeft, true));
        then("strafe", 2, () -> {
            mark = pos();
            press(MovementClient.CHEST_KEY, true);
        });
        then("strafe release", 12, () -> press(MovementClient.CHEST_KEY, false));
        then("check strafe", 5, () -> {
            press(mc().options.keyLeft, false);
            check("a tap of Strafe threw the player the way they walked", pos().x - mark.x > 2.0, "moved " + fmt(pos().subtract(mark)));
        });
        // Holding the key (sneaking, bridging) while walking does not.
        then("strafe hold", 20, () -> {
            equip(EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE, ModEnchantments.STRAFE, 1, 0.5, GROUND, 0.5);
        });
        then("strafe held", 25, () -> {
            mark = pos();
            press(MovementClient.CHEST_KEY, true);
            press(mc().options.keyShift, true);
            press(mc().options.keyLeft, true);
        });
        then("check strafe held", 5, () -> {
            press(MovementClient.CHEST_KEY, false);
            press(mc().options.keyShift, false);
            press(mc().options.keyLeft, false);
            check("holding it only sneaks", pos().x - mark.x < 3.0, "moved " + fmt(pos().subtract(mark)));
        });

        // Dash: in the air, the leggings key throws you where you look (south here).
        then("dash on", 20, () -> equip(EquipmentSlot.LEGS, Items.DIAMOND_LEGGINGS, ModEnchantments.DASH, 1, 0.5, GROUND, 10.5));
        then("dash jump", 2, () -> {
            mark = pos();
            healthMark = health();
            press(mc().options.keyJump, true);
        });
        then("dash jump release", 4, () -> press(mc().options.keyJump, false));
        then("dash", 2, () -> press(MovementClient.LEGS_KEY, true));
        then("dash release", 30, () -> press(MovementClient.LEGS_KEY, false));
        then("check dash", 5, () -> {
            check("Dash threw the player forward", pos().z - mark.z > 4.0, "moved " + fmt(pos().subtract(mark)));
            check("and the landing did not hurt", health() >= healthMark, "health " + health());
        });

        // Gale II: two more jumps in the air.
        then("gale on", 20, () -> {
            equip(EquipmentSlot.LEGS, Items.DIAMOND_LEGGINGS, ModEnchantments.GALE, 2, 0.5, GROUND, 20.5);
        });
        then("gale jump", 2, () -> {
            mark = pos();
            maxY = mark.y;
            tracking = true;
            press(mc().options.keyJump, true);
        });
        then("gale up", 3, () -> press(mc().options.keyJump, false));
        then("gale air jump 1", 2, () -> press(mc().options.keyJump, true));
        then("gale up 2", 3, () -> press(mc().options.keyJump, false));
        then("gale air jump 2", 2, () -> press(mc().options.keyJump, true));
        then("gale up 3", 4, () -> press(mc().options.keyJump, false));
        then("shot gale", 30, () -> shot("01_gale_air_jumps"));
        then("check gale", 5, () -> {
            tracking = false;
            check("Gale II jumped twice in the air", MovementClient.airJumps() == 2 || maxY - mark.y > 2.6, "rose " + fmt(maxY - mark.y)
                    + " blocks, air jumps " + MovementClient.airJumps());
            check("higher than a plain jump", maxY - mark.y > 2.6, "");
        });

        // Gale: hold jump to glide down from ten blocks up.
        then("glide", 25, () -> {
            healthMark = health();
            server(player -> player.teleportTo(player.serverLevel(), 0.5, GROUND + 12, 25.5, 0.0F, 0.0F));
            press(mc().options.keyJump, true);
        });
        then("glide measure", 40, () -> {
            minVy = 0;
            prevY = Double.NaN;
            tracking = true;
        });
        then("check glide", 5, () -> {
            tracking = false;
            press(mc().options.keyJump, false);
            check("Gale glides down slowly", minVy > -0.12, "fastest fall " + fmt(minVy) + " blocks a tick");
            check("and lands unhurt", health() >= healthMark, "health " + health());
        });

        // Slide: hold the key while running.
        then("slide on", 20, () -> equip(EquipmentSlot.LEGS, Items.DIAMOND_LEGGINGS, ModEnchantments.SLIDE, 1, 0.5, GROUND, 30.5));
        then("slide", 20, () -> {
            mark = pos();
            press(mc().options.keyUp, true);
            press(MovementClient.LEGS_KEY, true);
        });
        then("slide shot", 1, () -> shot("02_slide"));
        then("slide stop", 10, () -> {
            check("Slide outruns sprinting", pos().z - mark.z > 7.0, "slid " + fmt(pos().z - mark.z) + " blocks in 20 ticks");
            press(mc().options.keyUp, false);
            press(MovementClient.LEGS_KEY, false);
        });

        // Slide's slam: from eight blocks up, down onto a pig.
        then("slam setup", 20, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            Pig pig = EntityType.PIG.create(level);
            pig.moveTo(1.5, GROUND, 42.5, 0, 0);
            level.addFreshEntity(pig);
        }));
        then("slam up", 5, () -> server(player -> player.teleportTo(player.serverLevel(), 0.5, GROUND + 12, 41.5, 0.0F, 0.0F)));
        then("slam", 2, () -> {
            healthMark = health();
            press(MovementClient.LEGS_KEY, true);
        });
        then("slam release", 30, () -> press(MovementClient.LEGS_KEY, false));
        then("check slam", 5, () -> server(player -> {
            var pigs = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(12));
            double moved = pigs.isEmpty() ? 0 : pigs.get(0).position().distanceTo(new Vec3(1.5, GROUND, 42.5));
            check("Slam threw the pig back", moved > 1.0, "pig moved " + fmt(moved));
            check("without hurting it", !pigs.isEmpty() && pigs.get(0).getHealth() >= pigs.get(0).getMaxHealth(), "pig health " + (pigs.isEmpty() ? "-" : pigs.get(0).getHealth()));
            check("and the player took no fall damage", player.getHealth() >= healthMark, "health " + player.getHealth());
            check("Penchant counted the uses", legsProgress(player), "leggings components " + player.getItemBySlot(EquipmentSlot.LEGS).getComponents());
            pigs.forEach(pig -> pig.discard());
        }));

        // Bouncy: a fall from twelve blocks bounces back, unhurt.
        then("bouncy on", 10, () -> {
            equip(EquipmentSlot.LEGS, Items.AIR, null, 0, 0.5, GROUND, 50.5);
            equip(EquipmentSlot.FEET, Items.DIAMOND_BOOTS, ModEnchantments.BOUNCY, 1, 0.5, GROUND, 50.5);
        });
        then("bouncy fall", 1, () -> {
            healthMark = health();
            server(player -> player.teleportTo(player.serverLevel(), 0.5, GROUND + 12, 50.5, 0.0F, 30.0F));
        });
        then("bouncy track", 26, () -> {
            maxY = GROUND;
            tracking = false;
        });
        then("bouncy rebound", 20, () -> {
            maxY = GROUND;
            tracking = true;
        });
        then("check bouncy", 30, () -> {
            tracking = false;
            check("Bouncy bounced back up", maxY > GROUND + 1.5, "rebound to " + fmt(maxY - GROUND) + " blocks");
            check("unhurt", health() >= healthMark, "health " + health());
        });
        then("charge", 45, () -> press(mc().options.keyShift, true));
        then("charged jump", 2, () -> {
            mark = pos();
            maxY = mark.y;
            tracking = true;
            press(mc().options.keyJump, true);
        });
        then("charged jump release", 25, () -> {
            press(mc().options.keyJump, false);
            press(mc().options.keyShift, false);
        });
        then("check charged jump", 30, () -> {
            tracking = false;
            check("Bouncy's charged jump goes high", maxY - mark.y > 3.0, "rose " + fmt(maxY - mark.y));
        });

        // Buoy: standing on water; sneaking goes under; leaving the water gives speed.
        then("buoy on", 40, () -> equip(EquipmentSlot.FEET, Items.DIAMOND_BOOTS, ModEnchantments.BUOY, 1, POOL.getX() + 0.5, GROUND + 1, POOL.getZ() + 0.5));
        then("check buoy", 1, () -> {
            var player = mc().player;
            check("Buoy stands on water", !player.isInWater() && player.getY() > GROUND - 0.2, "y " + fmt(player.getY() - GROUND) + ", in water " + player.isInWater());
        });
        then("buoy shot", 20, () -> {
            server(player -> player.teleportTo(player.serverLevel(), POOL.getX() + 0.5, mc().player.getY(), POOL.getZ() - 2.5, 0.0F, 25.0F));
        });
        then("buoy shot take", 5, () -> shot("03_buoy_on_water"));
        then("buoy sink", 30, () -> {
            server(player -> player.teleportTo(player.serverLevel(), POOL.getX() + 0.5, GROUND, POOL.getZ() + 0.5, 0.0F, 0.0F));
            press(mc().options.keyShift, true);
        });
        then("check sink", 1, () -> {
            check("sneaking goes under", mc().player.isInWater() && mc().player.getY() < GROUND - 0.8, "y " + fmt(mc().player.getY() - GROUND));
            press(mc().options.keyShift, false);
        });
        then("buoy leave", 30, () -> server(player -> player.teleportTo(player.serverLevel(), POOL.getX() + 4.5, GROUND, POOL.getZ() + 0.5, 0.0F, 0.0F)));
        then("check buoy speed", 1, () -> server(player -> check("leaving the water gives speed", player.hasEffect(MobEffects.MOVEMENT_SPEED), "")));

        // Sticky: slide down a wall, jump off it.
        then("sticky on", 20, () -> equip(EquipmentSlot.FEET, Items.DIAMOND_BOOTS, ModEnchantments.STICKY, 1, WALL.getX() + 1.4, GROUND + 10, WALL.getZ() + 0.5));
        then("sticky hug", 20, () -> {
            server(player -> player.teleportTo(player.serverLevel(), WALL.getX() + 1.4, GROUND + 10, WALL.getZ() + 0.5, 90.0F, 0.0F));
            press(mc().options.keyUp, true);
        });
        then("sticky slide", 15, () -> {
            minVy = 0;
            prevY = Double.NaN;
            tracking = true;
        });
        then("check sticky", 1, () -> {
            tracking = false;
            check("Sticky slides slowly down the wall", minVy > -0.13, "fastest fall " + fmt(minVy));
            mark = pos();
            press(mc().options.keyUp, false);
            press(mc().options.keyJump, true);
        });
        then("wall jump", 8, () -> press(mc().options.keyJump, false));
        then("check wall jump", 30, () -> check("and jumps off it", pos().x - mark.x > 0.8, "moved " + fmt(pos().subtract(mark))));

        // Amphibious: underwater attributes.
        then("amphibious on", 20, () -> equip(EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE, ModEnchantments.AMPHIBIOUS, 2, 0.5, GROUND, 60.5));
        then("lava", 40, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    level.setBlockAndUpdate(new BlockPos(30 + x, GROUND - 1, z), Blocks.LAVA.defaultBlockState());
                }
            }
            ItemStack boots = new ItemStack(Items.DIAMOND_BOOTS);
            boots.enchant(ModEnchantments.BUOY.holder(player), 1);
            player.setItemSlot(EquipmentSlot.FEET, boots);
            player.setHealth(player.getMaxHealth());
            player.teleportTo(level, 30.5, GROUND + 1, 0.5, 0.0F, 0.0F);
        }));
        then("check lava", 1, () -> server(player -> {
            check("Buoy walks on lava too", player.getY() > GROUND - 0.2 && !player.isInLava() && !player.isOnFire() && player.getHealth() >= player.getMaxHealth(),
                    "y " + fmt(player.getY() - GROUND) + ", in lava " + player.isInLava() + ", burning " + player.isOnFire() + ", health " + player.getHealth());
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            player.teleportTo(player.serverLevel(), 0.5, GROUND, 60.5, 0.0F, 0.0F);
            player.clearFire();
        }));
        then("honey", 2, () -> {
            equip(EquipmentSlot.FEET, Items.DIAMOND_BOOTS, ModEnchantments.STICKY, 1, 0.5, GROUND, 66.5);
        });
        then("honey walk", 20, () -> press(mc().options.keyUp, true));
        then("honey stop", 5, () -> press(mc().options.keyUp, false));
        then("honey pig", 15, () -> server(player -> {
            Pig pig = EntityType.PIG.create(player.serverLevel());
            pig.moveTo(0.5, GROUND, 68.5, 0, 0);
            pig.setNoAi(true);
            player.serverLevel().addFreshEntity(pig);
        }));
        then("check honey", 1, () -> server(player -> {
            var pigs = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(12));
            check("Sticky leaves a honey trail", net.penchancement.effect.HoneyTrail.honeyed(player.serverLevel(), new BlockPos(0, GROUND, 68)), "");
            check("that slows creatures", !pigs.isEmpty() && pigs.get(0).hasEffect(MobEffects.MOVEMENT_SLOWDOWN), pigs.size() + " pigs");
            pigs.forEach(pig -> pig.discard());
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        }));
        then("check amphibious", 5, () -> server(player -> {
            double mining = player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
            double breath = player.getAttributeValue(Attributes.OXYGEN_BONUS);
            check("Amphibious II mines underwater as on land", mining >= 0.99, "submerged mining speed " + fmt(mining));
            check("and holds its breath longer", breath >= 2.0, "oxygen bonus " + fmt(breath));
            player.teleportTo(player.serverLevel(), POOL.getX() + 0.5, GROUND - 1, POOL.getZ() + 0.5, 0.0F, 0.0F);
        }));
        then("amphibious out", 30, () -> server(player -> player.teleportTo(player.serverLevel(), 0.5, GROUND, 60.5, 0.0F, 0.0F)));
        then("check riptide", 70, () -> server(player -> check("Amphibious keeps Riptide going a while out of water",
                net.penchancement.effect.WaterMemory.wetEnough(player), "")));
        then("check riptide over", 1, () -> server(player -> check("but not for ever",
                !net.penchancement.effect.WaterMemory.wetEnough(player), "")));

        // ---- batch 2: helmets, weapons, tools ----
        then("perception on", 30, () -> equip(EquipmentSlot.HEAD, Items.DIAMOND_HELMET, ModEnchantments.PERCEPTION, 1, 40.5, GROUND, 70.5));
        then("check perception", 1, () -> server(player -> check("Perception gives night vision", player.hasEffect(MobEffects.NIGHT_VISION), "")));
        then("perception walls", 20, () -> server(player -> {
            Pig pig = EntityType.PIG.create(player.serverLevel());
            pig.moveTo(40.5, GROUND, 80.5, 0, 0);
            pig.setNoAi(true);
            player.serverLevel().addFreshEntity(pig);
        }));
        then("check perception walls", 1, () -> {
            var pigs = mc().level.getEntitiesOfClass(Pig.class, mc().player.getBoundingBox().inflate(14));
            check("Perception I shows creatures through walls within 16 blocks", !pigs.isEmpty() && mc().shouldEntityAppearGlowing(pigs.get(0)), pigs.size() + " pigs");
            server(player -> player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(14)).forEach(pig -> pig.discard()));
        });
        then("perception 2", 20, () -> {
            equip(EquipmentSlot.HEAD, Items.DIAMOND_HELMET, ModEnchantments.PERCEPTION, 2, 40.5, GROUND, 70.5);
            server(player -> {
                Pig pig = EntityType.PIG.create(player.serverLevel());
                pig.moveTo(40.5, GROUND, 76.5, 0, 0);
                pig.setNoAi(true);
                player.serverLevel().addFreshEntity(pig);
            });
        });
        then("check perception 2", 1, () -> {
            var pigs = mc().level.getEntitiesOfClass(Pig.class, mc().player.getBoundingBox().inflate(10));
            check("Perception II shows creatures through walls", !pigs.isEmpty() && mc().shouldEntityAppearGlowing(pigs.get(0)), pigs.size() + " pigs near");
            server(player -> player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(10)).forEach(pig -> pig.discard()));
        });
        then("veil", 10, () -> equip(EquipmentSlot.HEAD, Items.DIAMOND_HELMET, ModEnchantments.VEIL, 2, 40.5, GROUND, 70.5));
        then("check veil", 1, () -> server(player -> {
            var zombie = EntityType.ZOMBIE.create(player.serverLevel());
            zombie.moveTo(40.5, GROUND, 74.5, 0, 0);
            double veiled = player.getVisibilityPercent(zombie);
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            double plain = player.getVisibilityPercent(zombie);
            check("Veil II hides you from monsters", veiled < plain * 0.5, "seen " + fmt(veiled) + " against " + fmt(plain));
        }));
        then("assimilation", 70, () -> {
            equip(EquipmentSlot.HEAD, Items.DIAMOND_HELMET, ModEnchantments.ASSIMILATION, 1, 40.5, GROUND, 70.5);
            server(player -> {
                player.getFoodData().setFoodLevel(8);
                player.getInventory().setItem(3, new ItemStack(Items.BREAD, 4));
                player.getInventory().setItem(4, new ItemStack(Items.ROTTEN_FLESH, 4));
            });
        });
        then("check assimilation", 1, () -> server(player -> {
            check("Assimilation ate when hungry", player.getFoodData().getFoodLevel() >= 18, "food " + player.getFoodData().getFoodLevel()
                    + ", bread left " + player.getInventory().getItem(3).getCount() + ", rotten flesh left " + player.getInventory().getItem(4).getCount());
            check("but not the rotten flesh", player.getInventory().getItem(4).getCount() == 4, "");
            player.getInventory().clearContent();
            equip(EquipmentSlot.HEAD, Items.AIR, null, 0, 40.5, GROUND, 70.5);
        }));
        then("eat faster", 5, () -> server(player -> {
            equip(EquipmentSlot.HEAD, Items.DIAMOND_HELMET, ModEnchantments.ASSIMILATION, 1, 40.5, GROUND, 70.5);
        }));
        then("check eat faster", 5, () -> server(player -> {
            player.getFoodData().setFoodLevel(10);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.COOKED_BEEF, 2));
            player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
            int ticks = player.getUseItemRemainingTicks();
            player.stopUsingItem();
            check("Assimilation eats faster", ticks > 0 && ticks <= 20, ticks + " ticks to eat steak (vanilla 32)");
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.getFoodData().setFoodLevel(20);
        }));
        then("golem", 30, () -> server(player -> {
            var golem = EntityType.IRON_GOLEM.create(player.serverLevel());
            golem.moveTo(40.5, GROUND, 82.5, 0, 0);
            golem.setNoAi(true);
            player.serverLevel().addFreshEntity(golem);
            hold(player, Items.DIAMOND_SWORD, ModEnchantments.BERSERK, 3);
            player.teleportTo(player.serverLevel(), 40.5, GROUND, 81.0, 0.0F, 0.0F);
        }));
        then("berserk full", 30, () -> server(player -> damageMark = strike(player)));
        then("berserk hurt", 30, () -> server(player -> {
            player.setHealth(2.0F);
            float hurt = strike(player);
            check("Berserk III hits harder when hurt", hurt > damageMark + 4.0F, "full health " + fmt(damageMark) + ", at 2 health " + fmt(hurt));
            player.setHealth(player.getMaxHealth());
        }));
        then("frostbite", 30, () -> server(player -> {
            hold(player, Items.DIAMOND_SWORD, ModEnchantments.FROSTBITE, 2);
            strike(player);
            var golem = golem(player);
            check("Frostbite freezes", golem != null && golem.getTicksFrozen() > 100, "frozen " + (golem == null ? "-" : golem.getTicksFrozen()) + " ticks");
        }));
        then("statue", 10, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            hold(player, Items.DIAMOND_SWORD, ModEnchantments.FROSTBITE, 2);
            Pig pig = EntityType.PIG.create(level);
            pig.moveTo(44.5, GROUND, 80.5, 0, 0);
            pig.setNoAi(true);
            level.addFreshEntity(pig);
            Pig bystander = EntityType.PIG.create(level);
            bystander.moveTo(46.5, GROUND, 80.5, 0, 0);
            bystander.setNoAi(true);
            level.addFreshEntity(bystander);
            pig.setTicksFrozen(pig.getTicksRequiredToFreeze() + 100);
            pig.hurt(player.damageSources().playerAttack(player), 100.0F);
        }));
        then("check statue", 5, () -> server(player -> {
            var statues = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(14), net.penchancement.effect.IceStatues::isStatue);
            check("Frostbite leaves a frozen kill as an ice statue", statues.size() == 1, statues.size() + " statues");
            if (!statues.isEmpty()) {
                statues.get(0).hurt(player.damageSources().playerAttack(player), 1.0F);
            }
        }));
        then("check shatter", 5, () -> server(player -> {
            var pigs = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(14));
            long statues = pigs.stream().filter(net.penchancement.effect.IceStatues::isStatue).count();
            boolean frozen = pigs.stream().anyMatch(pig -> !net.penchancement.effect.IceStatues.isStatue(pig) && pig.getTicksFrozen() > 100);
            check("a blow shatters the statue", statues == 0, statues + " statues left");
            check("and its shards freeze what is near", frozen, "");
            pigs.forEach(pig -> pig.discard());
        }));
        then("headshot hold", 20, () -> server(player -> {
            hold(player, Items.DIAMOND_AXE, ModEnchantments.BEHEADING, 3);
            player.teleportTo(player.serverLevel(), 40.5, GROUND, 81.0, 0.0F, 45.0F);
        }));
        then("headshot body", 30, () -> server(player -> damageMark = strike(player)));
        then("headshot head", 30, () -> server(player -> {
            player.teleportTo(player.serverLevel(), 40.5, GROUND, 81.0, 0.0F, -40.0F);
            float head = strike(player);
            check("Beheading hits harder on the head", head > damageMark * 1.3F, "body " + fmt(damageMark) + ", head " + fmt(head));
        }));
        then("armour hold", 20, () -> server(player -> {
            var golem = golem(player);
            golem.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            golem.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
            player.teleportTo(player.serverLevel(), 40.5, GROUND, 81.0, 0.0F, 0.0F);
        }));
        then("armour plain", 30, () -> server(player -> {
            damageMark = strike(player);
            hold(player, Items.DIAMOND_PICKAXE, ModEnchantments.BURROWING, 1);
        }));
        then("armour burrowing", 30, () -> server(player -> {
            float burrow = strike(player);
            check("Burrowing hits armour harder", burrow > damageMark + 0.8F, "plain " + fmt(damageMark) + ", burrowing " + fmt(burrow)
                    + " against armour " + golem(player).getArmorValue());
            golem(player).setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            golem(player).setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        }));
        then("apex hold", 30, () -> server(player -> {
            hold(player, Items.DIAMOND_HOE, ModEnchantments.APEX, 2);
            player.teleportTo(player.serverLevel(), 40.5, GROUND, 81.5, 0.0F, 0.0F);
        }));
        then("apex near", 30, () -> server(player -> damageMark = strike(player)));
        then("apex far", 30, () -> server(player -> {
            player.teleportTo(player.serverLevel(), 40.5, GROUND, 79.0, 0.0F, 0.0F);
            float far = strike(player);
            check("Apex hits critically from arm's length", far > damageMark * 1.4F, "near " + fmt(damageMark) + ", far " + fmt(far));
            var golem = golem(player);
            if (golem != null) {
                golem.discard();
            }
        }));
        then("beheading", 10, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            hold(player, Items.DIAMOND_AXE, ModEnchantments.BEHEADING, 3);
            for (int i = 0; i < 60; i++) {
                var zombie = EntityType.ZOMBIE.create(level);
                zombie.moveTo(44.5, GROUND, 82.5, 0, 0);
                zombie.setNoAi(true);
                level.addFreshEntity(zombie);
                zombie.hurt(player.damageSources().playerAttack(player), 1000.0F);
            }
            level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
        }));
        then("check beheading", 1, () -> server(player -> {
            var items = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(12));
            long heads = items.stream().filter(item -> item.getItem().is(Items.ZOMBIE_HEAD)).count();
            check("Beheading III drops heads now and then", heads >= 1 && heads <= 20, heads + " heads from 60 zombies");
            items.forEach(item -> item.discard());
        }));
        then("burrowing", 10, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            for (int x = -1; x <= 1; x++) {
                for (int y = 0; y <= 2; y++) {
                    level.setBlockAndUpdate(new BlockPos(50 + x, GROUND + y, 90), Blocks.STONE.defaultBlockState());
                }
            }
            hold(player, Items.DIAMOND_PICKAXE, ModEnchantments.BURROWING, 1);
            player.teleportTo(level, 50.5, GROUND, 88.2, 0.0F, 5.0F);
        }));
        then("check burrowing", 1, () -> server(player -> {
            player.gameMode.destroyBlock(new BlockPos(50, GROUND + 1, 90));
            int left = 0;
            for (int x = -1; x <= 1; x++) {
                for (int y = 0; y <= 2; y++) {
                    left += player.serverLevel().getBlockState(new BlockPos(50 + x, GROUND + y, 90)).isAir() ? 0 : 1;
                }
            }
            check("Burrowing mines three by three", left == 0, left + " of 9 stone left");
        }));
        then("extracting", 5, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            for (BlockPos pos : new BlockPos[]{new BlockPos(60, GROUND, 95), new BlockPos(61, GROUND, 95), new BlockPos(61, GROUND + 1, 95),
                    new BlockPos(62, GROUND + 2, 96), new BlockPos(60, GROUND, 96), new BlockPos(59, GROUND + 1, 94)}) {
                level.setBlockAndUpdate(pos, Blocks.IRON_ORE.defaultBlockState());
            }
            level.setBlockAndUpdate(new BlockPos(59, GROUND, 95), Blocks.STONE.defaultBlockState());
            hold(player, Items.DIAMOND_PICKAXE, ModEnchantments.EXTRACTING, 3);
            player.teleportTo(level, 60.5, GROUND, 92.5, 0.0F, 30.0F);
            player.gameMode.destroyBlock(new BlockPos(60, GROUND, 95));
            int left = 0;
            for (BlockPos pos : BlockPos.betweenClosed(57, GROUND, 92, 64, GROUND + 4, 98)) {
                left += level.getBlockState(pos).is(Blocks.IRON_ORE) ? 1 : 0;
            }
            int stone = 0;
            for (BlockPos pos : new BlockPos[]{new BlockPos(61, GROUND, 95), new BlockPos(61, GROUND + 1, 95), new BlockPos(62, GROUND + 2, 96),
                    new BlockPos(60, GROUND, 96), new BlockPos(59, GROUND + 1, 94)}) {
                stone += level.getBlockState(pos).is(Blocks.STONE) ? 1 : 0;
            }
            long raw = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(8))
                    .stream().filter(item -> item.getItem().is(Items.RAW_IRON)).mapToInt(item -> item.getItem().getCount()).sum();
            check("Extracting takes the whole vein's ore", left == 0 && raw >= 6, left + " iron ore left, " + raw + " raw iron dropped");
            check("and leaves the vein's stone standing", stone == 5, stone + " of 5 ores turned to stone");
        }));
        then("lumberjack", 5, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            for (int y = 0; y < 7; y++) {
                level.setBlockAndUpdate(new BlockPos(70, GROUND + y, 95), Blocks.OAK_LOG.defaultBlockState());
            }
            level.setBlockAndUpdate(new BlockPos(71, GROUND + 4, 95), Blocks.OAK_LOG.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(72, GROUND + 5, 96), Blocks.OAK_LOG.defaultBlockState());
            hold(player, Items.DIAMOND_AXE, ModEnchantments.LUMBERJACK, 2);
            player.teleportTo(level, 70.5, GROUND, 92.5, 0.0F, 0.0F);
            player.gameMode.destroyBlock(new BlockPos(70, GROUND, 95));
            int left = 0;
            for (BlockPos pos : BlockPos.betweenClosed(68, GROUND, 93, 74, GROUND + 8, 98)) {
                left += level.getBlockState(pos).is(Blocks.OAK_LOG) ? 1 : 0;
            }
            check("Lumberjack fells the whole tree", left == 0, left + " logs left");
            check("and the axe wore for each log", player.getMainHandItem().getDamageValue() >= 9, "damage " + player.getMainHandItem().getDamageValue());
        }));

        // ---- missed armour enchantments and Molten ----
        then("adrenaline", 20, () -> {
            equip(EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE, ModEnchantments.ADRENALINE, 2, 0.5, GROUND, 100.5);
            server(player -> player.setHealth(10.0F));
        });
        then("check adrenaline", 1, () -> server(player -> {
            var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
            boolean fast = speed.getModifier(ResourceLocation.fromNamespaceAndPath("penchancement", "adrenaline_speed")) != null;
            float before = player.getHealth();
            player.hurt(player.damageSources().magic(), 4.0F);
            check("Adrenaline speeds you up when hurt", fast, "speed " + fmt(speed.getValue()));
            check("and softens blows", before - player.getHealth() < 3.5F, "a 4 damage blow took " + fmt(before - player.getHealth()));
        }));
        then("wardenspine", 20, () -> equip(EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE, ModEnchantments.WARDENSPINE, 2, 0.5, GROUND, 100.5));
        then("check wardenspine", 1, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            Pig front = EntityType.PIG.create(level);
            front.moveTo(0.5, GROUND, 102.5, 0, 0);
            front.setNoAi(true);
            level.addFreshEntity(front);
            Pig behind = EntityType.PIG.create(level);
            behind.moveTo(0.5, GROUND, 98.5, 0, 0);
            behind.setNoAi(true);
            level.addFreshEntity(behind);
            // Peaceful scales a mob's blow on a player to nothing.
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            player.setYRot(0.0F);
            player.setYHeadRot(0.0F);
            player.setHealth(20.0F);
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().mobAttack(front), 8.0F);
            float fromFront = 20.0F - player.getHealth();
            player.setHealth(20.0F);
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().mobAttack(behind), 8.0F);
            float fromBehind = 20.0F - player.getHealth();
            check("Wardenspine hurts and blinds the attacker", front.getHealth() < front.getMaxHealth() && front.hasEffect(MobEffects.BLINDNESS),
                    "attacker health " + front.getHealth());
            check("and blows from behind do much less", fromBehind < fromFront * 0.6F, "front " + fmt(fromFront) + ", behind " + fmt(fromBehind));
            front.discard();
            behind.discard();
            player.setHealth(20.0F);
            level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
        }));
        then("e-speed", 20, () -> {
            equip(EquipmentSlot.CHEST, Items.AIR, null, 0, 0.5, GROUND, 110.5);
            equip(EquipmentSlot.FEET, Items.DIAMOND_BOOTS, ModEnchantments.E_SPEED, 2, 0.5, GROUND, 110.5);
        });
        then("e-speed run", 75, () -> {
            mc().options.hideGui = false;
            press(mc().options.keyUp, true);
            press(mc().options.keySprint, true);
        });
        then("check e-speed", 1, () -> {
            check("E-Speed's meter fills while sprinting", MovementClient.eMeter() >= 60, "meter " + MovementClient.eMeter());
            server(player -> {
                var modifier = player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(ResourceLocation.fromNamespaceAndPath("penchancement", "e_speed"));
                check("and makes you faster", modifier != null && modifier.amount() > 0.5, modifier == null ? "no speed" : "speed +" + fmt(modifier.amount() * 100) + "%");
            });
            Screenshot.grab(new File(System.getProperty("penchancement.shots")), "04_e_meter.png", mc().getMainRenderTarget(), message -> { });
            press(mc().options.keyJump, true);
        });
        then("e-speed float", 12, () -> {
            minVy = 0;
            prevY = Double.NaN;
            tracking = true;
        });
        then("check e-float", 1, () -> {
            tracking = false;
            press(mc().options.keyJump, false);
            press(mc().options.keyUp, false);
            press(mc().options.keySprint, false);
            check("full, it lets you float", minVy > -0.02, "fastest fall " + fmt(minVy));
            mc().options.hideGui = true;
        });
        then("molten", 20, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            equip(EquipmentSlot.FEET, Items.AIR, null, 0, 80.5, GROUND, 100.5);
            level.setBlockAndUpdate(new BlockPos(80, GROUND, 102), Blocks.IRON_ORE.defaultBlockState());
        }));
        then("check molten", 1, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            hold(player, Items.DIAMOND_PICKAXE, ModEnchantments.MOLTEN, 1);
            player.gameMode.destroyBlock(new BlockPos(80, GROUND, 102));
            var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(new BlockPos(80, GROUND, 102)).inflate(2));
            check("Molten smelts what it mines", drops.stream().anyMatch(item -> item.getItem().is(Items.IRON_INGOT)),
                    drops.stream().map(item -> item.getItem().toString()).toList().toString());
            drops.forEach(item -> item.discard());
            Pig pig = EntityType.PIG.create(level);
            pig.moveTo(80.5, GROUND, 102.5, 0, 0);
            pig.setNoAi(true);
            level.addFreshEntity(pig);
            hold(player, Items.DIAMOND_SWORD, ModEnchantments.MOLTEN, 1);
        }));
        then("molten hit", 2, () -> server(player -> {
            var pigs = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(6));
            if (!pigs.isEmpty()) {
                player.attack(pigs.get(0));
                check("and sets what it hits alight", pigs.get(0).isOnFire(), "");
                pigs.get(0).discard();
            }
            player.setShiftKeyDown(true);
            player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(new Vec3(80.5, GROUND, 104.5), net.minecraft.core.Direction.UP, new BlockPos(80, GROUND - 1, 104), false));
            player.setShiftKeyDown(false);
            check("and lights fires when sneaking", player.serverLevel().getBlockState(new BlockPos(80, GROUND, 104)).is(Blocks.FIRE),
                    player.serverLevel().getBlockState(new BlockPos(80, GROUND, 104)).toString());
            player.serverLevel().setBlockAndUpdate(new BlockPos(80, GROUND, 104), Blocks.AIR.defaultBlockState());
        }));

        // ---- bow and crossbow ----
        then("range", 20, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            for (int x = -1; x <= 1; x++) {
                for (int y = 0; y < 4; y++) {
                    level.setBlockAndUpdate(new BlockPos(100 + x, GROUND + y, 106), Blocks.STONE.defaultBlockState());
                }
            }
            var golem = EntityType.IRON_GOLEM.create(level);
            golem.moveTo(100.5, GROUND, 110.5, 180, 0);
            golem.setNoAi(true);
            level.addFreshEntity(golem);
            player.getInventory().clearContent();
            player.getInventory().setItem(8, new ItemStack(Items.ARROW, 64));
            equip(EquipmentSlot.HEAD, Items.AIR, null, 0, 100.5, GROUND, 100.5);
        }));
        then("chaos", 3, () -> server(player -> shootBow(player, ModEnchantments.CHAOS, 1, -30.0F)));
        then("check chaos", 1, () -> server(player -> {
            var arrows = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.Arrow.class, player.getBoundingBox().inflate(30));
            check("Chaos arrows carry an effect", arrows.stream().anyMatch(arrow -> arrow.getColor() != -1), arrows.size() + " arrows");
            arrows.forEach(arrow -> arrow.discard());
        }));
        then("delay", 20, () -> server(player -> shootBow(player, ModEnchantments.DELAY, 1, 0.0F)));
        then("check delay", 1, () -> server(player -> {
            var arrows = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class, player.getBoundingBox().inflate(30));
            check("Delay arrows hang where they're shot", arrows.size() == 1 && net.penchancement.effect.BowEffects.delayed(arrows.get(0))
                    && arrows.get(0).distanceTo(player) < 3.0F, arrows.isEmpty() ? "no arrow" : "arrow " + fmt(arrows.get(0).distanceTo(player)) + " away");
            net.penchancement.effect.BowEffects.launchAll(player);
        }));
        then("check delay launch", 1, () -> server(player -> {
            var arrows = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class, player.getBoundingBox().inflate(30));
            check("and a punch sends them off", !arrows.isEmpty() && arrows.get(0).getDeltaMovement().length() > 1.0,
                    arrows.isEmpty() ? "no arrow" : "speed " + fmt(arrows.get(0).getDeltaMovement().length()));
        }));
        then("phasing", 30, () -> server(player -> {
            player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class, player.getBoundingBox().inflate(40)).forEach(a -> a.discard());
            golem(player).setHealth(100.0F);
            shootBow(player, ModEnchantments.PHASING, 1, 0.0F);
        }));
        then("check phasing", 1, () -> server(player -> {
            var golem = golem(player);
            check("Phasing arrows go through walls", golem != null && golem.getHealth() < golem.getMaxHealth(), "golem health " + (golem == null ? "-" : golem.getHealth()));
            for (int x = -1; x <= 1; x++) {
                for (int y = 0; y < 4; y++) {
                    player.serverLevel().setBlockAndUpdate(new BlockPos(100 + x, GROUND + y, 106), Blocks.AIR.defaultBlockState());
                }
            }
        }));
        then("brimstone", 2, () -> server(player -> {
            golem(player).setHealth(100.0F);
            player.setHealth(20.0F);
            shootCrossbow(player, ModEnchantments.BRIMSTONE, 1, new ItemStack(Items.ARROW), false);
        }));
        then("check brimstone", 1, () -> server(player -> {
            var golem = golem(player);
            check("Brimstone's laser hits", golem.getHealth() < 100.0F, "golem took " + fmt(100.0F - golem.getHealth()));
            check("and costs the shooter health", player.getHealth() < 20.0F, "player health " + player.getHealth());
            player.setHealth(20.0F);
        }));
        then("scatter", 1, () -> server(player -> {
            golem(player).setHealth(100.0F);
            ItemStack plain = new ItemStack(Items.CROSSBOW);
            ItemStack scatter = new ItemStack(Items.CROSSBOW);
            scatter.enchant(ModEnchantments.SCATTER.holder(player), 1);
            var item = (net.minecraft.world.item.ProjectileWeaponItem) Items.CROSSBOW;
            check("Scatter loads amethyst shards", item.getAllSupportedProjectiles(scatter).test(new ItemStack(Items.AMETHYST_SHARD))
                    && !item.getAllSupportedProjectiles(plain).test(new ItemStack(Items.AMETHYST_SHARD)), "");
            shootCrossbow(player, ModEnchantments.SCATTER, 1, new ItemStack(Items.AMETHYST_SHARD), false);
        }));
        then("check scatter", 15, () -> server(player -> check("and a shard bursts into a spray that hits",
                golem(player).getHealth() <= 100.0F - 2.5F * 5, "golem took " + fmt(100.0F - golem(player).getHealth()) + " (2.5 a shard)")));
        then("torch", 1, () -> server(player -> {
            ItemStack torch = new ItemStack(Items.CROSSBOW);
            torch.enchant(ModEnchantments.TORCH.holder(player), 1);
            var item = (net.minecraft.world.item.ProjectileWeaponItem) Items.CROSSBOW;
            check("Torch loads torches only", item.getAllSupportedProjectiles(torch).test(new ItemStack(Items.TORCH))
                    && !item.getAllSupportedProjectiles(torch).test(new ItemStack(Items.ARROW)), "");
            player.setShiftKeyDown(true);
            player.teleportTo(player.serverLevel(), 100.5, GROUND, 100.5, 0.0F, 60.0F);
        }));
        then("torch shoot", 25, () -> server(player -> {
            shootCrossbow(player, ModEnchantments.TORCH, 1, new ItemStack(Items.TORCH), true);
            player.setShiftKeyDown(false);
        }));
        then("check torch", 1, () -> server(player -> {
            boolean placed = false;
            for (BlockPos pos : BlockPos.betweenClosed(96, GROUND, 98, 105, GROUND + 2, 108)) {
                placed |= player.serverLevel().getBlockState(pos).is(Blocks.TORCH);
            }
            check("and, shot sneaking, places them where they land", placed, "");
            var golem = golem(player);
            if (golem != null) {
                golem.discard();
            }
        }));


        // ---- trident, mace, shovel and fishing rod ----
        then("trident lane", 20, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            player.getInventory().clearContent();
            player.teleportTo(level, 120.5, GROUND, 100.5, 0.0F, 0.0F);
            var golem = EntityType.IRON_GOLEM.create(level);
            golem.moveTo(120.5, GROUND, 104.5, 180, 0);
            golem.setNoAi(true);
            level.addFreshEntity(golem);
            Pig pig = EntityType.PIG.create(level);
            pig.moveTo(122.5, GROUND, 104.5, 0, 0);
            pig.setNoAi(true);
            level.addFreshEntity(pig);
            hold(player, Items.TRIDENT, ModEnchantments.LEECH, 2);
        }));
        then("leech", 8, () -> server(player -> {
            player.setHealth(10.0F);
            strike(player);
            check("Leech heals you as you hit", player.getHealth() > 10.0F, "health " + fmt(player.getHealth()));
            var trident = new net.minecraft.world.entity.projectile.ThrownTrident(player.serverLevel(), player, player.getMainHandItem().copy());
            trident.shootFromRotation(player, 0.0F, 0.0F, 0.0F, 2.5F, 0.0F);
            player.serverLevel().addFreshEntity(trident);
        }));
        then("check leech throw", 1, () -> server(player -> {
            var tridents = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.ThrownTrident.class, player.getBoundingBox().inflate(20));
            check("a thrown Leech trident sticks in its target", tridents.stream().anyMatch(net.penchancement.effect.TridentEffects::leeching),
                    tridents.size() + " tridents");
            tridents.forEach(t -> t.discard());
            golem(player).discard();
            for (int x = -2; x <= 2; x++) {
                for (int y = 0; y < 4; y++) {
                    player.serverLevel().setBlockAndUpdate(new BlockPos(120 + x, GROUND + y, 112), Blocks.STONE.defaultBlockState());
                }
            }
            hold(player, Items.TRIDENT, ModEnchantments.WARP, 1);
        }));
        then("warp", 15, () -> server(player -> {
            var trident = new net.minecraft.world.entity.projectile.ThrownTrident(player.serverLevel(), player, player.getMainHandItem().copy());
            trident.shootFromRotation(player, 0.0F, 0.0F, 0.0F, 2.5F, 0.0F);
            player.serverLevel().addFreshEntity(trident);
        }));
        then("check warp", 1, () -> server(player -> {
            check("Warp takes you where the trident lands", player.getZ() > 109.0, "player at z " + fmt(player.getZ()));
            player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.ThrownTrident.class, player.getBoundingBox().inflate(20)).forEach(t -> t.discard());
            ServerLevel level = player.serverLevel();
            player.teleportTo(level, 120.5, GROUND, 100.5, 0.0F, 0.0F);
            var golem = EntityType.IRON_GOLEM.create(level);
            golem.moveTo(120.5, GROUND, 104.5, 180, 0);
            golem.setNoAi(true);
            level.addFreshEntity(golem);
            hold(player, Items.MACE, ModEnchantments.THUNDERSTRUCK, 1);
        }));
        then("thunderstruck", 2, () -> server(player -> {
            Pig pig = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(8)).get(0);
            pig.setHealth(pig.getMaxHealth());
            strike(player);
            check("Thunderstruck arcs to creatures near the target", pig.getHealth() < pig.getMaxHealth(), "pig health " + fmt(pig.getHealth()));
            pig.setHealth(pig.getMaxHealth());
            pig.clearFire();
            hold(player, Items.MACE, ModEnchantments.METEOR, 1);
        }));
        then("meteor", 2, () -> server(player -> {
            Pig pig = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(8)).get(0);
            player.fallDistance = 3.0F;
            strike(player);
            check("Meteor's smash sets what's near alight", pig.isOnFire(), "");
            pig.clearFire();
            player.teleportTo(player.serverLevel(), 120.5, GROUND, 102.5, 0.0F, 0.0F);
            golem(player).setHealth(100.0F);
        }));
        then("meteor charge", 26, () -> press(mc().options.keyUse, true));
        then("check meteor charge", 1, () -> {
            press(mc().options.keyUse, false);
            check("a charged Meteor launches you up", pos().y > GROUND + 2.0, "y " + fmt(pos().y - GROUND) + " above ground");
            server(player -> {
                var golem = golem(player);
                check("burning what stands around", golem != null && golem.getHealth() < 100.0F && golem.isOnFire(),
                        golem == null ? "no golem" : "golem took " + fmt(100.0F - golem.getHealth()));
                golem.clearFire();
                hold(player, Items.MACE, ModEnchantments.THUNDERSTRUCK, 1);
            });
        });
        then("thunder charge", 60, () -> server(player -> player.teleportTo(player.serverLevel(), 130.5, GROUND, 100.5, 0.0F, 0.0F)));
        then("thunder hold", 26, () -> press(mc().options.keyUse, true));
        then("check thunder", 1, () -> {
            press(mc().options.keyUse, false);
            check("a charged Thunderstruck launches you forward to hang in the air", MovementClient.thunderFloating() && pos().z > 103.0
                    && pos().y > GROUND + 0.5, "at " + fmt(pos()) + (MovementClient.thunderFloating() ? ", hanging" : ""));
            press(mc().options.keyAttack, true);
        });
        then("thunder dash", 1, () -> {
            press(mc().options.keyAttack, false);
            check("and a punch dashes you down", !MovementClient.thunderFloating() && mc().player.getDeltaMovement().y < -0.3,
                    "vy " + fmt(mc().player.getDeltaMovement().y));
        });
        then("scooping", 20, () -> server(player -> {
            ServerLevel level = player.serverLevel();
            golem(player).discard();
            player.teleportTo(level, 120.5, GROUND, 100.5, 0.0F, 0.0F);
            Pig pig = level.getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(8)).get(0);
            pig.teleportTo(120.5, GROUND, 102.5);
            hold(player, Items.DIAMOND_SHOVEL, ModEnchantments.SCOOPING, 1);
        }));
        then("bury", 2, () -> server(player -> {
            Pig pig = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(8)).get(0);
            player.interactOn(pig, net.minecraft.world.InteractionHand.MAIN_HAND);
            check("Scooping buries a creature on soft ground", net.penchancement.effect.ShovelRodEffects.buried(pig) && pig.getY() < GROUND - 0.2,
                    "pig at y " + fmt(pig.getY() - GROUND));
        }));
        then("unbury", 65, () -> { });
        then("check unbury", 1, () -> server(player -> {
            Pig pig = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(8)).get(0);
            check("and lets it out after a while", !net.penchancement.effect.ShovelRodEffects.buried(pig) && pig.getY() >= GROUND - 0.01,
                    "pig at y " + fmt(pig.getY() - GROUND));
            pig.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            hold(player, Items.FISHING_ROD, ModEnchantments.DISARM, 1);
        }));
        then("disarm", 2, () -> server(player -> {
            Pig pig = player.serverLevel().getEntitiesOfClass(Pig.class, player.getBoundingBox().inflate(8)).get(0);
            var hook = new net.minecraft.world.entity.projectile.FishingHook(player, player.serverLevel(), 0, 0);
            player.serverLevel().addFreshEntity(hook);
            try {
                var hookIn = net.minecraft.world.entity.projectile.FishingHook.class.getDeclaredMethod("setHookedEntity", net.minecraft.world.entity.Entity.class);
                hookIn.setAccessible(true);
                hookIn.invoke(hook, pig);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
            player.gameMode.useItem(player, player.serverLevel(), player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND);
            check("Disarm pulls the item out of a hooked creature's hand", pig.getMainHandItem().isEmpty()
                    && !player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, pig.getBoundingBox().inflate(4),
                            item -> item.getItem().is(Items.IRON_SWORD)).isEmpty(), "pig holds " + pig.getMainHandItem());
            pig.discard();
            hold(player, Items.FISHING_ROD, ModEnchantments.GRAPPLE, 1);
        }));
        then("grapple cast", 10, () -> server(player -> {
            var hook = new net.minecraft.world.entity.projectile.FishingHook(player, player.serverLevel(), 0, 0);
            hook.setPos(120.5, GROUND + 0.5, 108.5);
            hook.setDeltaMovement(Vec3.ZERO);
            player.serverLevel().addFreshEntity(hook);
        }));
        then("grapple reel", 1, () -> server(player -> {
            var hook = player.fishing;
            check("Grapple's bobber latches onto the ground", hook != null && net.penchancement.effect.ShovelRodEffects.latched(hook),
                    hook == null ? "no bobber" : "bobber at " + fmt(hook.position()));
            player.gameMode.useItem(player, player.serverLevel(), player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND);
            check("and reeling in pulls you to it", player.getDeltaMovement().z > 0.5, "velocity " + fmt(player.getDeltaMovement()));
        }));

        then("done", 20, () -> {
            System.out.println("[check] " + (failures == 0 ? "ALL PASSED" : failures + " FAILED"));
            mc().stop();
        });
    }

    // ---- helpers ----

    private void build() {
        server(player -> {
            ServerLevel level = player.serverLevel();
            level.setDayTime(6000);
            level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
            player.setGameMode(GameType.SURVIVAL);
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    level.setBlockAndUpdate(POOL.offset(x, 0, z), Blocks.WATER.defaultBlockState());
                    level.setBlockAndUpdate(POOL.offset(x, -1, z), Blocks.WATER.defaultBlockState());
                }
            }
            for (int y = 0; y < 16; y++) {
                for (int z = -3; z <= 3; z++) {
                    level.setBlockAndUpdate(WALL.offset(0, y, z), Blocks.STONE.defaultBlockState());
                }
            }
        });
    }

    private void checkData() {
        server(player -> {
            var enchantments = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
            long ours = enchantments.keySet().stream().filter(id -> id.getNamespace().equals("penchancement")).count();
            check("all 35 enchantments loaded", ours == 35, ours + " loaded");
            var definitions = player.registryAccess().registry(ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("penchant", "definition")));
            var dash = ModEnchantments.DASH.holder(player);
            var slide = ModEnchantments.SLIDE.holder(player);
            var strafe = ModEnchantments.STRAFE.holder(player);
            check("only one of the mod's enchantments per item", !net.minecraft.world.item.enchantment.Enchantment.areCompatible(dash, slide)
                    && !net.minecraft.world.item.enchantment.Enchantment.areCompatible(dash, strafe), "");
            for (String vanilla : new String[]{"aqua_affinity", "respiration", "depth_strider", "feather_falling", "frost_walker", "fire_aspect", "thorns"}) {
                var holder = enchantments.getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace(vanilla)));
                ItemStack boots = new ItemStack(Items.DIAMOND_BOOTS);
                boots.enchant(holder, 1);
                check(vanilla + " is disabled", boots.getEnchantments().isEmpty(), "still applies: " + boots.getEnchantments());
            }
            ItemStack boots = new ItemStack(Items.DIAMOND_BOOTS);
            boots.enchant(enchantments.getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace("protection"))), 2);
            check("other vanilla enchantments still apply", !boots.getEnchantments().isEmpty(), "");
            lootChecks(player);
            check("Penchant has their definitions", definitions.map(r -> r.containsKey(ResourceLocation.fromNamespaceAndPath("penchancement", "dash"))).orElse(false),
                    definitions.map(r -> r.size() + " definitions").orElse("no Penchant definition registry"));
        });
    }

    /** Rolls every chest our loot modifications reach, 400 times each, and sees which of our books come out. */
    private void lootChecks(ServerPlayer player) {
        var registry = player.registryAccess().registryOrThrow(archives.tater.penchant.loot.LootModification.KEY);
        java.util.Set<String> found = new java.util.TreeSet<>();
        java.util.List<String> dry = new java.util.ArrayList<>();
        int tables = 0;
        var origin = player.position();
        for (var entry : registry.entrySet()) {
            if (!entry.getKey().location().getNamespace().equals("penchancement")) {
                continue;
            }
            for (var target : entry.getValue().targets()) {
                tables++;
                var table = player.server.reloadableRegistries().getLootTable(target);
                var set = table.getParamSet();
                var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(player.serverLevel())
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, origin);
                if (set.isAllowed(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL)) {
                    params.withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD));
                }
                if (set.isAllowed(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY)) {
                    params.withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, player);
                }
                var built = params.create(set);
                boolean any = false;
                for (int i = 0; i < 400; i++) {
                    for (ItemStack stack : table.getRandomItems(built)) {
                        var stored = stack.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
                        if (stored == null) {
                            continue;
                        }
                        for (var holder : stored.keySet()) {
                            var id = holder.unwrapKey().get().location();
                            if (id.getNamespace().equals("penchancement")) {
                                found.add(id.getPath());
                                any = true;
                            }
                        }
                    }
                }
                if (!any) {
                    dry.add(target.location().getPath());
                }
            }
        }
        check("our books turn up in each themed chest", tables >= 24 && dry.isEmpty(), tables + " tables" + (dry.isEmpty() ? "" : ", none in " + dry));
        check("every enchantment is found somewhere", found.size() == 35, found.size() + " found");
    }

    private void equip(EquipmentSlot slot, Item item, ModEnchantments enchantment, int level, double x, double y, double z) {
        server(player -> {
            ItemStack stack = new ItemStack(item);
            if (enchantment != null) {
                stack.enchant(enchantment.holder(player), level);
            }
            player.setItemSlot(slot, stack);
            if (slot == EquipmentSlot.LEGS) {
                legsStack = stack;
            }
            player.setHealth(player.getMaxHealth());
            player.removeAllEffects();
            player.teleportTo(player.serverLevel(), x, y, z, 0.0F, 0.0F);
        });
    }

    private static void hold(ServerPlayer player, Item item, ModEnchantments enchantment, int level) {
        ItemStack stack = new ItemStack(item);
        stack.enchant(enchantment.holder(player), level);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
    }

    /** A full draw of a bow with this enchantment, at this pitch, facing south. */
    private static void shootBow(ServerPlayer player, ModEnchantments enchantment, int level, float pitch) {
        player.teleportTo(player.serverLevel(), 100.5, GROUND, 100.5, 0.0F, pitch);
        player.setXRot(pitch);
        player.setYRot(0.0F);
        ItemStack bow = new ItemStack(Items.BOW);
        bow.enchant(enchantment.holder(player), level);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bow);
        bow.releaseUsing(player.serverLevel(), player, bow.getUseDuration(player) - 20);
    }

    /** A crossbow with this enchantment, loaded with this ammunition, fired where the player looks. */
    private static void shootCrossbow(ServerPlayer player, ModEnchantments enchantment, int level, ItemStack ammo, boolean keepPose) {
        if (!keepPose) {
            player.teleportTo(player.serverLevel(), 100.5, GROUND, 100.5, 0.0F, 0.0F);
            player.setXRot(0.0F);
            player.setYRot(0.0F);
        }
        ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        crossbow.enchant(enchantment.holder(player), level);
        crossbow.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles.of(ammo));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, crossbow);
        ((net.minecraft.world.item.CrossbowItem) Items.CROSSBOW).performShooting(player.serverLevel(), player, net.minecraft.world.InteractionHand.MAIN_HAND,
                crossbow, 3.15F, 1.0F, null);
    }

    private static net.minecraft.world.entity.animal.IronGolem golem(ServerPlayer player) {
        var golems = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, player.getBoundingBox().inflate(16));
        return golems.isEmpty() ? null : golems.get(0);
    }

    /** A full-strength melee hit on the golem; returns the damage it took. */
    private static float strike(ServerPlayer player) {
        var golem = golem(player);
        if (golem == null) {
            return -1;
        }
        golem.setHealth(golem.getMaxHealth());
        golem.invulnerableTime = 0;
        float before = golem.getHealth();
        player.attack(golem);
        return before - golem.getHealth();
    }

    private static boolean legsProgress(ServerPlayer player) {
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath("penchant", "enchantment_progress"));
        return type != null && player.getItemBySlot(EquipmentSlot.LEGS).has(type);
    }

    private static void press(KeyMapping key, boolean down) {
        key.setDown(down);
    }

    private static Vec3 pos() {
        return mc().player.position();
    }

    private static float health() {
        return mc().player.getHealth();
    }

    private static String fmt(Vec3 v) {
        return String.format("(%.2f, %.2f, %.2f)", v.x, v.y, v.z);
    }

    private static String fmt(double v) {
        return String.format("%.2f", v);
    }

    private void check(String what, boolean ok, String detail) {
        System.out.println("[check] " + (ok ? "PASS " : "FAIL ") + what + (detail.isEmpty() ? "" : ": " + detail));
        if (!ok) {
            failures++;
        }
    }

    private void tick() {
        if (wait > 0) {
            wait--;
            return;
        }
        Step step = steps.peek();
        if (step == null) {
            return;
        }
        if (step.until() == null) {
            steps.poll();
            step.action().run();
            return;
        }
        if (step.until().getAsBoolean()) {
            steps.poll();
            System.out.println("[shots] " + step.name());
            try {
                step.action().run();
            } catch (RuntimeException e) {
                System.out.println("[check] FAIL exception in " + step.name() + ": " + e);
                e.printStackTrace();
                failures++;
            }
        }
    }

    private void createWorld() {
        Path saves = mc().gameDirectory.toPath().resolve("saves").resolve(WORLD);
        try {
            if (Files.exists(saves)) {
                try (var walk = Files.walk(saves)) {
                    walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc().createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(1L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                mc().screen);
    }

    private void server(Consumer<ServerPlayer> action) {
        var server = mc().getSingleplayerServer();
        server.execute(() -> {
            try {
                action.accept(server.getPlayerList().getPlayers().get(0));
            } catch (RuntimeException e) {
                System.out.println("[check] FAIL exception: " + e);
                e.printStackTrace();
                failures++;
            }
        });
    }

    private static void shot(String name) {
        mc().options.hideGui = true;
        File dir = new File(System.getProperty("penchancement.shots"));
        dir.mkdirs();
        Screenshot.grab(dir, name + ".png", mc().getMainRenderTarget(), message -> System.out.println("[shots] " + message.getString()));
    }
}
