package com.kaansavukduran.openlist

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.time.*
import java.time.temporal.TemporalAdjusters.*
import java.util.UUID

import android.app.KeyguardManager
import android.provider.Settings
import java.io.File

@Composable fun Browse(vm:Agenda,p:Prefs,active:List<Task>,projects:List<String>,go:(String)->Unit) {
    var dialog by rememberSaveable { mutableStateOf("") }
    val labels=active.flatMap { it.labels() }.distinct().sorted()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=18.dp)) {
        listOf("Tüm görevler","Favoriler","Şablonlar","Tamamlananlar","İstatistikler","Geçmiş","Arşiv","Çöp kutusu","Ayarlar").forEach { name->
            Option(name,when(name) { "Tüm görevler"->active.size.toString();"Favoriler"->active.count { it.star }.toString();else->"" }) { go(name) }
        }
        Line()
        Row(verticalAlignment=Alignment.CenterVertically) {
            Heading("Projeler",Modifier.weight(1f))
            IconButton(onClick={ dialog="Proje" }) { Icon(Icons.Default.Add,"Proje oluştur",tint=C.primary) }
        }
        projects.forEach { project->
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Option("  ".repeat(project.count { it=='/' }.coerceAtMost(5))+project.substringAfterLast('/'),
                        active.count { it.project==project || it.project.startsWith("$project/") }.toString()) { go("/"+project) }
                }
                if(project in p.projects && active.none { it.project==project }) IconButton(onClick={vm.settings(p.copy(projects=p.projects-project))}) { Icon(Icons.Default.Close,"Projeyi kaldır") }
            }
        }
        if(projects.isEmpty()) Muted("Görevleri bir arada tutmak için proje oluştur.",Modifier.padding(bottom=14.dp))
        Line()
        Row(verticalAlignment=Alignment.CenterVertically) {
            Heading("Filtreler",Modifier.weight(1f))
            IconButton(onClick={dialog="Filtre"}) { Icon(Icons.Default.Add,"Filtre oluştur",tint=C.primary) }
        }
        p.filters.forEach { f->
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Option(f.name){go("?"+f.name)} }
                IconButton(onClick={vm.settings(p.copy(filters=p.filters-f))}) { Icon(Icons.Default.Close,"Filtreyi kaldır") }
            }
        }
        if(labels.isNotEmpty()) { Heading("Etiketler",Modifier.padding(top=16.dp)); labels.forEach { Option("#"+it){go("#"+it)} } }
        Spacer(Modifier.height(100.dp))
    }
    if(dialog!="") {
        var f by remember { mutableStateOf(Filter()) }
        AlertDialog(onDismissRequest={dialog=""},title={Heading("$dialog oluştur")},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Field(f.name,"Ad") { f=f.copy(name=it) }
                if(dialog=="Filtre") {
                    Field(f.query,"Aranan kelime veya etiket") { f=f.copy(query=it) }
                    Field(f.project,"Proje") { f=f.copy(project=it) }
                    Toggle("Sadece favoriler",f.starred){f=f.copy(starred=it)}
                    Muted("Öncelik")
                    Choices(listOf("Tümü")+priorities,f.priority+1) { f=f.copy(priority=it-1) }
                    Muted("Tarih")
                    Choices(listOf("Tümü","Bugün","Geciken","Tarihsiz","7 gün"),f.range) {f=f.copy(range=it)}
                } else Muted("Alt proje için örneğin Eğitim/Anatomi yaz.")
            }
        },confirmButton={TextButton(enabled=f.name.isNotBlank(),onClick={
            val name=f.name.trim()
            vm.settings(if(dialog=="Proje") p.copy(projects=(p.projects+name).distinct()) else
                p.copy(filters=p.filters.filterNot { it.name==name }+f.copy(name=name)))
            dialog=""
        }) { Text("Kaydet") }},dismissButton={TextButton(onClick={dialog=""}){Text("Vazgeç")}})
    }
}

