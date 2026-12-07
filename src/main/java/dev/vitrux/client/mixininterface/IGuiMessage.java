/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixininterface;

import com.mojang.authlib.GameProfile;

public interface IGuiMessage {
    String vitrux$getText();

    int vitrux$getId();

    void vitrux$setId(int id);

    GameProfile vitrux$getSender();

    void vitrux$setSender(GameProfile profile);
}
