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
        then("strafe", 2, () -> {
            mark = pos();
            press(MovementClient.CHEST_KEY, true);
        });
        then("strafe release", 20, () -> press(MovementClient.CHEST_KEY, false));
        then("check strafe", 5, () -> check("Strafe threw the player back", pos().z - mark.z < -1.5, "moved " + fmt(pos().subtract(mark))));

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
            check("Slam threw the pig back", moved > 1.0, "pig moved " + fmt(moved) + ", hurt " + (pigs.isEmpty() ? "-" : pigs.get(0).getHealth()));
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
        then("check amphibious", 5, () -> server(player -> {
            double mining = player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
            double breath = player.getAttributeValue(Attributes.OXYGEN_BONUS);
            check("Amphibious II mines underwater as on land", mining >= 0.99, "submerged mining speed " + fmt(mining));
            check("and holds its breath longer", breath >= 2.0, "oxygen bonus " + fmt(breath));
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
            check("all 8 enchantments loaded", ours == 8, ours + " loaded");
            var definitions = player.registryAccess().registry(ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("penchant", "definition")));
            var dash = ModEnchantments.DASH.holder(player);
            var slide = ModEnchantments.SLIDE.holder(player);
            var strafe = ModEnchantments.STRAFE.holder(player);
            check("only one of the mod's enchantments per item", !net.minecraft.world.item.enchantment.Enchantment.areCompatible(dash, slide)
                    && !net.minecraft.world.item.enchantment.Enchantment.areCompatible(dash, strafe), "");
            for (String vanilla : new String[]{"aqua_affinity", "respiration", "depth_strider", "feather_falling", "frost_walker"}) {
                var holder = enchantments.getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace(vanilla)));
                ItemStack boots = new ItemStack(Items.DIAMOND_BOOTS);
                boots.enchant(holder, 1);
                check(vanilla + " is disabled", boots.getEnchantments().isEmpty(), "still applies: " + boots.getEnchantments());
            }
            ItemStack boots = new ItemStack(Items.DIAMOND_BOOTS);
            boots.enchant(enchantments.getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace("protection"))), 2);
            check("other vanilla enchantments still apply", !boots.getEnchantments().isEmpty(), "");
            check("Penchant has their definitions", definitions.map(r -> r.containsKey(ResourceLocation.fromNamespaceAndPath("penchancement", "dash"))).orElse(false),
                    definitions.map(r -> r.size() + " definitions").orElse("no Penchant definition registry"));
        });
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
