package fr.scodocprime.app.data

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

fun netMessage(e: Throwable): String = when (e) {
    is UnknownHostException -> "pas d'accès à internet"
    is SocketTimeoutException -> "le serveur met trop de temps à répondre"
    is ConnectException, is NoRouteToHostException -> "le serveur est injoignable"
    is SSLException -> "connexion sécurisée impossible"
    is SocketException -> "connexion interrompue"
    else -> e.message ?: "erreur réseau"
}
