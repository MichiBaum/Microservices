package com.michibaum.chess_service.database

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository
import java.util.*

@Repository
interface PersonRepository : JpaRepository<Person, UUID>, JpaSpecificationExecutor<Person> {
    @EntityGraph(value = "with-accounts")
    fun findByFirstnameContainingIgnoreCaseAndLastnameContainingIgnoreCase(firstname: String, lastname: String): Set<Person>

    @EntityGraph(value = "with-accounts")
    fun findByFirstnameContainingIgnoreCase(firstname: String): Set<Person>

    @EntityGraph(value = "with-accounts")
    fun findByLastnameContainingIgnoreCase(lastname: String): Set<Person>

    @Query("SELECT p FROM Person p LEFT JOIN FETCH p.accounts WHERE p.id = :id")
    fun findByIdEagerAccounts(id: UUID): Person?

    @Query("SELECT DISTINCT p FROM Person p LEFT JOIN FETCH p.accounts WHERE p.id IN :ids")
    fun findAllEagerAccountsByIdIn(ids: Collection<UUID>): List<Person>

    @Query("SELECT DISTINCT p FROM Person p LEFT JOIN FETCH p.accounts")
    fun findAllEagerAccounts(): List<Person>

    @Query("SELECT p.id FROM Person p ORDER BY p.id")
    fun findAllIds(): List<UUID>

    @Query("SELECT p.id FROM Person p ORDER BY p.id LIMIT :limit")
    fun findTopIds(limit: Int): List<UUID>
}