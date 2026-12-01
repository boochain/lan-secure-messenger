package io.github.frec86.lanmessenger

import android.widget.Toast
import kotlin.concurrent.thread
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ---------------------------------------------------------------- home: app bar · pills · connection banner · chat list · add pill · floating tab capsule */
@Composable
fun Home(st: AppState, openPage: (String) -> Unit = {}, open: (String) -> Unit) {
    var booted by remember { mutableStateOf(Native.running()) }
    var showFr by remember { mutableStateOf(Native.running() && !Native.firstRunDone()) }
    var showRecovery by remember { mutableStateOf(false) }
    var recoveryForced by remember { mutableStateOf(false) }
    var showAcct by remember { mutableStateOf(false) }
    val p = LocalPalette.current
    var tab by rememberSaveable { mutableIntStateOf(0) }; var fileSub by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableIntStateOf(0) }; var folder by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }; var dlg by remember { mutableStateOf("") }
    var upd by remember { mutableStateOf(Triple(2, "", "")) }
    var updJson by remember { mutableStateOf("") }
    var updBusy by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }; var q by rememberSaveable { mutableStateOf("") }
    val act = LocalContext.current as? android.app.Activity
    var lastBack by remember { mutableLongStateOf(0L) }
    DisposableEffect(Unit) {
        val t = Thread {
            var i = 0
            while (!Native.running() && i < 80) { Thread.sleep(50); i++ }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                booted = true
                showFr = !Native.firstRunDone()
            }
        }
        t.start()
        onDispose { }
    }
    BackHandler {
        when {
            showFr || showAcct || showRecovery || !booted -> act?.finish()
            searching -> { searching = false; q = "" }
            tab != 0 -> tab = 0
            filter != 0 -> filter = 0
            android.os.SystemClock.uptimeMillis() - lastBack < 2000 -> act?.finish()
            else -> { lastBack = android.os.SystemClock.uptimeMillis(); Toast.makeText(act, "再按一次退出", Toast.LENGTH_SHORT).show() }
        }
    }
    if (!booted) {
        Box(Modifier.fillMaxSize().background(p.window), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text("正在打开", color = p.fg)
        }
        return
    }
    if (showFr) { FirstRunScreen { showFr = false }; return }
    if (showAcct) { FirstRunScreen(lockAccount = true) { showAcct = false }; return }
    if (showRecovery) {
        RecoveryCodeScreen(forceConfirm = recoveryForced, onDone = { showRecovery = false; recoveryForced = false }, onBack = { if (!recoveryForced) showRecovery = false })
        return
    }
    // tabs: 0 聊天, 1 联系人, 2 文件 (传输/文件站子页), 3 设置 — at most 4 destinations
    // system Back at the root: close search, then go to the 聊天 tab, then double-press within 2 s to exit
    val convs = st.convs()
    val totalUnread = convs.sumOf { it.unread }
    Box(Modifier.fillMaxSize().background(p.window)) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 96.dp)) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = if (searching) 4.dp else 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (searching) {
                IconButton({ searching = false; q = "" }) { Ic(R.drawable.ms_back, "关闭搜索", p.fg) }
                SearchField(q, { q = it }, "搜索联系人和群组", Modifier.weight(1f))
            } else {
                if (tab == 3 && dlg == "relay") IconButton({ dlg = "" }) { Ic(R.drawable.ms_back, "返回", p.fg) }
                // Title bar: app icon, never the app name. Section titles only for non-chat tabs.
                Image(painterResource(R.drawable.ic_app), "局域网安全通讯", modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)))
                Spacer(Modifier.width(10.dp))
                val title = if (tab == 3 && dlg == "relay") "中转服务器（可选）" else when (tab) { 1 -> "联系人"; 2 -> "文件"; 3 -> "设置"; else -> "" }
                if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleLarge, color = p.fg, modifier = Modifier.weight(1f).widthIn(min = 0.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                else Spacer(Modifier.weight(1f))
                if (tab <= 1) IconButton({ searching = true }) { Ic(R.drawable.ms_search, "搜索", p.fg) }
            }
            Box {
                IconButton({ menu = true }, Modifier.semantics { contentDescription = "菜单" }) { Ic(R.drawable.ms_more, "菜单", p.fg) }
                // Overflow holds at most 5 items; everything else lives in settings / add-contact pages.
                LsmMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("添加联系人") }, { menu = false; dlg = "add" }, leadingIcon = { Ic(R.drawable.ms_add_contact) })
                    DropdownMenuItem({ Text("我的二维码") }, { menu = false; dlg = "qr" }, leadingIcon = { Ic(R.drawable.ms_add_contact) })
                    DropdownMenuItem({ Text("扫描二维码") }, { menu = false; dlg = "scan" }, leadingIcon = { Ic(R.drawable.ms_add_contact) })
                    DropdownMenuItem({ Text("创建群组") }, { menu = false; dlg = "group" }, leadingIcon = { Ic(R.drawable.ms_groups) })
                    DropdownMenuItem({ Text("刷新联系人") }, { menu = false; Native.refreshPeers(); Repo.refresh(); Repo.toast.value = "已刷新联系人" }, leadingIcon = { Ic(R.drawable.ms_network) })
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                1 -> ContactsPane(st, q) { fp -> open("dm:$fp") }
                2 -> FilesPane(st, fileSub) { fileSub = it }
                0 -> {
                    val shown = convs.filter { c -> convVisible(c, folder) && when (filter) { 1 -> c.unread > 0; 2 -> c.group; 3 -> c.via; else -> true } &&
                            (q.isBlank() || c.name.contains(q, true)) }
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                        item(key = "chips") { Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip(filter == 0, "全部", null) { filter = 0 }
                            Chip(filter == 1, if (totalUnread > 0) "未读 ${convs.count { it.unread > 0 }}" else "未读", null) { filter = 1 }
                            Chip(filter == 2, "群组", R.drawable.ms_groups, modifier = Modifier.testTag("LSMF_nav_groups")) { filter = 2 }
                            Chip(filter == 3, "经服务器", R.drawable.ms_via_server) { filter = 3 }
                            convs.flatMap { it.folders }.distinct().sorted().forEach { f -> Chip(folder == f, f, null) { folder = if (folder == f) "" else f } }
                            convs.count { it.archived }.takeIf { it > 0 }?.let { n -> Chip(folder == FILTER_ARCHIVED, "已归档 $n", null) { folder = if (folder == FILTER_ARCHIVED) "" else FILTER_ARCHIVED } }
                        } }
                        item(key = "conn") { ConnBanner(st) }
                        items(shown, key = { it.id }) { c -> ConvRow(c) { open(c.id) } }
                        if (shown.isEmpty()) item(key = "empty") {
                            when {
                                q.isNotBlank() -> EmptyState(R.drawable.ms_search, "没有找到“$q”", "试试别的名字。")
                                filter == 2 -> EmptyState(R.drawable.ms_groups, "还没有群组", "点右上角菜单「创建群组」，选择已信任的联系人。")
                                filter == 3 -> EmptyState(R.drawable.ms_via_server, "没有经服务器中转的会话", "局域网内的联系人都是直连的。")
                                filter == 1 -> EmptyState(R.drawable.ms_tick_double, "全部已读", "没有未读消息。")
                                else -> EmptyState(R.drawable.ms_empty_chat, "还没有联系人", "同一 Wi-Fi 下运行本软件的设备会自动出现在这里。\n也可以点右上角菜单「添加联系人」，按 IP 地址添加（如 192.168.1.20）。")
                            }
                        }
                    }
                    Fab(R.drawable.ms_add_contact, "添加", "按 IP 添加", Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 8.dp)) { dlg = "add" }
                }
                else -> if (dlg == "relay") RelayScreen(st) { dlg = "" } else Settings(st, {
                        if (it == "update") { upd = Triple(2, "正在检查…", Updates.RELEASES); updJson = ""; Updates.check(st.me.version) { n, m, u, j -> upd = Triple(n, m, u); updJson = j } }
                        dlg = it
                    }, openPage, onRecovery = { recoveryForced = false; showRecovery = true }, onAccount = { showAcct = true })
            }
        }
    }
    Row(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .fillMaxWidth().height(64.dp).clip(RoundedCornerShape(32.dp)).background(p.navBar),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val items = listOf(
            Triple("聊天", R.drawable.ms_chats to R.drawable.ms_chats_fill, "LSMF_nav_chats"),
            Triple("联系人", R.drawable.ms_add_contact to R.drawable.ms_add_contact, "LSMF_nav_contacts"),
            Triple("文件", R.drawable.ms_transfers to R.drawable.ms_transfers_fill, "LSMF_nav_files_tab"),
            Triple("设置", R.drawable.ms_settings to R.drawable.ms_settings_fill, "LSMF_nav_settings"))
        items.forEachIndexed { i, (label, icons, hook) ->
            val (ic, icOn) = icons
            val on = tab == i
            val n = when (i) { 0 -> totalUnread; 2 -> st.transfers.count { it.state == "active" || it.state == "offered" }; else -> 0 }
            Column(
                Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 6.dp)
                    .background(if (on) p.rowSel else Color.Transparent, RoundedCornerShape(24.dp))
                    .clickable { tab = i; searching = false; q = ""; if (dlg == "relay") dlg = "" }
                    .testTag(hook).padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ic(if (on) icOn else ic, null, if (on) p.fg else p.fg2)
                    if (n > 0) { Spacer(Modifier.width(4.dp)); CountBadge(n) }
                }
                Text(label, color = if (on) p.fg else p.fg2, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
    }
    when (dlg) {
        "add" -> TextDialog("按 IP 添加", "输入对方 IP 地址（可带端口，如 192.168.1.20 或 192.168.1.20:41235），或粘贴添加链接 lsm://…：", onOk = { if (it.trim().startsWith("lsm://")) Ux.addUri(it) else { val e = Native.addAddr(it); if (e.isNotEmpty()) Repo.toast.value = e } }, onDismiss = { dlg = "" })
        "link" -> TextDialog("通过链接添加", "粘贴 lsm://add、lsm://relay 或 lsm://pair 链接：", onOk = { Ux.applyUri(it) }, onDismiss = { dlg = "" })
        "scan" -> QrScanScreen(onResult = { Ux.applyUri(it); dlg = "" }, onDismiss = { dlg = "" })
        "qr" -> QrDialog { dlg = "" }
        "name" -> TextDialog("修改昵称", "新的显示名称：", st.me.name, onOk = { Native.setName(it); Repo.refresh() }, onDismiss = { dlg = "" })
        "group" -> PickContacts(st, "创建群组", true, true, true, { fps, n -> val r = Native.groupCreate(n, fps.joinToString(",")); if (r.startsWith("!")) Repo.toast.value = r.drop(1); Repo.refresh() }, { dlg = "" })
        "pin" -> { val pin = remember { Native.pinOffer() }
            LsmAlertDialog(onDismissRequest = { dlg = "" }, title = { Text("PIN 配对") }, text = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(pin, style = MaterialTheme.typography.displayMedium, fontFamily = FontFamily.Monospace, letterSpacing = 6.sp, color = p.fg)
                Spacer(Modifier.height(8.dp)); Text("请让对方在“输入 PIN 配对”中输入（5 分钟内有效）。") } }, confirmButton = { TextButton({ dlg = "" }) { Text("好") } }) }
        "diag" -> LsmAlertDialog(onDismissRequest = { dlg = "" }, title = { Text("诊断信息") },
            text = { Text(Native.diagnostics(), fontSize = 11.sp, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton({ dlg = "" }) { Text("关闭") } })
        "update" -> {
            val canInstall = upd.first == 1 && Updates.asset(updJson, "android.apk") != null && Updates.asset(updJson, "SHA256SUMS") != null
            LsmAlertDialog(onDismissRequest = { if (!updBusy) dlg = "" }, title = { Text("检查更新") }, text = { Text(upd.second) },
            confirmButton = {
                when {
                    canInstall -> TextButton(enabled = !updBusy, onClick = { val a = act ?: return@TextButton; updBusy = true; Updates.beginInstall(a, updJson) { msg -> upd = Triple(upd.first, msg, upd.third); updBusy = false } }) { Text(if (updBusy) "正在下载…" else "下载并安装") }
                    upd.first == 1 || upd.first == -1 -> TextButton({ dlg = ""; try { act?.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(upd.third))) } catch (_: Exception) {} }) { Text(if (upd.first == 1) "打开下载页" else "打开发布页") }
                    else -> TextButton({ dlg = "" }) { Text("好") }
                }
            },
            dismissButton = { if (upd.first == 1 || upd.first == -1) TextButton(enabled = !updBusy, onClick = { dlg = "" }) { Text("取消") } })
        }
        "about" -> LsmAlertDialog(onDismissRequest = { dlg = "" }, title = { Text("关于") }, text = { Text("局域网安全通讯 Android 版 ${st.me.version}\n\n所有版本互通（协议 v5）：Noise_XX_25519_ChaChaPoly_BLAKE2s 加密、自动发现、按 IP 添加、PIN 配对、群组、文件传输、送达/已读回执。\n\n本机端口 TCP ${st.me.port}") }, confirmButton = { TextButton({ dlg = "" }) { Text("好") } })
    }
}

