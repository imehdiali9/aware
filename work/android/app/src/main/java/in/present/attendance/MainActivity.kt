package `in`.present.attendance

import android.animation.ValueAnimator
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PresentTheme { OpeningAnimation { AccountRoot() } } }
    }
}

@Composable fun PresentApp() {
    val context = LocalContext.current
    val store = remember { Store(context) }
    var data by remember { mutableStateOf(AppData()) }
    var loaded by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var overview by rememberSaveable { mutableStateOf(false) }
    var reviewDate by rememberSaveable { mutableStateOf<String?>(null) }
    var accountEditor by rememberSaveable { mutableStateOf(false) }
    var profileEditor by rememberSaveable { mutableStateOf(false) }
    var restoring by remember { mutableStateOf<AppData?>(null) }
    val darkHeader = false
    val paperColor=Paper.toArgb(); val night=LocalNight.current
    SideEffect {
        (context as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = if (darkHeader || night) SystemBarStyle.dark(Charcoal.toArgb()) else SystemBarStyle.light(paperColor, paperColor),
            navigationBarStyle = if(night) SystemBarStyle.dark(paperColor) else SystemBarStyle.light(paperColor, paperColor)
        )
    }
    val scope = rememberCoroutineScope()
    val mutex = remember { Mutex() }
    val snack = remember { SnackbarHostState() }
    val tabStates = rememberSaveableStateHolder()
    LaunchedEffect(retry) {
        try { data = withContext(Dispatchers.IO) { store.load().let { saved -> if(saved.curriculumKey.isEmpty()) saved.profile?.let { withSemesterSubjects(saved,it,Syllabus.load(context)) } ?: saved else saved }.let { identifySyllabusSubjects(it,Syllabus.load(context)) }.also { store.save(it) } }; loaded = true; loadError = false }
        catch (_: Exception) { loadError = true }
    }
    var lastEdit by remember { mutableStateOf<ReversibleEdit?>(null) }
    suspend fun restoreEdit(edit: ReversibleEdit) {
        mutex.withLock {
            try { val restored=withContext(Dispatchers.IO){store.update{recoverEdit(it,edit)}};data=restored;lastEdit=null }
            catch(e: Exception){scope.launch{snack.showSnackbar(e.message?:"Could not undo. Your records were kept.")}}
        }
    }
    fun offerUndo(before: AppData,after: AppData,label: String) {
        val edit=ReversibleEdit(before,after,label);lastEdit=edit
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            if(snack.showSnackbar(label,"Undo",true,SnackbarDuration.Long)==SnackbarResult.ActionPerformed)restoreEdit(edit)
        }
    }
    val update: ((AppData) -> AppData) -> Unit = { transform ->
        scope.launch {
            mutex.withLock {
                try {
                    var before=data
                    val next = withContext(Dispatchers.IO) { store.update{current->before=current;transform(current)} }
                    data = next
                    importantEdit(before,next)?.let{offerUndo(before,next,it)}
                } catch (e: Exception) { scope.launch { snack.showSnackbar(e.message ?: "Could not save. Your previous records are safe. Please try again.") } }
            }
        }
    }
    LaunchedEffect(data,loaded) {
        if(loaded) withContext(Dispatchers.IO) { runCatching { AttendanceReminders.schedule(context,data) } }
    }
    val lifecycleOwner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner,loaded) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(loaded && event==androidx.lifecycle.Lifecycle.Event.ON_RESUME) scope.launch(Dispatchers.IO) {
                runCatching { AttendanceReminders.schedule(context,store.load()) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(loaded,lifecycleOwner) {
        if(loaded && AccountApi.configured()) lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while(isActive) {
                AccountSession.current(context)?.let { session ->
                    withContext(Dispatchers.IO){AccountSync.sync(context,session)}
                    mutex.withLock { data=withContext(Dispatchers.IO){store.load()} }
                }
                delay(10_000)
            }
        }
    }
    val markAll: (LocalDate)->Unit = { date -> scope.launch {
        var added=emptyList<Entry>()
        var curriculum=""
        mutex.withLock {
            try {
                var count=emptyList<Entry>()
                val next=withContext(Dispatchers.IO){store.update{current->
                    curriculum=current.curriculumKey;count=markUnmarkedPresent(current,date)
                    current.copy(entries=current.entries.filterNot{old->count.any{it.key==old.key}}+count)
                }}
                data=next;added=count
            } catch(_: Exception) { scope.launch { snack.showSnackbar("Could not save attendance. Please try again.") } }
        }
        if(added.isNotEmpty() && snack.showSnackbar("${counted(added.size,"unmarked period")} marked present.",actionLabel="Undo",withDismissAction=true,duration=SnackbarDuration.Long)==SnackbarResult.ActionPerformed) {
            update { undoBulkMark(it,added,curriculum) }
        }
    } }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val snapshot = data
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Unable to open file")
                    stream.bufferedWriter().use { it.write(encode(snapshot)) }
                }
                context.getSharedPreferences("backup_status",0).edit().putLong("last_export",System.currentTimeMillis()).apply()
                snack.showSnackbar("Backup exported.")
            } catch (_: Exception) { snack.showSnackbar("Could not export this backup. Try a different location.") }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null)scope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(uri) ?: error("Unable to open file")
                    val bytes = stream.use { input ->
                        val buffer = ByteArray(8192)
                        val output = java.io.ByteArrayOutputStream()
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= 4_000_000)
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                    decode(bytes.toString(Charsets.UTF_8)).let { identifySyllabusSubjects(it,Syllabus.load(context)) }.also { require(it.profile != null) }
                }
                restoring = imported
            } catch (_: Exception) { snack.showSnackbar("This file isn’t a valid Aware backup.") }
        }
    }
    BackHandler(loaded && data.profile != null && (tab != 0 || overview) && !profileEditor) { if(overview)overview=false else tab=0 }
    Box(Modifier.fillMaxSize().background(if(darkHeader) Charcoal else Paper)) {
        when {
            loadError -> Column(Modifier.fillMaxSize().background(Paper).safeDrawingPadding().padding(28.dp), verticalArrangement=Arrangement.Center) {
                Title("Your records\nneed attention.")
                Note("We couldn’t read the saved file. It has not been changed. Retry, or restore a backup you exported earlier.")
                Primary("Try again",Modifier.fillMaxWidth()){retry++}
                TextButton({restore.launch(arrayOf("application/json","text/plain","application/octet-stream"))}) { Text("Restore a backup") }
            }
            !loaded -> Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { CircularProgressIndicator(color=Lime) }
            data.profile == null -> Onboarding(data,update,{accountEditor=true})
            else -> Scaffold(
                modifier=Modifier.statusBarsPadding(),containerColor=Paper,
                contentWindowInsets=WindowInsets(0,0,0,0),
                bottomBar={BottomNav(tab){overview=false;tab=it}}
            ) { padding ->
                val destination = if (overview) 4 else tab
                val animators = ValueAnimator.areAnimatorsEnabled()
                AnimatedContent(
                    targetState = destination,
                    modifier = Modifier.padding(padding).fillMaxSize(),
                    transitionSpec = {
                        val direction = if (targetState > initialState) 1 else -1
                        val enterMs = if (animators) 280 else 0
                        val exitMs = if (animators) 220 else 0
                        val fadeOutMs = if (animators) 160 else 0
                        val enter = slideInHorizontally(
                            animationSpec = tween(durationMillis = enterMs, easing = FastOutSlowInEasing),
                            initialOffsetX = { width -> direction * (width / 6) }
                        ) + fadeIn(animationSpec = tween(durationMillis = enterMs, easing = FastOutSlowInEasing))
                        val exit = slideOutHorizontally(
                            animationSpec = tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
                            targetOffsetX = { width -> -direction * (width / 8) }
                        ) + fadeOut(animationSpec = tween(durationMillis = fadeOutMs, easing = FastOutSlowInEasing))
                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    },
                    label = "tabTransition"
                ) { current ->
                    tabStates.SaveableStateProvider(current) {
                        when (current) {
                            4 -> OverviewScreen(data,{overview=false},{date->reviewDate=date.toString();overview=false;tab=0},update)
                            0 -> DayScreen(data,update,{tab=2},{tab=1},markAll,reviewDate,{reviewDate=null})
                            1 -> SubjectsScreen(data,update,{overview=true})
                            2 -> WeekScreen(data,update,{tab=1})
                            3 -> YouScreen(data,update,{profileEditor=true},{export.launch("Aware-${LocalDate.now()}.json")},{restore.launch(arrayOf("application/json","text/plain","application/octet-stream"))},lastEdit?.takeIf{it.after==data}?.label,{lastEdit?.let{edit->scope.launch{restoreEdit(edit)}}},{accountEditor=true})
                        }
                    }
                }
            }
        }
        SnackbarHost(snack,Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal=16.dp,vertical=90.dp))
    }
    if(accountEditor) Dialog({accountEditor=false},properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        PresentTheme { AccountScreen(data,{accountEditor=false},{scope.launch{mutex.withLock{data=withContext(Dispatchers.IO){store.load()}}}}) }
    }
    if(profileEditor && data.profile != null) Dialog({profileEditor=false},properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        PresentTheme { ProfileForm(data.profile!!,false,{profileEditor=false}){p->update{withSemesterSubjects(it,p,Syllabus.load(context))};profileEditor=false} }
    }
    restoring?.let { backup -> PresentDialog(
        onDismissRequest={restoring=null},title={Text("Restore this backup?")},
        text={Text("This replaces the profile and attendance on this device with ${backup.profile!!.name}’s backup (${counted(backup.subjects.size,"subject")}, ${counted(backup.entries.size,"record")}). Export your current records first if you want to keep them.")},
        confirmButton={DialogAction({
            scope.launch {
                mutex.withLock {
                    try { val before=data;val canUndo=loaded && data.profile!=null;withContext(Dispatchers.IO){store.save(backup)};data=backup;loaded=true;loadError=false;tab=0;overview=false;restoring=null;if(canUndo)offerUndo(before,backup,"Backup restored") }
                    catch (_: Exception) { restoring=null;scope.launch{snack.showSnackbar("Could not restore. Existing records were kept.")} }
                }
            }
        }){Text("Replace and restore")}},dismissButton={TextButton({restoring=null}){Text("Cancel")}}
    ) }
}

