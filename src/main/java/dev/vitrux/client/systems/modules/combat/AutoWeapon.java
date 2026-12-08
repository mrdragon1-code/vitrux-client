/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.systems.modules.combat;

import dev.vitrux.client.events.entity.player.AttackEntityEvent;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.utils.entity.DamageUtils;
import dev.vitrux.client.utils.player.FindItemResult;
import dev.vitrux.client.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AutoWeapon extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Weapon> weapon = sgGeneral.add(new EnumSetting.Builder<Weapon>()
        .name("weapon")
        .description("What type of weapon to use.")
        .defaultValue(Weapon.Sword)
        .build()
    );

    private final Setting<Integer> threshold = sgGeneral.add(new IntSetting.Builder()
        .name("threshold")
        .description("If the non-preferred weapon produces this much damage this will favor it over your preferred weapon.")
        .defaultValue(4)
        .build()
    );

    private final Setting<Boolean> smart = sgGeneral.add(new BoolSetting.Builder()
        .name("smart")
        .description("Looks at the fight on every hit: mace while you fall onto the target, axe against a raised shield.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> antiBreak = sgGeneral.add(new BoolSetting.Builder()
        .name("anti-break")
        .description("Prevents you from breaking your weapon.")
        .defaultValue(false)
        .build()
    );

    public AutoWeapon() {
        super(Categories.Combat, "auto-weapon", "Finds the best weapon to use in your hotbar.");
    }

    @EventHandler
    private void onAttack(AttackEntityEvent event) {
        // mace-assist picked the weapon of each of its hits itself (an axe and then a mace against a shield)
        if (MaceAssist.isStriking()) return;
        if (event.entity instanceof LivingEntity livingEntity) {
            InvUtils.swap(getBestWeapon(livingEntity), false);
        }
    }

    private boolean usable(ItemStack stack) {
        return !antiBreak.get() || stack.getMaxDamage() - stack.getDamageValue() > 10;
    }

    private int getBestWeapon(LivingEntity target) {
        if (smart.get()) {
            // An axe lowers a shield, which would block even a smash: it comes first
            if (target.isBlocking()) {
                FindItemResult axe = InvUtils.findInHotbar(stack -> stack.is(ItemTags.AXES) && usable(stack));
                if (axe.isHotbar()) return axe.slot();
            }

            // The smash needs 1.5 blocks of fall and no elytra
            if (mc.player.fallDistance > 1.5 && !mc.player.onGround() && !mc.player.isFallFlying()) {
                // A mace already in hand was chosen by you or by mace-assist
                if (mc.player.getMainHandItem().is(Items.MACE) && usable(mc.player.getMainHandItem()))
                    return mc.player.getInventory().getSelectedSlot();

                int mace = Modules.get().get(MaceAssist.class).bestMace(target, mc.player.fallDistance);
                if (mace >= 0 && usable(mc.player.getInventory().getItem(mace))) return mace;
            }
        }

        int slotS = mc.player.getInventory().getSelectedSlot();
        int slotA = mc.player.getInventory().getSelectedSlot();
        double damageS = 0;
        double damageA = 0;
        double currentDamageS;
        double currentDamageA;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (stack.is(ItemTags.SWORDS)
                && (!antiBreak.get() || (stack.getMaxDamage() - stack.getDamageValue()) > 10)) {
                currentDamageS = DamageUtils.getAttackDamage(mc.player, target, stack);
                if (currentDamageS > damageS) {
                    damageS = currentDamageS;
                    slotS = i;
                }
            } else if (stack.is(ItemTags.AXES)
                && (!antiBreak.get() || (stack.getMaxDamage() - stack.getDamageValue()) > 10)) {
                currentDamageA = DamageUtils.getAttackDamage(mc.player, target, stack);
                if (currentDamageA > damageA) {
                    damageA = currentDamageA;
                    slotA = i;
                }
            }
        }
        if (weapon.get() == Weapon.Sword && threshold.get() > damageA - damageS) return slotS;
        else if (weapon.get() == Weapon.Axe && threshold.get() > damageS - damageA) return slotA;
        else if (weapon.get() == Weapon.Sword && threshold.get() < damageA - damageS) return slotA;
        else if (weapon.get() == Weapon.Axe && threshold.get() < damageS - damageA) return slotS;
        else return mc.player.getInventory().getSelectedSlot();
    }

    public enum Weapon {
        Sword,
        Axe
    }
}
