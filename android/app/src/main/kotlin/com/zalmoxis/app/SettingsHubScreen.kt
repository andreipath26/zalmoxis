package com.zalmoxis.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal data class SettingsCategory(val id:String,val title:String,val summary:String,val keywords:Set<String>)
internal object SettingsCatalog {
    val categories = listOf(
        SettingsCategory("personalization","Personalization","Choose the active assistant style.",setOf("profile","persona","assistant","style","language","instructions")),
        SettingsCategory("appearance","Appearance & accessibility","Theme and Android accessibility options.",setOf("dark","light","system","contrast","text","motion","talkback","font")),
        SettingsCategory("ai","AI & intelligence","Choose models and review local-first behavior.",setOf("model","runtime","automatic","local","remote","air","inference","installed models","license","provenance")),
        SettingsCategory("voice","Voice & conversation","Dictation, speech output, and optional local voices.",setOf("microphone","speech","recognition","synthesis","voice pack","captions","dictation")),
        SettingsCategory("memory","Memory & knowledge","Review and manage information Zalmoxis keeps.",setOf("facts","documents","knowledge","retention","export","embedding")),
        SettingsCategory("research","Internet & research","Control public research and open the research workspace.",setOf("internet","web","online","sources","multilingual","search","scheduled","background research")),
        SettingsCategory("autonomy","Autonomy & proactive assistance","Review reminders and safety controls.",setOf("assist","act","delegate","approval","emergency stop","reminder","quiet hours")),
        SettingsCategory("connections","Connections & integrations","Manage connected agents and external services.",setOf("provider","agent","mcp","pairing","credential","account","integration")),
        SettingsCategory("privacy","Privacy & security","Check Android permissions and open system controls.",setOf("permission","microphone","calendar","camera","biometric","security","privacy","authorization","scoped grant","revoke")),
        SettingsCategory("storage","Storage, backup & data","Inspect app cache and remove temporary files.",setOf("space","backup","restore","delete","export","cache","models","storage","temporary files")),
        SettingsCategory("performance","Performance & battery","Review model resources and downloads.",setOf("memory","ram","thermal","battery","download","performance","power saving")),
        SettingsCategory("notifications","Notifications","Manage notification permission and channels.",setOf("alerts","reminders","quiet hours","channel","proactive","daily limit")),
        SettingsCategory("advanced","Advanced & diagnostics","Open runtime diagnostics and technical tools.",setOf("benchmark","telemetry","logs","device","offline","audit","developer")),
        SettingsCategory("about","About Zalmoxis","Version, updates, documentation, and licensing.",setOf("version","update","repository","license","help","terms","threat model","third-party notices")),
    )
    fun search(query:String):List<SettingsCategory> {
        val q=query.trim().lowercase(Locale.ROOT)
        return if(q.isEmpty()) categories else categories.filter { c ->
            c.title.lowercase(Locale.ROOT).contains(q) || c.summary.lowercase(Locale.ROOT).contains(q) ||
                c.keywords.any { it.lowercase(Locale.ROOT).contains(q) }
        }
    }
    fun byId(id:String)=categories.firstOrNull { it.id==id }
}

internal data class VoiceSettingsSnapshot(val voiceMode:String,val voicePack:String?,val preferKokoro:Boolean,val kokoroVoiceId:String?,val dictationLanguage:String)