/** small 经服务器 chip (icon + text) for relay peers: list row and chat header */
@Composable
fun ViaBadge(modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(p.navBar).padding(horizontal = 6.dp, vertical = 1.dp).semantics { contentDescription = "经服务器中转" },
        verticalAlignment = Alignment.CenterVertically) {
        Ic(R.drawable.ms_via_server, null, p.chipFg, 14.dp); Spacer(Modifier.width(3.dp))
        Text("经服务器", fontSize = 12.sp, lineHeight = 16.sp, color = p.chipFg, maxLines = 1)
    }
}

@Composable
fun Chip(on: Boolean, label: String, icon: Int?, modifier: Modifier = Modifier, click: () -> Unit) {
    val p = LocalPalette.current
    val tint = if (on) p.fg else p.fg2
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(if (on) p.rowSel else Color.Transparent)
            .border(1.dp, if (on) p.rowSel else p.fg2, RoundedCornerShape(20.dp))
            .clickable(onClick = click).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (on) { Ic(R.drawable.ms_tick, null, tint, 18.dp); Spacer(Modifier.width(6.dp)) }
        else if (icon != null) { Ic(icon, null, tint, 18.dp); Spacer(Modifier.width(6.dp)) }
        Text(label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}

@Composable
fun ConnBanner(st: AppState) {
    val p = LocalPalette.current
    val net = remember(st.contacts.size, st.running) { lanSubnet() }
    val (ok, txt) = when {
        st.error.isNotEmpty() -> false to "启动失败：" + st.error
        !st.running -> false to "正在启动…"
        net == null -> false to "未连接局域网 · 连上 Wi-Fi 后会自动发现联系人"
        else -> true to "已连接 · 局域网 $net" + (if (st.relay.enabled && st.relay.state == "online") " · 中转服务器" else "") + " · ${st.contacts.size} 位联系人"
    }
    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.chip).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Ic(if (ok) R.drawable.ms_network else R.drawable.ms_info, null, if (ok) p.online else if (st.error.isNotEmpty()) p.error else p.fg2, 18.dp)
        Spacer(Modifier.width(12.dp)); Text(txt, style = MaterialTheme.typography.bodySmall, color = if (st.error.isNotEmpty()) p.error else p.fg2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** 72 dp row: 48 dp avatar(+dot) · [group icon] name [shield][cloud] · time / [ticks][sender:][file icon] preview · unread pill */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ConvRow(c: Conv, click: () -> Unit) {
    val p = LocalPalette.current; val m = c.last; val unread = c.unread > 0
    var menu by remember { mutableStateOf(false) }
    var confirmDel by remember { mutableStateOf(false) }
    val muted = !c.group && Native.isMuted(c.key)
    fun pin() { Native.setConvPinned(c.id, !c.pinned); Repo.refresh() }
    fun read() { Native.markRead(c.id); Repo.refresh() }
    fun markItUnread() { Native.markUnread(c.id); Repo.refresh() }
    fun mute() { if (!c.group) { Native.setMuted(c.key, !Native.isMuted(c.key)); Repo.refresh() } }
    var revealed by remember { mutableStateOf(false) }
    // LSMF_chat_list_swipe: swipe left reveals inline pin/read/mute/delete (Telegram/WhatsApp style), not a popup.
    // Slide the whole row off-screen so leftover preview text is not mid-glyph clipped at x=0.
    BackHandler(enabled = revealed) { revealed = false }
    Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(22.dp)).testTag("LSMF_chat_list_swipe").semantics { contentDescription = "LSMF_chat_list_menu" }
        .clipToBounds()
        .pointerInput(c.id) {
            var acc = 0f
            detectHorizontalDragGestures(
                onDragStart = { acc = 0f },
                onHorizontalDrag = { change, drag ->
                    change.consume()
                    acc += drag
                    if (acc < -16f) revealed = true
                    else if (acc > 16f) revealed = false
                }
            )
        }) {
        if (revealed) {
            Row(Modifier.matchParentSize().background(p.window).clickable { revealed = false }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                TextButton({ pin(); revealed = false }, Modifier.testTag("LSMF_chat_pin")) { Text(if (c.pinned) "取消置顶" else "置顶", color = p.fg, fontSize = 13.sp) }
                TextButton({ read(); revealed = false }, Modifier.testTag("LSMF_chat_mark_read")) { Text("已读", color = p.fg, fontSize = 13.sp) }
                if (!c.group) TextButton({ mute(); revealed = false }, Modifier.testTag("LSMF_chat_mute")) { Text(if (muted) "取消免打扰" else "免打扰", color = p.fg, fontSize = 13.sp) }
                TextButton({ confirmDel = true; revealed = false }, Modifier.testTag("LSMF_chat_delete")) { Text("删除", color = p.error, fontSize = 13.sp) }
            }
        }
        BoxWithConstraints {
            Row(Modifier.fillMaxWidth().height(72.dp).offset(x = if (revealed) -maxWidth else 0.dp).background(p.chip).combinedClickable(onClick = { if (revealed) revealed = false else click() }, onLongClick = { menu = true }).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(c.name, c.key, 48.dp, c.online, p.chip)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                      Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        if (c.group) { Ic(R.drawable.ms_groups, "群组", p.fg2, 18.dp); Spacer(Modifier.width(6.dp)) }
                        Text(c.name, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = .15.sp, fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal, color = p.fg,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                        if (c.trusted) Ic(R.drawable.ms_trusted, "已验证身份", p.online, 16.dp, Modifier.padding(start = 4.dp))
                        if (c.via) ViaBadge(Modifier.padding(start = 6.dp))
                        if (c.pinned) Text("📌", fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp).semantics { contentDescription = "已置顶" })
                      }
                        Spacer(Modifier.width(8.dp))
                        if (m != null) Text(listTime(m.ts), fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = .4.sp, color = if (unread) p.accent else p.fg2, fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val pv = if (unread) p.fg else p.fg2
                        if (m != null && m.out) { Ticks(m.status, p.fg2, p.read); Spacer(Modifier.width(4.dp)) }
                        val from = if (c.group && m != null) (if (m.out) "我" else m.sender) + ": " else ""
                        val txt = when { m == null -> if (c.group) "${c.members} 位成员" else if (c.online) "在线" else "离线"; m.kind == 1 -> if (isImage(m.file)) "照片" else m.file; else -> m.body.replace('\n', ' ') }
                        if (m != null && m.kind == 1 && from.isEmpty()) { Ic(fileIcon(m.file), null, pv, 18.dp); Spacer(Modifier.width(4.dp)) }
                        if (c.draft.isNotEmpty()) Text("[草稿] ", fontSize = 14.sp, lineHeight = 20.sp, color = p.error)
                        Text(if (c.draft.isNotEmpty()) c.draft.replace('\n', ' ') else from + txt, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = .25.sp, color = pv, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (unread) { Spacer(Modifier.width(8.dp)); CountBadge(c.unread) }
                    }
                }
            }
            LsmMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(if (c.pinned) "取消置顶" else "置顶") }, { menu = false; pin() }, modifier = Modifier.testTag("LSMF_chat_pin"))
                DropdownMenuItem({ Text(if (unread) "标为已读" else "标为未读") }, { menu = false; if (unread) read() else markItUnread() }, modifier = Modifier.testTag(if (unread) "LSMF_chat_mark_read" else "LSMF_chat_mark_unread"))
                if (!c.group) DropdownMenuItem({ Text(if (muted) "取消免打扰" else "免打扰") }, { menu = false; mute() }, modifier = Modifier.testTag("LSMF_chat_mute"))
                if (!c.group) DropdownMenuItem({ Text(if (c.trusted) "取消信任" else "信任") }, { menu = false; Native.setTrust(c.key, if (c.trusted) 0 else 1); Repo.refresh() })
                DropdownMenuItem({ Text("删除会话…") }, { menu = false; confirmDel = true }, modifier = Modifier.testTag("LSMF_chat_delete"))
            }
        }
    }
    if (confirmDel) {
        AlertDialog(onDismissRequest = { confirmDel = false }, title = { Text("删除与 ${c.name} 的聊天记录？") },
            text = { Text("只会从本机删除，对方仍保留这些消息。此操作无法撤销。") },
            confirmButton = { TextButton({ confirmDel = false; Native.clearConversation(c.id); Repo.refresh() }) { Text("删除") } },
            dismissButton = { TextButton({ confirmDel = false }) { Text("取消") } })
    }
}

