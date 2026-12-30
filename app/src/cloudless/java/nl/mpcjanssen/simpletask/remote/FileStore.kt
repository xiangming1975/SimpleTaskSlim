package nl.mpcjanssen.simpletask.remote

import android.Manifest
import android.content.pm.PackageManager
import android.os.*
import android.util.Log
import androidx.core.content.ContextCompat
import nl.mpcjanssen.simpletask.R
import nl.mpcjanssen.simpletask.TodoApplication
import nl.mpcjanssen.simpletask.util.broadcastAuthFailed
import nl.mpcjanssen.simpletask.util.join
import java.io.File
import java.io.FileOutputStream
import java.io.FilenameFilter
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.*
import kotlin.reflect.KClass

object FileStore : IFileStore {
    private const val TAG = "FileStore"

    private var lastSeenRemoteId by TodoApplication.config.StringOrNullPreference(R.string.file_current_version_id)
    private var observer: TodoObserver? = null

    override val isOnline = true

    init {
        Log.i(TAG, "onCreate")
        Log.i(TAG, "Default path: ${getDefaultFile().path}")
        observer = null
    }

    override val isEncrypted: Boolean
        get() = false

    val isAuthenticated: Boolean
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                TodoApplication.app, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

    private fun requireAuthentication(): Boolean {
        if (!isAuthenticated) {
            broadcastAuthFailed(TodoApplication.app.localBroadCastManager)
            return false
        }
        return true
    }

    override fun loadTasksFromFile(file: File): List<String> {
        if (!requireAuthentication()) {
            throw IOException("Storage permission not granted")
        }

        Log.i(TAG, "Loading tasks")
        val lines = file.readLines()
        Log.i(TAG, "Read ${lines.size} lines from $file")
        setWatching(file)
        lastSeenRemoteId = file.lastModified().toString()

        return lines
    }

    override fun needSync(file: File): Boolean {
        if (!requireAuthentication()) {
            return true
        }

        return lastSeenRemoteId != file.lastModified().toString()
    }

    override fun todoNameChanged() {
        lastSeenRemoteId = ""
    }

    override fun writeFile(file: File, contents: String) {
        if (!requireAuthentication()) {
            throw IOException("Storage permission not granted")
        }

        Log.i(TAG, "Writing file to  ${file.canonicalPath}")
        writeTextAtomically(file, contents)
    }