@Composable
internal fun SettingsHubScreen(
    onBack:()->Unit,
    onModels:()->Unit,
    onKnowledge:()->Unit,
    onResearch:()->Unit,
    onConnections:()->Unit,
    onDiagnostics:()->Unit,
    onWorkspace:()->Unit,
    themeMode:String,
    onThemeChange:(String)->Unit,
    initialCategory:String?=null,
    memoryCore:LocalMemoryCore?=null,
    onVoiceSettingsChanged:(VoiceSettingsSnapshot)->Unit={},
    modifier:Modifier=Modifier,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(initialCategory) { selectedId = initialCategory?.let(SettingsCatalog::byId)?.id }
    var query by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled=selectedId!=null) { selectedId=null }
    val category=selectedId?.let(SettingsCatalog::byId)
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=18.dp, vertical=14.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            TextButton(onClick={ if(selectedId!=null) selectedId=null else onBack() }) { Text(if(selectedId!=null) "‹ Settings" else "‹ Back") }
            Column(Modifier.weight(1f)) {
                Text(category?.title ?: "Settings", style=MaterialTheme.typography.headlineSmall)
                Text(category?.summary ?: "Adjust Zalmoxis when you need to. Core features do not require an account or API key.", style=MaterialTheme.typography.bodyMedium, color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if(category==null) {
            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("Search settings")},singleLine=true)
            val matches=SettingsCatalog.search(query)
            if(matches.isEmpty()) Text("No settings match “$query”. Try voice, memory, or research.")
            matches.forEach { item ->
                Card(Modifier.fillMaxWidth().clickable(role=Role.Button){selectedId=item.id}) {
                    Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(item.title,style=MaterialTheme.typography.titleMedium)
                        Text(item.summary,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else when(category.id) {
            "personalization" -> PersonalizationSettings()
            "appearance" -> AppearanceSettings(themeMode,onThemeChange)
            "ai" -> ModelIntelligenceSettings(onModels)
            "voice" -> VoiceSettingsScreen(onVoiceSettingsChanged)
            "memory" -> NavigationSettings("Knowledge", "Review saved facts, source details, documents, and corrections in the Knowledge library.", "Open Knowledge", onKnowledge)
            "research" -> ResearchControlsSettings(onResearch)
            "autonomy" -> AutonomySettings(memoryCore,onDiagnostics,onWorkspace)
            "connections" -> NavigationSettings("Connections", "A configured provider is not necessarily authenticated or available. Review live connection status and pairing in the Connections workspace.", "Open connections", onConnections)
            "privacy" -> PrivacySecuritySettings()
            "storage" -> StorageDataSettings(onModels)
            "performance" -> DevicePerformanceSettings(onModels)
            "notifications" -> ProactiveNotificationSettings()
            "advanced" -> NavigationSettings("Diagnostics", "Runtime and audit details are kept separate from ordinary assistant workflows.", "Open diagnostics", onDiagnostics)
            "about" -> AboutInformationSettings()
        }
    }
}

@Composable private fun PersonalizationSettings() {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("zalmoxis_security",Context.MODE_PRIVATE)}
    var persona by remember{mutableStateOf(prefs.getString("active_persona","FRIDAY")?:"FRIDAY")}
    var expanded by remember{mutableStateOf(false)}
    val options: List<com.zalmoxis.app.skills.SkillPersona> = remember { listOf(com.zalmoxis.app.skills.SkillPersona.FRIDAY, com.zalmoxis.app.skills.SkillPersona.DUME, com.zalmoxis.app.skills.SkillPersona.KAREN) }
    Text("Active style",style=MaterialTheme.typography.titleMedium)
    Text("The selected persona is shared with Chat. It does not change permissions or bypass action approval.")
    OutlinedButton(onClick={expanded=true}){Text("Style: ${persona.lowercase().replaceFirstChar{it.uppercase()}}")}
    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
        options.forEach { option -> DropdownMenuItem(text={Text(option.name.lowercase().replaceFirstChar{it.uppercase()})},onClick={
            persona=option.name; prefs.edit().putString("active_persona",persona).apply(); expanded=false
        }) }
    }
}

@Composable private fun AppearanceSettings(themeMode:String,onThemeChange:(String)->Unit) {
    Text("Theme",style=MaterialTheme.typography.titleMedium)
    listOf("SYSTEM" to "Use device setting","DARK" to "Dark","LIGHT" to "Light").forEach{(value,label)->
        Row(Modifier.fillMaxWidth().clickable(role=Role.RadioButton){onThemeChange(value)}.padding(vertical=4.dp)) {
            RadioButton(selected=themeMode.equals(value,true),onClick={onThemeChange(value)})
            Column(Modifier.padding(start=8.dp,top=8.dp)){Text(label);if(value=="SYSTEM")Text("Follows Android’s light or dark setting.",style=MaterialTheme.typography.bodySmall)}
        }
    }
    Text("Text scaling, TalkBack, high contrast, keyboard behavior, and reduced motion follow Android accessibility settings.")
    val context=LocalContext.current
    OutlinedButton(onClick={openSystemSettings(context,Settings.ACTION_ACCESSIBILITY_SETTINGS)}){Text("Open Android accessibility settings")}
}

@Composable private fun IntelligenceSettings(onModels:()->Unit) {
    Text("Automatic model selection is recommended when available. Model compatibility and resource use are checked by the model manager.")
    Button(onClick=onModels){Text("Open models and downloads")}
    Text("Deterministic offline capabilities can work without a language model. Online research and remote inference are separate actions and require network access or an authorized provider.")
}

