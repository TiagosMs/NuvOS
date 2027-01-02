package com.decklauncher.ui.wizard

import android.os.Build
import android.os.Environment
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.decklauncher.data.*
import com.decklauncher.model.*
import com.decklauncher.ui.components.NuvIcon
import com.decklauncher.ui.components.VectorIcon
import com.decklauncher.ui.dialogs.*
import com.decklauncher.ui.theme.*

/** 6-step D-Pad navigable onboarding wizard with icon grids for Emulators, Games & Stores. */
@Composable
fun SetupWizardScreen(
    ui: LauncherUiState,
    vm: LauncherViewModel,
    onPickRomFolder: () -> Unit,
    onOpenStoragePermission: () -> Unit,
    onOpenHomeRoleSettings: () -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val glyphStyle = LocalGlyphStyle.current
    val accent = LocalAccentColor.current
    val totalSteps = 6
    var step by remember { mutableIntStateOf(0) }
    var focusIdx by remember { mutableIntStateOf(0) }
    var gridCols by remember { mutableIntStateOf(5) }
    var name by remember { mutableStateOf(ui.profileName) }
    var sgdbKey by remember { mutableStateOf(PrefsStore.sgdbApiKey(context)) }
    var iidbKey by remember { mutableStateOf(PrefsStore.iidbApiKey(context)) }

    val installedApps = remember(ui.allItems) {
        ui.allItems.filter { it.itemType == ItemType.APP }.sortedBy { it.label.lowercase() }
    }
    val nonEmuApps = remember(installedApps) { installedApps.filter { it.category != AppCategory.EMULADORES } }
    val isGridStep = step in 1..3
    val gridItems = when (step) { 1, 3 -> installedApps; 2 -> nonEmuApps; else -> emptyList() }

    LaunchedEffect(step) { focusIdx = 0 }

    fun finishWizard() {
        PrefsStore.setProfileName(context, name)
        if (sgdbKey.isNotBlank()) PrefsStore.setSgdbApiKey(context, sgdbKey)
        if (iidbKey.isNotBlank()) PrefsStore.setIidbApiKey(context, iidbKey)
        PrefsStore.setSetupDone(context, true)
        PrefsStore.setInterfaceChosen(context, true)
        vm.updatePreference({}, reloadLibrary = true)
        onFinish()
    }

    RegisterOverlayKeys("wizard_step_$step") { code ->
        when {
            code == KeyEvent.KEYCODE_BUTTON_R1 -> {
                SoundEffectManager.playTabSwitch(); if (step < totalSteps - 1) step++ else finishWizard(); true
            }
            code == KeyEvent.KEYCODE_BUTTON_L1 -> {
                if (step > 0) { step--; SoundEffectManager.playTabSwitch() }; true
            }
            code == KeyEvent.KEYCODE_BUTTON_START -> { SoundEffectManager.playConfirm(); finishWizard(); true }
            GlyphMapper.isBackKey(code, glyphStyle) -> {
                if (step > 0) { step--; SoundEffectManager.playCancelBack() } else finishWizard(); true
            }
            isGridStep -> handleGridDpad(code, focusIdx, gridItems.size, gridCols)?.let { focusIdx = it; true } ?: when {
                GlyphMapper.isConfirmKey(code, glyphStyle) -> {
                    SoundEffectManager.playConfirm()
                    when (step) {
                        1 -> installedApps.getOrNull(focusIdx)?.let { app ->
                            PrefsStore.toggleCustomEmulator(context, app.packageName, app.category != AppCategory.EMULADORES)
                            vm.requestReload(immediate = true)
                        }
                        2 -> nonEmuApps.getOrNull(focusIdx)?.let { vm.togglePinToHome(it) }
                        3 -> installedApps.getOrNull(focusIdx)?.let { vm.toggleStorePackage(it.packageName) }
                    }
                    true
                }
                else -> false
            }
            code == KeyEvent.KEYCODE_DPAD_UP -> { if (focusIdx > 0) { focusIdx--; SoundEffectManager.playNavMove() }; true }
            code == KeyEvent.KEYCODE_DPAD_DOWN -> {
                val max = when (step) { 0 -> 1; 4 -> 2; else -> 1 }
                if (focusIdx < max) { focusIdx++; SoundEffectManager.playNavMove() }; true
            }
            step == 0 && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) -> {
                val d = if (code == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1
                if (focusIdx == 0) {
                    val ifs = LauncherInterface.entries
                    vm.selectInterface(ifs[(ifs.indexOf(ui.launcherInterface) + d + ifs.size) % ifs.size])
                } else {
                    val styles = GlyphStyle.entries
                    vm.updatePreference({ PrefsStore.setGlyphStyle(context, styles[(styles.indexOf(ui.glyphStyle) + d + styles.size) % styles.size]) })
                }
                SoundEffectManager.playNavMove(); true
            }
            GlyphMapper.isConfirmKey(code, glyphStyle) -> {
                SoundEffectManager.playConfirm()
                when (step) {
                    0 -> step++
                    4 -> when (focusIdx) { 0 -> onOpenStoragePermission(); 1 -> onPickRomFolder(); else -> step++ }
                    else -> if (focusIdx == 0) onOpenHomeRoleSettings() else finishWizard()
                }
                true
            }
            else -> false
        }
    }

    val hasAllFiles = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    Box(Modifier.fillMaxSize().background(ColorBgDeep).safeDrawingPadding().imePadding().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Configuração Inicial NuvOS", style = MaterialTheme.typography.titleLarge, color = TextWhite)
                    Text("Passo ${step + 1} de $totalSteps  ·  LB / RB alterna passo  ·  D-Pad navega  ·  A seleciona", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(totalSteps) { i ->
                        Box(
                            Modifier
                                .size(width = if (i == step) 26.dp else 14.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        i == step -> accent
                                        i < step -> accent.copy(alpha = 0.50f)
                                        else -> SurfaceHigh
                                    }
                                )
                        )
                    }
                }
            }

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceLow)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .drawBehind { drawLine(TopBevel, Offset(16.dp.toPx(), 1f), Offset(size.width - 16.dp.toPx(), 1f), 1.dp.toPx()) }
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val colMod = if (isGridStep) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                Column(colMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (step) {
                        0 -> {
                            VectorIcon(NuvIcon.GAMEPAD, Modifier.size(34.dp), accent)
                            Text("Bem-vindo ao NuvOS", style = MaterialTheme.typography.headlineMedium, color = TextWhite)
                            Text("Escolha seus Emuladores, Jogos, Lojas, pastas de ROMs e chaves API", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            NuvTextField(name, { name = it }, "Nome do jogador")
                            ModalOptionRow("Interface da Launcher", "Use ◄ ► para escolher NuvOS ou Switch 2 (Escuro/Claro)", ui.launcherInterface.label, focused = focusIdx == 0) {
                                val ifs = LauncherInterface.entries
                                vm.selectInterface(ifs[(ifs.indexOf(ui.launcherInterface) + 1) % ifs.size])
                            }
                            ModalOptionRow("Estilo de Botões do Controle", "Use ◄ ► no D-Pad para alternar", ui.glyphStyle.label, focused = focusIdx == 1) {
                                val s = GlyphStyle.entries
                                vm.updatePreference({ PrefsStore.setGlyphStyle(context, s[(s.indexOf(ui.glyphStyle) + 1) % s.size]) })
                            }
                        }
                        1 -> {
                            Text("Quais aplicativos são Emuladores?", style = MaterialTheme.typography.titleLarge, color = TextWhite)
                            Text("A marca ou desmarca  ·  Itens marcados vão para a aba Emuladores", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            AppIconPickerGrid(
                                items = installedApps,
                                focusedIdx = focusIdx,
                                isSelected = { it.category == AppCategory.EMULADORES },
                                onColumnsChanged = { gridCols = it },
                                onItemClick = { i, app ->
                                    focusIdx = i
                                    PrefsStore.toggleCustomEmulator(context, app.packageName, app.category != AppCategory.EMULADORES)
                                    vm.requestReload(immediate = true)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        2 -> {
                            Text("O que fica na aba Jogos?", style = MaterialTheme.typography.titleLarge, color = TextWhite)
                            Text("A marca ou desmarca  ·  O restante fica organizado em Apps", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            AppIconPickerGrid(
                                items = nonEmuApps,
                                focusedIdx = focusIdx,
                                isSelected = { it.category == AppCategory.JOGOS },
                                onColumnsChanged = { gridCols = it },
                                onItemClick = { i, app -> focusIdx = i; vm.togglePinToHome(app) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        3 -> {
                            Text("Quais apps são suas Lojas?", style = MaterialTheme.typography.titleLarge, color = TextWhite)
                            Text("A marca ou desmarca  ·  Ficam no ícone de sacola na barra superior", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            AppIconPickerGrid(
                                items = installedApps,
                                focusedIdx = focusIdx,
                                isSelected = { it.packageName.lowercase() in ui.storePackages },
                                onColumnsChanged = { gridCols = it },
                                onItemClick = { i, app -> focusIdx = i; vm.toggleStorePackage(app.packageName) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        4 -> {
                            Text("Pastas de ROMs (${ui.romItems.size} ROMs detectadas)", style = MaterialTheme.typography.titleLarge, color = TextWhite)
                            ModalOptionRow("1. Acesso a Arquivos do Sistema", if (hasAllFiles) "Permissão concedida" else "Necessário para ler /sdcard/emulacao/Roms", if (hasAllFiles) "OK" else "Conceder", focused = focusIdx == 0, onClick = onOpenStoragePermission)
                            ModalOptionRow("2. Adicionar Pasta de ROMs (SAF / microSD)", if (ui.romFolders.isEmpty()) "Nenhuma pasta manual" else ui.romFolders.joinToString { it.displayName }, "Selecionar", focused = focusIdx == 1, onClick = onPickRomFolder)
                            ModalOptionRow("Reescanear ROMs agora", "Atualiza biblioteca de emuladores", "${ui.romItems.size} ROMs", focused = focusIdx == 2) { vm.requestReload(immediate = true) }
                        }
                        else -> {
                            Text("Chaves API e Launcher Padrão", style = MaterialTheme.typography.titleLarge, color = TextWhite)
                            NuvTextField(sgdbKey, { sgdbKey = it }, "SteamGridDB API Key (opcional)", secret = true)
                            NuvTextField(iidbKey, { iidbKey = it }, "iiDB X-API-Key (opcional)", secret = true)
                            ModalOptionRow("Definir NuvOS como Launcher Padrão", "Recebe atalhos xCloud / GeForce NOW", "Abrir", focused = focusIdx == 0, onClick = onOpenHomeRoleSettings)
                            ModalOptionRow("Concluir e Abrir Launcher", "Você pode refazer este guia nas Configurações", "Iniciar", focused = focusIdx == 1) { finishWizard() }
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                ModalButton(if (step > 0) "◄ Voltar (LB)" else "Pular", primary = false) { if (step > 0) step-- else finishWizard() }
                ModalButton(if (step == totalSteps - 1) "Concluir (RB)" else "Avançar (RB) ►") {
                    SoundEffectManager.playConfirm(); if (step == totalSteps - 1) finishWizard() else step++
                }
            }
        }
    }
}
