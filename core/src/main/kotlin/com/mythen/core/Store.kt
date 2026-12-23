package com.mythen.core

import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.ByteBuffer

sealed class StorageReadResult {
    data class Ok(val bytes: ByteArray) : StorageReadResult() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Ok) return false
            return bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    object Missing : StorageReadResult()

    data class Unavailable(val reason: String) : StorageReadResult()
}

interface ProtectedStorage {
    fun read(): StorageReadResult
    fun writeAtomic(bytes: ByteArray): Boolean
    fun readBackup(): StorageReadResult
    fun writeBackup(bytes: ByteArray): Boolean
}

sealed class StoreLoadResult {
    data class Ok(val state: PersistedAppState, val migratedFromVersion: Int? = null) : StoreLoadResult()
    data class CorruptRestored(val state: PersistedAppState) : StoreLoadResult()
    data class LockedUnavailable(val reason: String) : StoreLoadResult()
}

class VersionedAppStore(private val storage: ProtectedStorage) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): StoreLoadResult {
        return when (val primary = storage.read()) {
            is StorageReadResult.Unavailable -> StoreLoadResult.LockedUnavailable(primary.reason)
            is StorageReadResult.Missing -> {
                val initial = PersistedAppState(
                    schemaVersion = CURRENT_SCHEMA_VERSION,
                    lockEnabled = true,
                )
                val encoded = encodeState(initial)
                if (storage.writeAtomic(encoded)) {
                    StoreLoadResult.Ok(initial)
                } else {
                    StoreLoadResult.LockedUnavailable("initial_write_failed")
                }
            }
            is StorageReadResult.Ok -> loadFromPrimaryBytes(primary.bytes)
        }
    }

    fun save(state: PersistedAppState): Boolean {
        val existing = storage.read()
        when (existing) {
            is StorageReadResult.Unavailable -> return false
            is StorageReadResult.Ok -> {
                if (isCompatiblePayload(existing.bytes)) {
                    if (!storage.writeBackup(existing.bytes)) {
                        return false
                    }
                }
            }
            is StorageReadResult.Missing -> Unit
        }
        val normalized = normalizeState(state.copy(schemaVersion = CURRENT_SCHEMA_VERSION))
        return storage.writeAtomic(encodeState(normalized))
    }

    fun migrateFromV0(rawJson: String): PersistedAppState {
        val obj = parseObjectStrict(rawJson)
        val schemaEl = obj["schemaVersion"]
        if (schemaEl != null) {
            val schemaVer = (schemaEl as? JsonPrimitive)?.intOrNull
                ?: throw IllegalArgumentException("invalid_v0_schema_version")
            if (schemaVer != 0) {
                throw IllegalArgumentException("unsupported_v0_schema_version:$schemaVer")
            }
        }

        val tutorialDone = readBooleanField(obj, "tutorialDone")
            ?: readBooleanField(obj, "tutorialCompletedOrDismissed")
            ?: false

        val rawLang = readStringField(obj, "lang")
            ?: readStringField(obj, "locale")
            ?: "SYSTEM"

        val lockOn = readBooleanField(obj, "lockOn")
            ?: readBooleanField(obj, "lockEnabled")
            ?: true

        val rawTimeout = readStringField(obj, "lockTimeout") ?: "ONE_MINUTE"

        val steps = readStringListField(obj, "steps")
            ?: readStringListField(obj, "completedSetupSteps")
            ?: emptyList()

        return normalizeState(
            PersistedAppState(
                schemaVersion = CURRENT_SCHEMA_VERSION,
                tutorialCompletedOrDismissed = tutorialDone,
                locale = rawLang,
                lockEnabled = lockOn,
                lockTimeout = rawTimeout,
                completedSetupSteps = steps,
            ),
        )
    }

    private fun loadFromPrimaryBytes(bytes: ByteArray): StoreLoadResult {
        val raw = decodeUtf8Strict(bytes) ?: return restoreFromBackup("corrupt_utf8")
        val obj = try {
            parseObjectStrict(raw)
        } catch (_: IllegalArgumentException) {
            return restoreFromBackup("corrupt_json")
        } catch (_: SerializationException) {
            return restoreFromBackup("corrupt_json")
        }

        val versionInfo = classifyVersion(obj)
        return when (versionInfo) {
            VersionKind.V0 -> migrateV0AndPersist(bytes, raw)
            VersionKind.CURRENT -> {
                val decoded = decodeCurrentState(raw) ?: return restoreFromBackup("corrupt_schema_v1")
                StoreLoadResult.Ok(decoded)
            }
            VersionKind.UNSUPPORTED -> restoreFromBackup("unsupported_schema_version")
        }
    }

    private fun migrateV0AndPersist(priorBytes: ByteArray, rawJson: String): StoreLoadResult {
        if (!storage.writeBackup(priorBytes)) {
            return StoreLoadResult.LockedUnavailable("migration_backup_failed")
        }
        val migrated = try {
            migrateFromV0(rawJson)
        } catch (_: IllegalArgumentException) {
            return restoreFromBackup("migration_parse_failed")
        } catch (_: SerializationException) {
            return restoreFromBackup("migration_parse_failed")
        }

        val encoded = encodeState(migrated)
        return if (storage.writeAtomic(encoded)) {
            StoreLoadResult.Ok(migrated, migratedFromVersion = 0)
        } else {
            restoreFromBackup("migration_interrupted")
        }
    }

    private fun restoreFromBackup(reason: String): StoreLoadResult {
        return when (val backup = storage.readBackup()) {
            is StorageReadResult.Unavailable -> StoreLoadResult.LockedUnavailable("backup_unavailable:${backup.reason}")
            is StorageReadResult.Missing -> StoreLoadResult.LockedUnavailable("$reason:backup_missing")
            is StorageReadResult.Ok -> {
                val restored = decodeCompatibleBackup(backup.bytes)
                    ?: return StoreLoadResult.LockedUnavailable("$reason:backup_corrupt")
                StoreLoadResult.CorruptRestored(restored)
            }
        }
    }

    private fun isCompatiblePayload(bytes: ByteArray): Boolean {
        return decodeCompatibleBackup(bytes) != null
    }

    private fun decodeCompatibleBackup(bytes: ByteArray): PersistedAppState? {
        val raw = decodeUtf8Strict(bytes) ?: return null
        val obj = try {
            parseObjectStrict(raw)
        } catch (_: IllegalArgumentException) {
            return null
        } catch (_: SerializationException) {
            return null
        }
        return when (classifyVersion(obj)) {
            VersionKind.CURRENT -> decodeCurrentState(raw)
            VersionKind.V0 -> try {
                migrateFromV0(raw)
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: SerializationException) {
                null
            }
            VersionKind.UNSUPPORTED -> null
        }
    }

    private fun decodeCurrentState(rawJson: String): PersistedAppState? {
        return try {
            val decoded = json.decodeFromString<PersistedAppState>(rawJson)
            if (decoded.schemaVersion != CURRENT_SCHEMA_VERSION) {
                null
            } else {
                normalizeState(decoded)
            }
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    private fun classifyVersion(obj: JsonObject): VersionKind {
        val versionEl = obj["schemaVersion"]
        if (versionEl != null) {
            val prim = versionEl as? JsonPrimitive ?: return VersionKind.UNSUPPORTED
            val version = prim.intOrNull ?: return VersionKind.UNSUPPORTED
            return when (version) {
                0 -> VersionKind.V0
                CURRENT_SCHEMA_VERSION -> VersionKind.CURRENT
                else -> VersionKind.UNSUPPORTED
            }
        }
        val legacyKeys = setOf("tutorialDone", "lang", "lockOn", "steps")
        return if (obj.keys.any { it in legacyKeys }) {
            VersionKind.V0
        } else {
            VersionKind.UNSUPPORTED
        }
    }

    private fun parseObjectStrict(rawJson: String): JsonObject {
        val element = json.parseToJsonElement(rawJson)
        return element as? JsonObject ?: throw IllegalArgumentException("expected_json_object")
    }

    private fun readBooleanField(obj: JsonObject, key: String): Boolean? {
        val element = obj[key] ?: return null
        val prim = element as? JsonPrimitive ?: throw IllegalArgumentException("expected_boolean:$key")
        return prim.booleanOrNull ?: throw IllegalArgumentException("expected_boolean:$key")
    }

    private fun readStringField(obj: JsonObject, key: String): String? {
        val element = obj[key] ?: return null
        val prim = element as? JsonPrimitive ?: throw IllegalArgumentException("expected_string:$key")
        if (!prim.isString) throw IllegalArgumentException("expected_string:$key")
        return prim.contentOrNull
    }

    private fun readStringListField(obj: JsonObject, key: String): List<String>? {
        val element = obj[key] ?: return null
        val array = element as? JsonArray ?: throw IllegalArgumentException("expected_array:$key")
        return array.map { item ->
            val prim = item as? JsonPrimitive ?: throw IllegalArgumentException("expected_string_item:$key")
            if (!prim.isString) throw IllegalArgumentException("expected_string_item:$key")
            prim.content
        }
    }

    private fun normalizeState(state: PersistedAppState): PersistedAppState {
        val normalizedLocale = AppLocale.entries
            .firstOrNull { it.name.equals(state.locale.trim(), ignoreCase = true) }
            ?.name ?: AppLocale.SYSTEM.name

        val normalizedTimeout = LockTimeout.entries
            .firstOrNull { it.name.equals(state.lockTimeout.trim(), ignoreCase = true) }
            ?.name ?: LockTimeout.ONE_MINUTE.name

        val cleanedSteps = state.completedSetupSteps
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        return state.copy(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            locale = normalizedLocale,
            lockTimeout = normalizedTimeout,
            completedSetupSteps = cleanedSteps,
        )
    }

    private fun encodeState(state: PersistedAppState): ByteArray {
        return json.encodeToString(state).toByteArray(Charsets.UTF_8)
    }

    private fun decodeUtf8Strict(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }

    private enum class VersionKind {
        V0,
        CURRENT,
        UNSUPPORTED,
    }
}