@Composable private fun VoiceSettingsScreen(onChanged:(VoiceSettingsSnapshot)->Unit) {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("zalmoxis_speech",Context.MODE_PRIVATE)}
    var mode by remember{mutableStateOf(VoiceMode.read(prefs.getString("voice_mode",null)))}
    var pack by remember{mutableStateOf(prefs.getString("voice_pack",null))}
    var preferKokoro by remember{mutableStateOf(prefs.getBoolean("prefer_kokoro",false))}
    var kokoroVoice by remember{mutableStateOf(prefs.getString("kokoro_voice_id",null))}
    var dictation by remember{mutableStateOf(prefs.getString("dictation_language","system")?:"system")}
    var menu by remember{mutableStateOf(false)}
    val languages=listOf("system" to "Device language","en-US" to "English (US)","en-GB" to "English (UK)","fr-FR" to "Français","ro-RO" to "Română","es-ES" to "Español","de-DE" to "Deutsch","it-IT" to "Italiano","pt-BR" to "Português (Brasil)","hi-IN" to "हिन्दी","zh-CN" to "中文","ja-JP" to "日本語")
    fun publish()=onChanged(VoiceSettingsSnapshot(mode.name,pack,preferKokoro,kokoroVoice,dictation))
    Text("Dictation language",style=MaterialTheme.typography.titleMedium)
    OutlinedButton(onClick={menu=true}){Text("Language: ${languages.firstOrNull{it.first==dictation}?.second?:dictation}")}
    DropdownMenu(expanded=menu,onDismissRequest={menu=false}){languages.forEach{(tag,label)->DropdownMenuItem(text={Text(label)},onClick={
        dictation=tag;prefs.edit().putString("dictation_language",tag).apply();menu=false;publish()
    })}}
    Text("Speech output",style=MaterialTheme.typography.titleMedium)
    VoiceExperienceSettings(enabled=true,mode=mode,onMode={mode=it;prefs.edit().putString("voice_mode",it.name).apply();publish()},locale=Locale.getDefault(),preferred=pack,onPreferred={pack=it;prefs.edit().putString("voice_pack",it).apply();publish()})
    KokoroSettings(enabled=true,preferred=preferKokoro,locale=Locale.getDefault(),voiceId=kokoroVoice,onVoice={kokoroVoice=it;prefs.edit().putString("kokoro_voice_id",it).apply();publish()},onPreferred={preferKokoro=it;prefs.edit().putBoolean("prefer_kokoro",it).apply();publish()})
    Text("Optional voice downloads contact their model host. Installed local voices do not require a model API key.")
}

@Composable private fun NavigationSettings(title:String,description:String,button:String,onClick:()->Unit) {
    Text(title,style=MaterialTheme.typography.titleMedium)
    Text(description)
    Button(onClick=onClick){Text(button)}
}

@Composable private fun ResearchSettings(onResearch:()->Unit) {
    val context=LocalContext.current
    var publicResearch by remember{mutableStateOf(ReachPolicy.publicEnabled(context))}
    var automaticResearch by remember{mutableStateOf(ReachPolicy.automaticEnabled(context))}
    Text("Public internet research",style=MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Column(Modifier.weight(1f)){Text("Allow public research");Text("Applies only when you start a research action; it does not make internet research available offline.",style=MaterialTheme.typography.bodySmall)}
        Switch(checked=publicResearch,onCheckedChange={enabled->publicResearch=enabled;ReachPolicy.setPublic(context,enabled);if(!enabled){automaticResearch=false;ReachPolicy.setAutomatic(context,false);ReachPolicy.setBackground(context,false)}})
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Column(Modifier.weight(1f)){Text("Suggest research from Chat");Text("Supported questions may be routed to public sources.",style=MaterialTheme.typography.bodySmall)}
        Switch(checked=automaticResearch,enabled=publicResearch,onCheckedChange={automaticResearch=it;ReachPolicy.setAutomatic(context,it)})
    }
    Button(onClick=onResearch){Text("Open Research")}
}

@Composable private fun AutonomySettings(memoryCore:LocalMemoryCore?,onDiagnostics:()->Unit,onWorkspace:()->Unit) {
    var summary by remember{mutableStateOf("Loading current safety state…")}
    LaunchedEffect(memoryCore){summary=if(memoryCore==null)"Open Safety & Audit to inspect current permissions and approval controls." else runCatching{
        val state=memoryCore.getAutonomySettings()
        "Current mode: ${state.tier.name.lowercase().replaceFirstChar{it.uppercase()}}. Emergency stop: ${if(state.emergencyStopActive)"active" else "off"}."
    }.getOrElse{"Safety state is unavailable. Open Safety & Audit to inspect it."}}
    Text(summary)
    Text("Consequential actions remain subject to existing approval and authorization rules.")
    com.zalmoxis.app.proactive.BackgroundAssistanceSettings()
    Button(onClick=onDiagnostics){Text("Open Safety & Audit controls")}
    OutlinedButton(onClick=onWorkspace){Text("Open automations in Workspace")}
}

