/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.systems.friends;

import com.mojang.util.UndashedUuid;
import dev.vitrux.client.systems.System;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.systems.Systems;
import dev.vitrux.client.utils.misc.NbtUtils;
import dev.vitrux.client.utils.network.VitruxExecutor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import static dev.vitrux.client.VitruxClient.mc;

public class Friends extends System<Friends> implements Iterable<Friend> {
    private final List<Friend> friends = new ArrayList<>();

    public Friends() {
        super("friends");
    }

    public static Friends get() {
        return Systems.get(Friends.class);
    }

    public boolean add(Friend friend) {
        if (friend.name.isEmpty() || friend.name.contains(" ")) return false;
        if (get(friend.name) != null) return false;

        friends.add(friend);
        save();

        return true;
    }

    public boolean remove(Friend friend) {
        if (friends.remove(friend)) {
            save();
            return true;
        }

        return false;
    }

    public Friend get(String name) {
        for (Friend friend : friends) {
            if (friend.name.equalsIgnoreCase(name)) {
                return friend;
            }
        }

        return null;
    }

    public Friend get(Player player) {
        return get(player.getName().getString());
    }

    public Friend get(PlayerInfo player) {
        return get(player.getProfile().name());
    }

    public boolean isFriend(Player player) {
        return player != null && get(player) != null;
    }

    public boolean isFriend(PlayerInfo player) {
        return get(player) != null;
    }

    /** In your own scoreboard team. */
    public boolean isTeammate(Player player) {
        return mc.player != null && player != mc.player && mc.player.isAlliedTo(player);
    }

    public boolean shouldAttack(Player player) {
        if (isFriend(player)) return false;
        return !Config.get().ignoreTeammates.get() || !isTeammate(player);
    }

    public int count() {
        return friends.size();
    }

    public boolean isEmpty() {
        return friends.isEmpty();
    }

    @Override
    public @NonNull Iterator<Friend> iterator() {
        return friends.iterator();
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();

        tag.put("friends", NbtUtils.listToTag(friends));

        return tag;
    }

    @Override
    public Friends fromTag(CompoundTag tag) {
        friends.clear();

        for (Tag itemTag : tag.getListOrEmpty("friends")) {
            CompoundTag friendTag = (CompoundTag) itemTag;
            if (!friendTag.contains("name")) continue;

            String name = friendTag.getStringOr("name", "");
            if (get(name) != null) continue;

            String uuid = friendTag.getStringOr("id", "");
            Friend friend = !uuid.isBlank()
                ? new Friend(name, UndashedUuid.fromStringLenient(uuid))
                : new Friend(name);

            friends.add(friend);
        }

        Collections.sort(friends);

        VitruxExecutor.execute(() -> friends.forEach(Friend::updateInfo));

        return this;
    }
}
