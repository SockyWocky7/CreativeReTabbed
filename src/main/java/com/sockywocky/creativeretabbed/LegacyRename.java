package com.sockywocky.creativeretabbed;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import net.neoforged.fml.loading.FMLPaths;

public final class LegacyRename {

    // Constants
    private static final String OLD = LegacyIds.OLD_NAMESPACE;
    private static final String MARKER_NAME = "migrated_from_" + OLD + ".txt";
    private static final String README_NAME = "README.txt";
    private static final String README_TEXT = "These files were copied to config/" + ReTabbed.MODID
            + " when the mod was renamed to Creative: Re-Tabbed.\r\n"
            + "This folder is no longer read, and it can be deleted.\r\n";

    private static final Set<String> BINARY_EXTENSIONS = Set.of(
            "png", "gif", "jpg", "jpeg", "bmp", "webp", "ico", "ogg", "mp3", "wav", "flac", "mid", "midi",
            "cvid", "mp4", "webm", "mkv", "mov", "avi", "zip", "jar", "gz", "ttf", "otf");

    private static final String STARTED_NAME = "migration_started.txt";
    private static final int ATTEMPTS = 3;
    private static final long RETRY_PAUSE_MS = 150;

    // State
    private static boolean ran;
    private static long startedAt;

    private LegacyRename() {}

    // Running the migration
    public static synchronized void run() {
        if (ran) {
            return;
        }
        ran = true;
        try {
            migrate(FMLPaths.CONFIGDIR.get());
        } catch (Throwable t) {
            ReTabbed.LOGGER.warn("[CRT] could not carry the old {} files over to config/{}; the mod starts "
                    + "with its defaults and will try again next launch", OLD, ReTabbed.MODID, t);
        }
    }

    // Copy files from the old config folder
    private static void migrate(Path configDir) throws IOException {
        Path oldDir = configDir.resolve(OLD);
        Path newDir = configDir.resolve(ReTabbed.MODID);
        Path marker = newDir.resolve(MARKER_NAME);
        if (Files.exists(marker)) {
            return;
        }
        List<Path> rootFiles = new ArrayList<>();
        try (Stream<Path> listing = Files.list(configDir)) {
            listing.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().startsWith(OLD))
                    .forEach(rootFiles::add);
        }
        boolean hasFolder = Files.isDirectory(oldDir);
        if (!hasFolder && rootFiles.isEmpty()) {
            return;
        }
        Files.createDirectories(newDir);
        Path started = newDir.resolve(STARTED_NAME);
        startedAt = startedAt(started);
        int[] tally = new int[3];
        for (Path file : rootFiles) {
            String name = file.getFileName().toString();
            copyOne(file, configDir.resolve(ReTabbed.MODID + name.substring(OLD.length())), tally);
        }
        if (hasFolder) {
            Files.createDirectories(newDir);
            Files.walkFileTree(oldDir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    try {
                        Files.createDirectories(newDir.resolve(oldDir.relativize(dir).toString()));
                    } catch (IOException e) {
                        tally[2]++;
                        ReTabbed.LOGGER.warn("[CRT] could not create the folder for {} under config/{}",
                                dir, ReTabbed.MODID, e);
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    Path relative = oldDir.relativize(file);
                    if (isOurReadme(relative, file)) {
                        return FileVisitResult.CONTINUE;
                    }
                    copyOne(file, newDir.resolve(relative.toString()), tally);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    tally[2]++;
                    ReTabbed.LOGGER.warn("[CRT] could not read {} to carry it over", file, e);
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        if (tally[2] > 0) {
            ReTabbed.LOGGER.warn("[CRT] {} old file(s) could not be carried over; the rest were copied, and "
                    + "the failed ones will be tried again next launch", tally[2]);
            return;
        }
        if (hasFolder) {
            writeReadme(oldDir);
        }
        AtomicFiles.writeString(marker, "Copied from the old " + OLD + " config on "
                + LocalDateTime.now().withNano(0) + "\r\n");
        Files.deleteIfExists(started);
        ReTabbed.LOGGER.info("[CRT] carried {} file(s) over from the old {} config to config/{} "
                + "({} already present, left untouched)", tally[0], OLD, ReTabbed.MODID, tally[1]);
    }

    // Copy timing
    private static long startedAt(Path started) throws IOException {
        if (Files.isRegularFile(started)) {
            try {
                return Long.parseLong(Files.readString(started, StandardCharsets.UTF_8).trim());
            } catch (NumberFormatException e) {
                ReTabbed.LOGGER.debug("[CRT] unreadable {}, starting the copy over", started);
            }
        }
        long now = System.currentTimeMillis();
        AtomicFiles.writeString(started, Long.toString(now));
        return now;
    }

    private static boolean madeSinceStart(Path target) throws IOException {
        return Files.getLastModifiedTime(target).toMillis() >= startedAt;
    }

    // Old folder readme
    private static boolean isOurReadme(Path relative, Path file) {
        if (relative.getNameCount() != 1 || !README_NAME.equals(relative.getFileName().toString())) {
            return false;
        }
        try {
            return README_TEXT.equals(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return false;
        }
    }

    private static void writeReadme(Path oldDir) {
        Path readme = oldDir.resolve(README_NAME);
        if (Files.exists(readme)) {
            return;
        }
        try {
            AtomicFiles.writeString(readme, README_TEXT);
        } catch (IOException e) {
            ReTabbed.LOGGER.warn("[CRT] could not write the note into {}", oldDir, e);
        }
    }

    // Copying files
    private static void copyOne(Path source, Path target, int[] tally) {
        if (source.getFileName().toString().endsWith(".tmp")) {
            ReTabbed.LOGGER.debug("[CRT] skipping unfinished write {}", source);
            return;
        }
        Exception last = null;
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            try {
                if (Files.exists(target) && !madeSinceStart(target)) {
                    tally[1]++;
                    ReTabbed.LOGGER.debug("[CRT] {} already exists, not copying over it", target);
                    return;
                }
                copyContents(source, target);
                tally[0]++;
                ReTabbed.LOGGER.debug("[CRT] copied {} to {}", source, target);
                return;
            } catch (IOException | RuntimeException e) {
                last = e;
                if (attempt < ATTEMPTS) {
                    try {
                        Thread.sleep(RETRY_PAUSE_MS);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        tally[2]++;
        ReTabbed.LOGGER.warn("[CRT] could not carry {} over to {}", source, target, last);
    }

    private static void copyContents(Path source, Path target) throws IOException {
        if (isBinaryName(source)) {
            copyBytes(source, target);
            return;
        }
        byte[] bytes = Files.readAllBytes(source);
        String text = decodeStrict(bytes);
        if (text == null) {
            copyBytes(source, target);
            return;
        }
        String mapped = LegacyIds.remapText(text);
        byte[] out = mapped.equals(text) ? bytes : mapped.getBytes(StandardCharsets.UTF_8);
        AtomicFiles.write(target, out);
        try {
            Files.setLastModifiedTime(target, Files.getLastModifiedTime(source));
        } catch (IOException e) {
            ReTabbed.LOGGER.debug("[CRT] could not keep the timestamp of {}", source);
        }
    }

    private static void copyBytes(Path source, Path target) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.copy(source, tmp, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // File type checks
    private static boolean isBinaryName(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot >= 0 && BINARY_EXTENSIONS.contains(name.substring(dot + 1));
    }

    private static String decodeStrict(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }
}
