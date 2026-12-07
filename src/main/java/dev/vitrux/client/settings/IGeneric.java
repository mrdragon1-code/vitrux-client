/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.settings;

import dev.vitrux.client.gui.GuiTheme;
import dev.vitrux.client.gui.WidgetScreen;
import dev.vitrux.client.utils.misc.ICopyable;
import dev.vitrux.client.utils.misc.ISerializable;

public interface IGeneric<T extends IGeneric<T>> extends ICopyable<T>, ISerializable<T> {
    WidgetScreen createScreen(GuiTheme theme, GenericSetting<T> setting);
}
