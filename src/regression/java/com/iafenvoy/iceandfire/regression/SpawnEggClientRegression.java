package com.iafenvoy.iceandfire.regression;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.nio.file.Files;
import java.util.List;

/** Opt-in visual check: resolve every real item model and capture its GUI rendering. */
@EventBusSubscriber(modid = "iceandfire", value = Dist.CLIENT)
public final class SpawnEggClientRegression {
    private static final List<String> SPECIES = List.of("fire_dragon", "ice_dragon", "lightning_dragon", "hippogryph",
            "gorgon", "pixie", "cyclops", "siren", "hippocampus", "death_worm", "cockatrice", "stymphalian_bird",
            "troll", "amphithere", "sea_serpent", "dread_thrall", "dread_ghoul", "dread_beast", "dread_scuttler",
            "lich", "dread_knight", "dread_horse", "hydra", "ghost");
    private static boolean opening;
    private static boolean checked;
    private static boolean capturing;
    private static volatile boolean captured;
    private static int ticks;
    private static int previewTicks;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("iceandfire.spawnEggPreview")) return;
        var client = Minecraft.getInstance();
        if (++ticks > 2400) throw new AssertionError("Spawn egg preview timed out");
        if (captured) {
            client.stop();
            return;
        }
        if (client.getOverlay() != null) return;
        if (!opening) {
            if (client.screen == null) return;
            opening = true;
            client.options.pauseOnLostFocus = false;
            client.options.guiScale().set(2);
            client.createWorldOpenFlows().createFreshLevel("spawn-eggs-" + System.currentTimeMillis(),
                    new LevelSettings("Spawn egg preview", GameType.CREATIVE,
                            LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(26, false, false),
                    registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                            .value().createWorldDimensions(), client.screen);
            return;
        }
        if (client.level == null || client.player == null) return;
        if (!checked) {
            var random = RandomSource.create(26);
            int checks = 0;
            for (var species : SPECIES) {
                var stack = stack(species);
                for (var context : ItemDisplayContext.values()) {
                    if (context == ItemDisplayContext.NONE) continue;
                    var state = new ItemStackRenderState();
                    client.getItemModelResolver().updateForTopItem(state, stack, context, client.level, client.player, 0);
                    var material = state.pickParticleMaterial(random);
                    var expected = Identifier.fromNamespaceAndPath("iceandfire", "item/spawn_egg_" + species);
                    if (state.isEmpty() || material == null || !material.sprite().contents().name().equals(expected))
                        throw new AssertionError("Wrong or missing spawn egg sprite: " + species + " / " + context);
                    checks++;
                }
            }
            Files.writeString(client.gameDirectory.toPath().resolve("spawn-egg-result.json"),
                    "{\"species\":24,\"resolved_contexts\":" + checks + ",\"missing_sprites\":0}");
            System.out.println("IAF SPAWN EGGS: resolved " + checks + " item/context combinations");
            checked = true;
            client.setScreen(new PreviewScreen());
        }
        if (++previewTicks >= 40 && !capturing) {
            capturing = true;
            Screenshot.takeScreenshot(client.getMainRenderTarget(), image -> {
                try (image) {
                    image.writeToFile(client.gameDirectory.toPath().resolve("spawn-eggs-in-game.png"));
                    captured = true;
                } catch (Exception failure) {
                    throw new AssertionError("Could not save spawn egg screenshot", failure);
                }
            });
        }
    }

    private static ItemStack stack(String species) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("iceandfire", "spawn_egg_" + species)));
    }

    private static final class PreviewScreen extends Screen {
        private PreviewScreen() {
            super(Component.literal("Ice and Fire spawn eggs"));
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(0, 0, this.width, this.height, 0xFF202630);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            graphics.text(this.font, "ICE AND FIRE  /  MINECRAFT 26.1.2", 12, 12, 0xFFE1ECE7, false);
            int cell = this.width / 6;
            for (int i = 0; i < SPECIES.size(); i++) {
                int x = (i % 6) * cell, y = 34 + (i / 6) * 80;
                graphics.fill(x + 3, y, x + cell - 3, y + 75, 0xFF2B333E);
                var item = stack(SPECIES.get(i));
                graphics.pose().pushMatrix();
                graphics.pose().translate(x + (cell - 48) / 2F, y + 4);
                graphics.pose().scale(3);
                graphics.item(item, 0, 0, 0);
                graphics.pose().popMatrix();
                graphics.item(item, x + cell - 23, y + 36, 0);
                String name = SPECIES.get(i).replace('_', ' ');
                graphics.text(this.font, name, x + (cell - this.font.width(name)) / 2, y + 61, 0xFFD6DFDD, false);
            }
            graphics.text(this.font, "VANILLA REFERENCES", 12, 365, 0xFF98ACAE, false);
            var refs = List.of(Items.ENDER_DRAGON_SPAWN_EGG, Items.ALLAY_SPAWN_EGG, Items.GUARDIAN_SPAWN_EGG,
                    Items.HORSE_SPAWN_EGG, Items.SKELETON_SPAWN_EGG, Items.SPIDER_SPAWN_EGG);
            for (int i = 0; i < refs.size(); i++) {
                graphics.pose().pushMatrix();
                graphics.pose().translate(i * cell + (cell - 48) / 2F, 386);
                graphics.pose().scale(3);
                graphics.item(new ItemStack(refs.get(i)), 0, 0, 0);
                graphics.pose().popMatrix();
            }
        }
    }
}
