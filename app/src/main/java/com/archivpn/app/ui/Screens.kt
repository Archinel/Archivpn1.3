@file:OptIn(ExperimentalMaterial3Api::class)

package com.archivpn.app.ui

import android.content.ClipData
import android.content.Intent
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archivpn.app.data.Profile
import com.archivpn.app.data.Protocol
import com.archivpn.app.data.Stats
import com.archivpn.app.remote.RemoteApi
import com.archivpn.app.remote.RemoteState
import com.archivpn.app.share.ShareProxy
import com.archivpn.app.vpn.VpnState
import com.archivpn.app.vpn.VpnStatus
import com.archivpn.app.vpn.KillSwitchState
import com.archivpn.app.data.AppSettings
import com.archivpn.app.tunnel.ServerPing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

private fun clip(c: Context, text: String) {
    (c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("archivpn", text))
}

@Composable
fun AppRoot(vm: MainViewModel, onConnect: () -> Unit, onDisconnect: () -> Unit,
            onPickFile: () -> Unit, onSaveFile: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }
    val msg by vm.msg.collectAsState()
    LaunchedEffect(msg) { msg?.let { snack.showSnackbar(it); vm.msg.value = null } }
    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = CardBg) {
                listOf("Accueil" to Icons.Default.PowerSettingsNew, "Profils" to Icons.Default.Dns,
                    "Partage" to Icons.Default.Wifi, "Logs" to Icons.Default.Description,
                    "Contact" to Icons.Default.Chat, "Compte" to Icons.Default.AdminPanelSettings)
                    .forEachIndexed { i, (l, ic) ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i },
                            icon = { Icon(ic, l) }, label = { Text(l) })
                    }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeScreen(vm, onConnect, onDisconnect)
                1 -> ProfilesScreen(vm, onPickFile)
                2 -> ShareScreen()   // Logs puis Contact juste en dessous
                3 -> LogScreen()
                4 -> ContactScreen()
                else -> AccountScreen(vm, onSaveFile)
            }
        }
    }
}

@Composable
fun NeonCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardBg).padding(16.dp), content = content)
}