@Composable
fun EmptyState(icon: Int, title: String, body: String) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(112.dp).clip(CircleShape).background(p.pCont), contentAlignment = Alignment.Center) { Ic(icon, null, p.onPCont, 56.dp) }
        Spacer(Modifier.height(24.dp)); Text(title, style = MaterialTheme.typography.titleLarge, color = p.fg, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp)); Text(body, style = MaterialTheme.typography.bodyMedium, color = p.fg2, textAlign = TextAlign.Center)
    }
}

@Composable
fun Fab(icon: Int, label: String, desc: String, modifier: Modifier, click: () -> Unit) {
    val p = LocalPalette.current
    Row(
        modifier.padding(16.dp).height(48.dp).clip(RoundedCornerShape(24.dp)).background(p.pCont)
            .clickable(onClick = click).padding(horizontal = 16.dp).semantics { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Ic(icon, null, p.onPCont); Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = p.onPCont)
    }
}

@Composable
fun Transfers(st: AppState) {
    val p = LocalPalette.current
    if (st.transfers.isEmpty()) { EmptyState(R.drawable.ms_transfers, "没有文件传输", "在聊天里点回形针发送文件，进度会显示在这里。"); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(st.transfers, key = { it.id }) { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(22.dp)).background(p.chip).border(1.dp, p.divider, RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(p.tile), contentAlignment = Alignment.Center) { Ic(fileIcon(t.name), null, p.tileFg) }
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(t.name, fontSize = 16.sp, lineHeight = 24.sp, color = p.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((if (t.out) "发送 · " else "接收 · ") + humanSize(t.size) + " · " + (if (t.paused) t.error else xferZh(t.state) + (if (t.state == "active" && t.size > 0) " ${t.done * 100 / t.size}%" else "") +
                        (if (t.error.isNotEmpty()) " · " + errZh(t.error) else "")), style = MaterialTheme.typography.bodyMedium, color = p.fg2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    // resumed transfer: where it continued from
                    if (t.resumed > 0 && t.size > 0 && !t.paused) Text("从 ${t.resumed * 100 / t.size}%（${humanSize(t.resumed)}）处续传", style = MaterialTheme.typography.bodySmall, color = p.fg2)
                    if (t.paused && t.size > 0) LinearProgressIndicator(progress = { t.done.toFloat() / t.size }, Modifier.fillMaxWidth().padding(top = 6.dp), color = p.fg2, trackColor = p.divider)
                    if (t.state == "active" && t.size > 0) LinearProgressIndicator(progress = { t.done.toFloat() / t.size }, Modifier.fillMaxWidth().padding(top = 6.dp), color = p.accent, trackColor = p.divider)
                }
                if (t.state == "active" || t.state == "offered") IconButton({ val e = Native.cancelTransfer(t.id); if (e.isNotEmpty()) Repo.toast.value = e; Repo.refresh() }) { Ic(R.drawable.ms_close, "取消", p.fg2) }
            }
        }
    }
}

