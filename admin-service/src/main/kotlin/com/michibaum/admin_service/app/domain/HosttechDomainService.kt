package com.michibaum.admin_service.app.domain

import com.michibaum.admin_service.app.domain.api.*
import com.michibaum.admin_service.app.domain.model.TXTRecord
import com.michibaum.admin_service.app.domain.model.ZoneWithoutRecords
import org.springframework.stereotype.Service

@Service
class HosttechDomainService(
    private val zonesApi: ZonesApi,
    private val recordsApi: RecordsApi,
    private val tokensApi: TokensApi,
    private val toolsApi: ToolsApi,
    private val usersApi: UsersApi,
    private val nameserversetsApi: NameserversetsApi,
    private val tokenStore: HosttechTokenStore
) {
    companion object {
        private const val ZONES_PAGE_SIZE = 100
        private const val MAX_ZONE_PAGES = 50
    }

    fun verifyAndSaveToken(userId: String, rawToken: String) {
        val normalized = tokenStore.validateFormat(rawToken)
        try {
            HosttechAuthContext.withToken(normalized) {
                usersApi.apiUserV1MeGet()
            }
        } catch (ex: ApiException) {
            if (ex.code == 401 || ex.code == 403) {
                throw InvalidHosttechTokenException("Hosttech rejected the provided API token.")
            }
            throw UpstreamHosttechException("Failed to verify token with Hosttech API (status ${ex.code}).")
        }
        tokenStore.save(userId, normalized)
    }

    fun getAllZonesForUser(userId: String): List<ZoneWithoutRecords> {
        val token = tokenStore.requireDecryptedToken(userId)
        return executeWithUserToken(userId) {
            getAllZones(token)
        }
    }

    fun removeAllAcmeChallengeRecordsForUser(userId: String) {
        val token = tokenStore.requireDecryptedToken(userId)
        executeWithUserToken(userId) {
            removeAllAcmeChallengeRecords(token)
        }
    }

    fun getAllZones(token: String): List<ZoneWithoutRecords> {
        return HosttechAuthContext.withToken(token) {
            val allZones = mutableListOf<ZoneWithoutRecords>()
            var offset = 0
            var page = 0
            while (page < MAX_ZONE_PAGES) {
                val batch = zonesApi.apiUserV1ZonesGet("*", ZONES_PAGE_SIZE, offset).data.orEmpty()
                allZones.addAll(batch)
                if (batch.size < ZONES_PAGE_SIZE) {
                    break
                }
                offset += ZONES_PAGE_SIZE
                page++
            }
            allZones
        }
    }

    fun removeAllAcmeChallengeRecords(token: String) {
        HosttechAuthContext.withToken(token) {
            val zones = getAllZones(token)

            zones.forEach { zone ->
                val zoneId = zone.id?.toString() ?: return@forEach
                val records = recordsApi.apiUserV1ZonesZoneIdRecordsGet(zoneId, "TXT")

                records.data.orEmpty().forEach { record ->
                    val txtRecord = record.actualInstance
                    if (txtRecord is TXTRecord && isAcmeChallengeRecordName(txtRecord.name)) {
                        val recordId = txtRecord.id ?: return@forEach
                        recordsApi.apiUserV1ZonesZoneIdRecordsRecordIdDelete(zoneId, recordId)
                    }
                }
            }
        }
    }

    private fun <T> executeWithUserToken(userId: String, block: () -> T): T {
        try {
            return block()
        } catch (ex: ApiException) {
            if (ex.code == 401 || ex.code == 403) {
                tokenStore.remove(userId)
                throw InvalidHosttechTokenException("Stored Hosttech API token was rejected or revoked by Hosttech.")
            }
            throw UpstreamHosttechException("Hosttech API request failed (status ${ex.code}).")
        }
    }

    private fun isAcmeChallengeRecordName(name: String?): Boolean {
        val normalized = name?.lowercase() ?: return false
        return normalized == "_acme-challenge" || normalized.startsWith("_acme-challenge.")
    }
}
