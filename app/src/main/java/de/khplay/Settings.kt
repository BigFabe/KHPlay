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
const val MP3 = "prefer_mp3"
const val SHUFFLE = "shuffle"
const val LANGUAGE = "language"

@Composable
fun AppLanguage(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val options = remember { context.getSharedPreferences(OPTIONS,0) }
    var language by remember { mutableStateOf(options.getString(LANGUAGE,"de")!!) }
    DisposableEffect(options) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { prefs,key ->
            if(key==LANGUAGE) language=prefs.getString(LANGUAGE,"de")!!
        }
        options.registerOnSharedPreferenceChangeListener(listener)
        onDispose { options.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val config = LocalConfiguration.current
    val translated = remember(config,language) {
        Configuration(config).apply { setLocale(Locale.forLanguageTag(language)) }
    }
    val localized = remember(translated) { context.createConfigurationContext(translated) }
    // Keep the Activity as the UI context for WebView and other platform views.
    CompositionLocalProvider(LocalConfiguration provides translated, LocalResources provides localized.resources, content=content)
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
    var mb by remember { mutableIntStateOf(options.getInt(CACHE_MB,256)) }
    val sizes = listOf(64,128,256,512,1024,2048,4096,8192,16384,32768)
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Label(stringResource(R.string.settings),26)
        Options(R.string.language,listOf("Deutsch","English"),if(options.getString(LANGUAGE,"de")=="en") 1 else 0) {
            options.edit().putString(LANGUAGE,if(it==1) "en" else "de").apply()
        }
        Options(R.string.quality,listOf("FLAC","MP3"),if(mp3) 1 else 0) {
            mp3=it==1
            options.edit().putBoolean(MP3,mp3).apply()
        }
        Hint(if(mp3) R.string.mp3_hint else R.string.flac_hint)
        MinimumLength(options)
        Label(stringResource(R.string.cache_size),18,mod=Modifier.padding(top=20.dp,bottom=9.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(panel).padding(4.dp)) {
            sizes.chunked(5).forEach { row ->
                Row {
                    row.forEach { size ->
                        val active = mb == size
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (active) accent else panel).clickable {
                                mb = size
                                options.edit().putInt(CACHE_MB, size).apply()
                            }.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                            Label(if (size < 1024) "$size MB" else "${size / 1024} GB",
                                14, color = if (active) bg else cream, lines = 2)
                        }
                    }
                }
            }
        }
        Hint(R.string.cache_hint)
        HorizontalDivider(Modifier.padding(vertical=21.dp),color=panel)
        account()
        HorizontalDivider(Modifier.padding(vertical=21.dp),color=panel)
        LastFmSettings(options)
        HistorySettings(options)
    }
}

@Composable
fun AccountSettings(signedIn:Boolean, busy:Boolean, manage:()->Unit, signOut:()->Unit) {
    Label(stringResource(R.string.account),18)
    Hint(if(signedIn) R.string.account_on else R.string.sign_info)
    Row(Modifier.padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Button(onClick=manage,enabled=!busy,colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=bg)) { Label(stringResource(if(signedIn) R.string.manage else R.string.sign_in),15,color=bg) }
        if(signedIn) OutlinedButton(onClick=signOut,enabled=!busy) { Label(stringResource(R.string.sign_out),15) }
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
        Hint(R.string.last_hint)
        if(!setup && !pending) {
            TextButton(onClick={setup=true}) { Text(stringResource(R.string.setup)) }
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
}

@Composable
private fun MinimumLength(options:SharedPreferences) {
    var seconds by remember { mutableIntStateOf(options.getInt(MIN_SECONDS,0)) }
    var editing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top=18.dp),verticalAlignment=Alignment.CenterVertically) {
        Label(stringResource(R.string.minimum),18,lines=2,mod=Modifier.weight(1f))
        Row(Modifier.clip(RoundedCornerShape(14.dp)).background(panel).clickable { editing=true }
            .padding(horizontal=14.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Label(if(seconds==0) stringResource(R.string.off) else clock(seconds*1000L),16,color=accent)
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Rounded.Edit,stringResource(R.string.change_min),Modifier.size(18.dp),tint=accent)
        }
    }
    Hint(R.string.min_help)
    val localizedStrings=LocalResources.current
    if(editing) {
        var input by remember { mutableStateOf(if(seconds==0) "" else seconds.toString()) }
        AlertDialog(onDismissRequest={editing=false},title={Text(localizedStrings.getString(R.string.minimum))},text={
            Column {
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
