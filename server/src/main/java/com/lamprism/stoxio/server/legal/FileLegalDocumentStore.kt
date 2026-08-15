package com.lamprism.stoxio.server.legal

import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.server.legal.model.LegalDocument
import com.lamprism.stoxio.server.legal.model.LegalDocumentSummary
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Stores operator-managed legal documents as a small local file catalog.
 *
 * @author RollW
 */
@Component
class FileLegalDocumentStore(
    configReader: ConfigReader,
    private val objectMapper: ObjectMapper,
) : LegalDocumentStore {
    private val directory = Path.of(
        configReader[LegalDocumentConfigKeys.DIRECTORY, LegalDocumentConfigKeys.DEFAULT_DIRECTORY]
            .ifBlank { LegalDocumentConfigKeys.DEFAULT_DIRECTORY },
    ).toAbsolutePath().normalize()
    private val lock = ReentrantReadWriteLock()

    init {
        lock.write { ensureCatalog() }
    }

    override fun list(language: String): List<LegalDocumentSummary> = lock.read {
        requireSupportedLanguage(language)
        catalog().documents.mapNotNull { document -> documentView(document, language) }
    }

    override fun document(key: String, language: String): LegalDocument? = lock.read {
        requireSupportedLanguage(language)
        val document = catalog().documents.firstOrNull { it.key == key } ?: return@read null
        val translation = translationOf(document, language) ?: return@read null
        legalDocument(document, translation)
    }

    override fun publishedDocument(key: String, language: String): LegalDocument? = lock.read {
        requireSupportedLanguage(language)
        val document = catalog().documents.firstOrNull { it.key == key } ?: return@read null
        val translation = translationOf(document, language) ?: return@read null
        if (!translation.published) {
            return@read null
        }
        legalDocument(document, translation)
    }

    override fun save(document: LegalDocument): LegalDocument = lock.write {
        requireSupportedLanguage(document.language)
        val currentCatalog = catalog()
        val storedDocument = currentCatalog.documents.firstOrNull { it.key == document.key }
            ?: throw IllegalArgumentException("Unknown legal document: ${document.key}")
        val translation = requireTranslation(storedDocument, document.language)
        val updatedTranslation = translation.copy(
            title = document.title.trim(),
            summary = document.summary.trim(),
            published = document.published,
        )
        require(updatedTranslation.title.isNotBlank()) { "Legal document title must not be blank." }
        require(document.content.isNotBlank()) { "Legal document content must not be blank." }
        writeAtomically(documentPath(updatedTranslation), document.content)
        val updatedDocument = storedDocument.copy(
            translations = storedDocument.translations.map {
                if (it.language == document.language) updatedTranslation else it
            },
            requiredForRegistration = document.requiredForRegistration,
        )
        writeCatalog(currentCatalog.copy(documents = currentCatalog.documents.map {
            if (it.key == document.key) updatedDocument else it
        }))
        legalDocument(updatedDocument, updatedTranslation)
    }

    override fun requireAcceptedRegistrationDocuments(acceptedKeys: Set<String>) {
        lock.read {
            val missing = catalog().documents.filter {
                it.requiredForRegistration && it.translations.all { translation -> translation.published } &&
                    it.key !in acceptedKeys
            }
            require(missing.isEmpty()) { "Required legal documents were not accepted." }
        }
    }

    private fun catalog(): Catalog {
        val catalogPath = directory.resolve(CATALOG_FILE_NAME)
        check(Files.exists(catalogPath)) { "Legal document catalog is not initialized." }
        return objectMapper.readValue(catalogPath.toFile(), Catalog::class.java)
    }

    private fun ensureCatalog() {
        Files.createDirectories(directory)
        val catalogPath = directory.resolve(CATALOG_FILE_NAME)
        if (!Files.exists(catalogPath)) {
            initializeDefaults()
            return
        }
    }

    private fun initializeDefaults() {
        val defaultCatalog = readResource(DEFAULT_CATALOG_RESOURCE, Catalog::class.java)
        for (document in defaultCatalog.documents) {
            for (translation in document.translations) {
                writeAtomically(documentPath(translation), readTextResource(translation.template))
            }
        }
        writeCatalog(defaultCatalog)
    }

    private fun <T> readResource(path: String, type: Class<T>): T =
        ClassPathResource(path).inputStream.use { input -> objectMapper.readValue(input, type) }

    private fun readTextResource(path: String): String =
        ClassPathResource(path).inputStream.use { input -> input.readBytes().toString(StandardCharsets.UTF_8) }

    private fun documentView(document: StoredDocument, language: String): LegalDocumentSummary? {
        val translation = translationOf(document, language) ?: return null
        return documentView(document, translation)
    }

    private fun documentView(
        document: StoredDocument,
        translation: StoredTranslation,
    ): LegalDocumentSummary = LegalDocumentSummary(
        key = document.key,
        title = translation.title,
        summary = translation.summary,
        published = translation.published,
        requiredForRegistration = document.requiredForRegistration,
    )

    private fun legalDocument(
        document: StoredDocument,
        translation: StoredTranslation,
    ): LegalDocument = LegalDocument(
        key = document.key,
        language = translation.language,
        title = translation.title,
        summary = translation.summary,
        content = contentOf(translation),
        published = translation.published,
        requiredForRegistration = document.requiredForRegistration,
    )

    private fun translationOf(document: StoredDocument, language: String): StoredTranslation? =
        document.translations.firstOrNull { it.language == language }

    private fun requireSupportedLanguage(language: String) {
        require(language in SUPPORTED_LANGUAGES) { "Unsupported legal document language: $language" }
    }

    private fun requireTranslation(document: StoredDocument, language: String): StoredTranslation =
        translationOf(document, language)
            ?: throw IllegalArgumentException("Unsupported legal document language: $language")

    private fun contentOf(translation: StoredTranslation): String =
        Files.readString(documentPath(translation), StandardCharsets.UTF_8)

    private fun documentPath(translation: StoredTranslation): Path {
        val path = directory.resolve(translation.fileName).normalize()
        require(path.parent?.parent == directory) { "Invalid legal document file name." }
        return path
    }

    private fun writeCatalog(catalog: Catalog) {
        writeAtomically(directory.resolve(CATALOG_FILE_NAME), objectMapper.writeValueAsString(catalog))
    }

    private fun writeAtomically(path: Path, content: String) {
        path.parent?.let(Files::createDirectories)
        val temporaryPath = Files.createTempFile(path.parent, path.fileName.toString(), ".tmp")
        try {
            Files.writeString(temporaryPath, content, StandardCharsets.UTF_8)
            try {
                Files.move(temporaryPath, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (ignored: AtomicMoveNotSupportedException) {
                Files.move(temporaryPath, path, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporaryPath)
        }
    }

    data class Catalog(
        val documents: List<StoredDocument> = emptyList(),
    )

    data class StoredDocument(
        val key: String,
        val translations: List<StoredTranslation> = emptyList(),
        val requiredForRegistration: Boolean = false,
    )

    data class StoredTranslation(
        val language: String,
        val title: String,
        val summary: String = "",
        val fileName: String,
        val template: String,
        val published: Boolean = false,
    )

    companion object {
        private const val CATALOG_FILE_NAME = "catalog.json"
        private const val DEFAULT_CATALOG_RESOURCE = "legal/catalog.json"
        private val SUPPORTED_LANGUAGES = setOf("zh-Hans", "en")
    }
}
