package com.mythen.core.chat

import java.util.Locale

enum class CpuArch(val supportedForOllama: Boolean) {
    X86_64(true),
    ARM64(true),
    UNSUPPORTED(false),
}

data class HostArchInfo(
    val rawArch: String,
    val normalized: CpuArch,
)

data class HostMemoryInfo(
    val totalBytes: Long,
    val availableBytes: Long,
)

data class HostDiskInfo(
    val mountPoint: String,
    val totalBytes: Long,
    val availableBytes: Long,
)

data class OllamaRuntimeInfo(
    val installed: Boolean,
    val version: String?,
    val daemonRunning: Boolean,
    val rawOutput: String,
)

data class InstalledOllamaModel(
    val name: String,
    val id: String,
    val sizeBytes: Long,
    val modified: String,
)

data class RunningOllamaModel(
    val name: String,
    val processor: String,
)

data class VpsHostInspection(
    val arch: HostArchInfo,
    val memory: HostMemoryInfo,
    val disk: HostDiskInfo,
    val runtime: OllamaRuntimeInfo,
    val installedModels: List<InstalledOllamaModel>,
    val runningModels: List<RunningOllamaModel> = emptyList(),
    val loopbackOnlyBound: Boolean = true,
)

data class CatalogModelSpec(
    val modelName: String,
    val publisher: String,
    val quantization: String,
    val license: String,
    val downloadBytes: Long,
    val stagingExtraBytes: Long,
    val workingMemoryBytes: Long,
    val osRamReserveBytes: Long = DEFAULT_OS_RAM_RESERVE_BYTES,
    val osDiskReserveBytes: Long = DEFAULT_OS_DISK_RESERVE_BYTES,
    val supportsToolCalling: Boolean = false,
) {
    val totalDiskWithStagingBytes: Long
        get() = downloadBytes + stagingExtraBytes + osDiskReserveBytes

    val totalRamRequiredBytes: Long
        get() = workingMemoryBytes + osRamReserveBytes
}

private const val MIB = 1024L * 1024L
private const val GIB = 1024L * MIB
private const val DEFAULT_OS_RAM_RESERVE_BYTES = 512L * MIB
private const val DEFAULT_OS_DISK_RESERVE_BYTES = 512L * MIB
private const val OLLAMA_RUNTIME_INSTALL_DISK_BYTES = 1_536L * MIB

object LocalModelCatalog {
    val curatedModels: List<CatalogModelSpec> = listOf(
        CatalogModelSpec(
            modelName = "qwen2.5:0.5b",
            publisher = "Alibaba Qwen",
            quantization = "Q4_K_M",
            license = "Apache-2.0",
            downloadBytes = 398L * 1_000_000L,
            stagingExtraBytes = 420L * 1_000_000L,
            workingMemoryBytes = 900L * MIB,
            supportsToolCalling = false,
        ),
        CatalogModelSpec(
            modelName = "qwen3:0.6b",
            publisher = "Alibaba Qwen",
            quantization = "Q4_K_M",
            license = "Apache-2.0",
            downloadBytes = 523L * 1_000_000L,
            stagingExtraBytes = 600L * 1_000_000L,
            workingMemoryBytes = 1_100L * MIB,
            supportsToolCalling = true,
        ),
        CatalogModelSpec(
            modelName = "llama3.2:1b",
            publisher = "Meta Llama",
            quantization = "Q4_K_M",
            license = "Llama-3.2-Community",
            downloadBytes = 1_300L * 1_000_000L,
            stagingExtraBytes = 1_400L * 1_000_000L,
            workingMemoryBytes = 2_048L * MIB,
            supportsToolCalling = true,
        ),
        CatalogModelSpec(
            modelName = "qwen3:1.7b",
            publisher = "Alibaba Qwen",
            quantization = "Q4_K_M",
            license = "Apache-2.0",
            downloadBytes = 1_400L * 1_000_000L,
            stagingExtraBytes = 1_500L * 1_000_000L,
            workingMemoryBytes = 2_560L * MIB,
            supportsToolCalling = true,
        ),
        CatalogModelSpec(
            modelName = "llama3.2:3b",
            publisher = "Meta Llama",
            quantization = "Q4_K_M",
            license = "Llama-3.2-Community",
            downloadBytes = 2_000L * 1_000_000L,
            stagingExtraBytes = 2_200L * 1_000_000L,
            workingMemoryBytes = 3_584L * MIB,
            supportsToolCalling = true,
        ),
        CatalogModelSpec(
            modelName = "qwen3:8b",
            publisher = "Alibaba Qwen",
            quantization = "Q4_K_M",
            license = "Apache-2.0",
            downloadBytes = 5_200L * 1_000_000L,
            stagingExtraBytes = 5_500L * 1_000_000L,
            workingMemoryBytes = 7_680L * MIB,
            supportsToolCalling = true,
        ),
    )

