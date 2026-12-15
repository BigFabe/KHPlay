package de.khplay

import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import java.util.Locale
import kotlinx.coroutines.*

const val OPTIONS = "options"
const val CACHE_MB = "cache_mb"
const val DEFAULT_CACHE_MB = 4096
const val MP3 = "prefer_mp3"
const val SHUFFLE = "shuffle"
const val LANGUAGE = "language"

internal fun appLocale(choice: String?, system: Locale): Locale = when (choice) {
    "de" -> Locale.GERMAN
    "en" -> Locale.ENGLISH
    else -> if (system.language in setOf("de","en")) system else Locale.ENGLISH
}

private val LanguageChoice = compositionLocalOf<String?> { null }

@Composable
fun AppLanguage(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val options = remember { context.getSharedPreferences(OPTIONS,0) }
    var language by remember { mutableStateOf(options.getString(LANGUAGE,null)) }
    DisposableEffect(options) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { prefs,key ->
            if(key==LANGUAGE) language=prefs.getString(LANGUAGE,null)
        }
        options.registerOnSharedPreferenceChangeListener(listener)
        onDispose { options.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val config = LocalConfiguration.current
    val translated = remember(config,language) {
        Configuration(config).apply { setLocale(appLocale(language,config.locales[0])) }
    }
    val localized = remember(translated) { context.createConfigurationContext(translated) }
    // Keep the Activity as the UI context for WebView and other platform views.
    CompositionLocalProvider(LanguageChoice provides language, LocalConfiguration provides translated,
        LocalResources provides localized.resources, content=content)
}

@Composable
private fun Options(title:Int, choices:List<String>,selected:Int, onPick:(Int)->Unit) {
    Label(stringResource(title),18,mod=Modifier.padding(top=20.dp,bottom=9.dp))
    val shape=RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(panel).padding(4.dp)) {
        choices.forEachIndexed { index, text ->
            val active=index==selected
            Box(Modifier.weight(1f).clip(shape).background(if(active) accent else panel)
                .clickable { if(!active) onPick(index) }.padding(vertical=12.dp),
                contentAlignment=Alignment.Center) {
                Label(text,15,color=if(active) bg else cream)
            }
        }
    }
}

@Composable
fun SettingsPage(options: SharedPreferences, account: @Composable () -> Unit) {
    var mp3 by remember { mutableStateOf(options.getBoolean(MP3,false)) }
    var mb by remember { mutableIntStateOf(options.getInt(CACHE_MB,DEFAULT_CACHE_MB)) }
    val sizes = listOf(64,128,256,512,1024,2048,4096,8192,16384,32768)
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = LocalOverlayBottom.current).padding(20.dp)) {
        Label(stringResource(R.string.settings),26)
        val languages = listOf(null,"de","en")
        Options(R.string.language,listOf("System","Deutsch","English"),
            languages.indexOf(LanguageChoice.current).coerceAtLeast(0)) {
            options.edit().putString(LANGUAGE,languages[it]).apply()
        }
        Options(R.string.quality,listOf("FLAC","MP3"),if(mp3) 1 else 0) {
            mp3=it==1
            options.edit().putBoolean(MP3,mp3).apply()
        }
        Spacer(Modifier.height(12.dp))
        MinimumLength(options)
        var choosingCache by remember { mutableStateOf(false) }
        fun sizeLabel(value: Int) = if (value < 1024) "$value MB" else "${value / 1024} GB"
        SettingRow(stringResource(R.string.cache_size),sizeLabel(mb)) { choosingCache=true }
        if (choosingCache) {
            AlertDialog(onDismissRequest={choosingCache=false},
                title={Label(stringResource(R.string.cache_size),20)},
                text={
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        sizes.chunked(2).forEach { pair ->
                            Row {
                                pair.forEach { size ->
                                    Row(Modifier.weight(1f).heightIn(min=48.dp).clickable {
                                        mb=size
                                        options.edit().putInt(CACHE_MB,size).apply()
                                        choosingCache=false
                                    },verticalAlignment=Alignment.CenterVertically) {
                                        RadioButton(selected=size==mb,onClick=null)
                                        Label(sizeLabel(size),15,mod=Modifier.padding(start=8.dp))
                                    }
                                }
                            }
                        }
                    }
                },confirmButton={TextButton(onClick={choosingCache=false}) { Text(stringResource(R.string.cancel)) }})
        }
        WeatherSettings()
        HorizontalDivider(Modifier.padding(vertical=12.dp),color=panel)
        account()
        LastFmSettings(options)
    }
}

@Composable
private fun SettingRow(title: String, value: String, enabled: Boolean=true, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled=enabled,onClick=click)
        .heightIn(min=54.dp).padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
        Label(title,17,lines=2,mod=Modifier.weight(1f))
        Label(value,15,color=if(enabled) accent else quiet,lines=2,mod=Modifier.widthIn(max=155.dp))
        Icon(Icons.Rounded.ChevronRight,null,Modifier.size(22.dp),quiet)
    }
}

@Composable
fun AccountSettings(signedIn:Boolean, busy:Boolean, signIn:()->Unit, signOut:()->Unit) {
    if (signedIn) {
        Row(Modifier.fillMaxWidth().heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically) {
            Label("KHInsider",17,mod=Modifier.weight(1f))
            TextButton(onClick=signOut,enabled=!busy) {
                Label(stringResource(R.string.sign_out),15,color=if(busy) quiet else accent)
            }
        }
    } else {
        SettingRow("KHInsider",stringResource(R.string.login_short),!busy,signIn)
    }
}

