package com.silencedc.mantahcorp.client.sound;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.infrastructure.ElevatorCarEntity;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.supply.SeaplaneEntity;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import com.silencedc.mantahcorp.vehicle.VehicleModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Sounds that go on as long as a machine runs: rotors, barriers, motors and chargers. Each follows its machine
 * and fades in and out. Only the nearest machines are heard, so a hall full of robots does not fill every
 * channel the game has.
 */
@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
public final class MachineSounds {
    private static final int INTERVAL = 10;
    private static final double REACH = 28;
    /** Of each kind. */
    private static final int MOST = 5;

    private enum Loop {
        ROTORS(ModSounds.DRONE_ROTORS::get) {
            @Override
            float volume(Entity machine) {
                return machine instanceof DroneEntity drone && drone.isAirborne() ? 0.5F : 0;
            }

            @Override
            float pitch(Entity machine) {
                return 0.95F + (float) Math.min(0.35, ((DroneEntity) machine).shownVelocity().length() * 0.6);
            }
        },
        BARRIER(ModSounds.BARRIER_HUM::get) {
            @Override
            float volume(Entity machine) {
                return machine instanceof DroneEntity drone && drone.hasBarrier() ? 0.7F : 0;
            }
        },
        MOTOR(ModSounds.TRUCK_MOTOR::get) {
            @Override
            float volume(Entity machine) {
                return machine instanceof TransporterEntity truck && truck.stance() != RobotStance.OFF && truck.stance() != RobotStance.CHARGING
                        ? 0.12F + (float) Math.min(0.88, truck.shownPace() * 5) : 0;
            }

            @Override
            float pitch(Entity machine) {
                return 0.8F + (float) Math.min(0.6, ((TransporterEntity) machine).shownPace() * 2.2);
            }
        },
        CHARGER(ModSounds.ROBOT_CHARGING::get) {
            @Override
            float volume(Entity machine) {
                return machine instanceof SecurityRobot robot && robot.stance() == RobotStance.CHARGING ? 0.6F : 0;
            }
        },
        PLANE(ModSounds.PLANE_ENGINE::get) {
            @Override
            float volume(Entity machine) {
                return machine instanceof SeaplaneEntity plane ? 2.6F * plane.power() : 0;
            }

            @Override
            float pitch(Entity machine) {
                return 0.75F + 0.4F * ((SeaplaneEntity) machine).power();
            }

            /** Heard long before it lands. */
            @Override
            double reach() {
                return 130;
            }
        },
        ENGINE(ModSounds.VEHICLE_ENGINE::get) {
            @Override
            float volume(Entity machine) {
                return vehicle(machine, VehicleModel.Sound.ENGINE, 0.3F);
            }

            @Override
            float pitch(Entity machine) {
                return revs(machine);
            }
        },
        ELECTRIC(ModSounds.VEHICLE_ELECTRIC::get) {
            @Override
            float volume(Entity machine) {
                return vehicle(machine, VehicleModel.Sound.ELECTRIC, 0.04F) * 0.5F;
            }

            @Override
            float pitch(Entity machine) {
                return revs(machine);
            }
        },
        TRACKS(ModSounds.VEHICLE_TRACKS::get) {
            @Override
            float volume(Entity machine) {
                return vehicle(machine, VehicleModel.Sound.TRACKS, 0.35F);
            }

            @Override
            float pitch(Entity machine) {
                return revs(machine);
            }
        },
        SLED(ModSounds.VEHICLE_SLED::get) {
            @Override
            float volume(Entity machine) {
                return vehicle(machine, VehicleModel.Sound.SLED, 0.3F);
            }

            @Override
            float pitch(Entity machine) {
                return revs(machine);
            }
        },
        ELEVATOR(ModSounds.ELEVATOR_RUN::get) {
            @Override
            float volume(Entity machine) {
                return machine instanceof ElevatorCarEntity car && car.isMoving() ? 0.8F : 0;
            }
        };

        final Supplier<SoundEvent> sound;

        Loop(Supplier<SoundEvent> sound) {
            this.sound = sound;
        }

        /** Zero if this machine does not make this sound right now. */
        abstract float volume(Entity machine);

        float pitch(Entity machine) {
            return 1;
        }

        double reach() {
            return REACH;
        }

        private static float vehicle(Entity machine, VehicleModel.Sound sound, float idling) {
            return machine instanceof VehicleEntity vehicle && vehicle.model().sound() == sound && vehicle.isRunning()
                    ? idling + (1 - idling) * (float) Math.min(1, Math.abs(vehicle.shownSpeed()) * 1.6) : 0;
        }

        private static float revs(Entity machine) {
            return 0.7F + (float) Math.min(0.9, Math.abs(((VehicleEntity) machine).shownSpeed()) * 0.8);
        }
    }

    private record Key(int machine, Loop loop) {}

    private static final Set<Entity> MACHINES = new LinkedHashSet<>();
    private static final Map<Key, Playing> PLAYING = new HashMap<>();

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() && (event.getEntity() instanceof SecurityRobot || event.getEntity() instanceof ElevatorCarEntity || event.getEntity() instanceof SeaplaneEntity || event.getEntity() instanceof VehicleEntity)) {
            MACHINES.add(event.getEntity());
        }
    }

    @SubscribeEvent
    static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            MACHINES.remove(event.getEntity());
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        MACHINES.clear();
        PLAYING.clear();
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.isPaused() || MACHINES.isEmpty() || minecraft.level.getGameTime() % INTERVAL != 0) {
            return;
        }
        PLAYING.values().removeIf(Playing::isStopped);
        List<Entity> near = MACHINES.stream().filter(machine -> machine.level() == minecraft.level)
                .sorted(Comparator.comparingDouble(machine -> machine.distanceToSqr(minecraft.player))).toList();
        for (Loop loop : Loop.values()) {
            int heard = 0;
            for (Entity machine : near) {
                if (machine.distanceToSqr(minecraft.player) >= loop.reach() * loop.reach() || loop.volume(machine) <= 0) {
                    continue;
                }
                if (++heard > MOST) {
                    break;
                }
                Key key = new Key(machine.getId(), loop);
                if (!PLAYING.containsKey(key)) {
                    Playing playing = new Playing(machine, loop);
                    PLAYING.put(key, playing);
                    minecraft.getSoundManager().play(playing);
                }
            }
        }
    }

    private static final class Playing extends AbstractTickableSoundInstance {
        private static final float FADE = 0.12F;
        private static final float SILENT = 0.005F;

        private final Entity machine;
        private final Loop loop;

        private Playing(Entity machine, Loop loop) {
            super(loop.sound.get(), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            this.machine = machine;
            this.loop = loop;
            looping = true;
            delay = 0;
            volume = SILENT * 2;
            follow();
        }

        private void follow() {
            x = machine.getX();
            y = machine.getY() + machine.getBbHeight() / 2;
            z = machine.getZ();
        }

        @Override
        public void tick() {
            LocalPlayer player = Minecraft.getInstance().player;
            float goal = machine.isRemoved() || player == null || machine.distanceToSqr(player) > loop.reach() * loop.reach() * 1.3 ? 0 : loop.volume(machine);
            volume = Mth.lerp(FADE, volume, goal);
            if (goal > 0) {
                pitch = Mth.lerp(FADE, pitch, loop.pitch(machine));
            } else if (volume < SILENT) {
                stop();
                return;
            }
            follow();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

    private MachineSounds() {}
}
