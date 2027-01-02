package com.decklauncher.ui.dialogs

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.decklauncher.BuildConfig
import com.decklauncher.data.*
import com.decklauncher.model.*
import com.decklauncher.ui.components.NuvIcon
import com.decklauncher.ui.components.VectorIcon
import com.decklauncher.ui.theme.*

private data class MenuEntry(
    val title: String,
    val subtitle: String? = null,
    val trailing: String? = null,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun StartMenuDialog(
    initialTab: Int,
    ui: LauncherUiState,
    vm: LauncherViewModel,
    onPickWallpaper: () -> Unit,
    onOpenHomeRoleSettings: () -> Unit,
    onOpenUsageStatsSettings: () -> Unit,
    onOpenStoragePermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val glyphStyle = LocalGlyphStyle.current
    val accent = LocalAccentColor.current
    val tabs = listOf(
        "Biblioteca" to NuvIcon.BOOKS,
        "Aparência" to NuvIcon.PALETTE,
        "Metadados" to NuvIcon.DATABASE,
        "Emuladores" to NuvIcon.GAMEPAD,
        "Sistema" to NuvIcon.GEAR
    )
    var activeTab by remember { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }
    var focusedRow by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    val entries: List<MenuEntry> = when (activeTab) {
        0 -> listOf(
            MenuEntry("Ordenação", "Define a ordem dos jogos na Home", ui.sortMode.label) {
                val modes = GameSortMode.entries
                vm.updatePreference({ PrefsStore.setSortMode(context, modes[(modes.indexOf(ui.sortMode) + 1) % modes.size]) })
            },
            MenuEntry("Layout da Biblioteca", "Alterne entre Carrossel e Grade", ui.layoutMode.label) {
                val next = if (ui.layoutMode == LayoutMode.CAROUSEL) LayoutMode.GRID else LayoutMode.CAROUSEL
                vm.updatePreference({ PrefsStore.setLayoutMode(context, next) })
            },
            MenuEntry("Proporção das Capas", "Evita cortar capas 4:3 (SNES/N64) e 1:1 (PS1)", ui.coverAspectMode.label) {
                val modes = CoverAspectMode.entries
                vm.updatePreference({ PrefsStore.setCoverAspectMode(context, modes[(modes.indexOf(ui.coverAspectMode) + 1) % modes.size]) })
            },
            MenuEntry("Exibir todas as ROMs na Home", "Mostra todas as ROMs em Jogos sem fixar uma a uma", if (ui.showAllRomsInHome) "Ativo" else "Somente fixadas") {
                vm.updatePreference({ PrefsStore.setShowAllRomsInHome(context, !ui.showAllRomsInHome) }, reloadLibrary = true)
            },
            MenuEntry("Exibir Itens Ocultos", "Permite restaurar apps ou jogos ocultos", if (ui.showHidden) "Sim" else "Não") {
                vm.updatePreference({ PrefsStore.setShowHidden(context, !ui.showHidden) })
            },
            MenuEntry("Coleções Personalizadas", "${ui.collections.size} coleções criadas", "Gerenciar") {
                vm.setOverlay(Overlay.CollectionsManager)
            },
            MenuEntry("Minhas Lojas (Barra Superior)", "Escolha apps de lojas para acesso rápido no topo", "Gerenciar") {
                vm.setOverlay(Overlay.Stores)
            },
            MenuEntry("Navegador de Arquivos", ui.fileManagerPackage ?: "Escolher aplicativo", "Escolher") {
                vm.setOverlay(Overlay.FileManagerPicker)
            },
            MenuEntry("Organizar ROMs em Subpastas", "Separa ROMs por sistema sem sobrescrever arquivos", "Executar") {
                vm.setOverlay(
                    Overlay.Confirm(
                        title = "Organizar ROMs?",
                        message = "Move ROMs soltas para subpastas por console (mantendo .cue + .bin juntos, sem sobrescrever arquivos).",
                        confirmLabel = "Organizar",
                        isDestructive = false,
                        onConfirm = { vm.closeOverlay(); vm.organizeRomFolders() }
                    )
                )
            },
            MenuEntry("Backup e Restauração", "Exporta/importa perfil, favoritos, coleções e metadados", "Abrir") {
                vm.setOverlay(Overlay.BackupRestore)
            }
        )

        1 -> listOf(
            MenuEntry("Interface da Launcher", "NuvOS Clássico, Switch 2 (Escuro) ou Switch 2 (Claro)", ui.launcherInterface.label) { vm.setOverlay(Overlay.InterfacePicker) },
            MenuEntry("Perfil e Avatar", "Nome: ${ui.profileName}", "Editar") { vm.setOverlay(Overlay.AvatarPicker) },
            MenuEntry("Modo de Fundo", "Hero dinâmico, papel de parede, neutro ou OLED", ui.backgroundMode.label) {
                val modes = BackgroundMode.entries
                vm.updatePreference({ PrefsStore.setBackgroundMode(context, modes[(modes.indexOf(ui.backgroundMode) + 1) % modes.size]) })
            },
            MenuEntry("Escolher Papel de Parede", "Selecionar imagem da galeria", if (ui.hasCustomWallpaper) "Definido" else "Galeria") { onPickWallpaper() },
            MenuEntry("Blur no Fundo", "Desfoque leve no papel de parede e imagem Hero", if (ui.backdropBlurEnabled) "Ativo" else "Desativado") {
                vm.updatePreference({ PrefsStore.setBackdropBlurEnabled(context, !ui.backdropBlurEnabled) })
            },
            MenuEntry("Cor de Destaque (Accent)", "Altera botões primários, abas e indicadores", PrefsStore.ACCENT_PRESETS.firstOrNull { it.colorLong == ui.accentColorLong }?.name ?: "Custom") {
                val idx = PrefsStore.ACCENT_PRESETS.indexOfFirst { it.colorLong == ui.accentColorLong }
                vm.updatePreference({ PrefsStore.setAccentColor(context, PrefsStore.ACCENT_PRESETS[(idx + 1) % PrefsStore.ACCENT_PRESETS.size].colorLong) })
            },
            MenuEntry("Transição ao Iniciar Jogo", "Efeito ao abrir jogos e emuladores", ui.launchTransition.label) {
                val modes = LaunchTransitionType.entries
                vm.updatePreference({ PrefsStore.setLaunchTransition(context, modes[(modes.indexOf(ui.launchTransition) + 1) % modes.size]) })
            },
            MenuEntry("Estilo de Botões do Controle", "Alterna glifos e troca A/B no modo Nintendo", ui.glyphStyle.label) {
                val styles = GlyphStyle.entries
                vm.updatePreference({ PrefsStore.setGlyphStyle(context, styles[(styles.indexOf(ui.glyphStyle) + 1) % styles.size]) })
            },
            MenuEntry("Modo Desempenho", "Econômico desativa efeitos de fundo e fade", ui.performanceMode.label) {
                val modes = PerformanceMode.entries
                vm.updatePreference({ PrefsStore.setPerformanceMode(context, modes[(modes.indexOf(ui.performanceMode) + 1) % modes.size]) })
            },
            MenuEntry("Efeitos Sonoros (SFX)", "Cliques de navegação e confirmação", if (ui.sfxEnabled) "Ativo" else "Mudo") {
                vm.updatePreference({ PrefsStore.setSfxEnabled(context, !ui.sfxEnabled) })
            },
            MenuEntry("Música Tema dos Jogos", "Toca soundbites salvos ao focar um jogo", if (ui.themeMusicEnabled) "Ativo" else "Mudo") {
                vm.updatePreference({ PrefsStore.setThemeMusicEnabled(context, !ui.themeMusicEnabled) })
            }
        )

        2 -> listOf(
            MenuEntry("Provedor Padrão de Arte", "SteamGridDB, iiDB, Libretro (sem chave) ou ScreenScraper", ui.artworkProvider.label) {
                val ps = ArtworkProvider.entries
                vm.updatePreference({ PrefsStore.setArtworkProvider(context, ps[(ps.indexOf(ui.artworkProvider) + 1) % ps.size]) })
            },
            MenuEntry("Chave API SteamGridDB", if (PrefsStore.sgdbApiKey(context).isNotBlank()) "Configurada" else "Não configurada", "Editar") {
                vm.setOverlay(Overlay.TextInput("Chave SteamGridDB", "Cole sua API Key", PrefsStore.sgdbApiKey(context), secret = true) {
                    PrefsStore.setSgdbApiKey(context, it); vm.showToast("Chave SteamGridDB salva")
                })
            },
            MenuEntry("Chave API iiDB", if (PrefsStore.iidbApiKey(context).isNotBlank()) "Configurada" else "Não configurada", "Editar") {
                vm.setOverlay(Overlay.TextInput("Chave iiDB", "Cole sua X-API-Key", PrefsStore.iidbApiKey(context), secret = true) {
                    PrefsStore.setIidbApiKey(context, it); vm.showToast("Chave iiDB salva")
                })
            },
            MenuEntry("Credenciais ScreenScraper", if (PrefsStore.screenScraperUser(context).isNotBlank()) "Usuário: ${PrefsStore.screenScraperUser(context)}" else "Opcional (formato user:senha)", "Editar") {
                val cur = listOf(PrefsStore.screenScraperUser(context), PrefsStore.screenScraperPass(context)).filter { it.isNotBlank() }.joinToString(":")
                vm.setOverlay(Overlay.TextInput("ScreenScraper (usuário:senha)", "usuario:senha", cur, secret = true) { raw ->
                    val parts = raw.split(':', limit = 2)
                    PrefsStore.setScreenScraperCreds(context, parts.getOrElse(0) { "" }, parts.getOrElse(1) { "" })
                    vm.showToast("Credenciais ScreenScraper salvas")
                })
            },
            MenuEntry("Scraping em Lote (Faltantes)", "Baixa capas/heroes/logos faltantes (inclui Libretro grátis)", "Iniciar") {
                val pool = (ui.allItems.filter { it.category == AppCategory.JOGOS } + ui.romItems).distinctBy { it.id }
                vm.setOverlay(Overlay.BatchScrape(pool, missingOnly = true))
            },
            MenuEntry("Importar gamelist.xml / Pegasus", "Lê descrições, anos e artes locais das pastas de ROMs", "Importar") {
                vm.closeOverlay(); vm.importLocalMetadata()
            },
            MenuEntry("Limpar Todos os Metadados", "Remove capas, heroes, logos e músicas em cache", "Limpar", destructive = true) {
                vm.setOverlay(
                    Overlay.Confirm(
                        title = "Limpar todos os metadados?",
                        message = "Apaga todas as capas, banners, logos 3D e músicas tema baixadas. Jogos e ROMs não serão afetados.",
                        confirmLabel = "Limpar Tudo",
                        isDestructive = true,
                        onConfirm = { vm.closeOverlay(); vm.clearAllLibraryMetadata() }
                    )
                )
            }
        )

        3 -> listOf(
            MenuEntry("Pastas de ROMs (SAF / microSD)", "${ui.romFolders.size} pasta(s) configurada(s)", "Gerenciar") { vm.setOverlay(Overlay.RomFolders) },
            MenuEntry("Emuladores Customizados", "Marque ou remova apps da aba Emuladores", "Gerenciar") { vm.setOverlay(Overlay.CustomEmulators) },
            MenuEntry("Vídeos de Intro de Console", "Lê MP4s em /sdcard/Launcher/intros/ (${IntroManager.listInstalledUserIntros().size} encontrados)", if (ui.introsEnabled) "Ativo" else "Desativado") {
                vm.updatePreference({ PrefsStore.setIntrosEnabled(context, !ui.introsEnabled) })
            },
            MenuEntry("Permissão de Armazenamento", "Concede acesso completo para caminhos físicos de ROMs", "Abrir") { onOpenStoragePermission() },
            MenuEntry("Reescanear Biblioteca Agora", "Atualiza índice incremental SQLite de ROMs e apps", "Escanear") {
                vm.closeOverlay(); vm.requestReload(immediate = true); vm.showToast("Biblioteca atualizada")
            }
        )

        else -> listOf(
            MenuEntry("Definir NuvOS como Launcher Padrão", "Necessário para receber atalhos PinItemRequest (xCloud/GFN)", "Configurar") { onOpenHomeRoleSettings() },
            MenuEntry("Permissão de Tempo de Jogo", "Ativa leitura real via UsageStatsManager do Android", "Configurar") { onOpenUsageStatsSettings() },
            MenuEntry("Assistente de Configuração (Wizard)", "Reabre o guia inicial passo a passo", "Abrir") { vm.setOverlay(Overlay.Wizard) },
            MenuEntry(
                title = "Verificar Atualizações (GitHub)",
                subtitle = when (val u = ui.updateState) {
                    UpdateCheckState.Idle -> "Versão atual: v${BuildConfig.VERSION_NAME}"
                    UpdateCheckState.Checking -> "Verificando releases..."
                    is UpdateCheckState.Success -> if (u.info.hasUpdate) "Nova versão ${u.info.latestVersion} disponível (${u.info.formattedApkSize})" else "Você já está na última versão (${u.info.latestVersion})"
                    is UpdateCheckState.Error -> "Erro: ${u.message}"
                },
                trailing = if (ui.updateState is UpdateCheckState.Success && (ui.updateState as UpdateCheckState.Success).info.hasUpdate) "Baixar" else "Checar"
            ) {
                val cur = ui.updateState
                if (cur is UpdateCheckState.Success && cur.info.hasUpdate) UpdateManager.openDownloadOrRelease(context, cur.info)
                else vm.checkForUpdates()
            }
        )
    }

    LaunchedEffect(activeTab) { focusedRow = 0; listState.scrollToItem(0) }
    LaunchedEffect(focusedRow) { if (focusedRow in entries.indices) listState.animateScrollToItem(focusedRow) }

    NuvDialog(
        title = "Configurações NuvOS",
        subtitle = "LB / RB ou ◄ ► alternam seção  ·  D-Pad navega",
        maxWidth = 680.dp,
        onDismiss = onDismiss,
        onKeyEvent = { code ->
            when {
                code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_DPAD_LEFT -> {
                    activeTab = (activeTab - 1).coerceAtLeast(0); SoundEffectManager.playTabSwitch(); true
                }
                code == KeyEvent.KEYCODE_BUTTON_R1 || code == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    activeTab = (activeTab + 1).coerceAtMost(tabs.lastIndex); SoundEffectManager.playTabSwitch(); true
                }
                code == KeyEvent.KEYCODE_DPAD_UP -> { if (focusedRow > 0) { focusedRow--; SoundEffectManager.playNavMove() }; true }
                code == KeyEvent.KEYCODE_DPAD_DOWN -> { if (focusedRow < entries.lastIndex) { focusedRow++; SoundEffectManager.playNavMove() }; true }
                GlyphMapper.isConfirmKey(code, glyphStyle) -> {
                    entries.getOrNull(focusedRow)?.let { SoundEffectManager.playConfirm(); it.onClick() }; true
                }
                else -> false
            }
        }
    ) {
        // Two-pane SteamOS / PS5 Console Settings layout (strictly bounded to viewport via weight!)
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left Vertical Navigation Rail (scrollable on ultra-compact screens!)
            Column(
                modifier = Modifier.width(138.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                tabs.forEachIndexed { idx, (name, icon) ->
                    val selected = idx == activeTab
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) SurfaceMid else Color.Transparent)
                            .drawBehind {
                                if (selected) drawLine(accent, Offset(0f, 7.dp.toPx()), Offset(0f, size.height - 7.dp.toPx()), 3.dp.toPx())
                            }
                            .clickable(role = Role.Tab) { activeTab = idx; SoundEffectManager.playTabSwitch() }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        VectorIcon(icon, Modifier.size(15.dp), if (selected) accent else TextMuted)
                        Text(name, style = MaterialTheme.typography.labelLarge, color = if (selected) TextWhite else TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Quiet vertical divider
            Box(Modifier.width(1.dp).fillMaxHeight().background(BorderSubtle))

            // Right Options Pane with soft bottom fade (zero razor-sliced rows!)
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeTab == 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PrefsStore.ACCENT_PRESETS.forEach { preset ->
                            val selected = preset.colorLong == ui.accentColorLong
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.colorLong))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) FocusRing else BorderSubtle, CircleShape)
                                    .clickable { vm.updatePreference({ PrefsStore.setAccentColor(context, preset.colorLong) }) }
                            )
                        }
                    }
                }
                ScrollFadeBox(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(entries, key = { idx, e -> "${activeTab}_${idx}_${e.title}" }, contentType = { _, _ -> "menu_row" }) { idx, e ->
                            ModalOptionRow(
                                title = e.title,
                                subtitle = e.subtitle,
                                trailing = e.trailing,
                                focused = idx == focusedRow,
                                destructive = e.destructive,
                                onClick = { focusedRow = idx; SoundEffectManager.playConfirm(); e.onClick() }
                            )
                        }
                    }
                }
            }
        }
    }
}
