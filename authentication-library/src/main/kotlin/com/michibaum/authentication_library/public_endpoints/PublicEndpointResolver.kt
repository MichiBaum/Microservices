package com.michibaum.authentication_library.public_endpoints

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.type.filter.AnnotationTypeFilter
import org.springframework.web.bind.annotation.*
import java.lang.reflect.Method

/**
 * https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html
 */
class PublicEndpointResolver(
    private val publicAnnotation: Class<out Annotation>,
    private vararg val packageName: String
) { // TODO take into account that @RestController can have @RequestMapping

    private val logger: Logger = LoggerFactory.getLogger(PublicEndpointResolver::class.java)
    private val staticPublicEndpoints: ArrayList<PublicEndpointDetails> = ArrayList()

    fun addStaticPublicEndpoint(endpoint: PublicEndpointDetails){
        staticPublicEndpoints.add(endpoint)
    }

    fun addStaticPublicEndpoints(endpoints: List<PublicEndpointDetails>){
        staticPublicEndpoints.addAll(endpoints)
    }

    fun run(): List<PublicEndpointDetails> {
        val mappings = getAllRestController()
            .map { getMethodsAnnotatedWith(it) }
            .map { getMappingValue(it) }
            .flatten()

        val endpoints = staticPublicEndpoints + mappings

        logger.info("Found {} public endpoints", endpoints.size)
        for (endpoint in endpoints) {
            logger.info("Mapping: {} '{}' converted to: '{}'", endpoint.httpMethod, endpoint.rawPath, endpoint.path)
        }
        return endpoints
    }


    private fun getMethodsAnnotatedWith(type: Class<*>): List<Method> {
        logger.debug("Searching for methods annotated with {} in class: {}", publicAnnotation.name, type.name)
        val methods: Array<Method> = type.methods
        logger.debug("Found {} methods", methods.size)
        val annotatedMethods: MutableList<Method> = ArrayList(methods.size)
        for (method in methods) {
            if (!method.isBridge && AnnotatedElementUtils.hasAnnotation(method, publicAnnotation)) {
                annotatedMethods.add(method)
            }
        }
        logger.debug("Found {} annotated methods", annotatedMethods.size)
        return annotatedMethods
    }

    private fun getMappingValue(methods: List<Method>): List<PublicEndpointDetails> {
        return methods.map { getMappingValue(it) }
            .flatten()
            .toList()
    }

    private fun getMappingValue(method: Method): List<PublicEndpointDetails> {
        logger.debug("Searching for mapping annotation on method: {}", method.name)

        val patternType = AnnotatedElementUtils.findMergedAnnotation(method, PublicEndpoint::class.java)?.pattern
            ?: PublicPattern.ANT

        logger.debug("Using pattern type: {} for method: {}", patternType, method.name)

        val mappings = getEndpointsFromRequestMapping(method, patternType)
        logger.debug("Found mapping: {}", mappings)
        return mappings
    }

    private fun getEndpointsFromRequestMapping(
        method: Method,
        patternType: PublicPattern
    ): List<PublicEndpointDetails> {
        val requestMapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping::class.java)
            ?: return emptyList()
        val paths = requestMapping.path.takeIf { it.isNotEmpty() } ?: requestMapping.value
        val methods = requestMapping.method
        return paths.flatMap { path ->
            methods.map { reqMethod ->
                PublicEndpointDetails(path, reqMethod, patternType)
            }
        }
    }

    private fun getAllRestController(): List<Class<*>> {
        logger.debug("Searching for all RestController in packages: {}", packageName.joinToString(", "))
        val scanner = ClassPathScanningCandidateComponentProvider(false)
        scanner.addIncludeFilter(AnnotationTypeFilter(RestController::class.java))
        val beanDefinitions = packageName
            .map { scanner.findCandidateComponents(it) }
            .flatten()
            .filterNotNull()

        logger.debug("Found {} RestController", beanDefinitions.size)
        val classes = beanDefinitions.mapNotNull { Class.forName(it.beanClassName) }.toList()
        logger.debug("Resolved {} classes of RestController", classes.size)
        return classes
    }

}
