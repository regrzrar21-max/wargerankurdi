package com.example.app

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckHelper"

fun configureAppCheck(context: Context, intent: Intent? = null) {
    FirebaseApp.initializeApp(context)

    val appCheck = FirebaseAppCheck.getInstance()
    val providerFactory: AppCheckProviderFactory = if (BuildConfig.DEBUG) {
        DebugAppCheckProviderFactory.getInstance()
    } else {
        PlayIntegrityAppCheckProviderFactory.getInstance()
    }

    appCheck.installAppCheckProviderFactory(providerFactory)

    // چاپکردنی تۆکن بۆ یەکخستنەوەی لەگەڵ Firebase Console > Manage debug tokens
    if (BuildConfig.DEBUG) {
        appCheck.getAppCheckToken(false)
            .addOnSuccessListener { tokenResponse ->
                Log.d(TAG, "Debug App Check token ready (expires: ${tokenResponse.expireTimeMillis})")
            }
            .addOnFailureListener { error ->
                Log.w(TAG, "Debug App Check token check: ${error.message}")
            }
    }

    if (intent != null) {
        Log.d(TAG, "App Check configured with launch intent action=${intent.action}")
    }
}