    private fun writeTextAtomically(file: File, contents: String) {
        val parent = file.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw IOException("Could not create directory: ${parent.path}")
        }
        val tempFile = File(parent, ".${file.name}.tmp")
        FileOutputStream(tempFile, false).use { output ->
            output.write(contents.toByteArray(Charsets.UTF_8))
            output.flush()
            output.fd.sync()
        }
        try {
            try {
                Files.move(
                    tempFile.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tempFile.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    override fun readFile(file: File, fileRead: (contents: String) -> Unit) {
        if (!requireAuthentication()) {
            throw IOException("Storage permission not granted")
        }

        Log.i(TAG, "Reading file: ${file.path}")
        val contents: String
        val lines = file.readLines()
        contents = join(lines, "\n")
        fileRead(contents)
    }

    override fun loginActivity(): KClass<*>? {
        return LoginScreen::class
    }

    private fun setWatching(file: File) {
        Log.i(TAG, "Observer: adding folder watcher on ${file.parent}")

        val obs = observer
        if (obs != null && file.canonicalPath == obs.fileName) {
            Log.w(TAG, "Observer: already watching: ${file.canonicalPath}")
            return
        } else if (obs != null) {
            Log.w(TAG, "Observer: already watching different path: ${obs.fileName}")
            obs.ignoreEvents(true)
            obs.stopWatching()
            observer = null
        }

        observer = TodoObserver(file)
        Log.i(TAG, "Observer: modifying done")
    }

    override fun saveTasksToFile(file: File, lines: List<String>, eol: String): File {
        if (!requireAuthentication()) {
            throw IOException("Storage permission not granted")
        }

        Log.i(TAG, "Saving tasks to file: ${file.path}")
        val obs = observer
        obs?.ignoreEvents(true)
        try {
            writeTextAtomically(file, lines.joinToString(eol) + eol)
            lastSeenRemoteId = file.lastModified().toString()
        } finally {
            obs?.delayedStartListen(1000)
        }

        return file
    }

    override fun appendTaskToFile(file: File, lines: List<String>, eol: String) {
        if (!requireAuthentication()) {
            throw IOException("Storage permission not granted")
        }

        Log.i(TAG, "Appending ${lines.size} tasks to ${file.path}")
        val parent = file.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw IOException("Could not create directory: ${parent.path}")
        }
        FileOutputStream(file, true).use { output ->
            output.write((lines.joinToString(eol) + eol).toByteArray(Charsets.UTF_8))
            output.flush()
            output.fd.sync()
        }
    }

    override fun logout() {
    }

    override fun getDefaultFile(): File {
        return File(TodoApplication.app.getExternalFilesDir(null), "todo.txt")
    }

    override fun loadFileList(file: File, txtOnly: Boolean): List<FileEntry> {
        if (!requireAuthentication()) {
            throw IOException("Storage permission not granted")
        }

        val result = ArrayList<FileEntry>()

        if (file.canonicalPath == "/") {
            TodoApplication.app.getExternalFilesDir(null)?.let {
                result.add(FileEntry(it, true))
            }
        }

        val filter = FilenameFilter { dir, filename ->
            val sel = File(dir, filename)
            if (!sel.canRead()) {
                false
            } else {
                if (sel.isDirectory) {
                    result.add(FileEntry(File(filename), true))
                } else if (!txtOnly || filename.lowercase(Locale.US).endsWith(".txt")) {
                    result.add(FileEntry(File(filename), false))
                }
                true
            }
        }

        // Run the file applyFilter for side effects
        file.list(filter)

        return result
    }

    class TodoObserver(val file: File) : FileObserver(file) {
        private val tag = "FileWatchService"
        val fileName: String = file.canonicalPath
        private var ignoreEvents: Boolean = false
        private val handler: Handler

        private val delayedEnable = Runnable {
            Log.i(tag, "Observer: Delayed enabling events for: $fileName ")
            ignoreEvents(false)
        }

        init {
            this.startWatching()

            Log.i(tag, "Observer: creating observer on: $fileName")
            this.ignoreEvents = false
            this.handler = Handler(Looper.getMainLooper())
        }

        fun ignoreEvents(ignore: Boolean) {
            Log.i(tag, "Observer: observing events on $fileName? ignoreEvents: $ignore")
            this.ignoreEvents = ignore
        }

        override fun onEvent(event: Int, eventPath: String?) {
            // Depending on the Android version and how FileObserver was constructed,
            // eventPath is either the basename or a path relative to the parent folder.
            val changedPath = eventPath?.let { path ->
                val candidate = if (File(path).isAbsolute) File(path) else File(file.parentFile, path)
                try {
                    candidate.canonicalPath
                } catch (_: IOException) {
                    candidate.absolutePath
                }
            }
            if (eventPath == null || changedPath == fileName) {
                Log.d(tag, "Observer event: $fileName:$event")
                if (event == CLOSE_WRITE || event == MODIFY || event == MOVED_TO) {
                    if (ignoreEvents) {
                        Log.i(tag, "Observer: ignored event on: $fileName")
                    } else {
                        Log.i(tag, "File changed $fileName")
                        remoteTodoFileChanged()
                    }
                }
            }
        }

        fun delayedStartListen(ms: Int) {
            // Cancel any running timers
            handler.removeCallbacks(delayedEnable)

            // Reschedule
            Log.i(tag, "Observer: Adding delayed enabling to todoQueue")
            handler.postDelayed(delayedEnable, ms.toLong())
        }
    }
}