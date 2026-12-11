package com.itachi.universe

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent playlist of Saved Stream URLs (0 MB video storage on device or server).
 * Users can play directly from saved original/stream URLs without downloading, or refresh expired links.
 */
object SavedStreams {
    data class Item(
        val id: String = UUID.randomUUID().toString().replace("-", "").take(12),
        val sourceUrl: String = "",
        val title: String = "Saved Video",
        val site: String = "Web",
        val thumbnail: String = "",
        val mediaType: String = "video",
        val ext: String = "mp4",
        val qualityLabel: String = "HD",
        val directUrl: String = "",
        val streamUrl: String = "",
        val downloadUrl: String = "",
        val audioUrl: String = "",
        val qualitiesJson: String = "",
        val savedAtMs: Long = System.currentTimeMillis(),
    ) {
        fun playableUrl(): String = streamUrl.ifEmpty { directUrl }
    }

    private val gson = Gson()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val itemsList = ArrayList<Item>()
    private val listeners = ConcurrentHashMap.newKeySet<() -> Unit>()
    private var loaded = false

    private fun storeFile(ctx: Context): File {
        val dir = File(ctx.applicationContext.filesDir, "dl_vault")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "saved_streams.json")
    }

    private fun ensureLoaded(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            loaded = true
            val f = storeFile(ctx)
            if (f.exists()) {
                try {
                    val type = object : TypeToken<List<Item>>() {}.type
                    val parsed: List<Item>? = gson.fromJson(f.readText(Charsets.UTF_8), type)
                    if (parsed != null) {
                        itemsList.clear()
                        itemsList.addAll(parsed)
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun saveLocked(ctx: Context) {
        try {
            val f = storeFile(ctx)
            val tmp = File(f.parentFile, "saved_streams.json.tmp")
            tmp.writeText(gson.toJson(itemsList), Charsets.UTF_8)
            tmp.renameTo(f)
        } catch (_: Exception) {}
    }

    private fun notifyListeners() {
        mainHandler.post {
            for (l in listeners) {
                try { l() } catch (_: Exception) {}
            }
        }
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    fun snapshot(ctx: Context): List<Item> {
        ensureLoaded(ctx)
        synchronized(lock) { return ArrayList(itemsList) }
    }

    fun isSaved(ctx: Context, sourceUrl: String, directUrl: String = ""): Boolean {
        ensureLoaded(ctx)
        synchronized(lock) {
            return itemsList.any {
                (sourceUrl.isNotEmpty() && it.sourceUrl == sourceUrl) ||
                    (directUrl.isNotEmpty() && it.directUrl == directUrl)
            }
        }
    }

    fun saveOrUpdate(ctx: Context, item: Item): Item {
        val appCtx = ctx.applicationContext
        ensureLoaded(appCtx)
        synchronized(lock) {
            val idx = itemsList.indexOfFirst {
                (item.sourceUrl.isNotEmpty() && it.sourceUrl == item.sourceUrl) ||
                    (item.id.isNotEmpty() && it.id == item.id)
            }
            if (idx >= 0) {
                val updated = item.copy(id = itemsList[idx].id, savedAtMs = System.currentTimeMillis())
                itemsList.removeAt(idx)
                itemsList.add(0, updated)
                saveLocked(appCtx)
                notifyListeners()
                return updated
            } else {
                itemsList.add(0, item)
                saveLocked(appCtx)
                notifyListeners()
                return item
            }
        }
    }

    fun remove(ctx: Context, id: String) {
        val appCtx = ctx.applicationContext
        ensureLoaded(appCtx)
        synchronized(lock) {
            val idx = itemsList.indexOfFirst { it.id == id }
            if (idx >= 0) {
                itemsList.removeAt(idx)
                saveLocked(appCtx)
            }
        }
        notifyListeners()
    }
}
