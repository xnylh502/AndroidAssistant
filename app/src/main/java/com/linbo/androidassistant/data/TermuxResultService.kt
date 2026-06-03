package com.linbo.androidassistant.data

import android.app.Service
import android.content.Intent
import android.os.IBinder

class TermuxResultService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val requestCode = intent?.getIntExtra(EXTRA_REQUEST_CODE, -1) ?: -1
        if (requestCode >= 0) {
            val bundle = intent?.getBundleExtra(TermuxBridge.EXTRA_PLUGIN_RESULT_BUNDLE)
            TermuxCommandResults.complete(requestCode, TermuxCommandResults.resultFromBundle(bundle))
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }

    companion object {
        const val EXTRA_REQUEST_CODE = "com.linbo.androidassistant.termux.REQUEST_CODE"
    }
}
