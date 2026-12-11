/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixin;

import dev.vitrux.client.gui.GuiThemes;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.player.NameProtect;
import dev.vitrux.client.systems.proxies.Proxies;
import dev.vitrux.client.systems.proxies.Proxy;
import dev.vitrux.client.utils.network.ViaCompat;
import dev.vitrux.client.utils.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static dev.vitrux.client.VitruxClient.mc;

@Mixin(JoinMultiplayerScreen.class)
public abstract class JoinMultiplayerScreenMixin extends Screen {
    @Unique
    private int textColor1;
    @Unique
    private int textColor2;

    @Unique
    private String loggedInAs;
    @Unique
    private int loggedInAsLength;

    @Unique
    private Button accounts;

    @Unique
    private Button proxies;

    @Unique
    private static final int BUTTON_WIDTH = 75;
    @Unique
    private static final int BUTTON_HEIGHT = 20;
    @Unique
    private static final int MARGIN = 3;
    @Unique
    private static final int GAP = 2;

    public JoinMultiplayerScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        textColor1 = Color.fromRGBA(255, 255, 255, 255);
        textColor2 = Color.fromRGBA(175, 175, 175, 255);

        loggedInAs = "Logged in as ";
        loggedInAsLength = font.width(loggedInAs);

        if (accounts == null) {
            accounts = addRenderableWidget(
                new Button.Builder(Component.literal("Accounts"), _ -> minecraft.gui.setScreen(GuiThemes.get().accountsScreen()))
                    .size(BUTTON_WIDTH, BUTTON_HEIGHT)
                    .build()
            );
        }

        if (proxies == null) {
            proxies = addRenderableWidget(
                new Button.Builder(Component.literal("Proxies"), _ -> minecraft.gui.setScreen(GuiThemes.get().proxiesScreen()))
                    .size(BUTTON_WIDTH, BUTTON_HEIGHT)
                    .build()
            );
        }

        Config config = Config.get();
        Config.ButtonPosition accountPos = config.accountButtonAnchor.get();
        Config.ButtonPosition proxiesPos = config.proxiesButtonAnchor.get();
        boolean accountsVisible = accountPos != Config.ButtonPosition.Hidden;
        boolean proxiesVisible = proxiesPos != Config.ButtonPosition.Hidden;

        accounts.visible = accountsVisible;
        proxies.visible = proxiesVisible;

        positionButton(accounts, accountPos, proxiesVisible && proxiesPos == accountPos, true);
        positionButton(proxies, proxiesPos, accountsVisible && accountPos == proxiesPos, false);
    }

    @Unique
    private void positionButton(Button button, Config.ButtonPosition anchor, boolean sharingCorner, boolean isAccounts) {
        int leftOffset  = sharingCorner && isAccounts  ? BUTTON_WIDTH + GAP : 0;
        int rightOffset = sharingCorner && !isAccounts ? BUTTON_WIDTH + GAP : 0;

        // Next to the ViaFabricPlus button in the same corner: one row with its margin and even gaps
        int margin = MARGIN;
        if (anchor == vitrux$viaCorner()) {
            margin = ViaCompat.VIA_BUTTON_MARGIN;
            int viaRoom = ViaCompat.VIA_BUTTON_WIDTH + GAP;
            if (anchor == Config.ButtonPosition.TopLeft || anchor == Config.ButtonPosition.BottomLeft) leftOffset += viaRoom;
            else rightOffset += viaRoom;
        }

        switch (anchor) {
            case TopLeft     -> button.setPosition(margin + leftOffset, margin);
            case BottomLeft  -> button.setPosition(margin + leftOffset, this.height - margin - BUTTON_HEIGHT);
            case BottomRight -> button.setPosition(this.width  - margin - BUTTON_WIDTH - rightOffset, this.height - margin - BUTTON_HEIGHT);
            default -> button.setPosition(this.width  - margin - BUTTON_WIDTH - rightOffset, margin); // Top right
        }
    }

    @Unique
    private static Config.@Nullable ButtonPosition vitrux$viaCorner() {
        String corner = ViaCompat.multiplayerButtonCorner();
        if (corner == null) return null;
        return switch (corner) {
            case "LEFT_TOP" -> Config.ButtonPosition.TopLeft;
            case "RIGHT_TOP" -> Config.ButtonPosition.TopRight;
            case "LEFT_BOTTOM" -> Config.ButtonPosition.BottomLeft;
            case "RIGHT_BOTTOM" -> Config.ButtonPosition.BottomRight;
            default -> null;
        };
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float deltaTicks) {
        super.extractRenderState(graphics, mouseX, mouseY, deltaTicks);

        Config config = Config.get();

        if (!config.showAccountStatus.get() && !config.showProxiesStatus.get()) {
            return;
        }

        // Shifts the top left account and proxy text to right if buttons are also top left
        int x = MARGIN;
        if (config.proxiesButtonAnchor.get() != Config.ButtonPosition.Hidden && config.proxiesButtonAnchor.get() == Config.ButtonPosition.TopLeft) {
            x += BUTTON_WIDTH + GAP;
        }
        if (config.accountButtonAnchor.get() != Config.ButtonPosition.Hidden && config.accountButtonAnchor.get() == Config.ButtonPosition.TopLeft) {
            x += BUTTON_WIDTH + GAP;
        }

        int y = MARGIN;

        // Logged in as
        if (config.showAccountStatus.get()) {
            graphics.text(mc.font, loggedInAs, x, y, textColor1);
            graphics.text(mc.font, Modules.get().get(NameProtect.class).getName(minecraft.getUser().getName()), x + loggedInAsLength, y, textColor2);

            y += font.lineHeight + 2;
        }

        if (!config.showProxiesStatus.get()) {
            return;
        }

        // Proxy
        Proxy proxy = Proxies.get().getEnabled();

        String left = proxy != null ? "Using proxy " : "Not using a proxy";
        String right = proxy != null ? (proxy.name.get() != null && !proxy.name.get().isEmpty() ? "(" + proxy.name.get() + ") " : "") + proxy.address.get() + ":" + proxy.port.get() : null;

        graphics.text(mc.font, left, x, y, textColor1);
        if (right != null)
            graphics.text(mc.font, right, x + font.width(left), y, textColor2);
    }
}
