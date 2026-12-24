package fr.scodocprime.app.data

import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

open class ClearError(msg: String) : IOException(msg)

fun netMessage(e: Throwable): String = when (e) {
    is ClearError -> e.message ?: "erreur inattendue"
    is UnknownHostException -> "pas d'accès à internet"
    is SocketTimeoutException -> "le serveur met trop de temps à répondre"
    is ConnectException, is NoRouteToHostException -> "le serveur est injoignable"
    is SSLException -> "connexion sécurisée impossible"
    is SocketException -> "connexion interrompue"
    is IOException -> "erreur réseau"
    else -> "erreur inattendue"
}
