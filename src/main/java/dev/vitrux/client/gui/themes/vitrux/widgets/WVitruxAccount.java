/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets;

import dev.vitrux.client.gui.WidgetScreen;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.WAccount;
import dev.vitrux.client.systems.accounts.Account;
import dev.vitrux.client.utils.render.color.Color;

public class WVitruxAccount extends WAccount implements VitruxWidget {
    public WVitruxAccount(WidgetScreen screen, Account<?> account) {
        super(screen, account);
    }

    @Override
    protected Color loggedInColor() {
        return theme().loggedInColor.get();
    }

    @Override
    protected Color accountTypeColor() {
        return theme().textSecondaryColor.get();
    }
}
