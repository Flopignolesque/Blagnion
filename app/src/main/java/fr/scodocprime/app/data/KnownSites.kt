package fr.scodocprime.app.data

import java.net.URI

object KnownSites {
    const val IUT_CAS = "authc.univ-toulouse.fr"
    private val UNIVERSITY = listOf("univ-tlse2.fr", "univ-toulouse.fr", "partage.renater.fr")
    val LOGIN_PAGES = setOf(IUT_CAS, "cas.univ-tlse2.fr", "auth.argus.univ-tlse2.fr", "iris.univ-tlse2.fr", "mail.univ-tlse2.fr")

    fun host(u: String?): String = runCatching { URI(u ?: "").host?.lowercase() }.getOrNull().orEmpty()

    fun isUniversity(host: String): Boolean = UNIVERSITY.any { host == it || host.endsWith(".$it") }

    fun isIut(base: String): Boolean = host(base) == host(DEFAULT_URL)

    fun defaultCas(base: String): String? = if (isIut(base)) IUT_CAS else null

    fun mayBeCas(base: String, host: String): Boolean =
        host.isNotEmpty() && host != host(base) && (!isIut(base) || isUniversity(host))
}
