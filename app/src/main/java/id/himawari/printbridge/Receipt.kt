package id.himawari.printbridge
import org.json.JSONObject
data class Item(val name:String,val qty:Double,val price:Long,val total:Long)
data class Receipt(val store:String,val address:String,val invoice:String,val date:String,val cashier:String,
 val items:List<Item>,val subtotal:Long,val discount:Long,val tax:Long,val total:Long,
 val method:String,val payment:Long,val change:Long,val footer:String) {
 companion object {
  fun parse(json:String):Receipt {
   require(json.length<=48000) { "Data struk melebihi 48 KB" }
   val r=JSONObject(json); require(r.optInt("version",1)==1) { "Versi format tidak didukung" }
   require(r.optString("type","receipt")=="receipt") { "Tipe data bukan receipt" }
   val s=r.optJSONObject("store") ?: JSONObject(); val t=r.optJSONObject("transaction") ?: JSONObject()
   val a=r.optJSONArray("items") ?: error("items tidak ditemukan")
   require(a.length() in 1..200) { "Jumlah barang harus 1-200" }
   val items=(0 until a.length()).map { i -> val x=a.getJSONObject(i)
    Item(x.optString("name","Barang"),x.optDouble("qty",1.0),x.optLong("price"),x.optLong("total")) }
   return Receipt(s.optString("name","TOKO"),s.optString("address",""),t.optString("number","-"),
    t.optString("date",""),t.optString("cashier",""),items,r.optLong("subtotal"),r.optLong("discount"),
    r.optLong("tax"),r.optLong("total"),r.optString("payment_method","Tunai"),r.optLong("payment"),
    r.optLong("change"),r.optString("footer","Terima kasih"))
  }
 }
}