// ------------------------------------------------------------------ ACCUEIL
@Composable
fun HomeScreen(vm: MainViewModel, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    val state by VpnStatus.state.collectAsState()
    val message by VpnStatus.message.collectAsState()
    val s by Stats.live.collectAsState()
    val profiles by vm.profiles.collectAsState()
    val sel by vm.selectedId.collectAsState()
    val rs by vm.remoteState.collectAsState()
    val blocking by KillSwitchState.blocking.collectAsState()
    val color = when (state) { VpnState.CONNECTED -> Green; VpnState.CONNECTING -> Neon; VpnState.ERROR -> Red; else -> Color.Gray }
    val label = when (state) { VpnState.CONNECTED -> "CONNECTÉ"; VpnState.CONNECTING -> "CONNEXION…"; VpnState.ERROR -> "ERREUR"; else -> "DÉCONNECTÉ" }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Archivpn", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Neon)
        if (rs.maintenance || rs.message.isNotBlank())
            NeonCard { Text(if (rs.maintenance) "🛠 Maintenance : ${rs.message}" else "📢 ${rs.message}", color = Magenta) }
        NeonCard(Modifier, ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(8.dp))
                Text(label, color = color, fontWeight = FontWeight.Bold)
            }
            if (message.isNotBlank() && state != VpnState.CONNECTED) Text(message, color = Red, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { if (state == VpnState.IDLE || state == VpnState.ERROR) onConnect() else onDisconnect() },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (state == VpnState.CONNECTED) Red else Neon)
            ) { Text(if (state == VpnState.IDLE || state == VpnState.ERROR) "SE CONNECTER" else "DÉCONNECTER", fontWeight = FontWeight.Bold) }
            if (blocking) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) { Text("Débloquer internet (quitter le kill switch)") }
            }
        }
        Text("Profil", color = Color.Gray)
        if (profiles.isEmpty()) Text("Aucun profil : ajoutez-en ou importez une config .archivpn dans l'onglet Profils.", color = Color.Gray)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(profiles) { p ->
                FilterChip(selected = (sel ?: profiles.first().id) == p.id, onClick = { vm.select(p.id) },
                    enabled = state == VpnState.IDLE || state == VpnState.ERROR,
                    label = { Text((if (p.locked) "🔒 " else "") + p.name + (if (p.isExpired()) " (expiré)" else "") + if (vm.isDisabled(p)) " (off)" else "") })
            }
        }
        NeonCard {
            Text("Débit en direct", color = Color.Gray)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column { Text("▲ Upload", color = Magenta); Text(Stats.fmtSpeed(s.speedUp), fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                Column(horizontalAlignment = Alignment.End) { Text("▼ Download", color = Neon); Text(Stats.fmtSpeed(s.speedDown), fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            }
        }
        NeonCard {
            Text("Consommation", color = Color.Gray)
            listOf("Session" to (s.sessionUp to s.sessionDown), "Aujourd'hui" to (s.todayUp to s.todayDown), "Total" to (s.totalUp to s.totalDown))
                .forEach { (n, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(n); Text("▲ ${Stats.fmtBytes(v.first)}   ▼ ${Stats.fmtBytes(v.second)}")
                    }
                }
            TextButton(onClick = { Stats.reset() }) { Text("Réinitialiser les compteurs") }
        }
    }
}

// ------------------------------------------------------------------ PROFILS
@Composable
fun ProfilesScreen(vm: MainViewModel, onPickFile: () -> Unit) {
    val profiles by vm.profiles.collectAsState()
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<Profile?>(null) }
    val scope = rememberCoroutineScope()
    val pings = remember { mutableStateMapOf<String, Long>() }   // -1 = injoignable, -2 = non applicable
    fun testAll() {
        scope.launch {
            profiles.forEach { pr ->
                launch { pings[pr.id] = if (ServerPing.supports(pr)) (ServerPing.ping(pr) ?: -1L) else -2L }
            }
        }
    }
    LaunchedEffect(profiles.size) { testAll() }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Profils", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Neon)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { editing = Profile(name = "Nouveau") }) { Text("Ajouter") }
            OutlinedButton(onClick = onPickFile) { Text("Fichier") }
            OutlinedButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                vm.importText(cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty())
            }) { Text("Coller") }
            OutlinedButton(onClick = { testAll() }) { Text("Ping") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(profiles) { p ->
                NeonCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text((if (p.locked) "🔒 " else "") + p.name, fontWeight = FontWeight.Bold)
                            Text(p.protocol.label, color = Neon, fontSize = 12.sp)
                            val ms = pings[p.id]
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(
                                    when { ms == null -> Color.Gray; ms == -2L -> Color.Gray; ms < 0L -> Red; ms < 400L -> Green; else -> Magenta }))
                                Spacer(Modifier.width(6.dp))
                                Text(when { ms == null -> "test..."; ms == -2L -> "ping non applicable"; ms < 0L -> "injoignable"; else -> "$ms ms" },
                                    fontSize = 12.sp, color = Color.Gray)
                            }
                            if (p.expiresAt > 0L)
                                Text(if (p.isExpired()) "Expiré" else "Expire le " + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(p.expiresAt)),
                                    fontSize = 12.sp, color = if (p.isExpired()) Red else Magenta)
                            // Paramètres masqués si verrouillé
                            Text(if (p.locked) "Hôte, port, SNI, payload, identifiants masqués" else "${p.host}:${p.port}", color = Color.Gray, fontSize = 12.sp)
                        }
                        if (!p.locked) IconButton(onClick = { editing = p }) { Icon(Icons.Default.Edit, "Modifier") }
                        if (!p.remote) IconButton(onClick = { vm.delete(p.id) }) { Icon(Icons.Default.Delete, "Supprimer", tint = Red) }
                    }
                }
            }
        }
    }
    editing?.let { p -> ProfileDialog(p, onDismiss = { editing = null }, onSave = { vm.save(it); editing = null }) }
}

