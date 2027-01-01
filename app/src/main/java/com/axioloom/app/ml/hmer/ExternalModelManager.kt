package com.axioloom.app.ml.hmer

import android.content.Context
import java.io.File
import java.io.InputStream

enum class ActiveModelSource {
    BUNDLED,
    CUSTOM
}

data class ExternalModelStatus(
    val hasCustomModel: Boolean,
    val activeSource: ActiveModelSource,
    val customModelPath: String? = null,
    val customVocabCount: Int = 0
)

/**
 * Manages importing and validating external offline HMER ONNX models and vocabulary files
 * directly from local storage, without requiring an internet connection or app reinstallation.
 */
class ExternalModelManager(private val context: Context) {

    companion object {
        private val fileLock = Any()
    }

    private val lock = fileLock
    private val customDir = File(context.filesDir, "custom_hmer").apply { mkdirs() }
    val customModelFile = File(customDir, "custom_hmer.onnx")
    val customEncoderFile = File(customDir, "custom_encoder.onnx")
    val customDecoderFile = File(customDir, "custom_decoder.onnx")
    val customVocabFile = File(customDir, "custom_vocab.txt")

    fun hasCustomModel(): Boolean = synchronized(lock) {
        val hasVocab = customVocabFile.exists() && customVocabFile.length() > 0
        val hasSingle = customModelFile.exists() && customModelFile.length() > 0
        val hasEncDec = customEncoderFile.exists() && customEncoderFile.length() > 0 &&
                        customDecoderFile.exists() && customDecoderFile.length() > 0
        hasVocab && (hasSingle || hasEncDec)
    }

    fun isEncoderDecoder(): Boolean = synchronized(lock) {
        customEncoderFile.exists() && customEncoderFile.length() > 0 &&
            customDecoderFile.exists() && customDecoderFile.length() > 0
    }

    fun getStatus(): ExternalModelStatus = synchronized(lock) {
        val hasCustom = hasCustomModel()
        val vocabCount = if (hasCustom) {
            runCatching { customVocabFile.readLines().size }.getOrDefault(0)
        } else 0

        val modelPath = if (!hasCustom) null else when {
            isEncoderDecoder() -> "${customEncoderFile.name} + ${customDecoderFile.name}"
            customModelFile.exists() -> customModelFile.absolutePath
            else -> null
        }

        ExternalModelStatus(
            hasCustomModel = hasCustom,
            activeSource = if (hasCustom) ActiveModelSource.CUSTOM else ActiveModelSource.BUNDLED,
            customModelPath = modelPath,
            customVocabCount = vocabCount
        )
    }

    fun importCustomModel(modelInput: InputStream, vocabInput: InputStream): Result<ExternalModelStatus> = synchronized(lock) {
        runCatching {
            val tag = java.util.UUID.randomUUID().toString()
            val stagingDir = File(customDir, "staging_$tag")
            check(stagingDir.mkdirs() || stagingDir.exists()) { "Failed to create staging directory" }
            val tempModel = File(stagingDir, "model.onnx")
            val tempVocab = File(stagingDir, "vocab.txt")

            try {
                java.io.FileOutputStream(tempModel).use { out -> modelInput.copyTo(out); out.flush(); runCatching { out.fd.sync() } }
                java.io.FileOutputStream(tempVocab).use { out -> vocabInput.copyTo(out); out.flush(); runCatching { out.fd.sync() } }

                require(tempModel.length() > 1024) { "Custom ONNX model file is suspiciously small or empty" }
                val parsedVocab = HmerVocabulary.fromLines(tempVocab.readLines())
                require(parsedVocab.size >= 10) { "Vocabulary must contain at least 10 tokens, found ${parsedVocab.size}" }

                val backupDir = File(customDir, "backup_$tag")
                check(backupDir.mkdirs() || backupDir.exists()) { "Failed to create backup directory" }
                val committed = mutableListOf<File>()
                try {
                    for (existing in listOf(customModelFile, customEncoderFile, customDecoderFile, customVocabFile)) {
                        if (existing.exists()) {
                            check(existing.renameTo(File(backupDir, existing.name))) { "Failed to back up ${existing.name}" }
                        }
                    }

                    check(tempModel.renameTo(customModelFile)) { "Failed to commit custom ONNX model file" }
                    committed += customModelFile
                    check(tempVocab.renameTo(customVocabFile)) { "Failed to commit custom vocabulary file" }
                    committed += customVocabFile

                    backupDir.deleteRecursively()
                } catch (t: Throwable) {
                    committed.forEach { runCatching { it.delete() } }
                    val allRestored = backupDir.listFiles()?.all { it.renameTo(File(customDir, it.name)) } ?: true
                    if (allRestored) backupDir.deleteRecursively()
                    throw t
                }
            } finally {
                stagingDir.deleteRecursively()
            }

            getStatus()
        }
    }