@Composable fun Hint(text:Int) = Label(stringResource(text),14,false,quiet,5,Modifier.padding(top=7.dp))

@Composable
fun LastFmSettings(options:SharedPreferences) {
    val context=LocalContext.current
    val api=remember { LastFm(options) }
    val scope=rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(options) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { _,_ -> revision++ }
        options.registerOnSharedPreferenceChangeListener(listener)
        onDispose { options.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var setup by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val username=remember(revision) { options.getString(LAST_USER,null) }
    val pending=options.getBoolean(LAST_PENDING,false)
    fun browse(url:String) {
        val intent=android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url))
        context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun reset() {
        api.disconnect()
        key=""
        secret=""
        error=false
        setup=false
    }
    if (username == null && !setup && !pending) {
        SettingRow("Last.fm",stringResource(R.string.setup)) { setup=true }
        return
    }
    Label("Last.fm",20)
    if(username!=null) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(username,16,color=accent)
                Label(stringResource(R.string.scrobble),15,false,quiet)
            }
            Switch(checked=options.getBoolean(SCROBBLING,false),onCheckedChange={
                options.edit().putBoolean(SCROBBLING,it).apply()
            })
        }
        if(options.getBoolean(LAST_ERROR,false)) Hint(R.string.scrobble_error)
        else options.getString(LAST_SENT,null)?.let { Label(stringResource(R.string.last_ok)+" · "+it,14,false,quiet) }
        Hint(R.string.last_missing)
        TextButton(onClick=::reset) { Text(stringResource(R.string.disconnect)) }
    } else {
        if(pending) Hint(R.string.finish_info)
        else {
            Hint(R.string.api_info)
            TextButton(onClick={runCatching { browse("https://www.last.fm/api/account/create") }.onFailure { error=true }}) {
                Text(stringResource(R.string.get_key))
            }
            OutlinedTextField(key,{key=it.trim()},Modifier.fillMaxWidth(),singleLine=true,
                label={Text(stringResource(R.string.api_key))})
            OutlinedTextField(secret,{secret=it.trim()},Modifier.fillMaxWidth(),singleLine=true,
                visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),
                label={Text("Shared Secret")})
        }
        if(error) Hint(R.string.last_error)
        Button(modifier=Modifier.padding(top=14.dp),enabled=!working && (pending || (key.length==32 && secret.isNotEmpty())),
            onClick={
                working=true
                error=false
                scope.launch {
                    try {
                        if(pending) withContext(Dispatchers.IO) { api.finish() }
                        else {
                            val link=withContext(Dispatchers.IO) { api.begin(key,secret) }
                            secret=""
                            browse(link)
                        }
                    } catch(e:Exception) {
                        if(e is CancellationException) throw e
                        error=true
                    } finally { working=false }
                }
            }) { Text(stringResource(if(pending) R.string.finish else R.string.connect)) }
        TextButton(onClick=::reset,enabled=!working) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun MinimumLength(options:SharedPreferences) {
    var seconds by remember { mutableIntStateOf(options.getInt(MIN_SECONDS,0)) }
    var editing by remember { mutableStateOf(false) }
    SettingRow(stringResource(R.string.minimum),if(seconds==0) stringResource(R.string.off) else clock(seconds*1000L)) {
        editing=true
    }
    val localizedStrings=LocalResources.current
    if(editing) {
        var input by remember { mutableStateOf(if(seconds==0) "" else seconds.toString()) }
        AlertDialog(onDismissRequest={editing=false},title={Text(localizedStrings.getString(R.string.minimum))},text={
            Column {
                Hint(R.string.min_help)
                OutlinedTextField(input,{ if(it.length<=5 && it.all(Char::isDigit)) input=it },
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,
                    label={Text(localizedStrings.getString(R.string.seconds))},placeholder={Text("0")})
                Row(Modifier.fillMaxWidth().padding(top=8.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                    listOf(0,15,30,60).forEach { value ->
                        TextButton(onClick={input=value.toString()}) {
                            Text(if(value==0) localizedStrings.getString(R.string.off) else "${value}s")
                        }
                    }
                }
            }
        },confirmButton={
            TextButton(onClick={
                seconds=input.toIntOrNull() ?: 0
                options.edit().putInt(MIN_SECONDS,seconds).apply()
                editing=false
            }) { Text(localizedStrings.getString(R.string.save)) }
        },dismissButton={TextButton(onClick={editing=false}) { Text(localizedStrings.getString(R.string.cancel)) }})
    }
}

@Composable
private fun WeatherSettings() {
    val live = LocalLake.current.weather
    var details by remember { mutableStateOf(false) }
    val summary = if (live == null) stringResource(R.string.no_weather)
        else "${live.celsius} °C · ${stringResource(live.sky.title)}"
    SettingRow(stringResource(R.string.weather_title),summary) { details=true }
    if (details) {
        AlertDialog(onDismissRequest={details=false},title={Label("Breezy Weather",20)},text={
            Column {
                if (live == null) Label(stringResource(R.string.weather_hint),15,false,quiet,8)
                else {
                    val time = java.time.Instant.ofEpochSecond(live.time).atZone(java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                    Label("$summary · ${live.wind} km/h",16,color=accent,lines=2)
                    Label(stringResource(R.string.weather_time,time),14,false,quiet)
                }
            }
        },confirmButton={TextButton(onClick={details=false}) { Text(stringResource(R.string.close)) }})
    }
}
