package io.github.bholeykabhakt.apksrot.ui

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object SearchRoute

@Serializable
data class DetailsRoute(val packageName: String)

@Serializable
data class DeveloperRoute(val name: String)

@Serializable
data object ChooseAppsRoute

@Serializable
data object SettingsRoute