@Composable
fun Settings(st: AppState, dlg: (String) -> Unit, openPage: (String) -> Unit = {}, onRecovery: () -> Unit = { openPage("recovery") }, onAccount: () -> Unit = {}) {
    val p = LocalPalette.current
    var storageSub by remember { mutableStateOf("查看占用并清理半成品") }
    var storageAsk by remember { mutableStateOf(false) }
    var prevAsk by remember { mutableStateOf(false) }
    var qrShow by remember { mutableStateOf<Pair<String, String>?>(null) }
    fun showPair() {
        val u = Native.accountPairUri().let { if (it.startsWith("lsm://")) it else if (lsmUiTest()) lsmTestPairUri() else it }
        if (u.startsWith("lsm://")) qrShow = "配对新设备" to u else Repo.toast.value = u.ifEmpty { "无法生成配对码" }
    }
    fun refreshStorage() {
        val raw = Native.storageInfo()
        var hist = 0L; var dl = 0L; var part = 0L; var orph = 0L; var tot = 0L
        for (line in raw.lineSequence()) {
            val i = line.indexOf('\t'); if (i < 0) continue
            val k = line.substring(0, i); val v = line.substring(i + 1)
            when (k) {
                "history_bytes" -> hist = v.toLongOrNull() ?: 0
                "downloads_bytes" -> dl = v.toLongOrNull() ?: 0
                "partials_bytes" -> part = v.toLongOrNull() ?: 0
                "orphan_partials_bytes" -> orph = v.toLongOrNull() ?: 0
                "total_bytes" -> tot = v.toLongOrNull() ?: 0
            }
        }
        fun mb(n: Long) = if (n >= 1048576) "%.1f MB".format(n / 1048576.0) else if (n >= 1024) "%.0f KB".format(n / 1024.0) else "$n B"
        storageSub = "合计 ${mb(tot)} · 下载 ${mb(dl)} · 半成品 ${mb(part)}（孤儿 ${mb(orph)}）· 记录 ${mb(hist)}"
    }
    LaunchedEffect(Unit) { refreshStorage() }
    val mode = Native.accountMode()
    val user = Native.accountUser()
    var accountOpen by remember { mutableStateOf(false) }
    var passDlg by remember { mutableStateOf(false) }
    val relaySub = if (st.relay.enabled) {
        relayStateZh(st.relay.state) + (if (st.relay.host.isNotEmpty()) " · ${st.relay.host}" else "")
    } else "未启用，同网段仍走直连"
    if (accountOpen && mode == "account") {
        BackHandler { accountOpen = false }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ accountOpen = false }) { Ic(R.drawable.ms_back, "返回", p.fg) }
                Text("账号", style = MaterialTheme.typography.titleLarge, color = p.fg)
            }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SurfaceCard {
                    Text("用户名", style = MaterialTheme.typography.bodySmall, color = p.fg2)
                    Text(user.ifBlank { "未设置" }, style = MaterialTheme.typography.headlineSmall, color = p.fg)
                    Spacer(Modifier.height(8.dp))
                    Text("昵称  ${st.me.name}", style = MaterialTheme.typography.bodyMedium, color = p.fg)
                    Text("指纹  ${st.me.fp}", style = MaterialTheme.typography.bodySmall, color = p.fg2)
                    Text("服务器  " + (if (st.relay.host.isNotEmpty()) "${st.relay.host}:${st.relay.port}" else "未连接"), style = MaterialTheme.typography.bodySmall, color = p.fg2)
                }
                if (user.isNotEmpty()) SettingRow(R.drawable.ms_lock, "修改密码", "需要当前密码。服务器只保存哈希，备份用新密码重新加密。") { passDlg = true }
                SettingRow(R.drawable.ms_lock, "已登录设备", "这台中转上登过这个账号的设备") { Repo.toast.value = Native.accountDevices(false).ifEmpty { "已向服务器查询" } }
                SettingRow(R.drawable.ms_delete, "登出其他设备", "本机保留，不删除服务器上的备份") { Repo.toast.value = Native.accountDevices(true) }
                SettingRow(R.drawable.ms_lock, "恢复密钥", "v0.7.4 及更早的账号用来解开备份") { onRecovery() }
                SettingRow(R.drawable.ms_lock, "配对新设备", "给另一台设备扫的二维码") { showPair() }
                SettingRow(R.drawable.ms_lock, "上一份备份", "用服务器上的上一份覆盖本机") { prevAsk = true }
                SettingRow(R.drawable.ms_delete, "退出账号", "回到设备模式。服务器上的账号还在，可以再登录。") {
                    val r = Native.setAccountMode("device")
                    Repo.refresh()
                    accountOpen = false
                    Repo.toast.value = if (r.isNotEmpty() && !r.startsWith("RK")) r else "已退出账号"
                }
            }
        }
    } else LazyColumn(Modifier.fillMaxSize().testTag("LSMF_nav_settings"), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            SurfaceCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("LSMF_nav_profile").clickable {
                if (mode == "account") accountOpen = true else onAccount()
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(st.me.name, st.me.fp, 64.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (mode == "account" && user.isNotEmpty()) user else st.me.name, style = MaterialTheme.typography.titleLarge, color = p.fg, maxLines = 2)
                        Text(
                            if (mode == "account") "账号 · 昵称 ${st.me.name}" else "设备模式 · 未登录，点这里用用户名和密码登录",
                            style = MaterialTheme.typography.bodySmall, color = p.fg2, maxLines = 2
                        )
                    }
                }
            }
        }
        item { SectionLabel(if (mode == "account") "账号" else "设备模式") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mode == "account") {
                    SettingRow(R.drawable.ms_lock, "查看账号", if (user.isNotEmpty()) user else "用户名、服务器、修改密码") { accountOpen = true }
                    SettingRow(R.drawable.ms_lock, "修改密码", "当前密码和新密码") { passDlg = true }
                } else {
                    SettingRow(R.drawable.ms_lock, "登录或注册", "填写中转服务器、用户名和密码") { onAccount() }
                }
            }
        }
        item { SectionLabel("资料") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingRow(R.drawable.ms_edit, "个人资料", "头像、签名和本机显示") { openPage("profile") }
                SettingRow(R.drawable.ms_edit, "昵称", st.me.name.ifBlank { "怎么称呼你" }) { dlg("name") }
                SettingRow(R.drawable.ms_lock, "生成 PIN（让对方输入）", "6 位数字，限时让对方输入") { dlg("pin") }
                SettingRow(R.drawable.ms_lock, "恢复密钥", "换机时用来解开备份") { onRecovery() }
                SettingRow(R.drawable.ms_lock, "配对新设备", "给另一台设备扫的二维码") { showPair() }
            }
        }
        item { SectionLabel("网络") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingRow(R.drawable.ms_add_contact, "按 IP 添加", "同一网段里手动加上对方") { dlg("add") }
                SettingRow(R.drawable.ms_add_contact, "扫码", "扫对方的二维码或链接") { dlg("scan") }
                SettingRow(R.drawable.ms_groups, "建群", "成员默认互相信任") { dlg("group") }
                SettingRow(R.drawable.ms_via_server, "中转服务器（可选）", relaySub) { dlg("relay") }
                SettingRow(R.drawable.ms_via_server, "服务器二维码", "让别人扫这台中转") {
                    val u = Native.relayUri().ifEmpty { if (lsmUiTest()) lsmTestRelayUri() else "" }
                    if (u.startsWith("lsm://")) qrShow = "服务器二维码" to u else Repo.toast.value = "请先填写中转服务器"
                }
            }
        }
        item { SectionLabel("本机") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoCard(R.drawable.ms_network, "端口", "TCP ${st.me.port}")
                InfoCard(R.drawable.ms_open_folder, "接收目录", st.me.downloads)
                SettingRow(R.drawable.ms_delete, "存储", storageSub) { storageAsk = true }
                InfoCard(R.drawable.ms_via_server, "中转", relaySub)
                SettingRow(R.drawable.ms_diagnostics, "诊断信息", "版本、指纹和连接") { openPage("diag") }
                SettingRow(R.drawable.ms_info, "更新", "对照已发布的正式版") { dlg("update") }
                SettingRow(R.drawable.ms_info, "关于", "协议 v5，各端互通") { dlg("about") }
            }
        }
    }
    qrShow?.let { (title, uri) -> QrDialog(title, uri) { qrShow = null } }
    if (passDlg) ChangePasswordDialog { passDlg = false }
    if (storageAsk) {
        AlertDialog(
            onDismissRequest = { storageAsk = false },
            title = { Text("存储管理") },
            text = { Text(storageSub + "\n\n清理孤儿半成品并清除已完成的传输列表项？") },
            confirmButton = {
                TextButton({
                    val n = Native.cleanupStorage(true, true)
                    Repo.toast.value = "已清理 $n 项"; refreshStorage(); storageAsk = false
                }) { Text("清理") }
            },
            dismissButton = { TextButton({ storageAsk = false }) { Text("取消") } }
        )
    }
    if (prevAsk) {
        AlertDialog(
            onDismissRequest = { prevAsk = false },
            title = { Text("用上一份备份覆盖本机") },
            text = { Text("服务器保留当前这份加密备份，并用上一份覆盖本机身份和历史。没有上一份时不会改本机。恢复密钥仍然只在你手里。") },
            confirmButton = { TextButton({ prevAsk = false; Repo.toast.value = Native.accountPullPrev() }) { Text("覆盖本机") } },
            dismissButton = { TextButton({ prevAsk = false }) { Text("取消") } }
        )
    }
}

