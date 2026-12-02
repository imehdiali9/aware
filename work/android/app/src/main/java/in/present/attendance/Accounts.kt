package `in`.present.attendance

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OnlineSession(val userId:String,val username:String,val token:String,val expires:Long)
data class CloudCopy(val revision:Long,val data:AppData?)
class ApiFailure(val status:Int,message:String):Exception(message)

object AccountFiles {
    fun directory(context:Context,id:String=AccountSession.activeId(context)):File {
        if(id=="guest")return context.filesDir
        require(runCatching{java.util.UUID.fromString(id).toString()==id}.getOrDefault(false))
        return File(context.filesDir,"accounts/$id").apply{check(exists()||mkdirs())}
    }
}
object AccountSession {
    private fun prefs(context:Context)=context.getSharedPreferences("online_account",0)
    fun activeId(context:Context)=prefs(context).getString("active","guest")?:"guest"
    fun username(context:Context)=prefs(context).getString("username","")?:""
    private fun key():SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        return (store.getKey("aware_session_v1",null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder("aware_session_v1",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun current(context:Context):OnlineSession? {
        if(activeId(context)=="guest")return null
        return runCatching{
            val parts=prefs(context).getString("session",null)!!.split('.')
            val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)))}
            val o=JSONObject(String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),Charsets.UTF_8))
            OnlineSession(o.getString("user_id"),o.getString("username"),o.getString("token"),o.getLong("expires")).also{require(it.userId==activeId(context))}
        }.getOrNull()
    }
    fun save(context:Context,session:OnlineSession){
        val raw=JSONObject().put("user_id",session.userId).put("username",session.username).put("token",session.token).put("expires",session.expires).toString()
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,key())}
        val encrypted=cipher.doFinal(raw.toByteArray(Charsets.UTF_8))
        val value=Base64.encodeToString(cipher.iv,Base64.NO_WRAP)+"."+Base64.encodeToString(encrypted,Base64.NO_WRAP)
        check(prefs(context).edit().putString("session",value).putString("username",session.username).putString("active",session.userId).commit())
    }
    fun clear(context:Context){check(prefs(context).edit().clear().commit());AccountSync.clearStatus()}
}
class AccountApi(private val base:String=BuildConfig.AWARE_API_URL) {
    companion object {
        fun configured()=validUrl(BuildConfig.AWARE_API_URL)
        fun validUrl(value:String)=runCatching{val uri=URI(value);uri.scheme=="https" && !uri.host.isNullOrBlank() && uri.userInfo==null && uri.query==null && uri.fragment==null}.getOrDefault(false)
    }
    private fun request(path:String,method:String="GET",body:JSONObject?=null,token:String?=null):JSONObject {
        require(validUrl(base)){"Online accounts are not available in this build yet."}
        val connection=URI(base.trimEnd('/')+path).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod=method;connection.connectTimeout=10000;connection.readTimeout=15000;connection.instanceFollowRedirects=false
            connection.setRequestProperty("Accept","application/json")
            token?.let{connection.setRequestProperty("Authorization","Bearer $it")}
            body?.let{connection.doOutput=true;connection.setRequestProperty("Content-Type","application/json; charset=utf-8");connection.outputStream.use{out->out.write(it.toString().toByteArray(Charsets.UTF_8))}}
            val status=connection.responseCode
            val bytes=(if(status in 200..299)connection.inputStream else connection.errorStream)?.use{input->
                val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
                while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=4_500_000){"Server response is too large."};out.write(buffer,0,n)};out.toByteArray()
            }?:byteArrayOf()
            val result=runCatching{JSONObject(String(bytes,Charsets.UTF_8))}.getOrElse{throw ApiFailure(status,"Could not read the server response.")}
            if(status !in 200..299)throw ApiFailure(status,result.optString("detail","The server could not complete this request.").take(300))
            return result
        }finally{connection.disconnect()}
    }
    fun authenticate(username:String,password:String,register:Boolean):OnlineSession {
        val result=request(if(register)"/v1/register" else "/v1/login","POST",JSONObject().put("username",username.trim().lowercase(java.util.Locale.ROOT)).put("password",password))
        return OnlineSession(result.getString("user_id"),result.getString("username"),result.getString("token"),result.getLong("expires"))
    }
    fun get(session:OnlineSession):CloudCopy {
        val result=request("/v1/attendance",token=session.token)
        return CloudCopy(result.getLong("revision"),result.optJSONObject("data")?.let{decode(it.toString())})
    }
    fun put(session:OnlineSession,data:AppData,expected:Long):Long=request("/v1/attendance","PUT",JSONObject().put("expected_revision",expected).put("data",JSONObject(encode(data))),session.token).getLong("revision")
    fun logout(session:OnlineSession){request("/v1/logout","POST",JSONObject(),session.token)}
}

