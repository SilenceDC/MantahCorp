package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.center.CenterOrder;
import com.silencedc.mantahcorp.center.ScreenBlockEntity;
import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.client.center.CenterClient;
import com.silencedc.mantahcorp.client.center.WallPointer;
import com.silencedc.mantahcorp.client.dome.ClientDomes;
import com.silencedc.mantahcorp.client.infrastructure.FloorScreen;
import com.silencedc.mantahcorp.client.tablet.TabletScreen;
import com.silencedc.mantahcorp.network.CenterPayloads;
import com.silencedc.mantahcorp.network.TabletPayloads;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.tablet.TabletSection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * A real player who does what tools/multiplayer_test.py says. Tasks arrive as chat messages from the
 * console, "do:number:verb arguments", and the log says when each one is done.
 */
@EventBusSubscriber(modid = MantahCorpTests.MOD_ID, value = Dist.CLIENT)
public final class MultiplayerClient {
    private static final boolean ACTIVE = Boolean.getBoolean("mantahcorp.multiplayer");
    private static final Queue<String> TASKS = new ArrayDeque<>();
    private static BooleanSupplier until;
    private static String task;
    private static boolean greeted;
    private static int ticks;
    private static Vec3 last = Vec3.ZERO;
    private static double worstJump;

    @SubscribeEvent
    static void onMessage(ClientChatReceivedEvent.System event) {
        String text = event.getMessage().getString();
        if (ACTIVE && text.startsWith("do:")) {
            TASKS.add(text.substring(3));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (!ACTIVE) {
            return;
        }
        ticks++;
        Minecraft mc = minecraft();
        if (mc.player == null || mc.level == null) {
            greeted = false;
            return;
        }
        if (!greeted) {
            greeted = true;
            mc.options.pauseOnLostFocus = false;
            mc.options.renderDistance().set(8);
            say("here", "joined");
        }
        worstJump = Math.max(worstJump, Math.abs(mc.player.getY() - last.y));
        last = mc.player.position();
        if (task == null && !TASKS.isEmpty()) {
            String[] parts = TASKS.remove().split(":", 2);
            task = parts[0];
            until = start(parts[1].split(" "));
        }
        if (task != null && until.getAsBoolean()) {
            String done = task;
            task = null;
            say("did " + done, "");
        }
    }

    private static void say(String what, String detail) {
        MantahCorp.LOGGER.info("PLAYER {} {}: {}", minecraft().getUser().getName(), what, detail);
    }

    /** Starts something and says when it is finished. */
    private static BooleanSupplier start(String[] a) {
        Minecraft mc = minecraft();
        int began = ticks;
        switch (a[0]) {
            case "use" -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                return () -> true;
            }
            case "click" -> {
                BlockPos at = pos(a, 1);
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
                return () -> true;
            }
            case "tablet" -> {
                return () -> mc.screen instanceof TabletScreen tablet && tablet.isLoaded();
            }
            case "section" -> {
                TabletSection section = TabletSection.valueOf(a[1]);
                ((TabletScreen) mc.screen).open(section);
                return () -> mc.screen instanceof TabletScreen tablet && tablet.isLoaded() && tablet.section() == section;
            }
            case "nothing" -> {
                return () -> {
                    if (mc.screen != null) {
                        throw new IllegalStateException("A screen opened: " + mc.screen);
                    }
                    return ticks > began + 40;
                };
            }
            case "close" -> {
                if (mc.screen != null) {
                    mc.screen.onClose();
                }
                WallPointer.leave();
                return () -> mc.screen == null;
            }
            case "center" -> {
                return () -> WallPointer.isSitting() && WallPointer.view() != null && CenterClient.isLoaded();
            }
            case "page" -> {
                WallPointer.view().open(ScreenState.Page.valueOf(a[1]));
                WallPointer.changed();
                return () -> true;
            }
            case "wall" -> {
                return () -> mc.level.getBlockEntity(pos(a, 1)) instanceof ScreenBlockEntity screen && screen.state().page() == ScreenState.Page.valueOf(a[4]);
            }
            case "perform" -> {
                PacketDistributor.sendToServer(new TabletPayloads.Perform(TabletAction.valueOf(a[1]), UUID.randomUUID()));
                return () -> true;
            }
            case "barrier" -> {
                List<BlockPos> points = new ArrayList<>();
                for (int i = 1; i < a.length; i += 2) {
                    points.add(new BlockPos(Integer.parseInt(a[i]), 0, Integer.parseInt(a[i + 1])));
                }
                PacketDistributor.sendToServer(new CenterPayloads.Order(CenterOrder.places(CenterOrder.Kind.BARRIER, List.of(), points)));
                return () -> true;
            }
            case "links" -> {
                return () -> mc.level.getEntitiesOfClass(DroneEntity.class, mc.player.getBoundingBox().inflate(80)).stream().filter(drone -> drone.linked() != null).count()
                        >= Integer.parseInt(a[1]);
            }
            case "domes" -> {
                return () -> ClientDomes.all().size() == Integer.parseInt(a[1]);
            }
            case "climate" -> {
                return () -> ClientDomes.all().stream().anyMatch(dome -> dome.climate().preset().name().equals(a[1]));
            }
            case "state" -> {
                return () -> mc.level.getBlockState(pos(a, 1)).toString().contains(a[4]);
            }
            case "floor" -> {
                // The top floor is the first button.
                return () -> {
                    if (mc.screen instanceof FloorScreen screen && screen.children().getFirst() instanceof AbstractWidget button) {
                        worstJump = 0;
                        return screen.mouseClicked(button.getX() + 3, button.getY() + 3, 0);
                    }
                    return false;
                };
            }
            case "ride" -> {
                return () -> {
                    if (mc.player.getY() < Double.parseDouble(a[1])) {
                        return false;
                    }
                    say("rode", "largest step in a tick %.3f".formatted(worstJump));
                    return true;
                };
            }
            case "other" -> {
                return () -> mc.level.players().stream().anyMatch(player -> player.getGameProfile().getName().equals(a[1]) && player.getY() >= Double.parseDouble(a[2]));
            }
            case "walk" -> {
                // With the keyboard, facing south, so the game itself decides whether something is in the way.
                mc.options.keyUp.setDown(true);
                return () -> {
                    boolean there = mc.player.getZ() > Double.parseDouble(a[1]);
                    if (there) {
                        mc.options.keyUp.setDown(false);
                    }
                    return there;
                };
            }
            case "wait" -> {
                return () -> ticks > began + Integer.parseInt(a[1]);
            }
            case "photo" -> {
                Screenshot.grab(mc.gameDirectory, a[1].toLowerCase(Locale.ROOT) + ".png", mc.getMainRenderTarget(), message -> { });
                return () -> true;
            }
            case "quit" -> {
                mc.stop();
                return () -> true;
            }
            case "rejoin" -> {
                mc.level.disconnect();
                mc.disconnect();
                ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("localhost"), new ServerData("Test", "localhost", ServerData.Type.OTHER), false, null);
                return () -> mc.player != null;
            }
            default -> throw new IllegalArgumentException(Arrays.toString(a));
        }
    }

    private static BlockPos pos(String[] a, int from) {
        return new BlockPos(Integer.parseInt(a[from]), Integer.parseInt(a[from + 1]), Integer.parseInt(a[from + 2]));
    }

    private static Minecraft minecraft() {
        return Minecraft.getInstance();
    }

    private MultiplayerClient() {}
}
