package fr.scodocprime.app.edt

private object FixtureAnchor

fun fixture(name: String): String = FixtureAnchor::class.java.getResource("/edt/$name")!!.readText()
