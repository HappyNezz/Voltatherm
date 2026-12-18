package com.example.ui

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.R
import com.example.auth.findActivity

fun shareVoltThermApp(context: Context) {
    val playUrl = "https://play.google.com/store/apps/details?id=${context.packageName}"
    val shareBody = buildString {
        append("Check out VoltTherm for real-time phone temperature monitoring, ")
        append("battery health diagnostics, instant overheat alerts, and AI insights.\n")
        append(playUrl)
    }

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_app_subject))
        putExtra(Intent.EXTRA_TEXT, shareBody)
    }

    val chooser = Intent.createChooser(
        sendIntent,
        context.getString(R.string.share_chooser_title),
    ).apply {
        if (context.findActivity() == null) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    runCatching {
        context.startActivity(chooser)
    }.onFailure { error ->
        Log.w("ShareApp", "Unable to launch share sheet", error)
    }
}
