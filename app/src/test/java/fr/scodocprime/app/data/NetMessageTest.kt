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
        assertEquals("trop de redirections", netMessage(ClearError("trop de redirections")))
        assertEquals("ScoDoc ne répond pas (erreur 502)", netMessage(ServerDownException("ScoDoc ne répond pas (erreur 502)")))
    }

    @Test fun rawEnglishMessagesAreNeverShown() {
        assertEquals("erreur réseau", netMessage(IOException("unexpected end of stream on com.android.okhttp.Address")))
        assertEquals("erreur inattendue", netMessage(IllegalStateException("closed")))
    }
}
