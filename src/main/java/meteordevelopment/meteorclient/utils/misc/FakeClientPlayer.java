/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.utils.misc;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlags;
import java.util.Map;
import net.minecraft.server.ServerLinks;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.world.level.Level;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import com.mojang.authlib.GameProfile;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.utils.PreInit;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.Difficulty;

import java.util.UUID;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class FakeClientPlayer {
    private static ClientLevel world;
    private static RemotePlayer player;
    private static PlayerInfo playerListEntry;

    private static UUID lastId;
    private static boolean needsNewEntry;

    private FakeClientPlayer() {
    }

    @PreInit
    public static void init() {
        MeteorClient.EVENT_BUS.subscribe(FakeClientPlayer.class);
    }

    public static RemotePlayer getPlayer() {
        UUID id = mc.getUser().getProfileId();

        if (player == null || (!id.equals(lastId))) {
            if (world == null) {
                world = new ClientLevel(
                    new ClientPacketListener(mc, new Connection(PacketFlow.CLIENTBOUND), new CommonListenerCookie(
                        null,
                        new GameProfile(mc.getUser().getProfileId(), mc.getUser().getName()),
                        null,
                        RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY),
                        FeatureFlags.DEFAULT_FLAGS,
                        null,
                        mc.getCurrentServer(),
                        null,
                        Map.of(),
                        null,
                        Map.of(),
                        ServerLinks.EMPTY,
                        Map.of(),
                        false,
                        SuggestionBox.EMPTY)
                    ),
                    new ClientLevel.ClientLevelData(Difficulty.NORMAL, false, false),
                    Level.OVERWORLD,
                    VanillaRegistries.createWorldLookup()
                        .lookupOrThrow(Registries.DIMENSION_TYPE)
                        .getOrThrow(BuiltinDimensionTypes.OVERWORLD),
                    1,
                    1,
                    null,
                    63
                );
            }

            player = new RemotePlayer(world, new GameProfile(id, mc.getUser().getName()));

            lastId = id;
            needsNewEntry = true;
        }

        return player;
    }

    public static PlayerInfo getPlayerListEntry() {
        if (playerListEntry == null || needsNewEntry) {
            playerListEntry = new PlayerInfo(new GameProfile(lastId, mc.getUser().getName()), false);
            needsNewEntry = false;
        }

        return playerListEntry;
    }
}
