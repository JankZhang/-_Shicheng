package com.example.ui.focus

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.system.FocusBlockerAccessibilityService
import com.example.ui.ShichengViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.TonalPillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
internal data class InstalledAppEntry(
    val packageName: String,
    val label: String,
    val searchKey: String,
    val initialChar: String,
    val badgeColorIndex: Int
)

private enum class WhitelistFilter(val label: String) {
    ALL("全部"),
    ALLOWED("已允许"),
    BLOCKED("已拦截")
}

private val PlaceholderPalette = listOf(
    Color(0xFF4F6AF5),
    Color(0xFF0E9F8E),
    Color(0xFFE08727),
    Color(0xFF7B61FF),
    Color(0xFFD95375),
    Color(0xFF3E8EBF)
)

/**
 * In-memory cache for installed launcher apps and rasterized ImageBitmap icons.
 * Keeps scrolling locked at 60/120fps and makes re-entering the whitelist instant.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal object InstalledAppsCache {
    private const val LIST_TTL_MS = 60_000L

    private val iconDispatcher = Dispatchers.Default.limitedParallelism(3)
    private val iconLru = LruCache<String, ImageBitmap>(200)

    @Volatile
    private var cachedApps: List<InstalledAppEntry>? = null

    @Volatile
    private var cachedAtMs: Long = 0L

    fun peekApps(): List<InstalledAppEntry>? = cachedApps

    fun getIcon(packageName: String): ImageBitmap? = iconLru.get(packageName)

    suspend fun loadApps(context: Context, forceRefresh: Boolean = false): List<InstalledAppEntry> {
        val now = System.currentTimeMillis()
        val existing = cachedApps
        if (!forceRefresh && existing != null && (now - cachedAtMs) < LIST_TTL_MS) {
            return existing
        }
        return withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val collator = Collator.getInstance(Locale.CHINA)
            val seen = HashSet<String>(128)
            val result = ArrayList<InstalledAppEntry>(128)
            val resolved = pm.queryIntentActivities(intent, 0)
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || !seen.add(pkg)) continue
                val label = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
                val initial = label.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                result.add(
                    InstalledAppEntry(
                        packageName = pkg,
                        label = label,
                        searchKey = "${label.lowercase(Locale.ROOT)} ${pkg.lowercase(Locale.ROOT)}",
                        initialChar = initial,
                        badgeColorIndex = abs(pkg.hashCode()) % PlaceholderPalette.size
                    )
                )
            }
            result.sortWith { a, b -> collator.compare(a.label, b.label) }
            cachedApps = result
            cachedAtMs = System.currentTimeMillis()
            result
        }
    }

    suspend fun loadOrDecodeIcon(
        pm: PackageManager,
        packageName: String,
        sizePx: Int
    ): ImageBitmap? {
        iconLru.get(packageName)?.let { return it }
        return withContext(iconDispatcher) {
            iconLru.get(packageName)?.let { return@withContext it }
            val decoded = runCatching {
                val drawable = pm.getApplicationIcon(packageName)
                val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, sizePx, sizePx)
                drawable.draw(canvas)
                bmp.asImageBitmap()
            }.getOrNull()
            if (decoded != null) {
                iconLru.put(packageName, decoded)
            }
            decoded
        }
    }

    suspend fun prewarmTopIcons(
        pm: PackageManager,
        entries: List<InstalledAppEntry>,
        sizePx: Int,
        limit: Int = 18
    ) {
        withContext(iconDispatcher) {
            val count = minOf(entries.size, limit)
            for (i in 0 until count) {
                val pkg = entries[i].packageName
                if (iconLru.get(pkg) == null) {
                    runCatching {
                        val drawable = pm.getApplicationIcon(pkg)
                        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        drawable.setBounds(0, 0, sizePx, sizePx)
                        drawable.draw(canvas)
                        iconLru.put(pkg, bmp.asImageBitmap())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhitelistScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pm = remember(context) { context.applicationContext.packageManager }
    val density = LocalDensity.current
    val iconSizePx = remember(density) { (44.dp.value * density.density).roundToInt().coerceIn(72, 160) }

    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val persistedWhitelist = remember(prefs.blockerWhitelistInitialized, prefs.blockerWhitelist) {
        if (prefs.blockerWhitelistInitialized) {
            prefs.blockerWhitelist
        } else {
            FocusBlockerAccessibilityService.DEFAULT_SYSTEM_WHITELIST
        }
    }

    // Optimistic local state for 0ms tap response; coalesces DataStore writes to prevent global recompositions.
    var localWhitelist by remember { mutableStateOf(persistedWhitelist) }
    var hasPendingLocalWrite by remember { mutableStateOf(false) }

    LaunchedEffect(persistedWhitelist) {
        if (!hasPendingLocalWrite) {
            localWhitelist = persistedWhitelist
        }
    }

    LaunchedEffect(localWhitelist, hasPendingLocalWrite) {
        if (!hasPendingLocalWrite) return@LaunchedEffect
        val target = localWhitelist
        delay(220L)
        vm.saveBlockerWhitelist(target)
        hasPendingLocalWrite = false
    }

    // Flush any pending toggle immediately if user navigates back before debounce completes
    val latestWhitelist by rememberUpdatedState(localWhitelist)
    val latestHasPending by rememberUpdatedState(hasPendingLocalWrite)
    DisposableEffect(Unit) {
        onDispose {
            if (latestHasPending) {
                vm.saveBlockerWhitelist(latestWhitelist)
            }
        }
    }

    var apps by remember { mutableStateOf(InstalledAppsCache.peekApps().orEmpty()) }
    var isLoading by remember { mutableStateOf(InstalledAppsCache.peekApps() == null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterName by rememberSaveable { mutableStateOf(WhitelistFilter.ALL.name) }
    val activeFilter = remember(filterName) {
        runCatching { WhitelistFilter.valueOf(filterName) }.getOrDefault(WhitelistFilter.ALL)
    }

    // Snapshot initially-allowed apps once so allowed apps appear on top without jumping when toggled
    val initialAllowedSnapshot = remember { persistedWhitelist }

    LaunchedEffect(Unit) {
        val loaded = InstalledAppsCache.loadApps(context)
        apps = loaded
        isLoading = false
        // Prewarm the first screenful of icons asynchronously so initial view & scroll are crisp
        val initialTop = loaded.sortedByDescending { it.packageName in initialAllowedSnapshot }
        launch { InstalledAppsCache.prewarmTopIcons(pm, initialTop, iconSizePx, limit = 18) }
    }

    val orderedApps = remember(apps, initialAllowedSnapshot) {
        if (initialAllowedSnapshot.isEmpty()) {
            apps
        } else {
            val allowedFirst = ArrayList<InstalledAppEntry>(apps.size)
            val rest = ArrayList<InstalledAppEntry>(apps.size)
            for (item in apps) {
                if (item.packageName in initialAllowedSnapshot) {
                    allowedFirst.add(item)
                } else {
                    rest.add(item)
                }
            }
            allowedFirst.addAll(rest)
            allowedFirst
        }
    }

    val allowedInstalledCount by remember(orderedApps, localWhitelist) {
        derivedStateOf {
            var count = 0
            for (item in orderedApps) {
                if (item.packageName in localWhitelist) count++
            }
            count
        }
    }

    val filteredApps by remember(orderedApps, searchQuery, activeFilter, localWhitelist) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            val out = ArrayList<InstalledAppEntry>(orderedApps.size)
            for (item in orderedApps) {
                val allowed = item.packageName in localWhitelist
                val passesFilter = when (activeFilter) {
                    WhitelistFilter.ALL -> true
                    WhitelistFilter.ALLOWED -> allowed
                    WhitelistFilter.BLOCKED -> !allowed
                }
                if (!passesFilter) continue
                if (q.isNotEmpty() && !item.searchKey.contains(q)) continue
                out.add(item)
            }
            out
        }
    }

    // Stable toggle callback so toggling one row ONLY recomposes that single row
    val onToggleApp = remember {
        { pkg: String ->
            val current = latestWhitelist
            localWhitelist = if (pkg in current) current - pkg else current + pkg
            hasPendingLocalWrite = true
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Column {
                        Text("应用屏蔽白名单", fontWeight = FontWeight.SemiBold)
                        if (!isLoading) {
                            Text(
                                "已允许 $allowedInstalledCount / 共 ${orderedApps.size} 款应用",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("whitelist_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            localWhitelist = FocusBlockerAccessibilityService.DEFAULT_SYSTEM_WHITELIST
                            hasPendingLocalWrite = true
                            vm.showMessage("已恢复默认系统白名单")
                        },
                        modifier = Modifier.testTag("whitelist_reset_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "恢复默认白名单")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Compact search field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("搜索应用名称或包名") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "清空搜索")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("whitelist_search_input")
            )

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WhitelistFilter.entries.forEach { f ->
                    val count = when (f) {
                        WhitelistFilter.ALL -> orderedApps.size
                        WhitelistFilter.ALLOWED -> allowedInstalledCount
                        WhitelistFilter.BLOCKED -> (orderedApps.size - allowedInstalledCount).coerceAtLeast(0)
                    }
                    TonalPillChip(
                        label = "${f.label} ($count)",
                        selected = activeFilter == f,
                        onClick = { filterName = f.name },
                        modifier = Modifier.testTag("whitelist_filter_${f.name.lowercase()}")
                    )
                }
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                "正在读取已安装应用…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                filteredApps.isEmpty() -> {
                    EmptyStateView(
                        icon = Icons.Default.Shield,
                        title = if (searchQuery.isNotBlank()) "未找到匹配的应用" else "该分类下暂无应用",
                        subtitle = "",
                        actionLabel = if (searchQuery.isNotBlank() || activeFilter != WhitelistFilter.ALL) "显示全部" else null,
                        onAction = if (searchQuery.isNotBlank() || activeFilter != WhitelistFilter.ALL) {
                            {
                                searchQuery = ""
                                filterName = WhitelistFilter.ALL.name
                            }
                        } else null,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("whitelist_app_list"),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        itemsIndexed(
                            items = filteredApps,
                            key = { _, item -> item.packageName },
                            contentType = { _, _ -> "whitelist_app_row" }
                        ) { index, app ->
                            val allowed = app.packageName in localWhitelist
                            WhitelistAppRow(
                                app = app,
                                allowed = allowed,
                                iconSizePx = iconSizePx,
                                showDivider = index < filteredApps.lastIndex,
                                onToggle = onToggleApp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WhitelistAppRow(
    app: InstalledAppEntry,
    allowed: Boolean,
    iconSizePx: Int,
    showDivider: Boolean,
    onToggle: (String) -> Unit
) {
    // Zero-coroutine synchronous hit when cached; bounded background decode only on cache miss
    val iconState = remember(app.packageName) {
        mutableStateOf(InstalledAppsCache.getIcon(app.packageName))
    }
    if (iconState.value == null) {
        val appContext = LocalContext.current.applicationContext
        LaunchedEffect(app.packageName) {
            iconState.value = InstalledAppsCache.loadOrDecodeIcon(
                pm = appContext.packageManager,
                packageName = app.packageName,
                sizePx = iconSizePx
            )
        }
    }
    val iconBitmap = iconState.value

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onToggle(app.packageName) }
            .testTag("whitelist_row_${app.packageName}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Crisp 44dp rounded-square app icon with instant monogram placeholder while decoding
            val bmp = iconBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "${app.label} 图标",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                val tint = PlaceholderPalette[app.badgeColorIndex]
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = app.initialChar,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tint
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(12.dp))

            Switch(
                checked = allowed,
                onCheckedChange = null
            )
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 74.dp, end = 16.dp),
                thickness = 0.6.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
        }
    }
}
