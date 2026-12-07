package id.himawari.printbridge
import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

class MainActivity:Activity() {
 private lateinit var status:TextView
 private lateinit var devices:Spinner
 private var paired:List<BluetoothDevice> = emptyList()
 private var bt:BluetoothAdapter?=null
 private var pending:Receipt?=null
 private var permissionPending=false
 private val req=701
 private val prefs by lazy{getSharedPreferences("printer",MODE_PRIVATE)}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  bt=(getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
  ui();loadDevices();handle(intent)
 }
 override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);handle(intent)}
 private fun ui(){
  val p=(18*resources.displayMetrics.density).toInt()
  val box=LinearLayout(this).apply{orientation=1;setPadding(p,p,p,p)}
  box.addView(TextView(this).apply{text="Himawari Print Bridge v0.3.0";textSize=24f})
  box.addView(TextView(this).apply{text="PUTIAN POS58-01 • RPP02N • 58 mm"})
  devices=Spinner(this);box.addView(TextView(this).apply{text="Printer paired"});box.addView(devices)
  box.addView(Button(this).apply{text="MUAT ULANG PERANGKAT";setOnClickListener{loadDevices()}})
  box.addView(Button(this).apply{text="TEST PRINT";setOnClickListener{printTest()}})
  status=TextView(this).apply{text="Status: siap";textSize=15f};box.addView(status)
  box.addView(TextView(this).apply{text="Buka halaman Web POS dan tekan Cetak Struk. Aplikasi menerima deep link dan mengirim ESC/POS via Bluetooth."})
  setContentView(ScrollView(this).apply{addView(box)})
 }
 private fun hasPermission()=Build.VERSION.SDK_INT<31 || ContextCompat.checkSelfPermission(this,Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED
 private fun loadDevices(){
  if(!hasPermission()){if(Build.VERSION.SDK_INT>=31)ActivityCompat.requestPermissions(this,arrayOf(Manifest.permission.BLUETOOTH_CONNECT),req);status.text="Menunggu izin Bluetooth";return}
  try{
   val a=bt ?: run{status.text="Bluetooth tidak tersedia";return}
   if(!a.isEnabled){status.text="Aktifkan Bluetooth";return}
   paired=a.bondedDevices.sortedBy{it.name ?: it.address}
   devices.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,
    if(paired.isEmpty())listOf("Belum ada perangkat paired") else paired.map{"${it.name ?: "Printer"} • ${it.address}"})
   val saved=prefs.getString("address",null)
   val ix=paired.indexOfFirst{it.address==saved}.let{if(it>=0)it else paired.indexOfFirst{d->(d.name ?: "").contains("RPP02N",true)}}
   if(ix>=0)devices.setSelection(ix)
   status.text="${paired.size} perangkat paired ditemukan"
  }catch(e:Exception){status.text="Gagal membaca Bluetooth: ${e.message}"}
 }
 private fun handle(i:Intent?){
  if(i?.action!=Intent.ACTION_VIEW)return
  val u:Uri=i.data ?: return
  if(u.scheme!="himawariprint"||u.host!="print")return
  try{
   val p=u.getQueryParameter("payload") ?: error("Payload tidak ditemukan")
   require(p.length<=70000){"Payload URL terlalu besar"}
   val n=p.replace('-','+').replace('_','/')
   val padded=n+"=".repeat((4-n.length%4)%4)
   val json=String(Base64.decode(padded,Base64.DEFAULT),Charsets.UTF_8)
   pending=Receipt.parse(json);permissionPending=true
   status.text="Struk diterima dari Web POS; menyiapkan cetak..."
   if(hasPermission())printPending()
  }catch(e:Exception){status.text="Data cetak tidak valid: ${e.message}"}
 }
 private fun selected():BluetoothDevice?=if(hasPermission())paired.getOrNull(devices.selectedItemPosition) else null
 private fun printPending(){
  val r=pending ?: return
  val d=selected() ?: run{status.text="Pair/pilih printer RPP02N, lalu tekan TEST PRINT atau kirim ulang struk";return}
  try{prefs.edit().putString("address",d.address).apply()}catch(_:Exception){}
  status.text="Mengirim ${r.invoice} ke ${d.name ?: d.address}..."
  val bytes=EscPosEncoder.encode(r)
  thread{try{BluetoothPrinter.print(d,bytes);runOnUiThread{status.text="Struk ${r.invoice}: data berhasil dikirim";pending=null;permissionPending=false}}
   catch(e:Exception){runOnUiThread{status.text="Gagal mencetak: ${e.message}";permissionPending=false}}}
 }
 private fun printTest(){
  pending=Receipt("HIMAWARI MART","PUTIAN POS58-01 TEST","TEST-0001","TEST","KASIR",
   listOf(Item("Kertas thermal 58mm",1.0,10000,10000)),10000,0,0,10000,"Tunai",10000,0,"Terima kasih")
  printPending()
 }
 override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
  super.onRequestPermissionsResult(code,permissions,results)
  if(code==req){if(results.isNotEmpty()&&results[0]==PackageManager.PERMISSION_GRANTED){loadDevices();if(permissionPending)printPending()}
   else status.text="Izin Bluetooth ditolak"}
 }
}
