package com.example.focusflow.sync
import com.example.focusflow.Prefs

import android.content.Context
import com.example.focusflow.data.AppDatabase
import com.example.focusflow.data.FocusSession
import com.example.focusflow.data.Task
import com.example.focusflow.data.TaskLabel
import com.example.focusflow.reminders.ReminderScheduler
import com.google.android.gms.tasks.Task as GmsTask
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// Keeps the phone's Room database and the user's cloud copy (Cloud Firestore) the same.
//
// Cloud layout:   users/{uid}/tasks/{cloudId}     users/{uid}/labels/{name}
//                 users/{uid}/sessions/{startedAt}
//
// Rule for tasks and labels: the copy with the NEWER updatedAt wins ("last edit wins").
// Deletions are stored as deleted = true, so they sync too.
object SyncManager {
    data class SyncState(
        val syncing: Boolean = false,
        val lastSyncedAt: Long? = null,
        val error: String? = null,
        val localOnly: Int = 0     // tasks made before signing in that were NOT uploaded
    )

    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    @Volatile private var pending = false

    // Safe to call as often as you like. If a sync is already running, it simply runs once more after.
    fun requestSync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            if (!mutex.tryLock()) { pending = true; return@launch }
            try {
                do { pending = false; runOnce(appContext) } while (pending)
            } finally {
                mutex.unlock()
            }
        }
    }

    // Lets the user choose to upload the tasks that were on the phone before they signed in.
    fun uploadExisting(context: Context) {
        context.applicationContext.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
            .edit().putLong("sync_since", 0L).apply()
        requestSync(context)
    }

    // "Delete forever": also remove the task's copy from the cloud (best effort).
    fun purge(context: Context, cloudId: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        scope.launch {
            runCatching {
                FirebaseFirestore.getInstance().collection("users").document(uid)
                    .collection("tasks").document(cloudId).delete().awaitFirebase()
            }
        }
    }

    private suspend fun runOnce(ctx: Context) {
        val user = FirebaseAuth.getInstance().currentUser ?: return   // not signed in: nothing to do
        _state.value = _state.value.copy(syncing = true, error = null)
        try {
            val localOnly = withTimeout(60_000) {
                val db = AppDatabase.get(ctx)
                val prefs = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

                // A different Google account signed in on this phone: clear the old account's
                // tasks and sessions first, so one person's data never lands in another's cloud.
                val lastUid = prefs.getString("sync_uid", null)
                val lastEmail = prefs.getString("sync_email", null)
                if (lastUid != null && lastUid != user.uid) {
                    // Same person, new Firebase project (the id changes with the project): keep the
                    // phone's tasks and upload all of them to the new cloud. Older versions did not
                    // save the e-mail, so a missing one is treated as the same person.
                    val samePerson = lastEmail == null || lastEmail.equals(user.email, ignoreCase = true)
                    if (samePerson) {
                        prefs.edit().putLong("sync_since", 0L).apply()
                    } else {
                        db.taskDao().clearAll()
                        db.focusSessionDao().clearAll()
                        prefs.edit().remove("sync_since").apply()
                    }
                }

                // The moment this phone first synced. Tasks made BEFORE it are not uploaded
                // unless the user chooses to (uploadExisting sets this back to 0).
                if (!prefs.contains("sync_since")) {
                    prefs.edit().putLong("sync_since", System.currentTimeMillis()).apply()
                }
                val since = prefs.getLong("sync_since", 0L)

                val root = FirebaseFirestore.getInstance().collection("users").document(user.uid)
                syncLabels(db, root)
                val notUploaded = syncTasks(ctx, db, root, since)
                syncSessions(db, root, since)
                prefs.edit().putString("sync_uid", user.uid).putString("sync_email", user.email ?: "").apply()
                notUploaded
            }
            _state.value = SyncState(lastSyncedAt = System.currentTimeMillis(), localOnly = localOnly)
        } catch (e: Exception) {
            _state.value = _state.value.copy(syncing = false, error = e.localizedMessage ?: "Unknown error")
        }
    }

    // ---------------- labels (keyed by name) ----------------
    private suspend fun syncLabels(db: AppDatabase, root: DocumentReference) {
        val col = root.collection("labels")
        val remote = col.get(Source.SERVER).awaitFirebase().documents.mapNotNull { d ->
            val name = d.getString("name") ?: return@mapNotNull null
            TaskLabel(
                name = name,
                color = d.getLong("color") ?: 0xFF5F6368,
                weight = (d.getLong("weight") ?: 1L).toInt(),
                updatedAt = d.getLong("updatedAt") ?: 0L,
                deleted = d.getBoolean("deleted") ?: false
            )
        }.associateBy { it.name }
        val local = db.labelDao().getAllForSync().associateBy { it.name }

        // Cloud -> phone
        for (r in remote.values) {
            val l = local[r.name]
            if (l == null || r.updatedAt > l.updatedAt) db.labelDao().upsert(r)
        }
        // Phone -> cloud
        val toPush = local.values.filter { l -> remote[l.name].let { it == null || l.updatedAt > it.updatedAt } }
        toPush.chunked(400).forEach { chunk ->
            val batch = FirebaseFirestore.getInstance().batch()
            chunk.forEach { l ->
                batch.set(
                    col.document(URLEncoder.encode(l.name, "UTF-8")),
                    mapOf(
                        "name" to l.name, "color" to l.color, "weight" to l.weight,
                        "updatedAt" to l.updatedAt, "deleted" to l.deleted
                    )
                )
            }
            batch.commit().awaitFirebase()
        }
    }

    // ---------------- tasks (keyed by cloudId) ----------------
    // Returns how many tasks were left on the phone only (made before signing in, not uploaded).
    private suspend fun syncTasks(ctx: Context, db: AppDatabase, root: DocumentReference, since: Long): Int {
        val col = root.collection("tasks")
        val remote = col.get(Source.SERVER).awaitFirebase().documents
            .mapNotNull { it.toTask() }.associateBy { it.cloudId }
        val localByCloudId = db.taskDao().getAllForSync().filter { it.cloudId.isNotBlank() }
            .associateBy { it.cloudId }

        // Cloud -> phone
        for (r in remote.values) {
            val l = localByCloudId[r.cloudId]
            if (l == null) {
                if (!r.deleted) {
                    val id = db.taskDao().insert(r)
                    ReminderScheduler.schedule(ctx, r.copy(id = id))
                }
            } else if (r.updatedAt > l.updatedAt) {
                val merged = r.copy(id = l.id)          // keep this phone's own row id
                db.taskDao().update(merged)
                if (merged.deleted) ReminderScheduler.cancel(ctx, l.id)
                else ReminderScheduler.schedule(ctx, merged)
            }
        }

        // Twins: the same task stored twice under two ids. Keep one, mark the rest deleted.
        removeDuplicates(ctx, db)

        // Phone -> cloud. A task that is not in the cloud yet is uploaded only if it was made
        // after this phone first synced (or the user chose to upload everything).
        val local = db.taskDao().getAllForSync().filter { it.cloudId.isNotBlank() }
        val toPush = local.filter { l ->
            val r = remote[l.cloudId]
            if (r == null) l.createdAt >= since else l.updatedAt > r.updatedAt
        }
        toPush.chunked(400).forEach { chunk ->
            val batch = FirebaseFirestore.getInstance().batch()
            chunk.forEach { t -> batch.set(col.document(t.cloudId), t.toMap()) }
            batch.commit().awaitFirebase()
        }
        return local.count { !it.deleted && remote[it.cloudId] == null && it.createdAt < since }
    }

    // Two live tasks with the same title and creation time are the same task twice.
    private suspend fun removeDuplicates(ctx: Context, db: AppDatabase) {
        val live = db.taskDao().getAllForSync().filter { !it.deleted }
        live.groupBy { it.title to it.createdAt }.values.filter { it.size > 1 }.forEach { group ->
            val keep = group.maxByOrNull { it.updatedAt }
            group.filter { it !== keep }.forEach { dup ->
                db.taskDao().update(dup.copy(deleted = true, updatedAt = System.currentTimeMillis()))
                ReminderScheduler.cancel(ctx, dup.id)
            }
        }
    }

    // ---------------- focus sessions (keyed by start time) ----------------
    private suspend fun syncSessions(db: AppDatabase, root: DocumentReference, since: Long) {
        val col = root.collection("sessions")
        // A session's task is stored by the task's cloudId, because row ids differ between phones.
        val tasks = db.taskDao().getAllForSync()
        val idByCloudId = tasks.associate { it.cloudId to it.id }
        val cloudIdById = tasks.associate { it.id to it.cloudId }

        val remoteDocs = col.get(Source.SERVER).awaitFirebase().documents
        val local = db.focusSessionDao().getAllForSync()
        val localKeys = local.map { it.startedAt }.toSet()
        val remoteKeys = remoteDocs.mapNotNull { it.getLong("startedAt") }.toSet()

        // Cloud -> phone
        for (d in remoteDocs) {
            val started = d.getLong("startedAt") ?: continue
            if (started !in localKeys) {
                db.focusSessionDao().insert(
                    FocusSession(
                        taskId = d.getString("taskCloudId")?.let { idByCloudId[it] },
                        startedAt = started,
                        durationSeconds = (d.getLong("durationSeconds") ?: 0L).toInt()
                    )
                )
            }
        }
        // Phone -> cloud
        local.filter { it.startedAt !in remoteKeys && it.startedAt >= since }.chunked(400).forEach { chunk ->
            val batch = FirebaseFirestore.getInstance().batch()
            chunk.forEach { s ->
                batch.set(
                    col.document(s.startedAt.toString()),
                    mapOf(
                        "startedAt" to s.startedAt,
                        "durationSeconds" to s.durationSeconds,
                        "taskCloudId" to s.taskId?.let { cloudIdById[it] }
                    )
                )
            }
            batch.commit().awaitFirebase()
        }
    }

    // ---------------- converting between Task and a cloud document ----------------
    private fun Task.toMap(): Map<String, Any?> = mapOf(
        "title" to title, "priority" to priority, "isDone" to isDone,
        "dueDate" to dueDate, "createdAt" to createdAt, "completedAt" to completedAt,
        "labels" to labels, "subtasks" to subtasks, "archived" to archived, "updatedAt" to updatedAt, "deleted" to deleted
    )

    private fun DocumentSnapshot.toTask(): Task? {
        val title = getString("title") ?: return null
        return Task(
            title = title,
            priority = (getLong("priority") ?: 1L).toInt(),
            isDone = getBoolean("isDone") ?: false,
            dueDate = getLong("dueDate"),
            createdAt = getLong("createdAt") ?: 0L,
            completedAt = getLong("completedAt"),
            labels = getString("labels") ?: "",
        subtasks = getString("subtasks") ?: "",
        archived = getBoolean("archived") ?: false,
            cloudId = id,
            updatedAt = getLong("updatedAt") ?: 0L,
            deleted = getBoolean("deleted") ?: false
        )
    }

    // Lets a coroutine wait for a Firebase Task to finish.
    private suspend fun <T> GmsTask<T>.awaitFirebase(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
    }
}
