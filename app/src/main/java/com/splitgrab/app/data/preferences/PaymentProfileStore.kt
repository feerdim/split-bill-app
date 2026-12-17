package com.splitgrab.app.data.preferences

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.splitgrab.app.domain.model.PaymentMethod
import com.splitgrab.app.domain.model.PaymentProfile
import com.splitgrab.app.domain.model.RoundingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private val Context.paymentDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "splitgrab_payment_profile"
)

class PaymentProfileStore(
    private val context: Context
) {
    val profileFlow: Flow<PaymentProfile> = context.paymentDataStore.data.map { prefs ->
        val userDisplayName = prefs[KEY_USER_DISPLAY_NAME].orEmpty()
        val rawMethods = prefs[KEY_METHODS].orEmpty()
        val methods = decodeMethods(rawMethods)
        val qrisPath = prefs[KEY_QRIS_PATH]?.takeIf { File(it).exists() }
        val rounding = prefs[KEY_ROUNDING_MODE]
            ?.let { runCatching { RoundingMode.valueOf(it) }.getOrNull() }
            ?: RoundingMode.EXACT
        val roundUpFractions = prefs[KEY_ROUND_UP_FRACTIONS] ?: true
        val detailedShare = prefs[KEY_DETAILED_SHARE] ?: false

        PaymentProfile(
            userDisplayName = userDisplayName,
            methods = methods,
            qrisImagePath = qrisPath,
            defaultRoundingMode = rounding,
            defaultRoundUpFractions = roundUpFractions,
            defaultDetailedShare = detailedShare
        )
    }

    suspend fun setUserDisplayName(name: String) {
        context.paymentDataStore.edit { prefs ->
            prefs[KEY_USER_DISPLAY_NAME] = name.trim()
        }
    }

    suspend fun saveMethods(methods: List<PaymentMethod>) {
        context.paymentDataStore.edit { prefs ->
            prefs[KEY_METHODS] = encodeMethods(methods)
        }
    }

    suspend fun addMethod(label: String, accountNumber: String, accountHolder: String) {
        context.paymentDataStore.edit { prefs ->
            val current = decodeMethods(prefs[KEY_METHODS].orEmpty()).toMutableList()
            current.add(
                PaymentMethod(
                    id = UUID.randomUUID().toString(),
                    label = label.trim(),
                    accountNumber = accountNumber.trim(),
                    accountHolder = accountHolder.trim()
                )
            )
            prefs[KEY_METHODS] = encodeMethods(current)
        }
    }

    suspend fun deleteMethod(methodId: String) {
        context.paymentDataStore.edit { prefs ->
            val updated = decodeMethods(prefs[KEY_METHODS].orEmpty())
                .filterNot { it.id == methodId }
            prefs[KEY_METHODS] = encodeMethods(updated)
        }
    }

    suspend fun saveQrisFromUri(sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "qris").apply { mkdirs() }
        val destFile = File(dir, "host_qris.png")
        val copied = context.contentResolver.openInputStream(sourceUri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
            true
        } ?: false

        if (!copied) return@withContext null

        context.paymentDataStore.edit { prefs ->
            prefs[KEY_QRIS_PATH] = destFile.absolutePath
        }
        destFile.absolutePath
    }

    suspend fun removeQris() = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "qris")
        File(dir, "host_qris.png").delete()
        context.paymentDataStore.edit { prefs ->
            prefs.remove(KEY_QRIS_PATH)
        }
    }

    suspend fun setDefaultRoundingMode(mode: RoundingMode) {
        context.paymentDataStore.edit { prefs ->
            prefs[KEY_ROUNDING_MODE] = mode.name
        }
    }

    suspend fun setDefaultRoundUpFractions(enabled: Boolean) {
        context.paymentDataStore.edit { prefs ->
            prefs[KEY_ROUND_UP_FRACTIONS] = enabled
        }
    }

    suspend fun setDefaultDetailedShare(detailed: Boolean) {
        context.paymentDataStore.edit { prefs ->
            prefs[KEY_DETAILED_SHARE] = detailed
        }
    }

    private fun encodeMethods(methods: List<PaymentMethod>): String =
        methods.joinToString(RECORD_SEP) { m ->
            listOf(m.id, m.label, m.accountNumber, m.accountHolder)
                .joinToString(FIELD_SEP) { it.replace(RECORD_SEP, " ").replace(FIELD_SEP, " ") }
        }

    private fun decodeMethods(raw: String): List<PaymentMethod> {
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { record ->
            val parts = record.split(FIELD_SEP)
            if (parts.size < 4) return@mapNotNull null
            PaymentMethod(
                id = parts[0],
                label = parts[1],
                accountNumber = parts[2],
                accountHolder = parts[3]
            )
        }
    }

    companion object {
        private val KEY_USER_DISPLAY_NAME = stringPreferencesKey("user_display_name")
        private val KEY_METHODS = stringPreferencesKey("payment_methods")
        private val KEY_QRIS_PATH = stringPreferencesKey("qris_image_path")
        private val KEY_ROUNDING_MODE = stringPreferencesKey("default_rounding_mode")
        private val KEY_ROUND_UP_FRACTIONS = booleanPreferencesKey("default_round_up_fractions")
        private val KEY_DETAILED_SHARE = booleanPreferencesKey("default_detailed_share")

        private const val RECORD_SEP = "\u001E"
        private const val FIELD_SEP = "\u001F"
    }
}
