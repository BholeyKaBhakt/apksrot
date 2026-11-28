package io.github.bholeykabhakt.apksrot.ui

import kotlinx.serialization.Serializable

@Serializable
data object SearchRoute

@Serializable
data class DetailsRoute(val packageName: String)
