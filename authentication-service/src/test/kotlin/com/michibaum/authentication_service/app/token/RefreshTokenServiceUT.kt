package com.michibaum.authentication_service.app.token

import com.auth0.jwt.algorithms.Algorithm
import com.michibaum.authentication_library.JwsWrapper
import com.michibaum.authentication_service.app.authentication.AuthenticationService
import com.michibaum.authentication_service.app.authentication.UserDetailsResolver
import com.michibaum.authentication_service.config.AuthenticationJwtProperties
import com.michibaum.authentication_service.database.RefreshTokenEntity
import com.michibaum.authentication_service.database.RefreshTokenRepository
import com.michibaum.authentication_service.database.UserCredentials
import com.michibaum.authentication_service.database.UserCredentialsRepository
import com.michibaum.usermanagement_library.UserDetailsDto
import com.michibaum.usermanagement_library.UsermanagementClient
import feign.FeignException
import feign.Request
import feign.RequestTemplate
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class RefreshTokenServiceUT {

    private val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val algorithm = Algorithm.RSA256(keyPair.public as RSAPublicKey, keyPair.private as RSAPrivateKey)
    private val jwtProperties = AuthenticationJwtProperties(
        accessTokenExpiration = Duration.ofMinutes(15),
        refreshTokenExpiration = Duration.ofDays(30),
        refreshReuseGracePeriod = Duration.ofSeconds(10)
    )
    private val authenticationService = AuthenticationService(keyPair, algorithm, jwtProperties)

    private lateinit var refreshTokenRepository: RefreshTokenRepository
    private lateinit var userCredentialsRepository: UserCredentialsRepository
    private lateinit var usermanagementClient: UsermanagementClient
    private var currentInstant: Instant = Instant.parse("2026-12-01T20:00:00Z")

    private lateinit var refreshTokenService: RefreshTokenService

    @BeforeEach
    fun setUp() {
        refreshTokenRepository = mockk()
        userCredentialsRepository = mockk()
        usermanagementClient = mockk()

        val clock = object : Clock() {
            override fun getZone(): ZoneOffset = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId): Clock = this
            override fun instant(): Instant = currentInstant
        }

        refreshTokenService = RefreshTokenService(
            authenticationService = authenticationService,
            refreshTokenRepository = refreshTokenRepository,
            userCredentialsRepository = userCredentialsRepository,
            userDetailsResolver = UserDetailsResolver(usermanagementClient),
            jwtProperties = jwtProperties,
            clock = clock
        )
    }

    @Test
    fun `should issue signed refresh token and persist sha256 hash`() {
        val savedSlot = slot<RefreshTokenEntity>()
        every { refreshTokenRepository.save(capture(savedSlot)) } answers { firstArg() }

        val rawToken = refreshTokenService.issueRefreshToken("user-1", "alice")

        assertNotEquals(rawToken, savedSlot.captured.tokenHash)
        assertEquals(64, savedSlot.captured.tokenHash.length)
        assertEquals(refreshTokenService.sha256Hex(rawToken), savedSlot.captured.tokenHash)
        assertEquals("user-1", savedSlot.captured.userId)
        assertEquals("alice", savedSlot.captured.username)
    }

    @Test
    fun `should rotate refresh token and mint fresh access token on valid refresh`() {
        val savedEntities = mutableListOf<RefreshTokenEntity>()
        every { refreshTokenRepository.save(any()) } answers {
            val entity = firstArg<RefreshTokenEntity>()
            savedEntities.removeIf { it.id == entity.id }
            savedEntities.add(entity)
            entity
        }

        val initialToken = refreshTokenService.issueRefreshToken("user-1", "alice")
        val initialEntity = savedEntities.first()

        every { refreshTokenRepository.findByIdForUpdate(initialEntity.id) } returns initialEntity
        every { userCredentialsRepository.findByUserId("user-1") } returns UserCredentials("user-1", "alice", "hash", enabled = true)
        every { usermanagementClient.getUserDetailsById("user-1") } returns UserDetailsDto("user-1", setOf("CHESS_SERVICE"))

        currentInstant = currentInstant.plusSeconds(60)
        val result = refreshTokenService.refresh(initialToken)

        val success = assertInstanceOf(RefreshResult.Success::class.java, result)
        assertEquals("alice", success.response.username)
        assertNotEquals(initialToken, success.response.refreshToken)
        assertNotNull(initialEntity.revokedAt)
        assertNotNull(initialEntity.replacedById)
        assertEquals(2, savedEntities.size)
        assertEquals(initialEntity.familyId, savedEntities.last().familyId)
    }

    @Test
    fun `should revoke entire token family when rotated token is replayed outside grace period`() {
        val savedSlot = slot<RefreshTokenEntity>()
        every { refreshTokenRepository.save(capture(savedSlot)) } answers { firstArg() }

        val rawToken = refreshTokenService.issueRefreshToken("user-1", "alice")
        val entity = savedSlot.captured.apply {
            revokedAt = LocalDateTime.ofInstant(currentInstant, ZoneOffset.UTC)
            replacedById = UUID.randomUUID()
        }

        every { refreshTokenRepository.findByIdForUpdate(entity.id) } returns entity
        every { refreshTokenRepository.revokeAllByFamilyId(entity.familyId, any()) } returns 1

        // Advance past 10s grace window
        currentInstant = currentInstant.plusSeconds(15)
        val result = refreshTokenService.refresh(rawToken)

        assertEquals(RefreshResult.Unauthorized, result)
        verify(exactly = 1) { refreshTokenRepository.revokeAllByFamilyId(entity.familyId, any()) }
    }

    @Test
    fun `should allow recovery across 3 concurrent tabs within 10s grace period with strictly monotonic iat_ms`() {
        val entities = mutableMapOf<UUID, RefreshTokenEntity>()
        every { refreshTokenRepository.save(any()) } answers {
            val e = firstArg<RefreshTokenEntity>()
            entities[e.id] = e
            e
        }
        every { refreshTokenRepository.findByIdForUpdate(any()) } answers { entities[firstArg()] }
        every { userCredentialsRepository.findByUserId("user-1") } returns UserCredentials("user-1", "alice", "hash", enabled = true)
        every { usermanagementClient.getUserDetailsById("user-1") } returns UserDetailsDto("user-1", setOf("CHESS_SERVICE"))

        val token1 = refreshTokenService.issueRefreshToken("user-1", "alice")
        currentInstant = currentInstant.plusSeconds(30)

        // Tab A rotates T1 -> T2
        val firstRefresh = assertInstanceOf(RefreshResult.Success::class.java, refreshTokenService.refresh(token1))
        // Tab B replays T1 in the exact same millisecond -> walks T1 -> T2 and rotates T2 -> T3
        val secondRefresh = assertInstanceOf(RefreshResult.Success::class.java, refreshTokenService.refresh(token1))
        // Tab C replays T1 200ms later (within 10s grace) -> walks T1 -> T2 -> T3 and rotates T3 -> T4
        currentInstant = currentInstant.plusMillis(200)
        val thirdRefresh = assertInstanceOf(RefreshResult.Success::class.java, refreshTokenService.refresh(token1))

        val iat1 = JwsWrapper(token1).getIssuedAtMillisOrNull()!!
        val iat2 = JwsWrapper(firstRefresh.response.refreshToken).getIssuedAtMillisOrNull()!!
        val iat3 = JwsWrapper(secondRefresh.response.refreshToken).getIssuedAtMillisOrNull()!!
        val iat4 = JwsWrapper(thirdRefresh.response.refreshToken).getIssuedAtMillisOrNull()!!

        assertTrue(iat1 < iat2, "Expected T2 iat_ms ($iat2) > T1 iat_ms ($iat1)")
        assertTrue(iat2 < iat3, "Expected T3 iat_ms ($iat3) > T2 iat_ms ($iat2) even in same clock millisecond")
        assertTrue(iat3 < iat4, "Expected T4 iat_ms ($iat4) > T3 iat_ms ($iat3)")
        verify(exactly = 0) { refreshTokenRepository.revokeAllByFamilyId(any(), any()) }
    }

    @Test
    fun `should return ServiceUnavailable without revoking token when usermanagement is unreachable`() {
        val savedSlot = slot<RefreshTokenEntity>()
        every { refreshTokenRepository.save(capture(savedSlot)) } answers { firstArg() }
        val rawToken = refreshTokenService.issueRefreshToken("user-1", "alice")
        val entity = savedSlot.captured

        every { refreshTokenRepository.findByIdForUpdate(entity.id) } returns entity
        every { userCredentialsRepository.findByUserId("user-1") } returns UserCredentials("user-1", "alice", "hash", enabled = true)
        val req = Request.create(Request.HttpMethod.GET, "/api/users/user-1", emptyMap(), null, RequestTemplate())
        every { usermanagementClient.getUserDetailsById("user-1") } throws FeignException.ServiceUnavailable("Down", req, null, emptyMap())

        val result = refreshTokenService.refresh(rawToken)

        assertEquals(RefreshResult.ServiceUnavailable, result)
        assertEquals(null, entity.revokedAt)
    }

    @Test
    fun `should revoke family on logout`() {
        val savedSlot = slot<RefreshTokenEntity>()
        every { refreshTokenRepository.save(capture(savedSlot)) } answers { firstArg() }
        val rawToken = refreshTokenService.issueRefreshToken("user-1", "alice")
        val entity = savedSlot.captured

        every { refreshTokenRepository.findById(entity.id) } returns Optional.of(entity)
        every { refreshTokenRepository.revokeAllByFamilyId(entity.familyId, any()) } returns 1

        refreshTokenService.logout(rawToken)

        verify(exactly = 1) { refreshTokenRepository.revokeAllByFamilyId(entity.familyId, any()) }
    }
}
