package com.lilbean.keychain.ui

import androidx.compose.runtime.Composable

/**
 * Release build: zero debug simulator UI or fake data.
 */
@Composable
fun DebugDeveloperCard(@Suppress("UNUSED_PARAMETER") onEnableSimulated: () -> Unit) = Unit

@Composable
fun SimulatedDebugBanner(@Suppress("UNUSED_PARAMETER") visible: Boolean) = Unit
