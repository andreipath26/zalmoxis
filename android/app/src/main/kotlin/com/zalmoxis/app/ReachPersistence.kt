package com.zalmoxis.app

import android.content.Context
import androidx.work.*
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** App-private, bounded cache. No credentials or conversation history. */
internal object ReachPersistence {
    private fun prefs(c: Context) = c.getSharedPreferences("reach_cache_v1",Context.MODE_PRIVATE)
    internal fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    fun encode(hits: List<ResearchSearchHit>): String = JSONArray().apply {
        hits.take(8).forEach { h -> put(JSONObject().put("title",h.title).put("url",h.url).put("description",h.description)
            .put("stars",h.stars).put("date",h.updatedAt).put("kind",h.sourceKind)) }
    }.toString()
    fun decode(raw: String): List<ResearchSearchHit> {
        val arr = JSONArray(raw)
        return (0 until minOf(arr.length(),8)).mapNotNull { i ->
            val h = arr.optJSONObject(i) ?: return@mapNotNull null
            val url = h.optString("url")
            if (!GeneralWebResearch.validUrl(url)) return@mapNotNull null
            ResearchSearchHit(h.optString("title").take(160),url,h.optString("description").take(700),h.optLong("stars"),h.optString("date").take(80),h.optString("kind").take(32))
        }
    }
    suspend fun search(c: Context, query: String, freshOnly: Boolean = false): List<ResearchSearchHit> = withContext(Dispatchers.IO) {
        ReachPolicy.requirePublic(c)
        val key = hash(query.trim())
        val prefs = prefs(c)
        try {
            val hits = GeneralWebResearch.search(query, allowCached = !freshOnly)
            if (hits.none { it.description.startsWith("[Cached;") }) {
                synchronized(this@ReachPersistence) {
                    val edit = prefs.edit()
                    val keys = prefs.all.keys.filter { it.startsWith("time_") }.sortedBy { prefs.getLong(it,0) }
                    keys.filter { it != "time_"+key }.dropLast(23).forEach {
                        edit.remove(it).remove("hits_"+it.removePrefix("time_"))
                    }
                    edit.putString("hits_"+key,encode(hits)).putLong("time_"+key,System.currentTimeMillis()).apply()
                }
            }
            hits
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (freshOnly || System.currentTimeMillis()-prefs.getLong("time_"+key,0)>86400000L) throw e
            val stored = prefs.getString("hits_"+key,null) ?: throw e
            decode(stored).map { it.copy(description="[Cached; live search unavailable] "+it.description) }
        }
    }
}

/** One explicit daily public query per device. Results are staged for review, never trusted memory. */
internal object ReachWatch {
    private const val NAME = "reach-daily-watch"
    private fun prefs(c: Context) = c.getSharedPreferences("reach_watch_v1",Context.MODE_PRIVATE)
    fun topic(c: Context) = prefs(c).getString("topic","").orEmpty()
    fun report(c: Context) = prefs(c).getString("report","No research run yet.").orEmpty()
    fun schedule(c: Context, q: String) {
        ReachPolicy.requirePublic(c)
        check(ReachPolicy.backgroundEnabled(c)) { "Enable scheduled research first." }
        require(q.trim().length in 3..160 && q.none { it.isISOControl() })
        prefs(c).edit().clear().putString("topic",q.trim()).apply()
        val request = PeriodicWorkRequestBuilder<ReachWatchWorker>(24,TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(NAME,ExistingPeriodicWorkPolicy.REPLACE,request)
    }
    fun stop(c: Context) {
        prefs(c).edit().clear().apply()
        WorkManager.getInstance(c).cancelUniqueWork(NAME)
    }
    internal fun changes(previous: List<String>, current: List<String>): List<String> = current.distinct().filterNot { it in previous }
    suspend fun run(c: Context) {
        val q = topic(c)
        if (q.isBlank() || !ReachPolicy.publicEnabled(c) || !ReachPolicy.backgroundEnabled(c)) return
        val hits = ReachPersistence.search(c,q,true)
        val fingerprints = hits.map { ReachPersistence.hash(it.url+"\n"+it.title+"\n"+it.description+"\n"+it.updatedAt) }
        val previous = prefs(c).getString("fingerprints","").orEmpty().split(",").filter { it.isNotBlank() }
        val added = changes(previous,fingerprints).toSet()
        val updated = hits.zip(fingerprints).filter { it.second in added }.map { it.first }
        val text = "Checked "+java.util.Date()+" — "+updated.size+" new or changed search records (not verified claims).\n"+
            updated.joinToString("\n") { it.title+" — "+it.url }
        if (topic(c)==q) prefs(c).edit().putString("fingerprints",fingerprints.joinToString(",")).putString("report",text).apply()
    }
}
class ReachWatchWorker(context: Context, params: WorkerParameters): CoroutineWorker(context,params) {
    override suspend fun doWork(): Result = try {
        if (!LocalMemoryCore(applicationContext).use { it.getAutonomySettings().emergencyStopActive }) ReachWatch.run(applicationContext)
        Result.success()
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { if(runAttemptCount < 2) Result.retry() else Result.failure() }
}
