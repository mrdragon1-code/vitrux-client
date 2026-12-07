/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.world;

import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.player.InvUtils;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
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

    /** Offers that gave nothing when tried: no room, or a payment the villager does not accept. */
    private final IntSet failed = new IntOpenHashSet();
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
            failed.clear();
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
            if (failed.contains(i) || !wanted(offers.get(i)) || !affordable(menu, offers.get(i))) continue;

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
        int offer = selected;
        selected = -1;

        ItemStack result = menu.getSlot(RESULT_SLOT).getItem();
        if (result.isEmpty()) {
            failed.add(offer);
            return;
        }

        int before = result.getCount();
        Item item = result.getItem();
        InvUtils.shiftClick().slotId(RESULT_SLOT);

        // A shift click trades until the payment or the room runs out: an untouched result means there is no room
        ItemStack after = menu.getSlot(RESULT_SLOT).getItem();
        if (after.getItem() == item && after.getCount() == before) failed.add(offer);
        else traded = true;
    }

    private boolean wanted(MerchantOffer offer) {
        return !offer.isOutOfStock() && (buy.get().contains(offer.getResult().getItem())
            || sell.get().contains(offer.getCostA().getItem()) || sell.get().contains(offer.getCostB().getItem()));
    }

    private boolean affordable(MerchantMenu menu, MerchantOffer offer) {
        return has(menu, offer.getCostA()) && (offer.getCostB().isEmpty() || has(menu, offer.getCostB()));
    }

    /** Counts what the window can pay with: the inventory and what is still lying in the two payment slots. */
    private boolean has(MerchantMenu menu, ItemStack cost) {
        int count = 0;
        for (int i = 0; i < menu.slots.size(); i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (i != RESULT_SLOT && stack.getItem() == cost.getItem()) count += stack.getCount();
        }
        return count >= cost.getCount();
    }
}
