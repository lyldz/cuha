package com.lyldz.cuha.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyldz.cuha.BuildConfig
import com.lyldz.cuha.R
import com.lyldz.cuha.data.CuhaSettings
import com.lyldz.cuha.data.PushSensitivity
import com.lyldz.cuha.data.ReleaseInfo
import com.lyldz.cuha.data.StrokeMode
import com.lyldz.cuha.physics.AimGuideLevel
import com.lyldz.cuha.physics.PhysicsProfile
import com.lyldz.cuha.physics.TableSize
import com.lyldz.cuha.render.TableTheme
import com.lyldz.cuha.rules.AiDifficulty
import com.lyldz.cuha.rules.PracticePreset

@Composable
fun ModeMenuOverlay(
    aiDifficulty: AiDifficulty,
    hasActiveGame: Boolean,
    onSelectAi: (AiDifficulty) -> Unit,
    onSelectTwoPlayer: () -> Unit,
    onSelectPractice: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050A09))
            .clickable(onClick = onDismiss)
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF50E1715))
                .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    BrandHeader()
                    Text(
                        text = stringResource(R.string.app_tagline),
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.settings_title), color = TextPrimary, fontSize = 12.sp)
                    }
                    if (hasActiveGame) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.resume_match), color = Color(0xFF4ADE80), fontSize = 12.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 8-Top AI Kartı + 3 Zorluk
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF14231F))
                    .border(1.dp, Color(0x30FFFFFF), RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Text(stringResource(R.string.mode_ai_title), color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.mode_ai_subtitle), color = TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AiDifficulty.EASY to R.string.ai_easy,
                        AiDifficulty.MEDIUM to R.string.ai_medium,
                        AiDifficulty.HARD to R.string.ai_hard
                    ).forEach { (diff, labelRes) ->
                        val active = diff == aiDifficulty
                        Button(
                            onClick = { onSelectAi(diff) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) Color(0xFFD4AF37) else Color(0xFF1E322C),
                                contentColor = if (active) Color(0xFF0A110F) else TextPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(labelRes), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ModeActionCard(
                    title = stringResource(R.string.mode_two_player_title),
                    subtitle = stringResource(R.string.mode_two_player_subtitle),
                    onClick = onSelectTwoPlayer,
                    modifier = Modifier.weight(1f)
                )
                ModeActionCard(
                    title = stringResource(R.string.mode_practice_title),
                    subtitle = stringResource(R.string.mode_practice_subtitle),
                    onClick = onSelectPractice,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BrandHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Adaptive launcher ikonu: 108dp tuvalin görünen 72dp'lik orta kısmı kırpılır.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colorResource(R.color.ic_launcher_background))
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.requiredSize(42.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.app_name),
            color = Color(0xFFD4AF37),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.alignByBaseline()
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "v${BuildConfig.VERSION_NAME}",
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alignByBaseline()
        )
    }
}

@Composable
private fun ModeActionCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF14231F))
            .border(1.dp, Color(0x30FFFFFF), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = TextSecondary, fontSize = 11.sp)
    }
}

@Composable
fun PracticePresetsOverlay(
    onSelectPreset: (PracticePreset) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB0050A09))
            .clickable(onClick = onDismiss)
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xF50E1715))
                .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                .clickable(enabled = false) {}
                .padding(18.dp)
        ) {
            Text(stringResource(R.string.presets_title), color = Color(0xFFD4AF37), fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            val items = listOf(
                PracticePreset.FULL_BREAK to R.string.preset_break,
                PracticePreset.DRAW_TEST to R.string.preset_draw,
                PracticePreset.FOLLOW_TEST to R.string.preset_follow,
                PracticePreset.MASSE_CURVE to R.string.preset_masse,
                PracticePreset.CUSHION_ENGLISH to R.string.preset_cushion
            )
            items.forEach { (preset, resId) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF162621))
                        .clickable { onSelectPreset(preset) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(stringResource(resId), color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.close), color = TextSecondary)
            }
        }
    }
}

