/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.systems.modules.world;

import dev.vexora.client.events.world.TickEvent;
import dev.vexora.client.settings.*;
import dev.vexora.client.systems.modules.Categories;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.List;

public class AutoTrader extends Module {
    private static final int RESULT_SLOT = 2;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<List<Item>> buy = sgGeneral.add(new ItemListSetting.Builder()
        .name("buy")
        .description("Takes every offer that gives one of these items.")
        .build()
    );

    private final Setting<List<Item>> sell = sgGeneral.add(new ItemListSetting.Builder()
        .name("sell")
        .description("Takes every offer that asks for one of these items.")
        .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("delay")
        .description("Ticks between two clicks.")
        .defaultValue(5)
        .range(1, 20)
        .sliderRange(1, 20)
        .build()
    );

    private final Setting<Boolean> close = sgGeneral.add(new BoolSetting.Builder()
        .name("close-when-done")
        .description("Closes the villager after trading, once nothing is left to trade.")
        .defaultValue(false)
        .build()
    );

    private int containerId = -1;
    private int timer;
    private int selected = -1;
    private boolean traded, stopped;

    public AutoTrader() {
        super(Categories.World, "auto-trader", "Trades the items you choose with the villager you open.");
    }

    @Override
    public void onDeactivate() {
        containerId = -1;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!(mc.player.containerMenu instanceof MerchantMenu menu)) {
            containerId = -1;
            return;
        }

        if (menu.containerId != containerId) {
            containerId = menu.containerId;
            timer = delay.get();
            selected = -1;
            traded = false;
            stopped = false;
        }

        if (stopped || --timer > 0) return;
        timer = delay.get();

        if (selected >= 0) take(menu);
        else select(menu);
    }

    private void select(MerchantMenu menu) {
        // The offers arrive after the window opens
        MerchantOffers offers = menu.getOffers();
        if (offers.isEmpty()) return;

        for (int i = 0; i < offers.size(); i++) {
            if (!wanted(offers.get(i)) || !affordable(offers.get(i))) continue;

            selected = i;
            menu.setSelectionHint(i);
            menu.tryMoveItems(i);
            mc.player.connection.send(new ServerboundSelectTradePacket(i));
            return;
        }

        stopped = true;
        if (traded && close.get()) mc.player.closeContainer();
    }

    private void take(MerchantMenu menu) {
        selected = -1;

        ItemStack result = menu.getSlot(RESULT_SLOT).getItem();
        if (result.isEmpty()) {
            stopped = true;
            return;
        }

        int before = result.getCount();
        Item item = result.getItem();
        InvUtils.shiftClick().slotId(RESULT_SLOT);

        // Nothing moved: no room for it
        ItemStack after = menu.getSlot(RESULT_SLOT).getItem();
        if (after.getItem() == item && after.getCount() == before && InvUtils.findEmpty().slot() == -1) stopped = true;
        else traded = true;
    }

    private boolean wanted(MerchantOffer offer) {
        return !offer.isOutOfStock() && (buy.get().contains(offer.getResult().getItem()) || sell.get().contains(offer.getCostA().getItem()));
    }

    private boolean affordable(MerchantOffer offer) {
        return has(offer.getCostA()) && (offer.getCostB().isEmpty() || has(offer.getCostB()));
    }

    private boolean has(ItemStack cost) {
        return InvUtils.find(stack -> stack.getItem() == cost.getItem()).count() >= cost.getCount();
    }
}