fun dataHash(data:AppData):String {
    // JSON object/map order is irrelevant; list order remains significant.
    fun canonical(value:Any?):String=when(value){
        is JSONObject->value.keys().asSequence().toList().sorted().joinToString(",","{","}"){JSONObject.quote(it)+":"+canonical(value.get(it))}
        is org.json.JSONArray->(0 until value.length()).joinToString(",","[","]"){canonical(value.get(it))}
        is String->JSONObject.quote(value)
        null,JSONObject.NULL->"null"
        else->value.toString()
    }
    return MessageDigest.getInstance("SHA-256").digest(canonical(JSONObject(encode(data))).toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it)}
}
enum class SyncAction { MATCH, PUSH, PULL, CONFLICT }
fun syncAction(local:AppData,baseHash:String,baseRevision:Long,cloud:CloudCopy):SyncAction {
    val localHash=dataHash(local)
    if(cloud.data!=null && localHash==dataHash(cloud.data))return SyncAction.MATCH
    val localChanged=localHash!=baseHash
    if(cloud.revision!=baseRevision && localChanged)return SyncAction.CONFLICT
    return if(localChanged)SyncAction.PUSH else if(cloud.data!=null)SyncAction.PULL else SyncAction.MATCH
}
data class SyncStatus(val userId:String="guest",val message:String="Not signed in",val conflict:CloudCopy?=null)
object AccountSync {
    private val state=MutableStateFlow(SyncStatus())
    val status=state.asStateFlow()
    private val lock=Any()
    fun clearStatus(){state.value=SyncStatus()}
    private fun meta(context:Context,id:String)=context.getSharedPreferences("sync_$id",0)
    private fun base(context:Context,id:String,revision:Long,data:AppData){check(meta(context,id).edit().putLong("revision",revision).putString("hash",dataHash(data)).commit())}
    fun prepare(context:Context,session:OnlineSession,cloud:CloudCopy,copy:AppData?) {
        val directory=AccountFiles.directory(context,session.userId)
        if(!File(directory,"attendance.json").exists()){
            Store(context,session.userId).save(cloud.data?:copy?:AppData())
            base(context,session.userId,cloud.revision,cloud.data?:AppData())
        }
        AccountSession.save(context,session)
    }
    fun sync(context:Context,session:OnlineSession)=synchronized(lock){
        if(AccountSession.activeId(context)!=session.userId)return@synchronized
        if(state.value.userId==session.userId && state.value.conflict!=null)return@synchronized
        val store=Store(context,session.userId)
        try {
            val local=store.load();val preferences=meta(context,session.userId);val api=AccountApi();val cloud=api.get(session)
            if(AccountSession.activeId(context)!=session.userId)return@synchronized
            when(syncAction(local,preferences.getString("hash","")?:"",preferences.getLong("revision",0),cloud)){
                SyncAction.MATCH->base(context,session.userId,cloud.revision,cloud.data?:local)
                SyncAction.PUSH->{val revision=api.put(session,local,cloud.revision);base(context,session.userId,revision,local)}
                SyncAction.PULL->{if(!store.replaceIfUnchanged(local,cloud.data!!))return@synchronized;base(context,session.userId,cloud.revision,cloud.data)}
                SyncAction.CONFLICT->{state.value=SyncStatus(session.userId,"Changes on both devices need review",cloud);return@synchronized}
            }
            state.value=SyncStatus(session.userId,"Synced · ${java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))}")
        }catch(e:Exception){state.value=SyncStatus(session.userId,if(e is ApiFailure && e.status==401)"Session expired. Sign in again to sync." else if(e is ApiFailure&&e.status==409)"Newer changes found. Trying again shortly." else "Could not sync. Your records are saved on this phone.")}
    }
    fun resolve(context:Context,session:OnlineSession,usePhone:Boolean)=synchronized(lock){
        require(AccountSession.activeId(context)==session.userId)
        val status=state.value;val previous=status.conflict?:return@synchronized
        val store=Store(context,session.userId);val local=store.load();val api=AccountApi();val cloud=api.get(session)
        if(cloud.revision!=previous.revision){state.value=SyncStatus(session.userId,"The other device changed again. Review the latest copy.",cloud);return@synchronized}
        val folder=File(AccountFiles.directory(context,session.userId),"sync-recovery").apply{mkdirs()}
        val stamp=System.currentTimeMillis()
        File(folder,"$stamp-phone.json").writeText(encode(local))
        cloud.data?.let{File(folder,"$stamp-cloud.json").writeText(encode(it))}
        if(usePhone){val revision=api.put(session,local,cloud.revision);base(context,session.userId,revision,local)}
        else {require(cloud.data!=null);check(store.replaceIfUnchanged(local,cloud.data)){"This phone changed during sync. Please review again."};base(context,session.userId,cloud.revision,cloud.data)}
        state.value=SyncStatus(session.userId,"Synced")
    }
}
