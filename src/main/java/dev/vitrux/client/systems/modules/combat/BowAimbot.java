/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.systems.modules.combat;

import dev.vitrux.client.events.entity.player.InteractItemEvent;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.mixin.CrossbowItemAccessor;
import dev.vitrux.client.pathing.PathManagers;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.friends.Friends;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.entity.EntityUtils;
import dev.vitrux.client.utils.entity.SortPriority;
import dev.vitrux.client.utils.entity.TargetUtils;
import dev.vitrux.client.utils.player.InvUtils;
import dev.vitrux.client.utils.player.PlayerUtils;
import dev.vitrux.client.utils.player.ProjectileAim;
import dev.vitrux.client.utils.player.Rotations;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

public class BowAimbot extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> range = sgGeneral.add(new DoubleSetting.Builder()
        .name("range")
        .description("The maximum range the entity can be to aim at it.")
        .defaultValue(20)
        .range(0, 100)
        .sliderMax(100)
        .build()
    );

    private final Setting<Set<EntityType<?>>> entities = sgGeneral.add(new EntityTypeListSetting.Builder()
        .name("entities")
        .description("Entities to attack.")
        .onlyAttackable()
        .build()
    );

    private final Setting<SortPriority> priority = sgGeneral.add(new EnumSetting.Builder<SortPriority>()
        .name("priority")
        .description("What type of entities to target.")
        .defaultValue(SortPriority.LowestHealth)
        .build()
    );

    private final Setting<Boolean> predict = sgGeneral.add(new BoolSetting.Builder()
        .name("predict-movement")
        .description("Aims where the target will be when the shot arrives.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> fishingRod = sgGeneral.add(new BoolSetting.Builder()
        .name("fishing-rod")
        .description("Aims the fishing rod too, at the moment you cast it.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> babies = sgGeneral.add(new BoolSetting.Builder()
        .name("babies")
        .description("Whether or not to attack baby variants of the entity.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> nametagged = sgGeneral.add(new BoolSetting.Builder()
        .name("nametagged")
        .description("Whether or not to attack mobs with a name tag.")
        .defaultValue(false)
        .build()
    );


    private final Setting<Boolean> pauseOnCombat = sgGeneral.add(new BoolSetting.Builder()
        .name("pause-on-combat")
        .description("Freezes Baritone temporarily until you released the bow.")
        .defaultValue(false)
        .build()
    );

    private boolean wasPathing;
    private Entity target;

    // The view is turned while the game fires a crossbow or casts a rod, and turned back right after
    private boolean turned;
    private float turnedYaw, turnedPitch;

    public BowAimbot() {
        super(Categories.Combat, "bow-aimbot", "Aims your bow, crossbow and fishing rod for you.");
    }

    @Override
    public void onDeactivate() {
        turnBack();
        target = null;
        wasPathing = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        turnBack();

        if (!PlayerUtils.isAlive()) return;

        ItemStack stack = mc.player.getMainHandItem();
        if (!(stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem)) {
            target = null;
            resumePathing();
            return;
        }

        target = findTarget();

        if (target == null || !mc.options.keyUse.isDown() || !(stack.getItem() instanceof BowItem) || !hasArrows()) {
            resumePathing();
            return;
        }

        if (pauseOnCombat.get() && PathManagers.get().isPathing() && !wasPathing) {
            PathManagers.get().pause();
            wasPathing = true;
        }

        ProjectileAim.Angles angles = ProjectileAim.arrow(target, BowItem.getPowerForTime(mc.player.getTicksUsingItem()) * 3, true, predict.get());
        if (angles != null) Rotations.rotate(angles.yaw(), angles.pitch());
    }

    @EventHandler
    private void onUseItem(InteractItemEvent event) {
        if (!PlayerUtils.isAlive()) return;

        ItemStack stack = mc.player.getItemInHand(event.hand);
        ProjectileAim.Angles angles;

        if (stack.getItem() instanceof CrossbowItem) {
            ChargedProjectiles loaded = stack.get(DataComponents.CHARGED_PROJECTILES);
            // A rocket flies straight, unlike the arrow the aim is worked out for
            if (loaded == null || loaded.isEmpty() || loaded.contains(Items.FIREWORK_ROCKET)) return;

            target = findTarget();
            if (target == null) return;
            angles = ProjectileAim.arrow(target, CrossbowItemAccessor.vitrux$getSpeed(loaded), false, predict.get());
        } else if (stack.getItem() instanceof FishingRodItem) {
            // A second use reels the line in
            if (!fishingRod.get() || mc.player.fishing != null) return;

            target = findTarget();
            if (target == null) return;
            angles = ProjectileAim.bobber(target, predict.get());
        } else return;

        if (angles == null) return;

        turnBack();
        turnedYaw = (float) angles.yaw() - mc.player.getYRot();
        turnedPitch = (float) angles.pitch() - mc.player.getXRot();
        turn(turnedYaw, turnedPitch);
        turned = true;
    }

    /** Called when the item has been used; the next tick does it should the use have been stopped earlier. */
    public void turnBack() {
        if (!turned) return;

        turned = false;
        // The difference is taken off, so that mouse movement made in between is kept
        if (mc.player != null) turn(-turnedYaw, -turnedPitch);
    }

    private void turn(float yaw, float pitch) {
        mc.player.setYRot(mc.player.getYRot() + yaw);
        mc.player.setXRot(mc.player.getXRot() + pitch);
    }

    private Entity findTarget() {
        return TargetUtils.get(entity -> {
            if (entity == mc.player || entity == mc.getCameraEntity()) return false;
            if ((entity instanceof LivingEntity livingEntity && livingEntity.isDeadOrDying()) || !entity.isAlive())
                return false;
            if (!PlayerUtils.isWithin(entity, range.get())) return false;
            if (!entities.get().contains(entity.getType())) return false;
            if (!nametagged.get() && entity.hasCustomName()) return false;
            if (!PlayerUtils.canSeeEntity(entity)) return false;
            if (entity instanceof Player player) {
                if (player.isCreative()) return false;
                if (!Friends.get().shouldAttack(player)) return false;
            }
            return !(entity instanceof Animal animal) || babies.get() || !animal.isBaby();
        }, priority.get());
    }

    private boolean hasArrows() {
        return mc.player.getAbilities().instabuild || InvUtils.find(itemStack -> itemStack.getItem() instanceof ArrowItem).found();
    }

    private void resumePathing() {
        if (!wasPathing) return;

        PathManagers.get().resume();
        wasPathing = false;
    }

    @Override
    public String getInfoString() {
        return EntityUtils.getName(target);
    }
}
