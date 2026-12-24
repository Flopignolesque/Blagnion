package fr.scodocprime.app.data

object Session {
    @Volatile var epoch = 0
        private set

    @Synchronized
    fun end() {
        epoch++
    }
}
