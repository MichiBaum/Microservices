package com.michibaum.admin_service.app.hosttech.client

import com.michibaum.admin_service.app.hosttech.InvalidHosttechTokenException
import com.michibaum.admin_service.app.hosttech.UpstreamHosttechException
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import java.net.http.HttpClient

class HosttechClient(
    restClientBuilder: RestClient.Builder,
    val properties: HosttechClientProperties = HosttechClientProperties()
) {
    private val restClient: RestClient

    init {
        val httpClient = HttpClient.newBuilder()
            .connectTimeout(properties.connectTimeout)
            .build()
        val requestFactory = JdkClientHttpRequestFactory(httpClient).apply {
            setReadTimeout(properties.readTimeout)
        }
        restClient = restClientBuilder.clone()
            .baseUrl(properties.baseUri)
            .requestFactory(requestFactory)
            .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
            .build()
    }

    fun verifyToken(token: String) {
        try {
            restClient.get()
                .uri("/api/user/v1/me")
                .headers { it.setBearerAuth(token) }
                .retrieve()
                .toBodilessEntity()
        } catch (ex: RestClientResponseException) {
            val status = ex.statusCode.value()
            if (status == 401 || status == 403) {
                throw InvalidHosttechTokenException("Hosttech rejected the provided API token.", ex)
            }
            throw UpstreamHosttechException(
                message = "Failed to verify token with Hosttech API (status $status).",
                upstreamStatus = status,
                cause = ex
            )
        } catch (ex: RestClientException) {
            throw UpstreamHosttechException(
                message = "Failed to communicate with Hosttech API while verifying token.",
                upstreamStatus = null,
                cause = ex
            )
        }
    }

    fun getZonesPage(token: String, limit: Int, offset: Int): List<HosttechZone> {
        return executeRequest {
            restClient.get()
                .uri { builder ->
                    builder.path("/api/user/v1/zones")
                        .queryParam("limit", limit)
                        .queryParam("offset", offset)
                        .build()
                }
                .headers { it.setBearerAuth(token) }
                .retrieve()
                .body(HosttechZonesResponse::class.java)
                ?.data
                .orEmpty()
        }
    }

    fun getZoneRecords(token: String, zoneId: String, type: String? = null): List<HosttechRecord> {
        return executeRequest {
            restClient.get()
                .uri { builder ->
                    builder.path("/api/user/v1/zones/{zoneId}/records")
                    if (!type.isNullOrBlank()) {
                        builder.queryParam("type", type)
                    }
                    builder.build(zoneId)
                }
                .headers { it.setBearerAuth(token) }
                .retrieve()
                .body(HosttechRecordsResponse::class.java)
                ?.data
                .orEmpty()
        }
    }

    fun deleteZoneRecord(token: String, zoneId: String, recordId: Int): Boolean {
        return try {
            restClient.delete()
                .uri("/api/user/v1/zones/{zoneId}/records/{recordId}", zoneId, recordId)
                .headers { it.setBearerAuth(token) }
                .retrieve()
                .toBodilessEntity()
            true
        } catch (ex: RestClientResponseException) {
            val status = ex.statusCode.value()
            if (status == 404) {
                return false
            }
            throw translateResponseException(ex)
        } catch (ex: RestClientException) {
            throw UpstreamHosttechException(
                message = "Failed to communicate with Hosttech API.",
                upstreamStatus = null,
                cause = ex
            )
        }
    }

    private fun <T> executeRequest(block: () -> T): T {
        return try {
            block()
        } catch (ex: RestClientResponseException) {
            throw translateResponseException(ex)
        } catch (ex: RestClientException) {
            throw UpstreamHosttechException(
                message = "Failed to communicate with Hosttech API.",
                upstreamStatus = null,
                cause = ex
            )
        }
    }

    private fun translateResponseException(ex: RestClientResponseException): RuntimeException {
        val status = ex.statusCode.value()
        if (status == 401 || status == 403) {
            return InvalidHosttechTokenException(
                message = "Stored Hosttech API token was rejected or revoked by Hosttech.",
                cause = ex
            )
        }
        return UpstreamHosttechException(
            message = "Hosttech API request failed (status $status).",
            upstreamStatus = status,
            cause = ex
        )
    }
}