    fun importCustomEncoderDecoder(
        encoderInput: InputStream,
        decoderInput: InputStream,
        vocabInput: InputStream
    ): Result<ExternalModelStatus> = synchronized(lock) {
        runCatching {
            val tag = java.util.UUID.randomUUID().toString()
            val stagingDir = File(customDir, "staging_$tag")
            check(stagingDir.mkdirs() || stagingDir.exists()) { "Failed to create staging directory" }
            val tempEnc = File(stagingDir, "enc.onnx")
            val tempDec = File(stagingDir, "dec.onnx")
            val tempVocab = File(stagingDir, "vocab.txt")

            try {
                java.io.FileOutputStream(tempEnc).use { out -> encoderInput.copyTo(out); out.flush(); runCatching { out.fd.sync() } }
                java.io.FileOutputStream(tempDec).use { out -> decoderInput.copyTo(out); out.flush(); runCatching { out.fd.sync() } }
                java.io.FileOutputStream(tempVocab).use { out -> vocabInput.copyTo(out); out.flush(); runCatching { out.fd.sync() } }

                require(tempEnc.length() > 1024 && tempDec.length() > 1024) { "Encoder/Decoder ONNX files are suspiciously small" }
                val parsedVocab = HmerVocabulary.fromLines(tempVocab.readLines())
                require(parsedVocab.size >= 10) { "Vocabulary must contain at least 10 tokens, found ${parsedVocab.size}" }

                val backupDir = File(customDir, "backup_$tag")
                check(backupDir.mkdirs() || backupDir.exists()) { "Failed to create backup directory" }
                val committed = mutableListOf<File>()
                try {
                    for (existing in listOf(customModelFile, customEncoderFile, customDecoderFile, customVocabFile)) {
                        if (existing.exists()) {
                            check(existing.renameTo(File(backupDir, existing.name))) { "Failed to back up ${existing.name}" }
                        }
                    }

                    check(tempEnc.renameTo(customEncoderFile)) { "Failed to commit custom encoder file" }
                    committed += customEncoderFile
                    check(tempDec.renameTo(customDecoderFile)) { "Failed to commit custom decoder file" }
                    committed += customDecoderFile
                    check(tempVocab.renameTo(customVocabFile)) { "Failed to commit custom vocabulary file" }
                    committed += customVocabFile

                    backupDir.deleteRecursively()
                } catch (t: Throwable) {
                    committed.forEach { runCatching { it.delete() } }
                    val allRestored = backupDir.listFiles()?.all { it.renameTo(File(customDir, it.name)) } ?: true
                    if (allRestored) backupDir.deleteRecursively()
                    throw t
                }
            } finally {
                stagingDir.deleteRecursively()
            }

            getStatus()
        }
    }

    fun getValidCustomModelFile(): File? = synchronized(lock) {
        if (customModelFile.exists() && customModelFile.length() > 0) customModelFile else null
    }

    fun getValidCustomVocabFile(): File? = synchronized(lock) {
        if (customVocabFile.exists() && customVocabFile.length() > 0) customVocabFile else null
    }

    fun clearCustomModel(): Boolean = synchronized(lock) {
        var success = true
        if (customModelFile.exists()) success = success && customModelFile.delete()
        if (customEncoderFile.exists()) success = success && customEncoderFile.delete()
        if (customDecoderFile.exists()) success = success && customDecoderFile.delete()
        if (customVocabFile.exists()) success = success && customVocabFile.delete()
        customDir.listFiles()?.filter { it.isDirectory && (it.name.startsWith("staging_") || it.name.startsWith("backup_")) }
            ?.forEach { it.deleteRecursively() }
        success
    }
}