@Composable fun SettingsPage(vm:Agenda,p:Prefs) {
    val c=LocalContext.current
    var restore by remember { mutableStateOf<Uri?>(null) }
    val backup=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri->
        if(uri!=null) vm.runIO { c.export(c.contentResolver.openOutputStream(uri,"wt")!!);vm.info("Yedek kaydedildi") }
    }
    val spreadsheet=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri->
        if(uri!=null) vm.runIO {
            c.contentResolver.openOutputStream(uri,"wt")!!.bufferedWriter().use { it.write(csv(vm.tasks.value)) }
            vm.info("CSV kaydedildi")
        }
    }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri->restore=uri }
    restore?.let { uri->
        Confirm("Yedeği yükle?","Görevlerin ve işlem geçmişin bu yedekle değiştirilecek. Önce güncel bir yedek almanı öneririz.","Yükle",{restore=null}) {
            vm.runIO {
                val input=if(uri.scheme=="file") File(uri.path!!).inputStream() else c.contentResolver.openInputStream(uri)!!
                c.restore(input)
                vm.info("Yedek yüklendi")
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=18.dp)) {
        Heading("Görünüm")
        Choices(listOf("Grafit","Açık","AMOLED"),p.theme){vm.settings(p.copy(theme=it))}
        Toggle("Görevleri numaralandır",p.numbers) {vm.settings(p.copy(numbers=it))}
        Toggle("Sıkı satır aralığı",p.compact) {vm.settings(p.copy(compact=it))}
        Toggle("Hafta pazar günü başlasın",p.sunday) {vm.settings(p.copy(sunday=it))}
        Toggle("Türkçe tarihleri algıla",p.smart) {vm.settings(p.copy(smart=it))}
        Toggle("Tamamlarken titreşim",p.haptic) {vm.settings(p.copy(haptic=it))}
        Toggle("Kaydırma hareketleri",p.swipe) {vm.settings(p.copy(swipe=it))}
        if(p.swipe) Muted("Sağa kaydırarak tamamla, sola kaydırarak yarına ertele.",Modifier.padding(bottom=12.dp))
        Option("Varsayılan saat",p.defaultTime) { c.timeDialog(p.defaultTime) {vm.settings(p.copy(defaultTime=it))} }
        Option("Bildirimler",if(c.allowed()) "Açık" else "Kapalı") {
            c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))
        }
        Line()
        Heading("Hedefler",Modifier.padding(vertical=14.dp))
        listOf(true,false).forEach { daily->
            val value=if(daily) p.daily else p.weekly
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(if(daily) "Günlük" else "Haftalık",Modifier.weight(1f))
                fun update(n:Int) = vm.settings(if(daily) p.copy(daily=n) else p.copy(weekly=n))
                TextButton(onClick={update((value-1).coerceAtLeast(1))}) {Text("−")}
                Text(value.toString())
                TextButton(onClick={update(value+1)}) {Text("+")}
            }
        }
        Line()
        Heading("Gizlilik ve yedekler",Modifier.padding(vertical=14.dp))
        Toggle("Cihaz kilidini kullan",p.lock) {
            if(!it || c.getSystemService(KeyguardManager::class.java).isDeviceSecure) vm.settings(p.copy(lock=it))
            else vm.info("Önce telefonunda ekran kilidi ayarla.")
        }
        Toggle("Günlük yerel yedek",p.auto) {vm.settings(p.copy(auto=it))}
        Muted("Son 7 otomatik yedek uygulamada tutulur. Uygulamayı kaldırmadan önce dosyaya aktar. Dışa aktarılan dosyalar şifresizdir.")
        Option("Yedeği dışa aktar","ZIP") { backup.launch("OpenList-"+LocalDate.now()+".zip") }
        Option("Dosyadan geri yükle") { pick.launch(arrayOf("application/zip","application/octet-stream","application/x-zip-compressed")) }
        Option("Tabloya aktar","CSV") { spreadsheet.launch("OpenList.csv") }
        val copies=c.backups()
        if(copies.isNotEmpty()) Disclosure("Otomatik yedekler") {
            copies.forEach { file->Option(file.nameWithoutExtension,"Yükle") { restore=Uri.fromFile(file) } }
        }
        Line()
        Muted("OpenList 1.1.0  ·  Verilerin bu cihazda kalır.",Modifier.padding(vertical=26.dp))
    }
}
@Composable fun Insights(history:List<Event>,today:LocalDate,p:Prefs) {
    val counts=history.filter { it.action==FINISH }.groupingBy { it.day }.eachCount()
    val week=today.startOfWeek(p.sunday)
    val days=(0..6).map { week.plusDays(it.toLong()) }
    val total=days.sumOf { counts[it]?:0 }
    var streak=0
    var d=if(today in counts) today else today.minusDays(1)
    while(d in counts) { streak++;d=d.minusDays(1) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Heading("Bugün   "+(counts[today]?:0)+" / "+p.daily)
        LinearProgressIndicator(progress={((counts[today]?:0).toFloat()/p.daily).coerceAtMost(1f)},modifier=Modifier.fillMaxWidth())
        Heading("Bu hafta   "+total+" / "+p.weekly)
        days.forEach { day->
            val n=counts[day]?:0
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Muted(day.label("EEE"),Modifier.width(54.dp))
                LinearProgressIndicator(progress={(n.toFloat()/maxOf(p.daily,days.maxOf { counts[it]?:0 })).coerceAtMost(1f)},
                    modifier=Modifier.weight(1f).height(8.dp),trackColor=C.surfaceVariant)
                Text(n.toString(),Modifier.width(36.dp),textAlign=TextAlign.End)
            }
        }
        Line()
        Heading("$streak günlük seri")
        Muted("Toplam "+counts.values.sum()+" görev tamamladın.")
    }
}