@Composable
fun ChangePasswordDialog(onDismiss: () -> Unit) {
    val p = LocalPalette.current
    var old by remember { mutableStateOf("") }
    var neu by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val mask = if (show) VisualTransformation.None else PasswordVisualTransformation()
    val ok = !busy && old.isNotEmpty() && neu.length >= 8 && neu == again && neu != old
    LsmAlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text("修改密码") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("填写当前密码和新密码。至少 8 位。服务器只保存密码哈希，聊天备份会用新密码重新加密。", style = MaterialTheme.typography.bodySmall, color = p.fg2)
            OutlinedTextField(old, { old = it; err = "" }, label = { Text("当前密码") }, singleLine = true, visualTransformation = mask, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(neu, { neu = it; err = "" }, label = { Text("新密码") }, singleLine = true, visualTransformation = mask, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(again, { again = it; err = "" }, label = { Text("再输入一次新密码") }, singleLine = true, visualTransformation = mask, modifier = Modifier.fillMaxWidth())
            TextButton({ show = !show }) { Text(if (show) "隐藏密码" else "显示密码") }
            if (neu.isNotEmpty() && again.isNotEmpty() && neu != again) Text("两次新密码不一致", color = p.error, style = MaterialTheme.typography.bodySmall)
            if (err.isNotEmpty()) Text(err, color = p.error, style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = {
        TextButton(enabled = ok, onClick = {
            busy = true; err = ""
            val o = old; val n = neu
            thread {
                val r = Native.accountChangePassword(o, n)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    busy = false
                    if (r.isEmpty()) { Repo.toast.value = "密码已修改"; onDismiss() } else err = r
                }
            }
        }) { Text(if (busy) "正在修改…" else "修改") }
    }, dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("取消") } })
}