@Composable
fun ProfileDialog(init: Profile, onDismiss: () -> Unit, onSave: (Profile) -> Unit) {
    var p by remember { mutableStateOf(init) }
    var menu by remember { mutableStateOf(false) }
    fun f(label: String, v: String, set: (String) -> Unit, pw: Boolean = false) = @Composable {
        OutlinedTextField(v, set, label = { Text(label) }, singleLine = !label.contains("JSON") && !label.contains("Payload"),
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (pw) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)
    }
    AlertDialog(onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onSave(p) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
        title = { Text("Profil") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                f("Nom", p.name, { p = p.copy(name = it) })()
                Box { OutlinedButton(onClick = { menu = true }) { Text(p.protocol.label) }
                    DropdownMenu(menu, { menu = false }) { Protocol.values().forEach { pr ->
                        DropdownMenuItem(text = { Text(pr.label) }, onClick = { p = p.copy(protocol = pr); menu = false }) } } }
                if (p.protocol == Protocol.V2RAY) {
                    f("Config Xray JSON (outbound ou config complète)", p.v2json, { p = p.copy(v2json = it) })()
                } else {
                    f("Hôte SSH", p.host, { p = p.copy(host = it) })()
                    f("Port", p.port.toString(), { p = p.copy(port = it.toIntOrNull() ?: 0) })()
                    f("Utilisateur", p.user, { p = p.copy(user = it) })()
                    f("Mot de passe", p.pass, { p = p.copy(pass = it) }, true)()
                    if (p.protocol == Protocol.SNI_TLS) f("SNI", p.sni, { p = p.copy(sni = it) })()
                    if (p.protocol == Protocol.HTTP_PAYLOAD || p.protocol == Protocol.SSH_PAYLOAD) {
                        f("Proxy distant (hôte, optionnel)", p.proxyHost, { p = p.copy(proxyHost = it) })()
                        f("Proxy port", p.proxyPort.toString(), { p = p.copy(proxyPort = it.toIntOrNull() ?: 0) })()
                    }
                    if (p.protocol != Protocol.DNS_TUNNEL)
                        f("Payload ([host_port] [crlf] …)", p.payload, { p = p.copy(payload = it) })()
                    if (p.protocol == Protocol.DNS_TUNNEL) {
                        f("Domaine NS du tunnel", p.dnsDomain, { p = p.copy(dnsDomain = it) })()
                        f("Clé publique dnstt", p.dnsPubKey, { p = p.copy(dnsPubKey = it) })()
                        f("Résolveur (IP:53 ou https://… DoH)", p.dnsResolver, { p = p.copy(dnsResolver = it) })()
                    }
                }
            }
        })
}

// ------------------------------------------------------------------ PARTAGE
@Composable
fun ShareScreen() {
    val st by ShareProxy.state.collectAsState()
    val vpn by VpnStatus.state.collectAsState()
    var port by remember { mutableStateOf("8080") }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Partage de connexion", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Neon)
        Text("1) Activez le point d'accès Wi-Fi d'Android. 2) Démarrez le proxy. 3) Sur l'autre appareil, réglez le proxy HTTP sur l'adresse ci-dessous.", color = Color.Gray, fontSize = 13.sp)
        NeonCard {
            OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port d'écoute") }, singleLine = true, enabled = !st.active)
            Spacer(Modifier.height(10.dp))
            Button(enabled = vpn == VpnState.CONNECTED || st.active, modifier = Modifier.fillMaxWidth(), onClick = {
                if (st.active) ShareProxy.stop() else ShareProxy.start(port.toIntOrNull() ?: 8080)
            }) { Text(if (st.active) "Arrêter le partage" else "Démarrer le partage") }
            if (vpn != VpnState.CONNECTED && !st.active) Text("Connectez d'abord le VPN.", color = Magenta, fontSize = 12.sp)
        }
        NeonCard {
            Text("État : " + if (st.active) "ACTIF" else "inactif", color = if (st.active) Green else Color.Gray, fontWeight = FontWeight.Bold)
            if (st.active) { Text("Adresse : ${st.ip}:${st.port}", fontSize = 18.sp); Text("Appareils : ${st.clients}   Requêtes relayées : ${st.requests}") }
            if (st.error.isNotBlank()) Text(st.error, color = Red)
        }
    }
}

