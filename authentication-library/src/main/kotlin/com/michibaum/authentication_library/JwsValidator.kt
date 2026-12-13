package com.michibaum.authentication_library

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.exceptions.*
import java.security.interfaces.RSAPublicKey

open class JwsValidator {
    open fun validate(token: String, publicKey: RSAPublicKey?): JwsValidationResult {
        try {
            if (publicKey == null)
                return JwsValidationMissing(Exception("Public Key is missing"))
            val algorithm = JwsAlgorithm.algorithm(publicKey)
            val verifier: JWTVerifier = JWT.require(algorithm)
                .withIssuer(JwtClaimConstants.ISSUER)
                .build()
            val verifiedJwt = verifier.verify(token)
            val tokenType = verifiedJwt.getClaim(JwtClaimConstants.TOKEN_TYPE_CLAIM).asString()
            if (tokenType == JwtClaimConstants.TOKEN_TYPE_REFRESH) {
                return JwsValidationFailed(JWTVerificationException("Refresh token cannot be used as an access token"))
            }
            return JwsValidationSuccess(verifiedJwt)
        } catch (ex: AlgorithmMismatchException) {
            return JwsValidationAlgorithmMismatch(ex)
        } catch (ex: SignatureVerificationException) {
            return JwsValidationSignatureVerification(ex)
        } catch (ex: TokenExpiredException){
            return JwsValidationTokenExpired(ex)
        } catch (ex: MissingClaimException) {
            return JwsValidationFailed(ex)
        } catch (ex: IncorrectClaimException) {
            return JwsValidationFailed(ex)
        } catch (ex: JWTVerificationException) {
            return JwsValidationFailed(ex)
        } catch (ex: Exception) {
            return JwsValidationFailed(ex)
        }
    }

}