package fr.scodocprime.app.data

import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlin.test.Test
import kotlin.test.assertEquals

class NetMessageTest {
    @Test fun commonFailuresAreInFrench() {
        assertEquals("pas d'accès à internet", netMessage(UnknownHostException("Unable to resolve host")))
        assertEquals("le serveur met trop de temps à répondre", netMessage(SocketTimeoutException("timeout")))
        assertEquals("le serveur est injoignable", netMessage(ConnectException("Failed to connect")))
        assertEquals("connexion sécurisée impossible", netMessage(SSLHandshakeException("Chain validation failed")))
        assertEquals("connexion interrompue", netMessage(SocketException("Connection reset")))
    }

    @Test fun ourOwnMessagesAreKept() {
        assertEquals("Trop de redirections", netMessage(IOException("Trop de redirections")))
        assertEquals("erreur réseau", netMessage(IOException()))
    }
}
