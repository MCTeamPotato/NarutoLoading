package me.kall.narutoloading.media;

import org.jetbrains.annotations.NotNull;

public record MediaFingerprint(@NotNull String sha256, long size) {}