@Composable
fun FilesPane(st: AppState, sub: Int, onSub: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Segment(sub == 0, R.drawable.ms_transfers, "传输", Modifier.weight(1f).testTag("LSMF_nav_transfers")) { onSub(0) }
            Segment(sub == 1, R.drawable.ms_open_folder, "文件站", Modifier.weight(1f).testTag("LSMF_nav_files")) { onSub(1) }
        }
        Box(Modifier.weight(1f)) { if (sub == 0) Transfers(st) else FilesSite(st) }
    }
}

@Composable
fun ContactsPane(st: AppState, q: String, openFp: (String) -> Unit) {
    val p = LocalPalette.current
    val list = st.contacts.filter { q.isBlank() || it.name.contains(q, true) || it.fp.contains(q, true) }
    if (list.isEmpty()) { EmptyState(R.drawable.ms_add_contact, "还没有联系人", "同一 Wi-Fi 下运行本软件的设备会自动出现在这里。"); return }
    LazyColumn(Modifier.fillMaxSize().testTag("LSMF_nav_contacts"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.fp }) { k ->
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(22.dp)).background(p.chip).border(1.dp, p.divider, RoundedCornerShape(22.dp)).clickable { openFp(k.fp) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(k.name, k.fp, 48.dp, k.online, p.chip); Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(k.name, fontSize = 16.sp, color = p.fg, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((if (k.trust == 1) "已信任" else if (k.trust == 2) "已屏蔽" else "未信任") + " · " + (if (k.online) "在线" else "离线"), style = MaterialTheme.typography.bodyMedium, color = p.fg2)
                }
            }
        }
    }
}

