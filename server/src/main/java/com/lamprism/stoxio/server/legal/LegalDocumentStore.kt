package com.lamprism.stoxio.server.legal

import com.lamprism.stoxio.config.ConfigReader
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
class LegalDocumentStore(
    configReader: ConfigReader,
    private val objectMapper: ObjectMapper,
) {
    private val directory = Path.of(
        configReader[LegalDocumentConfigKeys.DIRECTORY, LegalDocumentConfigKeys.DEFAULT_DIRECTORY]
            .ifBlank { LegalDocumentConfigKeys.DEFAULT_DIRECTORY },
    ).toAbsolutePath().normalize()
    private val lock = ReentrantReadWriteLock()

    init {
        lock.write { ensureCatalog() }
    }

    fun list(language: String): List<LocalizedDocument> = lock.read {
        requireSupportedLanguage(language)
        catalog().documents.mapNotNull { document -> localizedDocument(document, language) }
    }

    fun publishedContent(key: String, language: String): DocumentContent? = lock.read {
        requireSupportedLanguage(language)
        val document = catalog().documents.firstOrNull { it.key == key } ?: return@read null
        val localized = localizedDocument(document, language) ?: return@read null
        if (!localized.translation.published) {
            return@read null
        }
        DocumentContent(localized, contentOf(localized))
    }

    fun update(key: String, language: String, update: DocumentUpdate): LocalizedDocument = lock.write {
        requireSupportedLanguage(language)
        val currentCatalog = catalog()
        val document = currentCatalog.documents.firstOrNull { it.key == key }
            ?: throw IllegalArgumentException("Unknown legal document: $key")
        val translation = requireTranslation(document, language)
        val updatedTranslation = translation.copy(
            title = update.title.trim(),
            summary = update.summary.trim(),
            published = update.published,
        )
        require(updatedTranslation.title.isNotBlank()) { "Legal document title must not be blank." }
        require(update.content.isNotBlank()) { "Legal document content must not be blank." }
        require(!updatedTranslation.published || !update.content.contains(PUBLICATION_PLACEHOLDER)) {
            "Complete every publication placeholder before publishing a legal document."
        }
        writeAtomically(documentPath(updatedTranslation), update.content)
        val updatedDocument = document.copy(
            translations = document.translations.map {
                if (it.language == language) updatedTranslation else it
            },
            requiredForRegistration = update.requiredForRegistration,
        )
        writeCatalog(currentCatalog.copy(documents = currentCatalog.documents.map {
            if (it.key == key) updatedDocument else it
        }))
        LocalizedDocument(updatedDocument, updatedTranslation)
    }

    fun hasDocument(key: String): Boolean = lock.read {
        catalog().documents.any { document -> document.key == key }
    }

    fun requireAcceptedRegistrationDocuments(acceptedKeys: Set<String>) {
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

    private fun localizedDocument(document: Document, language: String): LocalizedDocument? {
        val translation = document.translations.firstOrNull { it.language == language } ?: return null
        return LocalizedDocument(document, translation)
    }

    private fun requireSupportedLanguage(language: String) {
        require(language in SUPPORTED_LANGUAGES) { "Unsupported legal document language: $language" }
    }

    private fun requireTranslation(document: Document, language: String): Translation =
        document.translations.firstOrNull { it.language == language }
            ?: throw IllegalArgumentException("Unsupported legal document language: $language")

    private fun contentOf(document: LocalizedDocument): String =
        Files.readString(documentPath(document.translation), StandardCharsets.UTF_8)

    fun content(key: String, language: String): String = lock.read {
        requireSupportedLanguage(language)
        val document = catalog().documents.firstOrNull { it.key == key }
            ?: throw IllegalArgumentException("Unknown legal document: $key")
        contentOf(LocalizedDocument(document, requireTranslation(document, language)))
    }

    private fun documentPath(translation: Translation): Path {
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
        val documents: List<Document> = emptyList(),
    )

    data class Document(
        val key: String,
        val translations: List<Translation> = emptyList(),
        val requiredForRegistration: Boolean = false,
    )

    data class Translation(
        val language: String,
        val title: String,
        val summary: String = "",
        val fileName: String,
        val template: String,
        val published: Boolean = false,
    )

    data class DocumentUpdate(
        val title: String,
        val summary: String,
        val content: String,
        val published: Boolean,
        val requiredForRegistration: Boolean,
    )

    data class DocumentContent(
        val document: LocalizedDocument,
        val content: String,
    )

    data class LocalizedDocument(
        val document: Document,
        val translation: Translation,
    )

    companion object {
        private const val CATALOG_FILE_NAME = "catalog.json"
        private const val DEFAULT_CATALOG_RESOURCE = "legal/catalog.json"
        private const val PUBLICATION_PLACEHOLDER = "[TO BE COMPLETED BEFORE PUBLICATION]"
        private val SUPPORTED_LANGUAGES = setOf("zh-Hans", "en")
    }
}