    fun find(modelName: String): CatalogModelSpec? {
        val normalized = modelName.trim().lowercase(Locale.ROOT)
        return curatedModels.firstOrNull { it.modelName.lowercase(Locale.ROOT) == normalized }
    }
}

/**
 * Pure parsers for host capability inspection outputs (`uname -m`, `/proc/meminfo`,
 * `df -Pk`, `ollama --version`, `ollama list`, `ollama ps`).
 */
object VpsProbeParser {
    private val safeModelNameRegex = Regex("^[A-Za-z0-9._:/-]{1,128}$")

    fun parseUnameArch(raw: String): HostArchInfo {
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        val arch = when (trimmed) {
            "x86_64", "amd64" -> CpuArch.X86_64
            "aarch64", "arm64" -> CpuArch.ARM64
            else -> CpuArch.UNSUPPORTED
        }
        return HostArchInfo(rawArch = raw.trim(), normalized = arch)
    }

    fun parseMemInfo(raw: String): HostMemoryInfo {
        var totalKb = 0L
        var availableKb: Long? = null
        var freeKb = 0L
        var buffersKb = 0L
        var cachedKb = 0L

        for (line in raw.lineSequence()) {
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            val key = line.substring(0, idx).trim()
            val valuePart = line.substring(idx + 1).trim()
            val numStr = valuePart.split(Regex("\\s+")).firstOrNull() ?: continue
            val kb = numStr.toLongOrNull() ?: continue
            when (key) {
                "MemTotal" -> totalKb = kb
                "MemAvailable" -> availableKb = kb
                "MemFree" -> freeKb = kb
                "Buffers" -> buffersKb = kb
                "Cached" -> cachedKb = kb
            }
        }
        val effectiveAvailKb = availableKb ?: (freeKb + buffersKb + cachedKb)
        return HostMemoryInfo(
            totalBytes = totalKb.coerceAtLeast(0L) * 1024L,
            availableBytes = effectiveAvailKb.coerceAtLeast(0L) * 1024L,
        )
    }

