package nl.mpcjanssen.simpletask

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import nl.mpcjanssen.simpletask.util.broadcastFileSync

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i(TAG, "Executing Alarm callback")
        if (Constants.ALARM_RELOAD == intent.getStringExtra(Constants.ALARM_REASON_EXTRA)) {
            broadcastFileSync()
        } else {
            TodoApplication.todoList.reload("Alarm")
        }

    }

    companion object {
        private val TAG = AlarmReceiver::class.java.simpleName
    }
}