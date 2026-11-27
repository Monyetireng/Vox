package com.example.data

import android.content.Context
import com.example.R
import com.example.audio.CustomCreatedSdkPlugin
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreVoiceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                }
        )
    }

    fun observeCloudPresets(userId: String): Flow<List<CloudPreset>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/presets"
        emitAll(
            db.collection("users").document(uid).collection("presets")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudPreset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    fun observeCloudUsageStats(userId: String): Flow<List<CloudUsageStat>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/usageStats"
        emitAll(
            db.collection("users").document(uid).collection("usageStats")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudUsageStat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    fun observeCloudDspPlugins(userId: String): Flow<List<CloudDspPlugin>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/dspPlugins"
        emitAll(
            db.collection("users").document(uid).collection("dspPlugins")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudDspPlugin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    suspend fun ensureUserProfile(
        displayName: String,
        photoUrl: String?,
        targetOverlayApp: String,
        calibratedVocalTone: String,
        calibratedPitchHz: Int,
        calibratedResonance: String,
        calibratedNoiseDb: Int,
        autoAdaptationEnabled: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "AuraVoice User" }.take(80)
            val safePhoto = photoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500)
            val safeTargetApp = targetOverlayApp.trim().ifBlank { "Discord" }.take(50)
            val safeTone = calibratedVocalTone.trim().ifBlank { "Belum Dikalibrasi" }.take(60)
            val safeResonance = calibratedResonance.trim().ifBlank { "Default" }.take(60)
            val safePitch = calibratedPitchHz.coerceIn(0, 2000).toLong()
            val safeNoise = calibratedNoiseDb.coerceIn(-120, 0).toLong()

            if (!snapshot.exists()) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "photoUrl" to safePhoto,
                    "targetOverlayApp" to safeTargetApp,
                    "calibratedVocalTone" to safeTone,
                    "calibratedPitchHz" to safePitch,
                    "calibratedResonance" to safeResonance,
                    "calibratedNoiseDb" to safeNoise,
                    "autoAdaptationEnabled" to autoAdaptationEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf<String, Any?>(
                    "displayName" to safeName,
                    "photoUrl" to safePhoto,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        targetOverlayApp: String,
        calibratedVocalTone: String,
        calibratedPitchHz: Int,
        calibratedResonance: String,
        calibratedNoiseDb: Int,
        autoAdaptationEnabled: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val payload = mapOf<String, Any>(
                "targetOverlayApp" to targetOverlayApp.trim().ifBlank { "Discord" }.take(50),
                "calibratedVocalTone" to calibratedVocalTone.trim().ifBlank { "Belum Dikalibrasi" }.take(60),
                "calibratedPitchHz" to calibratedPitchHz.coerceIn(0, 2000).toLong(),
                "calibratedResonance" to calibratedResonance.trim().ifBlank { "Default" }.take(60),
                "calibratedNoiseDb" to calibratedNoiseDb.coerceIn(-120, 0).toLong(),
                "autoAdaptationEnabled" to autoAdaptationEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCloudPreset(
        name: String,
        description: String,
        iconName: String,
        pitch: Float,
        formant: Float,
        echoDelay: Int,
        reverbDecay: Float,
        distortion: Float
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/presets"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Nama preset tidak boleh kosong." }
            val cleanDesc = description.trim().ifBlank { "Preset suara kustom" }.take(240)
            val cleanIcon = iconName.trim().ifBlank { "custom" }.take(30)

            val docRef = db.collection("users").document(uid).collection("presets").document()
            docPath = docRef.path
            val payload = mapOf<String, Any>(
                "userId" to uid,
                "name" to cleanName,
                "description" to cleanDesc,
                "iconName" to cleanIcon,
                "pitch" to pitch.coerceIn(0.5f, 2.0f).toDouble(),
                "formant" to formant.coerceIn(-10f, 10f).toDouble(),
                "echoDelay" to echoDelay.coerceIn(0, 1000).toLong(),
                "reverbDecay" to reverbDecay.coerceIn(0f, 1f).toDouble(),
                "distortion" to distortion.coerceIn(0f, 1f).toDouble(),
                "customCreated" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudPreset(presetId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/presets/$presetId"
        return try {
            val uid = requireUserId()
            require(presetId.isNotBlank()) { "Preset ID cannot be blank" }
            val docRef = db.collection("users").document(uid).collection("presets").document(presetId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordCloudUsageStat(
        dayOfWeek: String,
        durationSeconds: Int,
        presetName: String,
        appsOverlaid: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/usageStats"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("usageStats").document()
            docPath = docRef.path
            val payload = mapOf<String, Any>(
                "userId" to uid,
                "dayOfWeek" to dayOfWeek.trim().ifBlank { "Hari Ini" }.take(20),
                "durationSeconds" to durationSeconds.coerceIn(0, 86400).toLong(),
                "presetName" to presetName.trim().ifBlank { "Kustom" }.take(60),
                "appsOverlaid" to appsOverlaid.trim().ifBlank { "Discord" }.take(100),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCloudDspPlugin(plugin: CustomCreatedSdkPlugin): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/dspPlugins/${plugin.id}"
        return try {
            val uid = requireUserId()
            val safeId = plugin.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
            require(safeId.isNotBlank()) { "Plugin ID invalid" }
            val docRef = db.collection("users").document(uid).collection("dspPlugins").document(safeId)
            docPath = docRef.path
            val algoName = when (plugin.algorithmType) {
                0 -> "PHASER_SWEEP"
                1 -> "SOFT_OVERDRIVE"
                2 -> "BITCRUSHER"
                3 -> "MEGAPHONE_BANDPASS"
                else -> "SOFT_OVERDRIVE"
            }
            val payload = mapOf<String, Any>(
                "userId" to uid,
                "name" to plugin.name.trim().ifBlank { "Custom DSP" }.take(80),
                "description" to plugin.description.trim().ifBlank { "Efek DSP real-time" }.take(300),
                "developer" to plugin.developer.trim().ifBlank { "AuraBrain Gemini AI" }.take(80),
                "algorithmType" to algoName,
                "param1" to plugin.param1.coerceIn(0f, 1f).toDouble(),
                "param2" to plugin.param2.coerceIn(0f, 1f).toDouble(),
                "pluginEnabled" to plugin.isEnabled,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCloudDspPlugin(
        pluginId: String,
        pluginEnabled: Boolean,
        param1: Float,
        param2: Float
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/dspPlugins/$pluginId"
        return try {
            val uid = requireUserId()
            require(pluginId.isNotBlank()) { "Plugin ID cannot be blank" }
            val docRef = db.collection("users").document(uid).collection("dspPlugins").document(pluginId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "pluginEnabled" to pluginEnabled,
                    "param1" to param1.coerceIn(0f, 1f).toDouble(),
                    "param2" to param2.coerceIn(0f, 1f).toDouble(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudDspPlugin(pluginId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/dspPlugins/$pluginId"
        return try {
            val uid = requireUserId()
            require(pluginId.isNotBlank()) { "Plugin ID cannot be blank" }
            val docRef = db.collection("users").document(uid).collection("dspPlugins").document(pluginId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