    fun parseDfPk(raw: String): HostDiskInfo {
        val lines = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.size < 2) {
            return HostDiskInfo(mountPoint = "/", totalBytes = 0L, availableBytes = 0L)
        }
        // Join wrapped lines after the header (common with long device mapper paths in POSIX df -Pk).
        val dataTokens = lines.drop(1).joinToString(" ").split(Regex("\\s+"))
        if (dataTokens.size < 6) {
            return HostDiskInfo(mountPoint = "/", totalBytes = 0L, availableBytes = 0L)
        }
        val totalKb = dataTokens[1].toLongOrNull() ?: 0L
        val availKb = dataTokens[3].toLongOrNull() ?: 0L
        val mount = dataTokens.drop(5).joinToString(" ")
        return HostDiskInfo(
            mountPoint = mount,
            totalBytes = totalKb.coerceAtLeast(0L) * 1024L,
            availableBytes = availKb.coerceAtLeast(0L) * 1024L,
        )
    }

    fun parseOllamaVersion(
        stdout: String,
        stderr: String = "",
        exitCode: Int = 0,
    ): OllamaRuntimeInfo {
        val combined = listOf(stdout, stderr).filter { it.isNotBlank() }.joinToString("\n").trim()
        val lower = combined.lowercase(Locale.ROOT)
        if (exitCode == 127 || "command not found" in lower || "ollama: not found" in lower) {
            return OllamaRuntimeInfo(
                installed = false,
                version = null,
                daemonRunning = false,
                rawOutput = combined,
            )
        }
        val versionRegex = Regex("(?:ollama version is|client version is)\\s+([0-9]+\\.[0-9]+(?:\\.[0-9A-Za-z.-]+)?)", RegexOption.IGNORE_CASE)
        val match = versionRegex.find(combined)
        val version = match?.groupValues?.getOrNull(1)
        val installed = version != null || (exitCode == 0 && "ollama" in lower)
        val warningStopped = "could not connect to a running ollama instance" in lower ||
            "connection refused" in lower ||
            "ollama server not responding" in lower
        return OllamaRuntimeInfo(
            installed = installed,
            version = version,
            daemonRunning = installed && !warningStopped && exitCode == 0,
            rawOutput = combined,
        )
    }

    fun parseOllamaList(stdout: String): List<InstalledOllamaModel> {
        val results = mutableListOf<InstalledOllamaModel>()
        for (rawLine in stdout.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("NAME", ignoreCase = true) && "SIZE" in line.uppercase(Locale.ROOT)) {
                continue
            }
            val match = Regex("^(\\S+)\\s+(\\S+)\\s+([0-9]+(?:\\.[0-9]+)?)\\s*(B|KB|MB|GB|TB|KiB|MiB|GiB|TiB)\\s+(.+)$", RegexOption.IGNORE_CASE)
                .find(line) ?: continue
            val name = match.groupValues[1]
            val id = match.groupValues[2]
            val sizeNum = match.groupValues[3].toDoubleOrNull() ?: 0.0
            val unit = match.groupValues[4].uppercase(Locale.ROOT)
            val modified = match.groupValues[5].trim()
            val multiplier = when (unit) {
                "B" -> 1.0
                "KB" -> 1_000.0
                "MB" -> 1_000_000.0
                "GB" -> 1_000_000_000.0
                "TB" -> 1_000_000_000_000.0
                "KIB" -> 1024.0
                "MIB" -> 1024.0 * 1024.0
                "GIB" -> 1024.0 * 1024.0 * 1024.0
                "TIB" -> 1024.0 * 1024.0 * 1024.0 * 1024.0
                else -> 1.0
            }
            results.add(
                InstalledOllamaModel(
                    name = name,
                    id = id,
                    sizeBytes = (sizeNum * multiplier).toLong(),
                    modified = modified,
                ),
            )
        }
        return results
    }

    fun parseOllamaPs(stdout: String): List<RunningOllamaModel> {
        val list = mutableListOf<RunningOllamaModel>()
        for (rawLine in stdout.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("NAME", ignoreCase = true) && "PROCESSOR" in line.uppercase(Locale.ROOT)) {
                continue
            }
            val cols = line.split(Regex("\\s{2,}|\\t+"))
            if (cols.isEmpty()) continue
            val name = cols[0].trim()
            if (name.isEmpty()) continue
            val processor = cols.getOrNull(3)?.trim() ?: "unknown"
            list.add(RunningOllamaModel(name = name, processor = processor))
        }
        return list
    }

    fun isSafeModelIdentifier(name: String): Boolean =
        safeModelNameRegex.matches(name) && ".." !in name
}

enum class VpsStepKind {
    RUNTIME_CHECK_OR_INSTALL,
    SERVICE_IMPACT_AND_PRIVACY,
    MODEL_DOWNLOAD,
    SINGLE_REPLY_CHECK,
}

enum class StepDisposition {
    REUSE_EXISTING,
    APPROVAL_REQUIRED,
}

data class VpsModelStep(
    val stepId: String,
    val kind: VpsStepKind,
    val disposition: StepDisposition,
    val title: String,
    val effectSummary: String,
    val commandPreview: String?,
    val requiresPrivileges: Boolean,
    val disruptiveToExistingSessions: Boolean,
)

enum class PlanBlockReason {
    UNSUPPORTED_ARCHITECTURE,
    INSUFFICIENT_RAM,
    INSUFFICIENT_DISK,
    INSUFFICIENT_RAM_AND_DISK,
    UNKNOWN_MODEL_SPEC,
}

sealed class VpsModelPlanOutcome {
    data class Ready(
        val targetModel: CatalogModelSpec,
        val inspection: VpsHostInspection,
        val runtimeReused: Boolean,
        val modelReused: Boolean,
        val steps: List<VpsModelStep>,
        val requiredRamBytes: Long,
        val requiredDiskBytes: Long,
    ) : VpsModelPlanOutcome()

    data class Blocked(
        val reason: PlanBlockReason,
        val targetModel: CatalogModelSpec?,
        val inspection: VpsHostInspection,
        val requiredRamBytes: Long,
        val availableRamBytes: Long,
        val requiredDiskBytes: Long,
        val availableDiskBytes: Long,
        val smallerAlternatives: List<CatalogModelSpec>,
        val recommendAlternateRoute: Boolean,
        val explanation: String,
    ) : VpsModelPlanOutcome()
}

