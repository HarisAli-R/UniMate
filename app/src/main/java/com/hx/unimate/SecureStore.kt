package com.hx.unimate

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

object SecureStore {

    private const val FILE = "unimate_secure"
    private const val KEY_ARID = "arid"
    private const val KEY_PASSWORD = "password"
    private const val KEY_PROFILE = "profile_json"
    private const val KEY_ATTENDANCE = "attendance_json"
    private const val KEY_LAST_SYNC = "last_sync"

    @Volatile
    private var cached: SharedPreferences? = null

    private fun prefs(context: Context): SharedPreferences {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: run {
                val masterKey = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
                EncryptedSharedPreferences.create(
                    FILE,
                    masterKey,
                    context.applicationContext,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                ).also { cached = it }
            }
        }
    }

    // ---- Login ----
    fun saveLogin(context: Context, arid: String, password: String) {
        prefs(context).edit()
            .putString(KEY_ARID, arid)
            .putString(KEY_PASSWORD, password)
            .apply()
    }

    // Kept so UniversityPortalActivity still compiles
    fun saveCredentials(context: Context, arid: String, password: String) =
        saveLogin(context, arid, password)

    fun getArid(context: Context): String? = prefs(context).getString(KEY_ARID, null)

    fun getPassword(context: Context): String? = prefs(context).getString(KEY_PASSWORD, null)

    fun isLoggedIn(context: Context): Boolean =
        !getArid(context).isNullOrEmpty() && !getPassword(context).isNullOrEmpty()

    fun hasCredentials(context: Context): Boolean = isLoggedIn(context)

    fun clearCredentials(context: Context) {
        prefs(context).edit().remove(KEY_ARID).remove(KEY_PASSWORD).apply()
    }

    // ---- Profile ----
    fun saveProfile(context: Context, profile: Profile) {
        prefs(context).edit().putString(KEY_PROFILE, profile.toJson()).apply()
    }

    fun getProfile(context: Context): Profile? =
        Profile.fromJson(prefs(context).getString(KEY_PROFILE, null))

    // ---- Attendance ----
    fun saveAttendance(context: Context, json: String) {
        prefs(context).edit()
            .putString(KEY_ATTENDANCE, json)
            .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
            .apply()
    }

    fun getAttendance(context: Context): String? = prefs(context).getString(KEY_ATTENDANCE, null)

    fun getLastSync(context: Context): Long = prefs(context).getLong(KEY_LAST_SYNC, 0L)

    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
    }
}