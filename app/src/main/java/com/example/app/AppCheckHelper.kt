package com.example.app

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckHelper"

fun configureAppCheck(context: Context, intent: Intent? = null) {
    FirebaseApp.initializeApp(context)

    if (BuildConfig.DEBUG) {
        Log.w(TAG, "Skipping App Check provider installation for local DEBUG build")
        return
    }

    val appCheck = FirebaseAppCheck.getInstance()
    val providerFactory: AppCheckProviderFactory =
        PlayIntegrityAppCheckProviderFactory.getInstance()

    appCheck.installAppCheckProviderFactory(providerFactory)

    if (intent != null) {
        Log.d(TAG, "App Check configured with launch intent action=${intent.action}")
    }
}