data class StepApprovalToken(
    val stepId: String,
    val kind: VpsStepKind,
    val hostProfileId: String,
    val modelName: String,
    val expiresAtMs: Long,
)

data class DownloadRecoveryInspection(
    val modelName: String,
    val modelReady: Boolean,
    val partialArtifactObserved: Boolean,
    val freeDiskBytes: Long,
    val requiresFreshApproval: Boolean,
    val note: String,
)

/**
 * Plans and enforces capacity-checked, step-approved Ollama setup on a user-controlled VPS (FR-022, SEC-003).
 * Never installs, restarts, downloads, or falls back to a remote provider without separate user approval.
 */
class VpsModelPlanner(
    private val catalog: List<CatalogModelSpec> = LocalModelCatalog.curatedModels,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val approvedSteps = mutableSetOf<String>()
    private val executedSteps = mutableSetOf<String>()
    private var planSeq: Long = 0L

    fun inspectHost(
        executor: RemoteCommandExecutor,
        timeoutMs: Long = 10_000L,
        maxOutputBytes: Int = 131_072,
    ): Result<VpsHostInspection> {
        val archOut = runFixedProbe(executor, "uname -m", timeoutMs, maxOutputBytes)
            ?: return Result.failure(IllegalStateException("arch_probe_failed"))
        val memOut = runFixedProbe(executor, "cat /proc/meminfo", timeoutMs, maxOutputBytes)
            ?: return Result.failure(IllegalStateException("meminfo_probe_failed"))
        val dfOut = runFixedProbe(executor, "df -Pk /", timeoutMs, maxOutputBytes)
            ?: return Result.failure(IllegalStateException("df_probe_failed"))
        val ollamaVerOut = runFixedProbe(executor, "ollama --version", timeoutMs, maxOutputBytes)
            ?: return Result.failure(IllegalStateException("ollama_version_probe_failed"))

        val runtime = VpsProbeParser.parseOllamaVersion(
            stdout = ollamaVerOut.stdoutText(),
            stderr = ollamaVerOut.stderrText(),
            exitCode = ollamaVerOut.exitCode,
        )
        val installedModels = if (runtime.installed) {
            val listOut = runFixedProbe(executor, "ollama list", timeoutMs, maxOutputBytes)
            if (listOut != null && listOut.exitCode == 0) {
                VpsProbeParser.parseOllamaList(listOut.stdoutText())
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }
        val runningModels = if (runtime.installed && runtime.daemonRunning) {
            val psOut = runFixedProbe(executor, "ollama ps", timeoutMs, maxOutputBytes)
            if (psOut != null && psOut.exitCode == 0) {
                VpsProbeParser.parseOllamaPs(psOut.stdoutText())
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }

        return Result.success(
            VpsHostInspection(
                arch = VpsProbeParser.parseUnameArch(archOut.stdoutText()),
                memory = VpsProbeParser.parseMemInfo(memOut.stdoutText()),
                disk = VpsProbeParser.parseDfPk(dfOut.stdoutText()),
                runtime = runtime,
                installedModels = installedModels,
                runningModels = runningModels,
                loopbackOnlyBound = true,
            ),
        )
    }

    @Synchronized
    fun evaluatePlan(
        hostProfileId: String,
        targetModelName: String,
        inspection: VpsHostInspection,
    ): VpsModelPlanOutcome {
        val currentPlanId = ++planSeq
        val spec = catalog.firstOrNull {
            it.modelName.equals(targetModelName.trim(), ignoreCase = true)
        } ?: return VpsModelPlanOutcome.Blocked(
            reason = PlanBlockReason.UNKNOWN_MODEL_SPEC,
            targetModel = null,
            inspection = inspection,
            requiredRamBytes = 0L,
            availableRamBytes = inspection.memory.availableBytes,
            requiredDiskBytes = 0L,
            availableDiskBytes = inspection.disk.availableBytes,
            smallerAlternatives = fittingAlternatives(inspection, Long.MAX_VALUE),
            recommendAlternateRoute = true,
            explanation = "Model '$targetModelName' is not in the curated local capacity catalog.",
        )

        if (!inspection.arch.normalized.supportedForOllama) {
            return VpsModelPlanOutcome.Blocked(
                reason = PlanBlockReason.UNSUPPORTED_ARCHITECTURE,
                targetModel = spec,
                inspection = inspection,
                requiredRamBytes = spec.totalRamRequiredBytes,
                availableRamBytes = inspection.memory.availableBytes,
                requiredDiskBytes = spec.totalDiskWithStagingBytes,
                availableDiskBytes = inspection.disk.availableBytes,
                smallerAlternatives = emptyList(),
                recommendAlternateRoute = true,
                explanation = "Host architecture '${inspection.arch.rawArch}' is unsupported for guided local Ollama setup.",
            )
        }

        val runtimeInstalled = inspection.runtime.installed
        val modelInstalled = inspection.installedModels.any {
            it.name.equals(spec.modelName, ignoreCase = true) ||
                it.name.equals("${spec.modelName}:latest", ignoreCase = true)
        }

        val runtimeDiskNeeded = if (runtimeInstalled) 0L else OLLAMA_RUNTIME_INSTALL_DISK_BYTES
        val modelDiskNeeded = if (modelInstalled) 0L else spec.totalDiskWithStagingBytes
        val requiredDiskBytes = runtimeDiskNeeded + modelDiskNeeded
        val requiredRamBytes = spec.totalRamRequiredBytes

        val insufficientRam = inspection.memory.availableBytes < requiredRamBytes
        val insufficientDisk = inspection.disk.availableBytes < requiredDiskBytes

        if (insufficientRam || insufficientDisk) {
            val blockReason = when {
                insufficientRam && insufficientDisk -> PlanBlockReason.INSUFFICIENT_RAM_AND_DISK
                insufficientRam -> PlanBlockReason.INSUFFICIENT_RAM
                else -> PlanBlockReason.INSUFFICIENT_DISK
            }
            val alternatives = fittingAlternatives(inspection, spec.workingMemoryBytes)
            return VpsModelPlanOutcome.Blocked(
                reason = blockReason,
                targetModel = spec,
                inspection = inspection,
                requiredRamBytes = requiredRamBytes,
                availableRamBytes = inspection.memory.availableBytes,
                requiredDiskBytes = requiredDiskBytes,
                availableDiskBytes = inspection.disk.availableBytes,
                smallerAlternatives = alternatives,
                recommendAlternateRoute = true,
                explanation = buildCapacityBlockExplanation(
                    spec = spec,
                    insufficientRam = insufficientRam,
                    insufficientDisk = insufficientDisk,
                    inspection = inspection,
                    requiredRam = requiredRamBytes,
                    requiredDisk = requiredDiskBytes,
                ),
            )
        }

        val steps = buildList {
            if (runtimeInstalled) {
                add(
                    VpsModelStep(
                        stepId = "$hostProfileId:${spec.modelName}:p$currentPlanId:runtime",
                        kind = VpsStepKind.RUNTIME_CHECK_OR_INSTALL,
                        disposition = StepDisposition.REUSE_EXISTING,
                        title = "Reuse installed Ollama ${inspection.runtime.version ?: ""}".trim(),
                        effectSummary = "Compatible runtime already present; zero installation or reinstall needed.",
                        commandPreview = null,
                        requiresPrivileges = false,
                        disruptiveToExistingSessions = false,
                    ),
                )
            } else {
                add(
                    VpsModelStep(
                        stepId = "$hostProfileId:${spec.modelName}:p$currentPlanId:runtime",
                        kind = VpsStepKind.RUNTIME_CHECK_OR_INSTALL,
                        disposition = StepDisposition.APPROVAL_REQUIRED,
                        title = "Install Ollama runtime from official Linux guide",
                        effectSummary = "Installs Ollama binary and service unit (~1.5 GiB disk).",
                        commandPreview = "curl -fsSL https://ollama.com/install.sh | sh",
                        requiresPrivileges = true,
                        disruptiveToExistingSessions = false,
                    ),
                )
            }

            val busyWithOtherModels = inspection.runningModels.isNotEmpty()
            val serviceNeedsAction = !inspection.runtime.daemonRunning || !inspection.loopbackOnlyBound
            add(
                VpsModelStep(
                    stepId = "$hostProfileId:${spec.modelName}:p$currentPlanId:service",
                    kind = VpsStepKind.SERVICE_IMPACT_AND_PRIVACY,
                    disposition = if (!serviceNeedsAction) StepDisposition.REUSE_EXISTING else StepDisposition.APPROVAL_REQUIRED,
                    title = if (!serviceNeedsAction) {
                        "Keep private loopback Ollama service running"
                    } else {
                        "Start or verify private loopback Ollama service (127.0.0.1:11434)"
                    },
                    effectSummary = if (busyWithOtherModels) {
                        "Active workload detected; preserve running service without forced restart."
                    } else if (!serviceNeedsAction) {
                        "Loopback-only local runtime already active with zero external exposure."
                    } else {
                        "Starts local Ollama service bound to 127.0.0.1 only (never exposes a public port)."
                    },
                    commandPreview = if (serviceNeedsAction && !busyWithOtherModels) {
                        "OLLAMA_HOST=127.0.0.1:11434 ollama serve"
                    } else {
                        null
                    },
                    requiresPrivileges = false,
                    disruptiveToExistingSessions = busyWithOtherModels && serviceNeedsAction,
                ),
            )

            if (modelInstalled) {
                add(
                    VpsModelStep(
                        stepId = "$hostProfileId:${spec.modelName}:p$currentPlanId:download",
                        kind = VpsStepKind.MODEL_DOWNLOAD,
                        disposition = StepDisposition.REUSE_EXISTING,
                        title = "Reuse installed model ${spec.modelName}",
                        effectSummary = "Model already listed locally; zero download or staging disk required.",
                        commandPreview = null,
                        requiresPrivileges = false,
                        disruptiveToExistingSessions = false,
                    ),
                )
            } else {
                add(
                    VpsModelStep(
                        stepId = "$hostProfileId:${spec.modelName}:p$currentPlanId:download",
                        kind = VpsStepKind.MODEL_DOWNLOAD,
                        disposition = StepDisposition.APPROVAL_REQUIRED,
                        title = "Download ${spec.modelName} (${spec.quantization}, ${spec.license})",
                        effectSummary = "Downloads ${spec.downloadBytes / 1_000_000L} MB plus staging space; zero automatic remote fallback.",
                        commandPreview = "ollama pull ${spec.modelName}",
                        requiresPrivileges = false,
                        disruptiveToExistingSessions = false,
                    ),
                )
            }

            add(
                VpsModelStep(
                    stepId = "$hostProfileId:${spec.modelName}:p$currentPlanId:verify_reply",
                    kind = VpsStepKind.SINGLE_REPLY_CHECK,
                    disposition = StepDisposition.APPROVAL_REQUIRED,
                    title = "Send 1 local reply test to ${spec.modelName}",
                    effectSummary = "Runs 1 prompt on VPS loopback only (127.0.0.1:11434) with zero external API fallback.",
                    commandPreview = "POST http://127.0.0.1:11434/api/chat (${spec.modelName})",
                    requiresPrivileges = false,
                    disruptiveToExistingSessions = false,
                ),
            )
        }

        return VpsModelPlanOutcome.Ready(
            targetModel = spec,
            inspection = inspection,
            runtimeReused = runtimeInstalled,
            modelReused = modelInstalled,
            steps = steps,
            requiredRamBytes = requiredRamBytes,
            requiredDiskBytes = requiredDiskBytes,
        )
    }

    /**
     * Records single-step explicit consent. Approval for one step never authorizes any other step.
     */
    @Synchronized
    fun approveStep(
        step: VpsModelStep,
        hostProfileId: String,
        modelName: String,
        ttlMs: Long = 60_000L,
    ): StepApprovalToken {
        val now = clockMs()
        approvedSteps.add(step.stepId)
        return StepApprovalToken(
            stepId = step.stepId,
            kind = step.kind,
            hostProfileId = hostProfileId,
            modelName = modelName,
            expiresAtMs = now + ttlMs.coerceAtLeast(1L),
        )
    }

    /**
     * Executes ONLY the approved download step via fixed JSON-stdin Python 3 invocation (zero shell interpolation).
     */
    @Synchronized
    fun executeApprovedModelDownload(
        token: StepApprovalToken,
        executor: RemoteCommandExecutor,
        timeoutMs: Long = 300_000L,
    ): Result<String> {
        if (token.kind != VpsStepKind.MODEL_DOWNLOAD) {
            return Result.failure(IllegalArgumentException("wrong_step_kind"))
        }
        if (token.stepId !in approvedSteps || token.stepId in executedSteps) {
            return Result.failure(IllegalStateException("missing_or_consumed_step_approval"))
        }
        if (clockMs() >= token.expiresAtMs) {
            return Result.failure(IllegalStateException("step_approval_expired"))
        }
        if (!VpsProbeParser.isSafeModelIdentifier(token.modelName)) {
            return Result.failure(IllegalArgumentException("unsafe_model_identifier"))
        }

        executedSteps.add(token.stepId)
        val jsonPayload = """{"model":"${token.modelName}"}""".toByteArray(Charsets.UTF_8)
        val out = try {
            executor.run(FIXED_OLLAMA_PULL_COMMAND, jsonPayload, timeoutMs, 65_536)
        } catch (ex: Exception) {
            return Result.failure(IllegalStateException("download_interrupted:${ex.message ?: "transport_error"}"))
        }
        return if (out.exitCode == 0) {
            Result.success(out.stdoutText().trim())
        } else {
            Result.failure(IllegalStateException("download_failed_exit_${out.exitCode}"))
        }
    }

    /**
     * Inspects host state after an interrupted model download before offering any new action (FR-022).
     * Never marks a missing or partial download as ready.
     */
    fun inspectDownloadAfterInterruption(
        targetModelName: String,
        executor: RemoteCommandExecutor,
        timeoutMs: Long = 10_000L,
    ): DownloadRecoveryInspection {
        val listOut = runFixedProbe(executor, "ollama list", timeoutMs, 65_536)
        val dfOut = runFixedProbe(executor, "df -Pk /", timeoutMs, 65_536)
        val installed = if (listOut != null && listOut.exitCode == 0) {
            VpsProbeParser.parseOllamaList(listOut.stdoutText())
        } else {
            emptyList()
        }
        val freeBytes = if (dfOut != null && dfOut.exitCode == 0) {
            VpsProbeParser.parseDfPk(dfOut.stdoutText()).availableBytes
        } else {
            0L
        }
        val fullyListed = installed.any {
            it.name.equals(targetModelName, ignoreCase = true) ||
                it.name.equals("$targetModelName:latest", ignoreCase = true)
        }
        return DownloadRecoveryInspection(
            modelName = targetModelName,
            modelReady = fullyListed,
            partialArtifactObserved = !fullyListed,
            freeDiskBytes = freeBytes,
            requiresFreshApproval = true,
            note = if (fullyListed) {
                "Model appears in ollama list; verify local reply separately before marking ready."
            } else {
                "Interrupted download did not complete; partial blobs do not make the model ready."
            },
        )
    }

    /**
     * Verifies a single approved local Ollama reply on the VPS with ZERO fallback to external routes.
     */
    @Synchronized
    fun verifyApprovedLocalReply(
        token: StepApprovalToken,
        route: ModelRouteProfile,
        transport: ProviderHttpTransport,
        localExecutionActiveOnVps: Boolean,
    ): TestExecutionOutcome {
        if (token.kind != VpsStepKind.SINGLE_REPLY_CHECK) {
            return TestExecutionOutcome.Blocked("wrong_step_kind", route)
        }
        if (token.stepId !in approvedSteps || token.stepId in executedSteps) {
            return TestExecutionOutcome.Blocked("missing_or_consumed_step_approval", route)
        }
        if (clockMs() >= token.expiresAtMs) {
            return TestExecutionOutcome.Blocked("step_approval_expired", route)
        }
        if (route.preset != ProviderPreset.OLLAMA) {
            return TestExecutionOutcome.Blocked("local_verification_requires_ollama_preset", route)
        }
        val originCheck = OriginValidator.validate(route.baseUrl, ProviderPreset.OLLAMA)
        if (originCheck !is OriginCheckResult.Valid || !originCheck.isLoopback) {
            return TestExecutionOutcome.Blocked("local_verification_requires_loopback_origin", route)
        }
        if (!localExecutionActiveOnVps) {
            // Do not certify local-only inference from loopback URL alone without host runtime evidence.
            return TestExecutionOutcome.Blocked("local_runtime_execution_unconfirmed", route)
        }

        val built = when (
            val res = ProviderRequestBuilder.build(
                route = route,
                approvedOrigin = originCheck.origin,
                messages = listOf(ChatPromptMessage(ChatRole.USER, "Reply with READY.")),
                stream = false,
            )
        ) {
            is RequestBuildResult.Ready -> res.request
            is RequestBuildResult.Rejected -> return TestExecutionOutcome.Blocked("request_rejected:${res.reason.name}", route)
        }

        executedSteps.add(token.stepId)

        val rawResponse = try {
            transport.send(built)
        } catch (ex: Exception) {
            // Local failure never triggers any remote fallback call.
            return TestExecutionOutcome.Executed(
                preview = InferencePreview(
                    previewId = token.stepId,
                    executionHost = token.hostProfileId,
                    processingDestination = originCheck.origin.originString,
                    model = route.model,
                    credentialOwner = "vps-local",
                    possibleCharge = false,
                    promptSummary = "Reply with READY.",
                    createdAtMs = clockMs(),
                    expiresAtMs = token.expiresAtMs,
                ),
                result = InferenceResult(
                    outcome = InferenceOutcome.ERROR,
                    text = "",
                    requestedModel = route.model,
                    errorCode = "local_runtime_unavailable",
                    errorMessage = ex.message ?: "Local runtime unavailable",
                    possibleCharge = false,
                ),
                updatedRoute = route,
            )
        }

        val parsed = ProviderResponseParser.parse(route, originCheck.origin, rawResponse)
        val updatedRoute = if (parsed.verified) {
            route.copy(verifiedAtMs = clockMs(), lastVerifiedModelId = parsed.reportedModelId)
        } else {
            route
        }
        return TestExecutionOutcome.Executed(
            preview = InferencePreview(
                previewId = token.stepId,
                executionHost = token.hostProfileId,
                processingDestination = originCheck.origin.originString,
                model = route.model,
                credentialOwner = "vps-local",
                possibleCharge = false,
                promptSummary = "Reply with READY.",
                createdAtMs = clockMs(),
                expiresAtMs = token.expiresAtMs,
            ),
            result = parsed,
            updatedRoute = updatedRoute,
        )
    }

    private fun fittingAlternatives(
        inspection: VpsHostInspection,
        maxWorkingMemoryBytes: Long,
    ): List<CatalogModelSpec> {
        val runtimeDiskNeeded = if (inspection.runtime.installed) 0L else OLLAMA_RUNTIME_INSTALL_DISK_BYTES
        return catalog.filter { candidate ->
            val modelAlreadyThere = inspection.installedModels.any {
                it.name.equals(candidate.modelName, ignoreCase = true)
            }
            val diskReq = runtimeDiskNeeded + if (modelAlreadyThere) 0L else candidate.totalDiskWithStagingBytes
            val ramReq = candidate.totalRamRequiredBytes
            candidate.workingMemoryBytes <= maxWorkingMemoryBytes &&
                inspection.memory.availableBytes >= ramReq &&
                inspection.disk.availableBytes >= diskReq
        }
    }

    private fun buildCapacityBlockExplanation(
        spec: CatalogModelSpec,
        insufficientRam: Boolean,
        insufficientDisk: Boolean,
        inspection: VpsHostInspection,
        requiredRam: Long,
        requiredDisk: Long,
    ): String {
        val parts = mutableListOf<String>()
        if (insufficientRam) {
            parts.add("RAM available ${inspection.memory.availableBytes / MIB} MiB < required ${requiredRam / MIB} MiB")
        }
        if (insufficientDisk) {
            parts.add("disk free ${inspection.disk.availableBytes / MIB} MiB < required ${requiredDisk / MIB} MiB (with staging)")
        }
        return "Blocked download for ${spec.modelName}: ${parts.joinToString("; ")}. Choose a smaller model/quantization or another route."
    }

    private fun runFixedProbe(
        executor: RemoteCommandExecutor,
        command: String,
        timeoutMs: Long,
        maxOutputBytes: Int,
    ): RemoteExecOutput? {
        return try {
            executor.run(command, null, timeoutMs, maxOutputBytes)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        // Strictly constant Python script pulling model via validated stdin JSON and subprocess argv (zero shell interpolation).
        val FIXED_OLLAMA_PULL_PYTHON: String = """
import json, subprocess, sys
req = json.loads(sys.stdin.buffer.read().decode("utf-8"))
model = req["model"]
proc = subprocess.run(["ollama", "pull", model], capture_output=True, text=True)
sys.stdout.write(proc.stdout or "")
sys.stderr.write(proc.stderr or "")
sys.exit(proc.returncode)
""".trim()

        val FIXED_OLLAMA_PULL_COMMAND: String = "python3 -c '$FIXED_OLLAMA_PULL_PYTHON'"
    }
}
