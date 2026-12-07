/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixininterface;

import net.minecraft.network.chat.Component;

public interface IChatHud {
    void vitrux$add(Component message, int id);
}
