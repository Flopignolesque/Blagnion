package fr.scodocprime.app.data

class LoginGate {
    @Volatile var tries = 0
        private set
    private var failure: Exception? = null

    fun pass(seen: Int, always: Boolean = false, login: () -> Unit) {
        synchronized(this) {
            if (!always && tries != seen) {
                failure?.let { throw it }
                return
            }
            tries++
            failure = null
            try {
                login()
            } catch (e: Exception) {
                if (!always) failure = e
                throw e
            }
        }
    }
}
