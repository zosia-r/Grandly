package pl.zpi.seniorassistant.data.mms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

class MmsResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val requestId = intent.getStringExtra(EXTRA_REQUEST_ID) ?: return
        Log.i(TAG, "Result for request=$requestId code=$resultCode")
        MmsResultBus.complete(requestId, resultCode)
    }

    companion object {
        private const val TAG = "MmsResultReceiver"
        const val EXTRA_REQUEST_ID = "requestId"
    }
}

internal object MmsResultBus {
    private val pending = ConcurrentHashMap<String, CompletableDeferred<Int>>()

    fun register(requestId: String): CompletableDeferred<Int> =
        CompletableDeferred<Int>().also { pending[requestId] = it }

    fun complete(requestId: String, resultCode: Int) {
        pending.remove(requestId)?.complete(resultCode)
    }

    fun cancel(requestId: String) {
        pending.remove(requestId)
    }
}
