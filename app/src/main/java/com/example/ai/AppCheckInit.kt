package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.FirebaseAI
import com.google.firebase.ai.ai
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.UUID

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
internal const val AI_FIREBASE_APP_NAME = "volttherm_ai"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val defaultApp = if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context) ?: FirebaseApp.getInstance()
        } else {
            FirebaseApp.getInstance()
        }

        val aiApp = FirebaseApp.getApps(context).firstOrNull { it.name == AI_FIREBASE_APP_NAME }
            ?: FirebaseApp.initializeApp(
                context.applicationContext,
                defaultApp.options,
                AI_FIREBASE_APP_NAME,
            )

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            val defaultPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX${defaultApp.persistenceKey}",
                Context.MODE_PRIVATE,
            )
            val resolvedDebugToken = if (!debugToken.isNullOrEmpty()) {
                // Synchronous commit() ensures the debug token is persisted before DebugAppCheckProviderFactory reads it.
                defaultPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
                debugToken
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
                defaultPrefs.getString(DEBUG_SECRET_KEY, null) ?: UUID.randomUUID().toString().also { generated ->
                    defaultPrefs.edit()
                        .putString(DEBUG_SECRET_KEY, generated)
                        .commit()
                }
            }

            val aiPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX${aiApp.persistenceKey}",
                Context.MODE_PRIVATE,
            )
            if (aiPrefs.getString(DEBUG_SECRET_KEY, null) != resolvedDebugToken) {
                aiPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, resolvedDebugToken)
                    .commit()
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance(),
            )
            FirebaseAppCheck.getInstance(aiApp).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance(),
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName,
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                    )
                    FirebaseAppCheck.getInstance(aiApp).installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

fun getAiFirebaseInstance(): FirebaseAI {
    val aiApp = runCatching { FirebaseApp.getInstance(AI_FIREBASE_APP_NAME) }.getOrNull()
    return if (aiApp != null) Firebase.ai(app = aiApp) else Firebase.ai
}
