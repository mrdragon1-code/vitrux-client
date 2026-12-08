/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.player;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * Where to look so that a shot lands on a target. The flight is replayed tick by tick with the same numbers as
 * {@code ProjectileEntitySimulator}; walls are not taken into account.
 */
public final class ProjectileAim {
    public record Angles(double yaw, double pitch) {}

    /** Height at the wanted distance and the ticks it took to get there. */
    private record Flight(double height, int ticks) {}

    private static final int MAX_TICKS = 100;

    private ProjectileAim() {
    }

    /**
     * An arrow leaving a bow or crossbow at the given speed in blocks per tick. A bow also gives it your own movement,
     * a crossbow does not.
     */
    public static Angles arrow(Entity target, double speed, boolean fromBow, boolean predict) {
        if (speed < 0.3) return null;

        Vec3 own = Vec3.ZERO;
        if (fromBow) {
            Vec3 movement = mc.player.getKnownMovement();
            own = new Vec3(movement.x, mc.player.onGround() ? 0 : movement.y, movement.z);
        }

        return solve(target, predict, own, mc.player.getEyeY() - 0.1, 0, (pitch, distance) -> {
            double x = 0, y = 0;
            double vx = Math.cos(pitch) * speed, vy = -Math.sin(pitch) * speed;

            for (int tick = 1; tick <= MAX_TICKS; tick++) {
                // Arrows move first, then slow down and fall
                double nextX = x + vx, nextY = y + vy;
                if (nextX >= distance) return new Flight(y + (nextY - y) * (distance - x) / (nextX - x), tick);

                x = nextX;
                y = nextY;
                vx *= 0.99;
                vy = vy * 0.99 - 0.05;
            }

            return null;
        });
    }

    /** The float of a fishing rod, which starts a little in front of the eyes. */
    public static Angles bobber(Entity target, boolean predict) {
        return solve(target, predict, Vec3.ZERO, mc.player.getEyeY(), 0.3, (pitch, distance) -> {
            double speed = 0.6 * Math.cos(pitch) + 0.5;
            double x = 0, y = 0;
            double vx = speed, vy = -Math.tan(pitch) * speed;

            for (int tick = 1; tick <= MAX_TICKS; tick++) {
                // The float falls first, then moves, then slows down
                vy -= 0.03;
                double nextX = x + vx, nextY = y + vy;
                if (nextX >= distance) return new Flight(y + (nextY - y) * (distance - x) / (nextX - x), tick);

                x = nextX;
                y = nextY;
                vx *= 0.92;
                vy *= 0.92;
            }

            return null;
        });
    }

    private interface Path {
        /** The flight at a pitch in radians (negative is upwards), or null when it never gets that far. */
        Flight at(double pitch, double distance);
    }

    private static Angles solve(Entity target, boolean predict, Vec3 own, double startY, double startForward, Path path) {
        Vec3 position = target.position();
        // Taken from the last two positions: the velocity of other players is not sent to the client
        double moveX = predict ? target.getX() - target.xo : 0;
        double moveZ = predict ? target.getZ() - target.zo : 0;

        double ticks = 0;
        Angles angles = null;

        // The time of flight depends on where the target will be and the other way round
        for (int i = 0; i < (predict || own.lengthSqr() > 0 ? 3 : 1); i++) {
            // Your movement slows with the arrow's drag, so it carries the shot this many times its length
            double carried = (1 - Math.pow(0.99, ticks)) / 0.01;
            double x = position.x + moveX * ticks - own.x * carried - mc.player.getX();
            double z = position.z + moveZ * ticks - own.z * carried - mc.player.getZ();
            double y = position.y + target.getBbHeight() / 2 - own.y * carried - startY;
            double distance = Math.max(0.1, Math.sqrt(x * x + z * z) - startForward);

            double pitch = pitchFor(path, distance, y);
            if (Double.isNaN(pitch)) return null;

            Flight flight = path.at(pitch, distance);
            if (flight != null) ticks = flight.ticks;
            angles = new Angles(Math.toDegrees(Math.atan2(z, x)) - 90, Math.toDegrees(pitch));
        }

        // Kept on the side of the current view, so that the view does not turn a whole circle
        double yaw = mc.player.getYRot() + net.minecraft.util.Mth.wrapDegrees(angles.yaw - mc.player.getYRot());
        return new Angles(yaw, angles.pitch);
    }

    /** The flattest pitch that reaches the height, or NaN when the target is out of range. */
    private static double pitchFor(Path path, double distance, double height) {
        double step = Math.toRadians(2);
        double below = Math.toRadians(80);

        for (double pitch = below - step; pitch >= Math.toRadians(-70); pitch -= step) {
            Flight flight = path.at(pitch, distance);

            if (flight != null && flight.height >= height) {
                double low = below, high = pitch;

                for (int i = 0; i < 12; i++) {
                    double middle = (low + high) / 2;
                    Flight between = path.at(middle, distance);
                    if (between != null && between.height >= height) high = middle;
                    else low = middle;
                }

                return high;
            }

            below = pitch;
        }

        return Double.NaN;
    }
}
