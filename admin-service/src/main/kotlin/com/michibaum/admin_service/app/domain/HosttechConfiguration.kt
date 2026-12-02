package com.michibaum.admin_service.app.domain

import com.fasterxml.jackson.core.JsonParser
import com.fasterxml.jackson.databind.DeserializationContext
import com.fasterxml.jackson.databind.JsonMappingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.annotation.JsonDeserialize
import com.fasterxml.jackson.databind.deser.std.StdDeserializer
import com.michibaum.admin_service.app.domain.api.*
import com.michibaum.admin_service.app.domain.model.*
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Duration

@Configuration
@EnableConfigurationProperties(HosttechTokenStoreProperties::class)
class HosttechConfiguration {

    companion object {
        val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)
        val DEFAULT_READ_TIMEOUT: Duration = Duration.ofSeconds(30)
        const val DEFAULT_BASE_URI: String = "https://api.ns1.hosttech.eu"
    }

    @JsonDeserialize(using = HosttechRecordDeserializer::class)
    private interface RecordDeserializationMixIn

    internal class HosttechRecordDeserializer : StdDeserializer<Record>(Record::class.java) {
        override fun deserialize(jp: JsonParser, ctxt: DeserializationContext): Record {
            val codec = jp.codec
            val tree: JsonNode = codec.readTree(jp)
            val recordType = tree.get("type")?.takeIf { !it.isNull }?.asText()
                ?: throw JsonMappingException.from(jp, "Missing 'type' discriminator field on Hosttech DNS Record")

            val targetClass = when (recordType) {
                "A" -> ARecord::class.java
                "AAAA" -> AAAARecord::class.java
                "CAA" -> CAARecord::class.java
                "CNAME" -> CNAMERecord::class.java
                "MX" -> MXRecord::class.java
                "NS" -> NSRecord::class.java
                "PTR" -> PTRRecord::class.java
                "SRV" -> SRVRecord::class.java
                "TXT" -> TXTRecord::class.java
                "TLSA" -> TLSARecord::class.java
                else -> throw JsonMappingException.from(jp, "Unsupported Hosttech DNS Record type: '$recordType'")
            }

            val instance = codec.treeToValue(tree, targetClass)
            return Record().apply {
                actualInstance = instance
            }
        }
    }

    @Bean
    fun hosttechApiClient(
        @org.springframework.beans.factory.annotation.Value("\${hosttech.api.base-uri:$DEFAULT_BASE_URI}")
        baseUri: String = DEFAULT_BASE_URI
    ): ApiClient {
        val mapper = ApiClient.createDefaultObjectMapper().apply {
            enable(com.fasterxml.jackson.databind.DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
            addMixIn(Record::class.java, RecordDeserializationMixIn::class.java)
        }
        val client = ApiClient()
        client.setObjectMapper(mapper)
        client.updateBaseUri(baseUri)
        client.setConnectTimeout(DEFAULT_CONNECT_TIMEOUT)
        client.setReadTimeout(DEFAULT_READ_TIMEOUT)
        client.setRequestInterceptor { builder ->
            HosttechAuthContext.getToken()?.let { token ->
                builder.header("Authorization", "Bearer $token")
            }
        }
        return client
    }

    @Bean
    fun zonesApi(hosttechApiClient: ApiClient): ZonesApi =
        ZonesApi(hosttechApiClient)

    @Bean
    fun recordsApi(hosttechApiClient: ApiClient): RecordsApi =
        RecordsApi(hosttechApiClient)

    @Bean
    fun tokensApi(hosttechApiClient: ApiClient): TokensApi =
        TokensApi(hosttechApiClient)

    @Bean
    fun toolsApi(hosttechApiClient: ApiClient): ToolsApi =
        ToolsApi(hosttechApiClient)

    @Bean
    fun usersApi(hosttechApiClient: ApiClient): UsersApi =
        UsersApi(hosttechApiClient)

    @Bean
    fun nameserversetsApi(hosttechApiClient: ApiClient): NameserversetsApi =
        NameserversetsApi(hosttechApiClient)

}