@Composable
fun FilesSite(st: AppState) {
    val info = remember { Native.storageInfo() }
    val files = remember(st.convs(), st.transfers) {
        st.convs().flatMap { c -> Repo.messages(c.id).filter { it.kind == 1 && !isStickerName(it.file) }.map { it } }
            .sortedByDescending { it.ts }.take(200)
    }
    LazyColumn(Modifier.fillMaxSize().testTag("LSMF_nav_files"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { InfoCard(R.drawable.ms_open_folder, "文件站", (info.ifBlank { "存储信息不可用" }) + "\n" + st.me.downloads) }
        if (files.isEmpty() && st.transfers.isEmpty()) item { EmptyState(R.drawable.ms_open_folder, "暂无文件", "在聊天中发送或接收的文件会出现在这里。") }
        items(st.transfers, key = { "t-" + it.id }) { t ->
            InfoCard(fileIcon(t.name), t.name, (if (t.out) "发送" else "接收") + " · " + xferZh(t.state))
        }
        items(files, key = { it.id }) { m ->
            InfoCard(if (isImageName(m.file)) R.drawable.ms_image else R.drawable.ms_file, m.file, if (isImageName(m.file)) "图片" else "文件")
        }
    }
}

@Composable
fun DiagScreen(back: () -> Unit) {
    val p = LocalPalette.current
    androidx.activity.compose.BackHandler { back() }
    Column(Modifier.fillMaxSize().background(p.window).statusBarsPadding().navigationBarsPadding().testTag("LSMF_nav_diagnostics")) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Ic(R.drawable.ms_back, "返回", p.fg) }
            Text("诊断信息", style = MaterialTheme.typography.titleLarge, color = p.fg)
        }
        DiagCards(Native.diagnostics(), Modifier.weight(1f))
    }
}
