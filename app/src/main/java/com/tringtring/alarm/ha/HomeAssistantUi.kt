package com.tringtring.alarm.ha

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tringtring.alarm.data.HomeAssistantConfig
import com.tringtring.alarm.data.LightSettings

// STUB(Agent D — Home Assistant): instellingenkaart voor URL + token + verbinding testen.
@Composable
fun HomeAssistantSettingsCard(
    config: HomeAssistantConfig,
    onConfigChange: (HomeAssistantConfig) -> Unit,
    modifier: Modifier = Modifier,
) {}

// STUB(Agent D — Home Assistant): lampkeuze + felheid + vertraging + fade-duur.
@Composable
fun LightSettingsEditor(
    settings: LightSettings,
    haConfig: HomeAssistantConfig,
    onChange: (LightSettings) -> Unit,
    modifier: Modifier = Modifier,
) {}
