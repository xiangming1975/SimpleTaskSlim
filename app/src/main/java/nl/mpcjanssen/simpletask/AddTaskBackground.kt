/**
 * This file is part of Simpletask.

 * Copyright (c) 2009-2012 Todo.txt contributors (http://todotxt.com)
 * Copyright (c) 2013- Mark Janssen

 * LICENSE:

 * Todo.txt Touch is free software: you can redistribute it and/or modify it under the terms of the GNU General Public
 * License as published by the Free Software Foundation, either version 2 of the License, or (at your option) any
 * later version.

 * Todo.txt Touch is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied
 * warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU General Public License for more
 * details.

 * You should have received a copy of the GNU General Public License along with Todo.txt Touch.  If not, see
 * //www.gnu.org/licenses/>.

 * @author Mark Janssen
 * *
 * @license http://www.gnu.org/licenses/gpl.html
 * *
 * @copyright 2009-2012 Todo.txt contributors (http://todotxt.com)
 * *
 * @copyright 2013- Mark Janssen
 */
package nl.mpcjanssen.simpletask

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import nl.mpcjanssen.simpletask.task.Task
import nl.mpcjanssen.simpletask.util.showToastLong
import nl.mpcjanssen.simpletask.util.showToastShort
import nl.mpcjanssen.simpletask.util.todayAsString
import java.io.IOException

class AddTaskBackground : Activity() {
    val TAG = "AddTaskBackground"

    public override fun onCreate(instance: Bundle?) {
        Log.d(TAG, "onCreate()")
        super.onCreate(instance)

        val intent = intent
        val action = intent.action
        val appendText = TodoApplication.config.shareAppendText

        when {
            Constants.INTENT_BACKGROUND_TASK == action -> {
                Log.d(TAG, "Adding background task")
                val text = intent.getStringExtra(Constants.EXTRA_BACKGROUND_TASK)
                if (text.isNullOrBlank()) {
                    Log.w(TAG, "Task was not in extras")
                    finish()
                } else {
                    addBackgroundTask(text, appendText)
                }
            }

            "com.google.android.gm.action.AUTO_SEND" == action -> {
                // Called as note to self from google search/now
                noteToSelf(intent, appendText)
            }

            Intent.ACTION_SEND == action -> {
                if (intent.type?.startsWith("text/") == true) {
                    Log.d(TAG, "Share")
                    var shareText = ""
                    if (intent.hasExtra(Intent.EXTRA_STREAM)) {
                        val uri = intent.extras?.get(Intent.EXTRA_STREAM) as Uri?
                        uri?.let {
                            try {
                                contentResolver.openInputStream(uri)?.use { input ->
                                    shareText = input.reader().readText()
                                }
                            } catch (e: IOException) {
                                Log.w(TAG, "Failed to read shared stream", e)
                            }
                        }
                    } else if (intent.hasExtra(Intent.EXTRA_TEXT)) {
                        shareText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: ""
                    }
                    if (shareText.isBlank()) {
                        Log.w(TAG, "Shared text was empty")
                        finish()
                    } else {
                        addBackgroundTask(shareText, appendText)
                    }
                } else {
                    val imageUri: Uri? = intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    if (imageUri != null) {
                        Log.i(TAG, "Added link to content: $imageUri")
                        addBackgroundTask(imageUri.toString(), appendText)
                    } else {
                        finish()
                    }
                }
            }

            else -> finish()
        }
    }

    private fun noteToSelf(intent: Intent, append_text: String) {
        val task = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
        if (intent.hasExtra(Intent.EXTRA_STREAM)) {
            Log.d(TAG, "Voice note added.")
        }
        addBackgroundTask(task, append_text)
    }

    private fun addBackgroundTask(sharedText: String, appendText: String) {
        val todoList = TodoApplication.todoList
        Log.d(TAG, "Adding background tasks to todolist $todoList")

        val rawLines = sharedText.split("\r\n|\r|\n".toRegex()).filterNot(String::isBlank)
        val lines = if (appendText.isBlank()) {
            rawLines
        } else {
            rawLines.map { "$it $appendText" }
        }
        val tasks = lines.map { text ->
            if (TodoApplication.config.hasPrependDate) {
                Task(text, todayAsString)
            } else {
                Task(text)
            }
        }
        if (tasks.isEmpty()) {
            finish()
            return
        }

        if (TodoApplication.config.hasShareTaskShowsEdit) {
            val editIntent = Intent(this, AddTask::class.java)
            editIntent.putExtra(
                Constants.EXTRA_PREFILL_TEXT,
                tasks.joinToString("\n") { it.text }
            )
            startActivity(editIntent)
            finish()
            return
        }

        todoList.addFromBackground(tasks) { success ->
            if (success) {
                showToastShort(TodoApplication.app, R.string.task_added)
            } else {
                showToastLong(TodoApplication.app, "Could not add task")
            }
        }
        finish()
    }
}