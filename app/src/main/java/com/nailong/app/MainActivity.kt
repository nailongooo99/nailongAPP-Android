package com.nailong.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nailong.app.ui.*

class MainActivity:FragmentActivity(){
    private val vm:MainViewModel by viewModels()
    private var unlocked by mutableStateOf(false)
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState);enableEdgeToEdge()
        if(savedInstanceState==null)receive(intent)
        setContent{
            val data by vm.data.collectAsStateWithLifecycle()
            val locked=data?.settings?.appLock==true && !unlocked
            SideEffect{if(data?.settings?.appLock==true)window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)}
            NailongTheme(data?.settings){
                if(locked)LockScreen(onUnlock={authenticate{unlocked=true}},onPin={pin->if(PinStore(this).verify(pin))unlocked=true else vm.error.value="密码错误或暂时锁定"},vm=vm)
                else NailongRoot(vm,this,onEnableLock={authenticate{unlocked=true;vm.change{it.copy(settings=it.settings.copy(appLock=true,lockMethods=listOf("device")))}}},onDisableLock={authenticate{vm.change{it.copy(settings=it.settings.copy(appLock=false,lockMethods=null))};PinStore(this).clear()}},onPin={pin->authenticate{PinStore(this).set(pin);unlocked=true;vm.change{it.copy(settings=it.settings.copy(appLock=true,lockMethods=listOf("device","password")))}}})
            }
        }
    }
    override fun onStop(){super.onStop();if(vm.data.value?.settings?.appLock==true)unlocked=false}
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);receive(intent)}
    private fun receive(i:Intent){
        val r=i.getStringExtra("route")
        if(r in listOf("home","courses","calendar","notes","more","tasks","exams","focus","settings","inbox","search"))vm.route.value=r
        if(i.action in listOf(Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE,Intent.ACTION_VIEW)){
            val list=mutableListOf<Uri>()
            i.clipData?.let{clip->for(n in 0 until clip.itemCount.coerceAtMost(50))clip.getItemAt(n).uri?.let{list+=it}}
            if(i.action==Intent.ACTION_SEND_MULTIPLE)i.getParcelableArrayListExtra(Intent.EXTRA_STREAM,Uri::class.java)?.take(50)?.let{list+=it}
            else i.getParcelableExtra(Intent.EXTRA_STREAM,Uri::class.java)?.let{list+=it}
            i.data?.let{list+=it}
            vm.inbox.value=list.filter{it.scheme=="content"}.distinct().take(50)
            vm.incomingText.value=i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.take(5_000_000)
            if(vm.inbox.value.isNotEmpty() || vm.incomingText.value!=null)vm.route.value="inbox"
        }
    }
    private fun authenticate(success:()->Unit){
        val allowed=BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if(BiometricManager.from(this).canAuthenticate(allowed)!=BiometricManager.BIOMETRIC_SUCCESS){vm.error.value="请先在系统设置中配置安全锁屏或强生物识别";return}
        val prompt=BiometricPrompt(this,ContextCompat.getMainExecutor(this),object:BiometricPrompt.AuthenticationCallback(){
            override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){success()}
            override fun onAuthenticationError(code:Int,message:CharSequence){vm.error.value=message.toString()}
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("验证身份").setSubtitle("解锁 nailong").setAllowedAuthenticators(allowed).build())
    }
}
class PinStore(c:android.content.Context){
    private val p=c.getSharedPreferences("pin",0)
    private fun derive(pin:String,salt:ByteArray):ByteArray=javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(javax.crypto.spec.PBEKeySpec(pin.toCharArray(),salt,210000,256)).encoded
    fun set(pin:String){
        require(pin.length in 6..64){"密码至少 6 位"}
        val salt=ByteArray(16).also{java.security.SecureRandom().nextBytes(it)}
        p.edit().putString("salt",android.util.Base64.encodeToString(salt,2)).putString("hash",android.util.Base64.encodeToString(derive(pin,salt),2)).remove("until").remove("fail").commit()
    }
    fun verify(pin:String):Boolean{
        if(System.currentTimeMillis()<p.getLong("until",0))return false
        val salt=p.getString("salt",null)?:return false;val hash=p.getString("hash",null)?:return false
        if(pin.length>64)return false
        val ok=java.security.MessageDigest.isEqual(derive(pin,android.util.Base64.decode(salt,2)),android.util.Base64.decode(hash,2))
        if(ok)p.edit().remove("fail").remove("until").commit()else{val n=p.getInt("fail",0)+1;p.edit().putInt("fail",if(n>=5)0 else n).putLong("until",if(n>=5)System.currentTimeMillis()+60000 else 0).commit()}
        return ok
    }
    fun clear(){p.edit().clear().commit()}
}
