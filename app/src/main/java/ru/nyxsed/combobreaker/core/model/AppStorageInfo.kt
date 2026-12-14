package ru.nyxsed.combobreaker.core.model

/** How much space the app keeps on the device: card images cache and the local database. */
data class AppStorageInfo(
    val cardImagesBytes: Long,
    val databaseBytes: Long,
)
