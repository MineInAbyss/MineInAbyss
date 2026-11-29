package com.mineinabyss.features.core.signsearch

import ca.spottedleaf.concurrentutil.util.Priority
import ca.spottedleaf.moonrise.patches.chunk_system.io.MoonriseRegionFileIO
import com.github.shynixn.mccoroutine.bukkit.minecraftDispatcher
import com.mineinabyss.features.abyss
import com.mineinabyss.idofront.textcomponents.toPlainText
import com.mineinabyss.idofront.time.ticks
import it.unimi.dsi.fastutil.longs.LongArrayList
import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.level.ServerLevel
import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.Tag
import org.bukkit.World
import org.bukkit.block.Sign
import org.bukkit.block.sign.Side
import org.bukkit.craftbukkit.CraftWorld
import java.nio.ByteBuffer
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.io.path.exists
import kotlin.io.path.inputStream
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class SignText(val x: Int, val y: Int, val z: Int, val front: List<String>, val back: List<String>)

class SignHit(val sign: SignText, val matched: List<String>, val frontMatches: Boolean, val backMatches: Boolean)

class ScanProgress {
    val total = AtomicInteger()
    val scanned = AtomicInteger()
    val failed = AtomicInteger()
    val matches = AtomicInteger()
    val hits = ConcurrentLinkedQueue<SignHit>()

    fun record(signs: List<SignText>, query: SignQuery) = signs.forEach { sign ->
        val (front, back) = query.matches(sign.front) to query.matches(sign.back)
        if ((front.isNotEmpty() || back.isNotEmpty()) && matches.incrementAndGet() <= MAX_KEPT_HITS)
            hits += SignHit(sign, (front + back).distinct(), front.isNotEmpty(), back.isNotEmpty())
    }

    fun fail(message: String) {
        if (failed.incrementAndGet() <= MAX_LOGGED_FAILURES) abyss.logger.w("Sign search $message")
    }

    companion object {
        // A term like "e" matches nearly every sign, so only this many are kept to bound memory
        const val MAX_KEPT_HITS = 5000
        const val MAX_LOGGED_FAILURES = 20
    }
}

object SignScanner {
    private val LOADED_PASS_BUDGET_PER_TICK = 2.milliseconds

    // Moonrise reads chunks on a single IO thread by default, so a handful of queued reads keeps it busy
    private const val MAX_DISK_READS_IN_FLIGHT = 16

    // A flushing save or world unload spins on the main thread until the world's IO queue is empty,
    // so reads go in batches with a main thread hop in between to let that queue drain
    private const val DISK_BATCH = 512

    // Reads against a world closed mid-scan may never complete
    private val READ_TIMEOUT = 30.seconds

    // Keeps parsing from competing with Moonrise workers and Netty for every core
    private val parseDispatcher = Dispatchers.Default.limitedParallelism(2)

    // A region file starts with 1024 four-byte location entries, zero meaning the chunk was never saved
    private const val REGION_HEADER_BYTES = 4096
    private val REGION_FILE = Regex("""r\.(-?\d+)\.(-?\d+)\.mca""")

    suspend fun scan(world: World, query: SignQuery, progress: ScanProgress) {
        val level = (world as CraftWorld).handle
        val loaded = withContext(abyss.minecraftDispatcher) { world.loadedChunks.asList() }
        val skip = LongOpenHashSet(loaded.size).apply { loaded.forEach { add(it.chunkKey) } }
        val unloaded = withContext(Dispatchers.IO) { savedChunks(world, regionFolder(level), skip, progress) }
        progress.total.addAndGet(loaded.size + unloaded.size)

        withContext(abyss.minecraftDispatcher) {
            val chunks = loaded.iterator()
            while (chunks.hasNext()) {
                val deadline = TimeSource.Monotonic.markNow() + LOADED_PASS_BUDGET_PER_TICK
                while (chunks.hasNext() && deadline.hasNotPassedNow()) {
                    val chunk = chunks.next()
                    if (chunk.isLoaded) {
                        progress.record(loadedSigns(chunk), query)
                        progress.scanned.incrementAndGet()
                    } else unloaded += chunk.chunkKey
                }
                delay(1.ticks)
            }
        }

        val reads = Semaphore(MAX_DISK_READS_IN_FLIGHT)
        for (batch in unloaded.indices step DISK_BATCH) {
            withContext(parseDispatcher) {
                for (i in batch until minOf(batch + DISK_BATCH, unloaded.size)) {
                    val key = unloaded.getLong(i)
                    reads.acquire()
                    launch {
                        val result = runCatching {
                            val chunk = withTimeoutOrNull(READ_TIMEOUT) { readChunk(level, key.chunkX, key.chunkZ) ?: CompoundTag() }
                                ?: error("read timed out")
                            progress.record(SignNbt.signsIn(chunk), query)
                        }
                        reads.release()
                        progress.scanned.incrementAndGet()
                        result.onFailure {
                            if (it is CancellationException) throw it
                            progress.fail("failed to read chunk ${key.chunkX}, ${key.chunkZ} in ${world.name}: ${it.message}")
                        }
                    }
                }
            }
            if (!withContext(abyss.minecraftDispatcher) { Bukkit.getWorld(world.uid) != null }) return
        }
    }

    private fun loadedSigns(chunk: Chunk) = chunk.getTileEntities({ Tag.ALL_SIGNS.isTagged(it.type) }, false)
        .filterIsInstance<Sign>()
        .map { SignText(it.x, it.y, it.z, it.plainLines(Side.FRONT), it.plainLines(Side.BACK)) }

    private fun Sign.plainLines(side: Side) = getSide(side).lines().map { it.toPlainText() }

    /**
     * Goes through the chunk system's IO so pending unsaved writes are seen,
     * at low priority so chunk loads for players are served first
     */
    private suspend fun readChunk(level: ServerLevel, x: Int, z: Int): CompoundTag? = suspendCancellableCoroutine { cont ->
        val task = MoonriseRegionFileIO.loadDataAsync(
            level, x, z, MoonriseRegionFileIO.RegionFileType.CHUNK_DATA,
            { data: CompoundTag?, error: Throwable? -> if (error != null) cont.resumeWithException(error) else cont.resume(data) },
            false, Priority.LOW,
        )
        cont.invokeOnCancellation { task.cancel() }
    }

    private fun regionFolder(level: ServerLevel): Path = level.server.storageSource.getDimensionPath(level.dimension()).resolve("region")

    private fun savedChunks(world: World, folder: Path, skip: LongOpenHashSet, progress: ScanProgress): LongArrayList {
        val keys = LongArrayList()
        if (!folder.exists()) return keys
        for (file in folder.listDirectoryEntries("r.*.mca")) {
            val (regionX, regionZ) = REGION_FILE.matchEntire(file.name)?.destructured ?: continue
            val header = runCatching { file.inputStream().use { it.readNBytes(REGION_HEADER_BYTES) } }.getOrElse {
                progress.fail("failed to read region ${file.name} in ${world.name}: ${it.message}")
                continue
            }
            if (header.size < REGION_HEADER_BYTES) continue
            val locations = ByteBuffer.wrap(header).asIntBuffer()
            for (i in 0 until locations.limit()) {
                val key = Chunk.getChunkKey(regionX.toInt() * 32 + (i and 31), regionZ.toInt() * 32 + (i shr 5))
                if (locations[i] != 0 && key !in skip) keys.add(key)
            }
        }
        return keys
    }

    private val Long.chunkX get() = toInt()
    private val Long.chunkZ get() = (this ushr 32).toInt()
}
