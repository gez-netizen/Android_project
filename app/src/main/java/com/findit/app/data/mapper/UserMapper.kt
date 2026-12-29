package com.findit.app.data.mapper

import com.findit.app.data.local.entity.UserEntity
import com.findit.app.domain.model.User
import com.findit.app.domain.repository.UserCredentials

fun UserEntity.toDomain(): User {
    return User(
        id = id,
        fullName = fullName,
        email = email,
        isGuest = false,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
    )
}

fun UserEntity.toCredentials(): UserCredentials {
    return UserCredentials(
        user = toDomain(),
        passwordHash = passwordHash,
    )
}

fun User.toEntity(passwordHash: String): UserEntity {
    return UserEntity(
        id = id,
        fullName = fullName,
        email = email,
        passwordHash = passwordHash,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
    )
}
