package com.michibaum.admin_service.app.hosttech

import com.michibaum.admin_service.app.hosttech.client.HosttechClient
import com.michibaum.admin_service.app.hosttech.client.HosttechRecord
import com.michibaum.admin_service.app.hosttech.client.HosttechZone
import com.michibaum.admin_service.app.hosttech.dto.AcmeCleanupResultDto
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

@Service
class HosttechDomainService(
    private val hosttechClient: HosttechClient,
    private val tokenStore: HosttechTokenStore
) {
    private val logger = LoggerFactory.getLogger(HosttechDomainService::class.java)

    companion object {
        private const val ZONES_PAGE_SIZE = 100
        private const val MAX_ZONE_PAGES = 50
    }

    private data class ZoneCleanupOutcome(
        val zoneLabel: String,
        val deletedCount: Int,
        val failed: Boolean
    )

    fun verifyAndSaveToken(userId: String, rawToken: String) {
        val normalized = tokenStore.validateFormat(rawToken)
        hosttechClient.verifyToken(normalized)
        tokenStore.save(userId, normalized)
        logger.info("Saved verified Hosttech API token for userId={}", userId)
    }

    fun getAllZonesForUser(userId: String): List<HosttechZone> {
        val token = tokenStore.requireDecryptedToken(userId)
        return executeWithUserToken(userId) {
            getAllZones(token)
        }
    }

    fun removeAllAcmeChallengeRecordsForUser(userId: String): AcmeCleanupResultDto {
        val token = tokenStore.requireDecryptedToken(userId)
        return executeWithUserToken(userId) {
            removeAllAcmeChallengeRecords(token, userId)
        }
    }

    fun getAllZones(token: String): List<HosttechZone> {
        val allZones = mutableListOf<HosttechZone>()
        var offset = 0
        var page = 0
        while (page < MAX_ZONE_PAGES) {
            val batch = hosttechClient.getZonesPage(token, ZONES_PAGE_SIZE, offset)
            allZones.addAll(batch)
            if (batch.size < ZONES_PAGE_SIZE) {
                break
            }
            offset += ZONES_PAGE_SIZE
            page++
        }
        return allZones
    }

    fun removeAllAcmeChallengeRecords(token: String, userId: String? = null): AcmeCleanupResultDto {
        val zones = getAllZones(token)
        val scannableZones = zones.filter { it.id != null }
        if (scannableZones.isEmpty()) {
            logger.info(
                "Completed ACME challenge cleanup (userId={}, scannedZones=0, deletedRecords=0, failedZones=0)",
                userId ?: "direct"
            )
            return AcmeCleanupResultDto(scannedZones = 0, deletedRecords = 0, failedZones = emptyList())
        }

        val semaphore = Semaphore(hosttechClient.properties.maxConcurrency)
        val outcomes = Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            val futures = scannableZones.map { zone ->
                executor.submit<ZoneCleanupOutcome> {
                    semaphore.acquire()
                    try {
                        cleanupZoneAcmeRecords(token, zone, userId)
                    } finally {
                        semaphore.release()
                    }
                }
            }

            futures.map { future ->
                try {
                    future.get()
                } catch (ex: ExecutionException) {
                    futures.forEach { it.cancel(true) }
                    throw ex.cause ?: ex
                }
            }
        }

        val deletedRecords = outcomes.sumOf { it.deletedCount }
        val failedZones = outcomes.filter { it.failed }.map { it.zoneLabel }
        logger.info(
            "Completed ACME challenge cleanup (userId={}, scannedZones={}, deletedRecords={}, failedZones={})",
            userId ?: "direct",
            scannableZones.size,
            deletedRecords,
            failedZones.size
        )

        return AcmeCleanupResultDto(
            scannedZones = scannableZones.size,
            deletedRecords = deletedRecords,
            failedZones = failedZones
        )
    }

    private fun cleanupZoneAcmeRecords(
        token: String,
        zone: HosttechZone,
        userId: String?
    ): ZoneCleanupOutcome {
        val zoneId = zone.id.toString()
        val zoneLabel = zone.name?.takeIf { it.isNotBlank() } ?: zoneId
        var deletedInZone = 0

        return try {
            val records = hosttechClient.getZoneRecords(token, zoneId, "TXT")
            records.forEach { record ->
                if (record is HosttechRecord.TXT && isAcmeChallengeRecordName(record.name)) {
                    val recordId = record.id ?: return@forEach
                    val deleted = hosttechClient.deleteZoneRecord(token, zoneId, recordId)
                    if (deleted) {
                        deletedInZone++
                        logger.info(
                            "Deleted ACME challenge TXT record (userId={}, zone={}, recordId={}, name={})",
                            userId ?: "direct",
                            zoneLabel,
                            recordId,
                            record.name
                        )
                    }
                }
            }
            ZoneCleanupOutcome(zoneLabel = zoneLabel, deletedCount = deletedInZone, failed = false)
        } catch (ex: InvalidHosttechTokenException) {
            throw ex
        } catch (ex: UpstreamHosttechException) {
            logger.warn(
                "Failed ACME challenge cleanup for zone '{}' (zoneId={}, userId={}, upstreamStatus={})",
                zoneLabel,
                zoneId,
                userId ?: "direct",
                ex.upstreamStatus,
                ex
            )
            ZoneCleanupOutcome(zoneLabel = zoneLabel, deletedCount = deletedInZone, failed = true)
        } catch (ex: RuntimeException) {
            logger.warn(
                "Unexpected error during ACME challenge cleanup for zone '{}' (zoneId={}, userId={})",
                zoneLabel,
                zoneId,
                userId ?: "direct",
                ex
            )
            ZoneCleanupOutcome(zoneLabel = zoneLabel, deletedCount = deletedInZone, failed = true)
        }
    }

    private fun <T> executeWithUserToken(userId: String, block: () -> T): T {
        return try {
            block()
        } catch (ex: InvalidHosttechTokenException) {
            tokenStore.remove(userId)
            logger.warn("Evicted rejected or revoked Hosttech API token for userId={}", userId)
            throw ex
        }
    }

    private fun isAcmeChallengeRecordName(name: String?): Boolean {
        val normalized = name?.lowercase() ?: return false
        return normalized == "_acme-challenge" || normalized.startsWith("_acme-challenge.")
    }
}
