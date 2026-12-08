package elinarcurios.player;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SyncFailedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Persistence for {@link WandPoolData} with an atomic write.
 *
 * <p>
 * Vanilla {@code MapStorage.saveData} writes straight to the target file; a crash in that window can
 * leave a truncated gzip and wipe every player's pool. This class instead writes
 * {@code <file>.atomic.tmp}, fsyncs it, then moves it over the target (ATOMIC_MOVE, with a
 * REPLACE_EXISTING fallback for filesystems that reject atomic moves). A crash leaves either the old
 * complete file or the new complete file.
 *
 * <p>
 * The on-disk wrapper stays {@code {data: <payload>}} — the same layout vanilla MapStorage used — so
 * a world written by either this class or the previous MapStorage-based build stays readable.
 *
 * <p>
 * Saves on world save (Forge event), every {@link #SAVE_INTERVAL_TICKS} server ticks (crash safety)
 * and on server stopping. All calls run on the server thread.
 */
public final class WandPoolStorage {

    private static final Logger LOGGER = LogManager.getLogger("ElinarCurios");

    /** Flush dirty data at most this often (200 ticks = 10 s). */
    private static final int SAVE_INTERVAL_TICKS = 200;

    private static final String TAG_DATA = "data";

    private static WandPoolData data;
    private static int ticks;
    private static boolean loadFailed;
    /** fsync can fail on some Windows/filesystem/network-drive setups; warn once, not every save. */
    private static boolean syncWarned;

    private WandPoolStorage() {}

    /** Null while the world is unavailable or an existing pool could not be read. */
    public static WandPoolData data() {
        if (data != null || loadFailed) return data;
        final File file = mapFile();
        if (file != null) data = load(file);
        return data;
    }

    public static void saveIfDirty() {
        final WandPoolData current = data;
        if (current == null || !current.isDirty()) return;
        if (save(current, mapFile())) current.setDirty(false);
    }

    public static void tick() {
        if (++ticks < SAVE_INTERVAL_TICKS) return;
        ticks = 0;
        saveIfDirty();
    }

    /** Drops the cached data when the world/server goes away (single-player world switch). */
    public static void reset() {
        data = null;
        loadFailed = false;
        ticks = 0;
    }

    private static WandPoolData load(final File file) {
        final WandPoolData loaded = new WandPoolData(WandPoolData.NAME);
        try (InputStream in = Files.newInputStream(file.toPath())) {
            final NBTTagCompound root = CompressedStreamTools.readCompressed(in);
            final NBTTagCompound payload = root.hasKey(TAG_DATA, 10) ? root.getCompoundTag(TAG_DATA) : root;
            if (!payload.hasKey("players", 9)) throw new IOException("Missing wand pool player list");
            final NBTTagList players = (NBTTagList) payload.getTag("players");
            if (players.tagCount() > 0 && players.func_150303_d() != 10)
                throw new IOException("Invalid wand pool player list");
            loaded.readFromNBT(payload);
        } catch (final NoSuchFileException missing) {
            // A new world has no pool file until the first deposit.
        } catch (final Exception e) {
            loadFailed = true;
            LOGGER.error(
                "Cannot read wand pool {}. Pool access is disabled until world reload. Original file retained.",
                file,
                e);
            return null;
        }
        loaded.setDirty(false);
        return loaded;
    }

    private static boolean save(final WandPoolData current, final File target) {
        if (target == null || loadFailed) return false;

        final NBTTagCompound payload = new NBTTagCompound();
        current.writeToNBT(payload);
        final NBTTagCompound root = new NBTTagCompound();
        root.setTag(TAG_DATA, payload);

        final File tmp = new File(target.getParentFile(), target.getName() + ".atomic.tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            // Minecraft closes the gzip stream, but the descriptor must stay open until fsync.
            CompressedStreamTools.writeCompressed(root, new FilterOutputStream(out) {

                @Override
                public void write(byte[] bytes, int offset, int length) throws IOException {
                    out.write(bytes, offset, length);
                }

                @Override
                public void close() throws IOException {
                    flush();
                }
            });
            try {
                out.getFD()
                    .sync();
            } catch (final SyncFailedException e) {
                // fsync is best-effort: the temp file is fully written and closed below, and the
                // atomic move still replaces the old file. Some filesystems (notably Windows
                // network/removable drives) reject FileDescriptor.sync with "sync failed"; the
                // old code treated that as a write failure and never saved the pool at all.
                if (!syncWarned) {
                    syncWarned = true;
                    LOGGER.info(
                        "[ElinarCurios] fsync is unavailable for the wand pool data directory; using the atomic move "
                            + "(data is written, durability is reduced only on a hard power loss)");
                }
            }
        } catch (final Exception e) {
            LOGGER.warn("[ElinarCurios] could not write wand pool temp file", e);
            return false;
        }

        try {
            Files.move(
                tmp.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (final Exception atomicFailure) {
            // Some filesystems reject ATOMIC_MOVE (or ATOMIC+REPLACE); a normal replace is still
            // vastly better than the old direct overwrite because the temp file was fully written.
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (final Exception fallback) {
                LOGGER.warn("[ElinarCurios] could not replace wand pool data file", fallback);
                return false;
            }
        }
    }

    private static File mapFile() {
        final MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return null;
        final WorldServer overworld = server.worldServerForDimension(0);
        if (overworld == null || overworld.getSaveHandler() == null) return null;
        return overworld.getSaveHandler()
            .getMapFileFromName(WandPoolData.NAME);
    }
}
