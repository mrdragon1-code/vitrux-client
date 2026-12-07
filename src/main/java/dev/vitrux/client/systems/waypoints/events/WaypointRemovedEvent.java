/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.systems.waypoints.events;

import dev.vitrux.client.systems.waypoints.Waypoint;

public record WaypointRemovedEvent(Waypoint waypoint) {
}
