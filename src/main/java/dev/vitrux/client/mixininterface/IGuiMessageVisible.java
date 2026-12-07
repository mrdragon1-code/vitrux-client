/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixininterface;

public interface IGuiMessageVisible extends IGuiMessage {
    boolean vitrux$isStartOfEntry();

    void vitrux$setStartOfEntry(boolean start);
}
