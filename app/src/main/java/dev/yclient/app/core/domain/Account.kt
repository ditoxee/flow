package dev.yclient.app.core.domain

/** Аккаунт пользователя: uid нужен для путей /users/{uid}/... */
data class Account(val uid: String, val login: String)
