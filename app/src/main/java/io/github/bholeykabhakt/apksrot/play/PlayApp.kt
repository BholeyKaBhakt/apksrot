package io.github.bholeykabhakt.apksrot.play

import com.aurora.gplayapi.model.App
import kotlinx.serialization.Serializable

/** What ApkSrot shows and stores about an app listed on Google Play. */
@Serializable
data class PlayApp(
    val packageName: String,
    val name: String,
    val developer: String = "",
    val iconUrl: String = "",
    val versionName: String = "",
    val versionCode: Long = 0,
    val size: Long = 0,
    val updatedOn: String = "",
    val changes: String = "",
    val shortDescription: String = "",
    val description: String = "",
    val downloads: String = "",
    val rating: String = "",
    val isFree: Boolean = true,
    val price: String = "",
    val offerType: Int = 0,
)

fun App.toPlayApp() = PlayApp(
    packageName = packageName,
    name = displayName.ifBlank { packageName },
    developer = developerName,
    iconUrl = iconArtwork.url,
    versionName = versionName,
    versionCode = versionCode,
    size = size,
    updatedOn = updatedOn,
    changes = changes,
    shortDescription = shortDescription,
    description = description,
    downloads = downloadString,
    rating = labeledRating,
    isFree = isFree,
    price = price,
    offerType = offerType,
)
