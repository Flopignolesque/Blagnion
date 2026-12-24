package fr.scodocprime.app.ui

import androidx.lifecycle.ViewModelProvider

fun freshViewModels() {
    val factory = ViewModelProvider.AndroidViewModelFactory::class.java
    factory.declaredFields.filter { it.type == factory }.forEach {
        it.isAccessible = true
        it.set(null, null)
    }
}
