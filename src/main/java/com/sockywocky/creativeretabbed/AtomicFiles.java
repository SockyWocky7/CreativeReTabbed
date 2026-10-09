package com.sockywocky.creativeretabbed;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public final class AtomicFiles {

    // Constants
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private AtomicFiles() {}

    // Writing
    public static void write(Path target, byte[] bytes) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(tmp, bytes);
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static void writeString(Path target, String text) throws IOException {
        write(target, text.getBytes(StandardCharsets.UTF_8));
    }

    // Keeping broken files
    public static Path keepCopy(Path source) {
        if (!Files.isRegularFile(source)) {
            return null;
        }
        Path aside = source.resolveSibling(source.getFileName() + ".broken-" + LocalDateTime.now().format(STAMP));
        try {
            Files.copy(source, aside, StandardCopyOption.REPLACE_EXISTING);
            return aside;
        } catch (IOException e) {
            ReTabbed.LOGGER.error("[CRT] could not keep a copy of {}", source, e);
            return null;
        }
    }

    public static Path quarantine(Path broken) {
        if (!Files.isRegularFile(broken)) {
            return null;
        }
        Path aside = broken.resolveSibling(broken.getFileName() + ".broken-" + LocalDateTime.now().format(STAMP));
        try {
            Files.move(broken, aside, StandardCopyOption.REPLACE_EXISTING);
            return aside;
        } catch (IOException e) {
            ReTabbed.LOGGER.error("[CRT] could not move unreadable {} aside", broken, e);
            return null;
        }
    }
}
