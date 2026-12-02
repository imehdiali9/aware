package `in`.present.attendance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable fun AccountRoot() {
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("online_account",0)}
    var id by remember{mutableStateOf(AccountSession.activeId(context))}
    DisposableEffect(prefs){val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{_,_->id=AccountSession.activeId(context)};prefs.registerOnSharedPreferenceChangeListener(listener);onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}}
    key(id){PresentApp()}
}

@Composable fun AccountScreen(data:AppData,close:()->Unit,reload:()->Unit) {
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var session by remember{mutableStateOf(AccountSession.current(context))}
    val status by AccountSync.status.collectAsState()
    var register by remember{mutableStateOf(false)}
    var username by remember{mutableStateOf(AccountSession.username(context))}
    var password by remember{mutableStateOf("")};var confirm by remember{mutableStateOf("")}
    var copyLocal by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    var signInAgain by remember{mutableStateOf(false)}
    val configured=AccountApi.configured()
    Column(Modifier.fillMaxSize().background(Paper).safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        TextButton({if(!busy)close()},enabled=!busy){Text("Close")}
        Title("Your account.",size=32)
        if(session!=null && !signInAgain){
            Text("@${session!!.username}",fontSize=22.sp)
            Text(if(status.userId==session!!.userId)status.message else "Ready to sync",color=Quiet)
            Text("Attendance syncs while Aware is open. Offline changes stay on this phone until the next successful sync. Photos and reminder settings stay on this device.",color=Quiet,fontSize=14.sp)
            Primary(if(busy)"Please wait…" else "Sync now",Modifier.fillMaxWidth(),!busy&&configured){busy=true;error="";scope.launch{try{withContext(Dispatchers.IO){AccountSync.sync(context,session!!)};reload()}catch(e:Exception){error="Could not sync. Your local records were kept."}finally{busy=false}}}
            val conflict=status.conflict?.takeIf{status.userId==session!!.userId}
            if(conflict!=null){
                Text("Choose which complete copy to keep",fontSize=19.sp)
                Text("This phone: ${counted(data.entries.count{it.status!="unmarked"},"record")}. Other device: ${counted(conflict.data?.entries?.count{it.status!="unmarked"}?:0,"record")}.",color=Quiet)
                Text("These copies are not merged. Choosing one replaces the other. Export a backup from your profile before replacing records you want to keep.",color=Quiet,fontSize=13.sp)
                listOf(true to "Use this phone’s copy",false to "Use the cloud copy").forEach{(phone,label)->
                    OutlinedButton({busy=true;error="";scope.launch{try{withContext(Dispatchers.IO){AccountSync.resolve(context,session!!,phone)};reload()}catch(e:Exception){error=e.message?:"Could not resolve these changes."}finally{busy=false}}},Modifier.fillMaxWidth(),enabled=!busy){Text(label)}
                }
            }
            TextButton({signInAgain=true;password=""}){Text("Sign in again")}
            OutlinedButton({busy=true;scope.launch{val current=session;withContext(Dispatchers.IO){try{current?.let{AccountApi().logout(it)}}catch(_:Exception){};AccountSession.clear(context)};close()}},Modifier.fillMaxWidth(),enabled=!busy){Text("Sign out")}
            Text("Signing out keeps this account’s offline records private on this phone. Sign back in to access them.",color=Quiet,fontSize=13.sp)
        }else{
            if(!configured)Text("Online accounts are not available in this build yet. Your records remain on this device.",color=Quiet)
            Text(if(register)"Create a username and password to sync attendance across your phones." else "Sign in to restore your attendance and sync this phone.",color=Quiet)
            Input("Username",username,{username=it},max=24)
            Text("3–24 letters, numbers or underscores. Usernames are not case-sensitive.",color=Quiet,fontSize=12.sp)
            AccountPassword("Password",password,{password=it})
            if(register){
                AccountPassword("Confirm password",confirm,{confirm=it})
                Text("Use at least 10 characters. Password recovery is not available yet; keep your password safe.",color=Quiet,fontSize=13.sp)
                if(data.profile!=null && AccountSession.activeId(context)=="guest")Row{
                    Checkbox(copyLocal,{copyLocal=it});Text("Copy this phone’s existing attendance into my new account.",Modifier.weight(1f).padding(top=12.dp),fontSize=14.sp)
                }
            }
            val valid=Regex("[a-zA-Z0-9_]{3,24}").matches(username.trim()) && password.length in 10..128 && (!register||password==confirm)
            Primary(if(busy)"Please wait…" else if(register)"Create account" else "Sign in",Modifier.fillMaxWidth(),configured&&valid&&!busy){
                busy=true;error=""
                scope.launch{
                    try {
                        val result=withContext(Dispatchers.IO){val api=AccountApi();val online=api.authenticate(username,password,register);val cloud=api.get(online);AccountSync.prepare(context,online,cloud,if(register&&copyLocal)data else null);online}
                        password="";confirm="";session=result;signInAgain=false;AccountSync.clearStatus();reload();close()
                    }catch(e:Exception){error=if(e is ApiFailure)e.message.orEmpty() else "Could not connect. Check your connection and try again."}
                    finally{busy=false;password="";confirm=""}
                }
            }
            TextButton({register=!register;password="";confirm="";error=""},enabled=!busy){Text(if(register)"Already have an account? Sign in" else "Create an account")}
            if(AccountSession.activeId(context)!="guest")TextButton({AccountSession.clear(context);close()},enabled=!busy){Text("Sign out on this phone")}
        }
        if(error.isNotEmpty())Text(error,color=Red)
    }
}
@Composable private fun AccountPassword(label:String,value:String,change:(String)->Unit){
    var visible by remember{mutableStateOf(false)}
    OutlinedTextField(value,{if(it.length<=128)change(it)},Modifier.fillMaxWidth(),label={Text(label)},singleLine=true,visualTransformation=if(visible)VisualTransformation.None else PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),trailingIcon={TextButton({visible=!visible}){Text(if(visible)"Hide" else "Show")}})
}