@Composable private fun PrivacySettings() {
    val context=LocalContext.current
    var revision by remember{mutableIntStateOf(0)}
    val permissions=remember(context,revision){buildList{
        add("Microphone" to isPermissionGranted(context,Manifest.permission.RECORD_AUDIO))
        add("Camera" to isPermissionGranted(context,Manifest.permission.CAMERA))
        add("Calendar" to isPermissionGranted(context,Manifest.permission.READ_CALENDAR))
        if(Build.VERSION.SDK_INT>=33)add("Notifications" to isPermissionGranted(context,Manifest.permission.POST_NOTIFICATIONS))
    }}
    Text("Android permission status",style=MaterialTheme.typography.titleMedium)
    permissions.forEach{(name,granted)->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Text(name);Text(if(granted)"Allowed" else "Not allowed",color=if(granted)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }}
    OutlinedButton(onClick={revision++}){Text("Refresh permission status")}
    Button(onClick={openAppDetails(context)}){Text("Open app permissions")}
    Text("Zalmoxis does not enable restricted Android services automatically.")
}

@Composable private fun StorageSettings() {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var refresh by remember{mutableIntStateOf(0)}
    var bytes by remember{mutableStateOf(0L)}
    var confirm by remember{mutableStateOf(false)}
    var clearing by remember{mutableStateOf(false)}
    LaunchedEffect(refresh){bytes=withContext(Dispatchers.IO){directoryBytes(context.cacheDir)}}
    Text("Temporary app cache",style=MaterialTheme.typography.titleMedium)
    Text(formatBytes(bytes))
    Text("Clearing cache removes temporary files only. It does not delete saved conversations, Knowledge, or installed model files.")
    OutlinedButton(onClick={confirm=true},enabled=!clearing){Text(if(clearing)"Clearing…" else "Clear temporary cache")}
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Clear temporary cache?")},text={Text("Temporary files will be removed. Saved conversations and Knowledge are not included.")},confirmButton={TextButton(onClick={
        confirm=false;clearing=true;scope.launch{withContext(Dispatchers.IO){context.cacheDir.listFiles()?.forEach{it.deleteRecursively()}};refresh++;clearing=false}
    }){Text("Clear cache")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
}

@Composable private fun PerformanceSettings(onModels:()->Unit) {
    Text("Model loading checks device compatibility and adapts to available memory. Avoid keeping several large models loaded at once.")
    Button(onClick=onModels){Text("Review model storage and resources")}
    Text("Battery, thermal, and background execution limits are ultimately enforced by Android and the device.")
}

@Composable private fun NotificationSettings() {
    val context=LocalContext.current
    Text("Notification channels are controlled by Android. Zalmoxis requests notification permission only where the platform requires it.")
    Button(onClick={
        val intent=if(Build.VERSION.SDK_INT>=26)Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName)
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",context.packageName,null))
        context.startActivity(intent.addNewTaskIfNeeded(context))
    }){Text("Open notification settings")}
}

@Composable private fun AboutSettings() {
    val context=LocalContext.current
    val version=remember(context){runCatching{context.packageManager.getPackageInfo(context.packageName,0).versionName}.getOrNull()?:"Unavailable"}
    Text("Zalmoxis",style=MaterialTheme.typography.titleLarge)
    Text("Version $version")
    AppUpdateSettings()
    OutlinedButton(onClick={openUrl(context,"https://github.com/andreipath26/zalmoxis")}){Text("Project repository")}
    OutlinedButton(onClick={openUrl(context,"https://github.com/andreipath26/zalmoxis/blob/main/LICENSE-SCOPE.md")}){Text("Licensing and component notices")}
    Text("Model licenses vary. Review a model’s own license before redistribution or commercial use.")
}

private fun isPermissionGranted(context:Context,permission:String)=ContextCompat.checkSelfPermission(context,permission)==PackageManager.PERMISSION_GRANTED
private fun openAppDetails(context:Context){context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",context.packageName,null)).addNewTaskIfNeeded(context))}
private fun openSystemSettings(context:Context,action:String){runCatching{context.startActivity(Intent(action).addNewTaskIfNeeded(context))}}
private fun openUrl(context:Context,url:String){runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)).addNewTaskIfNeeded(context))}}
private fun Intent.addNewTaskIfNeeded(context:Context):Intent=if(context !is Activity)addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)else this
private fun directoryBytes(file:File):Long=runCatching{file.walkTopDown().filter{it.isFile}.sumOf{it.length()}}.getOrDefault(0L)
private fun formatBytes(bytes:Long):String=when{
    bytes<1024L->"$bytes B"
    bytes<1024L*1024L->"${bytes/1024L} KB"
    else->String.format(Locale.ROOT,"%.1f MB",bytes/(1024.0*1024.0))
}
