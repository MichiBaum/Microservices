package com.michibaum.admin_service.app.hosttech

import com.michibaum.admin_service.app.hosttech.client.HosttechClient
import com.michibaum.admin_service.app.hosttech.client.HosttechClientProperties
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.client.RestClient

@Configuration
@EnableConfigurationProperties(HosttechTokenStoreProperties::class, HosttechClientProperties::class)
class HosttechConfiguration {

    @Bean
    fun hosttechClient(
        restClientBuilderProvider: ObjectProvider<RestClient.Builder>,
        properties: HosttechClientProperties
    ): HosttechClient {
        val builder = restClientBuilderProvider.getIfAvailable { RestClient.builder() }
        return HosttechClient(builder, properties)
    }
}
