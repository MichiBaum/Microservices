package com.michibaum.authentication_service.app.authentication

import com.michibaum.usermanagement_library.UserDetailsDto
import com.michibaum.usermanagement_library.UsermanagementClient
import feign.FeignException
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Lazy
import org.springframework.stereotype.Component

sealed interface UserDetailsLookupResult {
    data class Found(val userDetails: UserDetailsDto) : UserDetailsLookupResult
    data object NotFound : UserDetailsLookupResult
    data object ServiceUnavailable : UserDetailsLookupResult
}

@Component
class UserDetailsResolver(
    @Lazy private val usermanagementClient: UsermanagementClient
) {

    companion object {
        private val logger = LoggerFactory.getLogger(UserDetailsResolver::class.java)
    }

    fun resolve(userId: String): UserDetailsLookupResult {
        return try {
            val dto = usermanagementClient.getUserDetailsById(userId)
            if (dto != null) {
                UserDetailsLookupResult.Found(dto)
            } else {
                UserDetailsLookupResult.NotFound
            }
        } catch (_: FeignException.NotFound) {
            logger.warn("User profile not found in usermanagement-service")
            UserDetailsLookupResult.NotFound
        } catch (ex: FeignException) {
            logger.error("Error communicating with usermanagement-service: ${ex.message}")
            UserDetailsLookupResult.ServiceUnavailable
        } catch (ex: Exception) {
            logger.error("Unexpected error retrieving user details: ${ex.message}")
            UserDetailsLookupResult.ServiceUnavailable
        }
    }
}
