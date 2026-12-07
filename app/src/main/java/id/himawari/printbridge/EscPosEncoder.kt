package id.himawari.printbridge
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.util.Locale
object EscPosEncoder {
 private const val W=32
 private val nf=NumberFormat.getNumberInstance(Locale("id","ID"))
 fun encode(r:Receipt):ByteArray {
  val o=ByteArrayOutputStream()
  fun cmd(vararg n:Int){o.write(n.map{it.toByte()}.toByteArray())}
  fun clean(s:String)=s.replace("—","-").replace("–","-").replace("’","'").replace("é","e")
  fun line(s:String=""){o.write(clean(s).map{if(it.code in 32..126)it.code.toByte() else if(it=='\n')10 else 63}.toByteArray());cmd(10)}
  fun wrap(s:String){var x=s;while(x.length>W){var n=x.lastIndexOf(' ',W);if(n<=0)n=W;line(x.substring(0,n));x=x.substring(n).trimStart()};if(x.isNotEmpty())line(x)}
  fun pair(a:String,b:String){val gap=(W-a.length-b.length).coerceAtLeast(1);line(a+" ".repeat(gap)+b)}
  fun money(n:Long)="Rp "+nf.format(n)
  cmd(27,64);cmd(27,97,1);cmd(27,69,1);wrap(r.store.uppercase(Locale.ROOT));cmd(27,69,0)
  if(r.address.isNotBlank())wrap(r.address)
  cmd(27,97,0);line("-".repeat(W));line("No: ${r.invoice}");if(r.date.isNotBlank())line("Tgl: ${r.date}")
  if(r.cashier.isNotBlank())line("Kasir: ${r.cashier}");line("-".repeat(W))
  r.items.forEach { i -> wrap(i.name);val q=if(i.qty%1.0==0.0)i.qty.toLong().toString() else String.format(Locale.US,"%.2f",i.qty)
   pair("$q x ${nf.format(i.price)}".take(22),nf.format(i.total)) }
  line("-".repeat(W));pair("Subtotal",money(r.subtotal));if(r.discount!=0L)pair("Diskon",money(r.discount))
  if(r.tax!=0L)pair("Pajak",money(r.tax));cmd(27,69,1);pair("TOTAL",money(r.total));cmd(27,69,0)
  line("-".repeat(W));pair("Metode",r.method.take(12));pair("Bayar",money(r.payment));pair("Kembali",money(r.change))
  cmd(27,97,1);line();wrap(r.footer);line();line();line();cmd(27,97,0)
  return o.toByteArray() // Feed only; no cutter command assumed.
 }
}
