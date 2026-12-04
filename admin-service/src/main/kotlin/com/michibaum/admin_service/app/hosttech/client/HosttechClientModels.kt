package com.michibaum.admin_service.app.hosttech.client

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

@JsonIgnoreProperties(ignoreUnknown = true)
data class HosttechZonesResponse(
    val data: List<HosttechZone> = emptyList()
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class HosttechZone(
    val id: Int? = null,
    val name: String? = null,
    val email: String? = null,
    val ttl: Int? = null,
    val nameserver: String? = null,
    val dnssec: Boolean? = null,
    @param:JsonProperty("dnssec_email")
    @get:JsonProperty("dnssec_email")
    val dnssecEmail: String? = null
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class HosttechRecordsResponse(
    val data: List<HosttechRecord> = emptyList()
)

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.EXISTING_PROPERTY,
    property = "type",
    visible = true,
    defaultImpl = HosttechRecord.Unknown::class
)
@JsonSubTypes(
    JsonSubTypes.Type(value = HosttechRecord.A::class, name = "A"),
    JsonSubTypes.Type(value = HosttechRecord.AAAA::class, name = "AAAA"),
    JsonSubTypes.Type(value = HosttechRecord.CAA::class, name = "CAA"),
    JsonSubTypes.Type(value = HosttechRecord.CNAME::class, name = "CNAME"),
    JsonSubTypes.Type(value = HosttechRecord.MX::class, name = "MX"),
    JsonSubTypes.Type(value = HosttechRecord.NS::class, name = "NS"),
    JsonSubTypes.Type(value = HosttechRecord.PTR::class, name = "PTR"),
    JsonSubTypes.Type(value = HosttechRecord.SRV::class, name = "SRV"),
    JsonSubTypes.Type(value = HosttechRecord.TXT::class, name = "TXT"),
    JsonSubTypes.Type(value = HosttechRecord.TLSA::class, name = "TLSA")
)
sealed interface HosttechRecord {
    val id: Int?
    val type: String?
    val ttl: Int?
    val comment: String?

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class A(
        override val id: Int? = null,
        override val type: String? = "A",
        val name: String? = null,
        val ipv4: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class AAAA(
        override val id: Int? = null,
        override val type: String? = "AAAA",
        val name: String? = null,
        val ipv6: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class CAA(
        override val id: Int? = null,
        override val type: String? = "CAA",
        val name: String? = null,
        val flag: String? = null,
        val tag: String? = null,
        val value: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class CNAME(
        override val id: Int? = null,
        override val type: String? = "CNAME",
        val name: String? = null,
        val cname: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class MX(
        override val id: Int? = null,
        override val type: String? = "MX",
        val ownername: String? = null,
        val name: String? = null,
        val pref: Int? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class NS(
        override val id: Int? = null,
        override val type: String? = "NS",
        val ownername: String? = null,
        val targetname: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class PTR(
        override val id: Int? = null,
        override val type: String? = "PTR",
        val origin: String? = null,
        val name: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class SRV(
        override val id: Int? = null,
        override val type: String? = "SRV",
        val service: String? = null,
        val priority: Int? = null,
        val weight: Int? = null,
        val port: Int? = null,
        val target: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class TXT(
        override val id: Int? = null,
        override val type: String? = "TXT",
        val name: String? = null,
        val text: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class TLSA(
        override val id: Int? = null,
        override val type: String? = "TLSA",
        val name: String? = null,
        val text: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Unknown(
        override val id: Int? = null,
        override val type: String? = null,
        override val ttl: Int? = null,
        override val comment: String? = null
    ) : HosttechRecord
}