@Composable
fun SettingsOverlay(
    settings: CuhaSettings,
    updateStatus: UpdateStatus,
    onSetTheme: (TableTheme) -> Unit,
    onSetTableSize: (TableSize) -> Unit,
    onSetPhysicsProfile: (PhysicsProfile) -> Unit,
    onSetStrokeMode: (StrokeMode) -> Unit,
    onSetSensitivity: (PushSensitivity) -> Unit,
    onSetAimGuide: (AimGuideLevel) -> Unit,
    onToggleCallPocket: (Boolean) -> Unit,
    onToggleLeftHanded: (Boolean) -> Unit,
    onToggleTelemetry: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050A09))
            .clickable(onClick = onDismiss)
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF50E1715))
                .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                .clickable(enabled = false) {}
                .padding(18.dp)
        ) {
            BrandHeader()
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.settings_title), color = Color(0xFFD4AF37), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.close), color = TextPrimary)
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp)
            ) {
                // Masa Teması
                SettingGroupLabel(stringResource(R.string.setting_theme))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple(TableTheme.CLASSIC_EMERALD, R.string.theme_emerald, Color(0xFF0E5832)),
                        Triple(TableTheme.TOURNAMENT_BLUE, R.string.theme_blue, Color(0xFF0F4974)),
                        Triple(TableTheme.BURGUNDY_EBONY, R.string.theme_burgundy, Color(0xFF60121D))
                    ).forEach { (theme, labelRes, swatch) ->
                        val active = settings.tableTheme == theme
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) Color(0xFF213831) else Color(0xFF14211D))
                                .border(1.dp, if (active) Color(0xFFD4AF37) else Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                                .clickable { onSetTheme(theme) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(swatch))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(labelRes), color = TextPrimary, fontSize = 11.sp)
                        }
                    }
                }

                // Masa Ölçeği
                SettingGroupLabel(stringResource(R.string.setting_table_size))
                OptionRow(
                    options = listOf(
                        TableSize.SEVEN_FT to stringResource(R.string.size_7ft),
                        TableSize.EIGHT_FT to stringResource(R.string.size_8ft),
                        TableSize.NINE_FT to stringResource(R.string.size_9ft)
                    ),
                    selected = settings.tableSize,
                    onSelect = onSetTableSize
                )

                // Fizik Profili
                SettingGroupLabel(stringResource(R.string.setting_physics))
                OptionRow(
                    options = listOf(
                        PhysicsProfile.SIMULATION to stringResource(R.string.physics_simulation),
                        PhysicsProfile.RELAXED to stringResource(R.string.physics_relaxed)
                    ),
                    selected = settings.physicsProfile,
                    onSelect = onSetPhysicsProfile
                )

                // Vuruş Modu & Hassasiyet
                SettingGroupLabel(stringResource(R.string.setting_stroke))
                OptionRow(
                    options = listOf(
                        StrokeMode.DYNAMIC_PUSH to stringResource(R.string.stroke_mode_push),
                        StrokeMode.CLASSIC_PULLBACK to stringResource(R.string.stroke_mode_pullback)
                    ),
                    selected = settings.strokeMode,
                    onSelect = onSetStrokeMode
                )

                SettingGroupLabel(stringResource(R.string.setting_sensitivity))
                OptionRow(
                    options = listOf(
                        PushSensitivity.LOW to stringResource(R.string.sens_low),
                        PushSensitivity.MEDIUM to stringResource(R.string.sens_medium),
                        PushSensitivity.HIGH to stringResource(R.string.sens_high)
                    ),
                    selected = settings.pushSensitivity,
                    onSelect = onSetSensitivity
                )

                // Nişan Rehberi
                SettingGroupLabel(stringResource(R.string.setting_aim_guide))
                OptionRow(
                    options = listOf(
                        AimGuideLevel.FULL to stringResource(R.string.guide_full),
                        AimGuideLevel.CLASSIC to stringResource(R.string.guide_classic),
                        AimGuideLevel.PRO to stringResource(R.string.guide_pro)
                    ),
                    selected = settings.aimGuideLevel,
                    onSelect = onSetAimGuide
                )

                // Anahtarlar
                SwitchSettingRow(stringResource(R.string.setting_call_pocket), settings.callPocketEnabled, onToggleCallPocket)
                SwitchSettingRow(stringResource(R.string.setting_left_handed), settings.leftHandedLayout, onToggleLeftHanded)
                SwitchSettingRow(stringResource(R.string.setting_telemetry), settings.showTelemetry, onToggleTelemetry)
                SwitchSettingRow(stringResource(R.string.setting_sound), settings.soundEnabled, onToggleSound)
                SwitchSettingRow(stringResource(R.string.setting_haptics), settings.hapticsEnabled, onToggleHaptics)

                // Güncelleyici
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF14211D))
                        .padding(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Çuha v${BuildConfig.VERSION_NAME}", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        val msg = when (updateStatus) {
                            UpdateStatus.Idle -> ""
                            UpdateStatus.Checking -> stringResource(R.string.update_checking)
                            UpdateStatus.UpToDate -> stringResource(R.string.update_up_to_date)
                            is UpdateStatus.Available -> stringResource(R.string.update_available, updateStatus.info.tag)
                            UpdateStatus.Downloading -> stringResource(R.string.update_checking)
                            is UpdateStatus.Error -> stringResource(R.string.update_error)
                        }
                        if (msg.isNotEmpty()) {
                            Text(msg, color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                    if (updateStatus is UpdateStatus.Available) {
                        Button(onClick = { onDownloadUpdate(updateStatus.info) }) {
                            Text(stringResource(R.string.update_download), fontSize = 12.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCheckUpdates,
                            enabled = updateStatus != UpdateStatus.Checking &&
                                updateStatus != UpdateStatus.Downloading
                        ) {
                            Text(stringResource(R.string.setting_update_check), color = TextPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingGroupLabel(text: String) {
    Text(text, color = Color(0xFFD4AF37), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun <T> OptionRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) Color(0xFF213831) else Color(0xFF14211D))
                    .border(1.dp, if (active) Color(0xFFD4AF37) else Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                    .clickable { onSelect(value) }
                    .padding(horizontal = 8.dp, vertical = 9.dp)
            ) {
                Text(label, color = if (active) Color(0xFFFDF7E7) else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun SwitchSettingRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF14211D))
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(label, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
