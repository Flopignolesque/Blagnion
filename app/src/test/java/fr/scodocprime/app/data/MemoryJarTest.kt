package fr.scodocprime.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MemoryJarTest {
    @Test fun cookiesStayOnTheirSite() {
        val jar = MemoryJar()
        jar.store("https://mail.univ-tlse2.fr/service/preauth", listOf("ZM_AUTH_TOKEN=abc; Path=/; Secure; HttpOnly"))
        assertEquals("ZM_AUTH_TOKEN=abc", jar.header("https://mail.univ-tlse2.fr/home/~/inbox"))
        assertNull(jar.header("https://evil.example/"))
        assertNull(jar.header("http://mail.univ-tlse2.fr/"))
        assertNull(MemoryJar().header("https://mail.univ-tlse2.fr/"))
    }
}
