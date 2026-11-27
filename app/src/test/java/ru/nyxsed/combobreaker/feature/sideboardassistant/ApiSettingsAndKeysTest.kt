package ru.nyxsed.combobreaker.feature.sideboardassistant

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.repository.PreferencesAiSettingsRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.security.EncryptedApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.security.KeyCipher
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.OutputPreference
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.OutputMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.Support
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.AiProviderAccessUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiTargetRules
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LLMProviders
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AiSettingsData
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AiSettingsMessage
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.AiSettingsViewModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.ConnectionCheck
import ru.nyxsed.combobreaker.testutil.FakeAiSettingsRepository
import ru.nyxsed.combobreaker.testutil.FakeApiKeyStore
import ru.nyxsed.combobreaker.testutil.FakeLlmProvider
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule
import java.io.File
import java.security.GeneralSecurityException

class ApiSettingsAndKeysTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    /** Stands for the Android Keystore, which a JVM does not have: reversible, bound to the data. */
    private class TestCipher : KeyCipher {
        override fun encrypt(plain: ByteArray, associatedData: ByteArray): ByteArray =
            byteArrayOf(associatedData.sum().toByte()) + plain.map { (it.toInt() xor 0x5A).toByte() }

        override fun decrypt(encrypted: ByteArray, associatedData: ByteArray): ByteArray {
            if (encrypted.first() != associatedData.sum().toByte()) throw GeneralSecurityException("other data")
            return encrypted.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        }
    }

    private fun keyStore(directory: File) = EncryptedApiKeyStore({ directory }, TestCipher())

    @Test
    fun `keys are stored only encrypted, replaced and deleted`() = runBlocking {
        val directory = folder.newFolder()
        val store = keyStore(directory)
        assertEquals(emptySet<AIProviderType>(), store.storedKeys.first())

        assertTrue(store.save(AIProviderType.GEMINI, ApiKey("plain-secret-1")))
        assertTrue(store.save(AIProviderType.GEMINI, ApiKey("plain-secret-2")))

        assertEquals(setOf(AIProviderType.GEMINI), store.storedKeys.first())
        assertEquals(ApiKey("plain-secret-2"), store.get(AIProviderType.GEMINI))
        assertNull(store.get(AIProviderType.OPENROUTER))
        val files = directory.walk().filter { it.isFile }.toList()
        assertEquals(1, files.size)
        assertFalse("plain-secret" in files.single().readText())
        // A new instance, as after a restart.
        assertEquals(ApiKey("plain-secret-2"), keyStore(directory).get(AIProviderType.GEMINI))

        // A file moved to another provider cannot be read as its key.
        files.single().copyTo(File(files.single().parentFile, "openrouter.key"))
        assertNull(keyStore(directory).get(AIProviderType.OPENROUTER))

        store.delete(AIProviderType.GEMINI)
        store.delete(AIProviderType.OPENROUTER)
        assertEquals(emptySet<AIProviderType>(), store.storedKeys.first())
        assertTrue(directory.walk().none { it.isFile })
    }

    @Test
    fun `a cipher that fails stores nothing`() = runBlocking {
        val broken = object : KeyCipher {
            override fun encrypt(plain: ByteArray, associatedData: ByteArray) = throw IllegalStateException("no keystore")
            override fun decrypt(encrypted: ByteArray, associatedData: ByteArray) = throw IllegalStateException()
        }
        val directory = folder.newFolder()
        val store = EncryptedApiKeyStore({ directory }, broken)

        assertFalse(store.save(AIProviderType.GEMINI, ApiKey("x")))
        assertNull(store.get(AIProviderType.GEMINI))
        assertTrue(directory.walk().none { it.isFile })
    }

    @Test
    fun `settings are off by default, survive a restart and ignore a broken value`() = runBlocking {
        val dataStore = InMemoryPreferences()
        val repository = PreferencesAiSettingsRepository(dataStore)
        assertEquals(AIProviderSettings(), repository.settings.first())
        assertFalse(repository.settings.first().isApiAllowed)

        val chosen = AIProviderSettings(
            isApiAllowed = true,
            provider = AIProviderType.OPENROUTER,
            models = mapOf(AIProviderType.OPENROUTER to LLMModel("v/m", structuredOutput = Support.NO)),
            outputPreference = OutputPreference.JSON_ONLY,
            temperature = 0.5,
        )
        repository.update { chosen }
        assertEquals(chosen, repository.settings.first())

        dataStore.edit { it[stringPreferencesKey("ai_provider_settings")] = "{broken" }
        assertEquals(AIProviderSettings(), repository.settings.first())
    }

    /** A file-backed DataStore cannot replace its file in a JVM on Windows. */
    private class InMemoryPreferences : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    @Test
    fun `a request needs the permission, a provider, a key and a model`() {
        val keys = setOf(AIProviderType.GEMINI)
        val base = AIProviderSettings(
            isApiAllowed = true,
            provider = AIProviderType.GEMINI,
            models = mapOf(AIProviderType.GEMINI to LLMModel("m")),
        )
        fun problem(settings: AIProviderSettings, stored: Set<AIProviderType> = keys) =
            ApiTargetRules.target(settings, stored).problem

        assertNull(problem(base))
        assertEquals(LLMError.ApiDisabled, problem(base.copy(isApiAllowed = false)))
        assertEquals(LLMError.NoProvider, problem(base.copy(provider = null)))
        assertEquals(LLMError.MissingKey, problem(base, emptySet()))
        assertEquals(LLMError.NoModel, problem(base.copy(models = emptyMap())))
        // The web search needs the permission and a model that does not rule it out.
        assertFalse(ApiTargetRules.target(base, keys).canSearchWeb)
        assertTrue(ApiTargetRules.target(base.copy(isWebSearchAllowed = true), keys).canSearchWeb)
        val noSearch = mapOf(AIProviderType.GEMINI to LLMModel("m", webSearch = Support.NO))
        assertFalse(ApiTargetRules.target(base.copy(isWebSearchAllowed = true, models = noSearch), keys).canSearchWeb)
    }

    @Test
    fun `the answer format is the strictest one allowed and not ruled out`() {
        val unknown = LLMModel("m")
        val jsonOnly = LLMModel("m", structuredOutput = Support.NO, jsonMode = Support.YES)
        val neither = LLMModel("m", structuredOutput = Support.NO, jsonMode = Support.NO)

        assertEquals(OutputMode.JSON_SCHEMA, ApiTargetRules.outputMode(OutputPreference.AUTO, unknown))
        assertEquals(OutputMode.JSON, ApiTargetRules.outputMode(OutputPreference.AUTO, jsonOnly))
        assertEquals(OutputMode.TEXT, ApiTargetRules.outputMode(OutputPreference.AUTO, neither))
        assertEquals(OutputMode.JSON, ApiTargetRules.outputMode(OutputPreference.JSON_ONLY, unknown))
        assertEquals(OutputMode.TEXT, ApiTargetRules.outputMode(OutputPreference.JSON_ONLY, neither))
        assertEquals(OutputMode.TEXT, ApiTargetRules.outputMode(OutputPreference.PROMPT_ONLY, unknown))
    }

    @Test
    fun `the settings screen saves keys, checks them and chooses models`() = runBlocking {
        val repository = FakeAiSettingsRepository()
        val keys = FakeApiKeyStore()
        val provider = FakeLlmProvider()
        val viewModel = AiSettingsViewModel(
            repository,
            keys,
            AiProviderAccessUseCase(keys, LLMProviders(listOf(provider))),
        )
        val scope = CoroutineScope(Dispatchers.Unconfined)
        viewModel.uiState.launchIn(scope)
        fun data() = (viewModel.uiState.value.data as UiState.Success<AiSettingsData>).data
        assertEquals(listOf(AIProviderType.GEMINI), viewModel.uiState.value.providers)

        viewModel.onProviderChange(AIProviderType.GEMINI)
        viewModel.onKeySave("  secret  ")
        assertTrue(data().hasKey)
        assertEquals(ApiKey("secret"), keys.get(AIProviderType.GEMINI))
        assertFalse("the state never carries the key", "secret" in viewModel.uiState.value.toString())

        provider.connection = LLMResult.Failure(LLMError.Unauthorized("no"))
        viewModel.onCheckConnection()
        assertEquals(ConnectionCheck.Failed(LLMError.Unauthorized("no")), viewModel.uiState.value.connection)

        // A new key makes the old result meaningless.
        viewModel.onKeySave("other")
        assertEquals(ConnectionCheck.NotChecked, viewModel.uiState.value.connection)

        provider.models = LLMResult.Success(listOf(LLMModel("a", contextLength = 10), LLMModel("b")))
        viewModel.onRefreshModels()
        assertEquals(listOf("a", "b"), viewModel.uiState.value.modelList.models.map { it.id })
        assertNull("no model is chosen for the user", data().settings.model)
        viewModel.onModelIdEntered(" a ")
        assertEquals(10, data().settings.model!!.contextLength)
        viewModel.onModelIdEntered("typed-by-hand")
        assertEquals("typed-by-hand", data().settings.model!!.id)

        viewModel.onMaxOutputTokensChange(5)
        assertEquals(AIProviderSettings.MIN_OUTPUT_TOKENS, data().settings.maxOutputTokens)

        viewModel.onKeyDelete()
        assertFalse(data().hasKey)
        keys.canSave = false
        viewModel.onKeySave("x")
        assertEquals(AiSettingsMessage.KEY_NOT_SAVED, viewModel.uiState.value.message)
        scope.cancel()
    }
}
