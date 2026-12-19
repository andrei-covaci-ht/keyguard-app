package com.artemchep.keyguard.feature.family

import com.artemchep.keyguard.common.io.bind
import com.artemchep.keyguard.common.model.AccountId
import com.artemchep.keyguard.common.service.database.vault.VaultDatabaseManager
import com.artemchep.keyguard.common.service.text.Base64Service
import com.artemchep.keyguard.provider.bitwarden.api.builder.bodyOrApiException
import com.artemchep.keyguard.provider.bitwarden.api.builder.buildApiUrl
import com.artemchep.keyguard.provider.bitwarden.api.builder.headers
import com.artemchep.keyguard.provider.bitwarden.api.builder.routeAttribute
import com.artemchep.keyguard.provider.bitwarden.repository.BitwardenTokenRepository
import com.artemchep.keyguard.provider.bitwarden.transport.BitwardenHttpClientProvider
import com.artemchep.keyguard.provider.bitwarden.usecase.util.withRefreshableAccessToken
import io.ktor.client.request.get
import io.ktor.client.request.header
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal class FamilyClient(
    private val tokens: BitwardenTokenRepository,
    private val base64: Base64Service,
    private val clients: BitwardenHttpClientProvider,
    private val json: Json,
    private val database: VaultDatabaseManager,
) {
    suspend fun load(accountId: AccountId): FamilyState {
        val user = requireNotNull(tokens.getById(accountId).bind())
        return withRefreshableAccessToken(base64, clients.client(user.env.back()), json, database, user) { latest ->
            val env = latest.env.back()
            val api = env.buildApiUrl()
            require(api.startsWith("https://"))
            val http = clients.client(env)
            suspend fun read(path: String) = http.get(api + path) {
                headers(env)
                header("Cache-Control", "no-store")
                header("Authorization", "Bearer " + requireNotNull(latest.token).accessToken)
                attributes.put(routeAttribute, "family-status")
            }.bodyOrApiException<JsonObject>()
            readFamilyState(::read)
        }
    }
}