// ------------------------------------------------------------------ COMPTE / ADMIN
@Composable
fun AccountScreen(vm: MainViewModel, onSaveFile: (String) -> Unit) {
    val ctx = LocalContext.current
    val id by vm.instanceId.collectAsState()
    val unlocked by vm.adminUnlocked.collectAsState()
    var pinDialog by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Compte", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Neon)
        NeonCard {
            Text("ID unique d'installation", color = Color.Gray)
            Text(id, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { clip(ctx, id); vm.msg.value = "ID copié" }) { Text("Copier l'ID") }
        }
        SettingsCard()
        if (!unlocked) Button(onClick = { pinDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Accès administrateur") }
        else AdminPanel(vm, onSaveFile)
    }
    if (pinDialog) PinDialog(vm) { pinDialog = false }
}

@Composable
fun PinDialog(vm: MainViewModel, onClose: () -> Unit) {
    val has = remember { com.archivpn.app.data.AppInstance.hasPin() }
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(if (has) "PIN administrateur" else "Créer un PIN admin (6+ chiffres)") },
        text = { Column {
            OutlinedTextField(pin, { pin = it.filter(Char::isDigit) }, singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword))
            err?.let { Text(it, color = Red) } } },
        confirmButton = { TextButton(onClick = {
            if (has) { err = vm.unlockAdmin(pin); if (err == null) onClose() }
            else if (pin.length >= 6) { vm.createPin(pin); onClose() } else err = "6 chiffres minimum"
        }) { Text("Valider") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Annuler") } })
}

@Composable
fun AdminPanel(vm: MainViewModel, onSaveFile: (String) -> Unit) {
    val ctx = LocalContext.current
    val profiles by vm.profiles.collectAsState()
    val logged by vm.adminLogged.collectAsState()
    val servers by vm.servers.collectAsState()
    val export by vm.exportText.collectAsState()
    var target by remember { mutableStateOf("") }
    var lock by remember { mutableStateOf(true) }
    var days by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(setOf<String>()) }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var maint by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf("") }
    var disabled by remember { mutableStateOf("") }

    NeonCard {
        Text("Générateur de configuration chiffrée", fontWeight = FontWeight.Bold, color = Magenta)
        profiles.filter { !it.remote && !it.locked }.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(p.id in chosen, { chosen = if (it) chosen + p.id else chosen - p.id }); Text(p.name)
            }
        }
        OutlinedTextField(target, { target = it }, label = { Text("AppInstanceID cible (vide = tout appareil)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(days, { days = it.filter(Char::isDigit) }, label = { Text("Validité en jours (vide = illimitée)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(lock, { lock = it }); Text("Masquer / verrouiller (isLocked)") }
        Button(onClick = { vm.generate(profiles.filter { it.id in chosen }, target, lock, days.toIntOrNull() ?: 0) }) { Text("Générer") }
        if (export.isNotBlank()) {
            Text(export.take(80) + "…", fontSize = 11.sp, color = Color.Gray)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clip(ctx, export); vm.msg.value = "Copié" }) { Text("Copier") }
                OutlinedButton(onClick = { onSaveFile(export) }) { Text(".archivpn") }
            }
            qr(export)?.let { Image(it.asImageBitmap(), "QR", Modifier.size(220.dp).background(Color.White)) }
                ?: Text("Trop long pour un QR : utilisez le fichier ou le presse-papiers.", fontSize = 12.sp, color = Color.Gray)
        }
    }

    NeonCard {
        Text("Backend distant (Supabase)", fontWeight = FontWeight.Bold, color = Magenta)
        if (!RemoteApi.configured) Text("SUPABASE_URL / SUPABASE_ANON_KEY non configurés (voir README).", color = Color.Gray)
        else if (!logged) {
            OutlinedTextField(email, { email = it }, label = { Text("Email admin") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pass, { pass = it }, label = { Text("Mot de passe") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            Button(onClick = { vm.adminLogin(email, pass) }) { Text("Connexion") }
        } else {
            Text("Publier les profils cochés (cible/verrou ci-dessus) :", fontSize = 12.sp, color = Color.Gray)
            Button(onClick = { profiles.filter { it.id in chosen }.forEach { vm.publish(it, target, lock, days.toIntOrNull() ?: 0) } }) { Text("Publier") }
            servers.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(s.name); Text(if (s.target == null) "tous appareils" else "ciblé", fontSize = 11.sp, color = Color.Gray) }
                    Switch(s.enabled, { vm.toggleServer(s) })
                    IconButton(onClick = { vm.deleteServer(s) }) { Icon(Icons.Default.Delete, "Supprimer", tint = Red) }
                }
            }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(maint, { maint = it }); Spacer(Modifier.width(8.dp)); Text("Mode maintenance") }
            OutlinedTextField(banner, { banner = it }, label = { Text("Message / annonce") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(disabled, { disabled = it }, label = { Text("Protocoles désactivés (ex: V2RAY,DNS_TUNNEL)") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { vm.publishState(RemoteState(maint, banner, disabled.split(",").map { it.trim() }.filter { it.isNotEmpty() })) }) { Text("Publier l'état") }
        }
    }
    OutlinedButton(onClick = { vm.regenerateId() }, modifier = Modifier.fillMaxWidth()) { Text("Régénérer l'ID d'installation") }
}

// ------------------------------------------------------------------ RÉGLAGES
@Composable
fun SettingsCard() {
    var auto by remember { mutableStateOf(AppSettings.autoReconnect) }
    var kill by remember { mutableStateOf(AppSettings.killSwitch) }
    var mode by remember { mutableStateOf(AppSettings.splitMode) }
    var count by remember { mutableStateOf(AppSettings.splitApps.size) }
    var picker by remember { mutableStateOf(false) }
    NeonCard {
        Text("Réglages de connexion", fontWeight = FontWeight.Bold, color = Magenta)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Reconnexion automatique")
                Text("Relance le tunnel si la connexion tombe ou si le réseau change.", fontSize = 11.sp, color = Color.Gray)
            }
            Switch(auto, { auto = it; AppSettings.autoReconnect = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Kill switch")
                Text("Bloque tout internet si le VPN tombe, jusqu'à la reconnexion.", fontSize = 11.sp, color = Color.Gray)
            }
            Switch(kill, { kill = it; AppSettings.killSwitch = it })
        }
        Text("Split tunneling", color = Color.Gray)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Tout" to 0, "Seulement" to 1, "Sauf" to 2).forEach { (l, m) ->
                FilterChip(selected = mode == m, onClick = { mode = m; AppSettings.splitMode = m }, label = { Text(l) })
            }
        }
        if (mode != 0) {
            Text(
                if (mode == 1) "Seules les applis choisies passent par le VPN." else "Toutes les applis passent par le VPN sauf celles choisies.",
                fontSize = 11.sp, color = Color.Gray
            )
            OutlinedButton(onClick = { picker = true }) { Text("Choisir les applications ($count)") }
        }
        Text("Les changements s'appliquent à la prochaine connexion.", fontSize = 11.sp, color = Color.Gray)
    }
    if (picker) AppPickerDialog { picker = false; count = AppSettings.splitApps.size }
}

@Composable
fun AppPickerDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(i, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != ctx.packageName }
            .sortedBy { it.second.lowercase() }
    }
    var chosen by remember { mutableStateOf(AppSettings.splitApps) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Applications") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(apps) { (pkg, label) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(pkg in chosen, { chosen = if (it) chosen + pkg else chosen - pkg })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { AppSettings.splitApps = chosen; onClose() }) { Text("Valider") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Annuler") } }
    )
}

private fun qr(text: String): Bitmap? = try {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 600, 600)
    Bitmap.createBitmap(600, 600, Bitmap.Config.RGB_565).also { b ->
        for (x in 0 until 600) for (y in 0 until 600) b.setPixel(x, y, if (m[x, y]) AColor.BLACK else AColor.WHITE)
    }
} catch (_: Exception) { null }
