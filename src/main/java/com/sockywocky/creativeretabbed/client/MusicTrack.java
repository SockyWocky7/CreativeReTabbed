package com.sockywocky.creativeretabbed.client;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

record MusicTrack(Object handle, ResourceLocation key, Component title, Component author, Component album) {}
