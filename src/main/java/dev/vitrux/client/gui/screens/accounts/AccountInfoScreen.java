/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.screens.accounts;

import dev.vitrux.client.gui.GuiTheme;
import dev.vitrux.client.gui.WindowScreen;
import dev.vitrux.client.gui.widgets.containers.WHorizontalList;
import dev.vitrux.client.gui.widgets.pressable.WButton;
import dev.vitrux.client.systems.accounts.Account;
import dev.vitrux.client.systems.accounts.AccountType;
import dev.vitrux.client.systems.accounts.TokenAccount;
import dev.vitrux.client.utils.render.color.Color;

import static dev.vitrux.client.VitruxClient.mc;

public class AccountInfoScreen extends WindowScreen {
    private final Account<?> account;

    public AccountInfoScreen(GuiTheme theme, Account<?> account) {
        super(theme, account.getUsername() + " details");
        this.account = account;
    }

    @Override
    public void initWidgets() {
        TokenAccount e = (TokenAccount) account;
        WHorizontalList l = add(theme.horizontalList()).expandX().widget();

        String tokenLabel = account.getType() + " token:";
        if (account.getType() == AccountType.Session) tokenLabel = "";

        WButton copy = theme.button("Copy");
        copy.action = () -> mc.keyboardHandler.setClipboard(e.getToken());

        l.add(theme.label(tokenLabel));
        l.add(theme.label(account.getType() == AccountType.Session ? "Click to copy Token" : e.getToken()).color(Color.GRAY)).pad(5);
        l.add(copy);
    }
}
