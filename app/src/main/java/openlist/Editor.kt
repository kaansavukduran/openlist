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

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.compose.runtime.saveable.Saver
import java.time.format.DateTimeFormatter

val taskSaver=Saver<Task,String>(save={json.toJson(it)},restore={json.fromJson(it,Task::class.java)})
fun Context.dateDialog(date:LocalDate?,choose:(LocalDate)->Unit) {
    val d=date?:LocalDate.now()
    DatePickerDialog(this,{_,y,m,day->choose(LocalDate.of(y,m+1,day))},d.year,d.monthValue-1,d.dayOfMonth).show()
}
fun Context.timeDialog(time:String,choose:(String)->Unit) {
    val t=LocalTime.parse(time)
    TimePickerDialog(this,{_,h,m->choose(LocalTime.of(h,m).format(DateTimeFormatter.ofPattern("HH:mm")))},t.hour,t.minute,true).show()
}
fun <T> List<T>.toggle(item:T)=if(item in this) this-item else this+item

@Composable fun Disclosure(title:String,brief:String="",default:Boolean=false,content:@Composable ColumnScope.()->Unit) {
    var open by rememberSaveable { mutableStateOf(default) }
    Line()
    Row(Modifier.fillMaxWidth().clickable { open=!open }.heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),fontWeight=FontWeight.Medium,fontSize=15.sp)
        if(brief.isNotEmpty()) Muted(brief,Modifier.widthIn(max=160.dp),C.primary)
        Icon(if(open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,null,Modifier.padding(start=8.dp))
    }
    if(open) Column(Modifier.padding(bottom=16.dp),verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Editor(vm:Agenda,source:Task,exists:Boolean,p:Prefs,projects:List<String>,onDay:LocalDate?,close:()->Unit) {
    val c=LocalContext.current
    val today=LocalDate.now()
    val initial=remember(source,onDay) { if(onDay!=null && source.repeat!=ONCE) source.at(onDay) else source }
    var draft by rememberSaveable(stateSaver=taskSaver) { mutableStateOf(initial) }
    var smart by rememberSaveable { mutableStateOf(!exists && p.smart) }
    val detected=remember(draft.title,smart) { if(smart) parse(draft.title) else Task(title=draft.title) }
    val found=detected.title!=draft.title.trim()
    val t=if(!found) draft else draft.copy(title=detected.title,date=detected.date?:draft.date,
        time=detected.time.ifEmpty { draft.time },repeat=if(detected.repeat!=ONCE) detected.repeat else draft.repeat,
        step=if(detected.repeat!=ONCE) detected.step else draft.step,days=detected.days.ifEmpty { draft.days },
        until=detected.until?:draft.until,deadline=detected.deadline?:draft.deadline,anchor=0)
    fun set(update:Task) { draft=update; smart=false }
    var warning by remember { mutableStateOf("") }
    var countText by rememberSaveable { mutableStateOf(initial.left.toString()) }
    var series by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    fun back() { if(draft!=initial) discard=true else close() }
    BackHandler { back() }
    val focus=remember { FocusRequester() }
    LaunchedEffect(Unit) { if(!exists && initial.title.isEmpty()) focus.requestFocus() }
    val attach=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri->
        if(uri!=null) vm.attach(uri) { draft=draft.copy(files=draft.files+it) }
    }
    var allowed by remember { mutableStateOf(c.allowed()) }
    var exact by remember { mutableStateOf(c.exact()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        allowed=c.allowed()
        exact=c.exact()
        onPauseOrDispose { }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed=it }
    val clean=t.copy(title=t.title.trim(),project=t.project.trim(),section=t.section.trim(),snooze=if(t.date==initial.date && t.time==initial.time) t.snooze else 0).align()
    fun save() {
        if(clean.repeat!=ONCE && clean.left>0 && (countText.toIntOrNull()?:0)<1) { warning="Tekrar sayısını gir.";return }
        if(clean.title.isBlank()) { warning="Göreve bir başlık yaz."; return }
        if(clean.until!=null && clean.date!=null && clean.until<clean.date) { warning="Bitiş ilk tekrardan önce olamaz."; return }
        if(exists && initial.repeat!=ONCE && !initial.done && !initial.template) series=true
        else { vm.put(clean);close() }
    }
    if(series) AlertDialog(onDismissRequest={series=false},title={Heading("Tekrarlanan görevi düzenle")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val day=initial.date!!
            fun apply(scope:Scope) {
                vm.change(source.revise(day,clean,scope),"Seri güncellendi")
                close()
            }
            val sameRule=initial.repeat==clean.repeat && initial.step==clean.step &&
                initial.days.sorted()==clean.days.sorted() && initial.until==clean.until && initial.left==clean.left
            if(sameRule || clean.repeat==ONCE) Option("Yalnız bu tarih",day.label("d MMM")) { apply(Scope.SINGLE) }
            if(sameRule && clean.date==day && source.canSplitDay())
                Option("Bu ve sonraki "+weekdayPlural[day.dayOfWeek.value-1]) { apply(Scope.WEEKDAY) }
            if(source.date!=day) Option("Bu tarihten itibaren") { apply(Scope.FOLLOWING) }
            Option("Tüm tekrarlar") { apply(Scope.SERIES) }
            Muted("Tamamlanmış görevlerin geçmişi korunur.")
        }
    },confirmButton={TextButton(onClick={series=false}) { Text("Vazgeç") }})
    if(discard) Confirm("Değişiklikleri sil?","Kaydedilmemiş düzenlemeler kaybolacak.","Sil",{discard=false},close)
    if(deleting) Confirm("Çöpe taşı?",if(initial.repeat==0) initial.title else "Görev ve gelecek tekrarları çöpe taşınacak.","Çöpe taşı",{deleting=false}) {
        vm.put(source.copy(trash=true),"Çöpe taşındı");close()
    }
    Column(Modifier.fillMaxSize().background(C.background).safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start=4.dp,end=12.dp,top=6.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick={back()}) { Icon(Icons.Default.Close,"Kapat") }
            Heading(if(exists) "Görevi düzenle" else "Yeni görev",Modifier.weight(1f))
            MainButton(if(exists) "Kaydet" else "Ekle",enabled=t.title.isNotBlank()) { save() }
        }
        if(warning.isNotEmpty()) Muted(warning,Modifier.padding(horizontal=18.dp),C.error)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=18.dp,vertical=8.dp)) {
            OutlinedTextField(draft.title,{ draft=draft.copy(title=it);warning="" },Modifier.fillMaxWidth().focusRequester(focus),
                label={Text("Görev adı")},placeholder={Text("Örn. yarın 09:00 spor yap")},singleLine=true,
                keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done,capitalization=KeyboardCapitalization.Sentences),
                keyboardActions=KeyboardActions(onDone={save()}),shape=RoundedCornerShape(10.dp))
            if(found) {
                Muted(listOfNotNull(t.title,t.date?.label("d MMM"),t.time,t.summary(),t.until?.let { it.label("d MMM")+" son" },t.deadline?.label("d MMM")).filter { it.isNotBlank() }.joinToString("  ·  "),Modifier.padding(top=12.dp),C.primary)
                Row { TextButton(onClick={set(t)}){Text("Uygula")};TextButton(onClick={smart=false}){Text("Metni koru")} }
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Chip("Bugün",t.date==today) { set(t.copy(date=today,anchor=0)) }
                Chip("Yarın",t.date==today.plusDays(1)) { set(t.copy(date=today.plusDays(1),anchor=0)) }
                Chip(if(t.date==null || t.date==today || t.date==today.plusDays(1)) "Tarih" else t.date.label("d MMM yy"),t.date!=null && t.date!=today && t.date!=today.plusDays(1)) {
                    c.dateDialog(t.date) { set(t.copy(date=it,anchor=0)) }
                }
                Chip(t.time.ifEmpty { "Saat" },t.time.isNotBlank()) { c.timeDialog(t.time.ifBlank { p.defaultTime }) { set(t.copy(date=t.date?:today,time=it)) } }
                if(t.date!=null) Chip("Tarihsiz") { set(t.copy(date=null,time="",repeat=0,reminders=emptyList()).align()) }
                if(t.time.isNotEmpty()) Chip("Saati kaldır") { set(t.copy(time="",reminders=emptyList())) }
            }
            Spacer(Modifier.height(10.dp))
            Disclosure("Tekrar",t.description(),!exists && initial.rules.program) {
                Choices(frequencies,t.repeat) { n->
                    val d=t.date?:today
                    set(t.copy(repeat=n,date=d,step=1,anchor=0,days=listOf(d.dayOfWeek.value)).align())
                }
                if(t.repeat!=ONCE) {
                    if(t.repeat==WEEK) {
                        Muted("Haftanın günleri")
                        DayChips(t.days) { if(it.isNotEmpty()) set(t.copy(days=it)) }
                    }
                    Line()
                    Option("Başlangıç",t.date!!.label("d MMM yyyy")) { c.dateDialog(t.date) { set(t.copy(date=it,anchor=0)) } }
                    Heading("Bitiş tarihi")
                    val mode=when { t.until!=null->1; t.left>0->2; else->0 }
                    fun chooseEnd() { c.dateDialog(t.until?:clean.date) { set(t.copy(until=it,left=0)) } }
                    Choices(listOf("Süresiz","Şu tarihe kadar","Sayıyla"),mode) { n->
                        when(n) {
                            1->chooseEnd()
                            2->{countText=t.left.takeIf { it>0 }?.toString()?:"5";set(t.copy(left=countText.toInt(),until=null))}
                            else->set(t.copy(until=null,left=0))
                        }
                    }
                    if(t.until!=null) Option("Son gün dahil",t.until.label("d MMM yyyy")) { chooseEnd() }
                    if(mode==2) Field(countText,"İlk gün dahil tekrar sayısı",number=true) {
                        countText=it
                        set(t.copy(left=it.toIntOrNull()?.coerceAtLeast(1)?:1))
                    }
                    if(clean.date!=null && t.until!=null && clean.date>t.until) Muted("İlk tekrar bitiş tarihini geçiyor.",color=C.error)
                    val preview=clean.date?.let { start->clean.occurrences(start,start.plusYears(5)).take(3).map { it.label("d MMM yy") }.joinToString("  ·  ") }
                    if(!preview.isNullOrBlank()) Muted("Sırada  $preview",color=C.primary)
                    Disclosure("Aralık ve kaçırılanlar",if(t.step!=1) t.summary() else "",t.repeat==AFTER) {
                        if(t.repeat!=LAST) {
                            var interval by rememberSaveable(t.repeat) { mutableStateOf(t.step.toString()) }
                            Field(interval,if(t.repeat==AFTER) "Tamamlandıktan kaç gün sonra?" else "Tekrar aralığı",number=true) {
                                interval=it.take(3)
                                set(t.copy(step=interval.toIntOrNull()?.coerceIn(1,999)?:1))
                            }
                        }
                        Muted("Kaçırılan tekrarlar")
                        Choices(listOf("Tek gecikme","Biriktir","Atla"),t.missed) { set(t.copy(missed=it)) }
                    }
                }
            }
            Disclosure("Hatırlatıcı",if(t.reminders.isEmpty()) "" else t.reminders.size.toString()+" bildirim") {
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf(0,5,10,15,30,60,120,1440).forEach { n->
                        Chip(when(n) { 0->"Saatinde"; 1440->"1 gün önce"; else->"$n dk önce" },n in t.reminders) {
                            set(t.copy(date=t.date?:today,time=t.time.ifEmpty { p.defaultTime },reminders=t.reminders.toggle(n)))
                            if(!allowed && Build.VERSION.SDK_INT>=33) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
                if(!allowed) Option("Bildirimler kapalı","Ayarlar") { c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName)) }
                if(!exact && Build.VERSION.SDK_INT>=31) Option("Yaklaşık saat","Tam saat izni") {
                    runCatching { c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+c.packageName))) }
                }
            }
            Disclosure("Öncelik ve proje",listOf(t.project,if(t.priority>0) priorities[t.priority] else "").filter { it.isNotBlank() }.joinToString(" · ")) {
                Choices(priorities,t.priority) { set(t.copy(priority=it)) }
                Toggle("Favori",t.star) { set(t.copy(star=it)) }
                Field(t.project,"Proje · alt proje için / kullan") { set(t.copy(project=it)) }
                if(projects.isNotEmpty()) Choices(projects,projects.indexOf(t.project)) { set(t.copy(project=projects[it])) }
                Field(t.section,"Bölüm") { set(t.copy(section=it)) }
                Field(t.tags,"Etiketler · virgülle ayır") { set(t.copy(tags=it)) }
            }
            Disclosure("Alt görevler",if(t.parts.isEmpty()) "" else t.parts.count { it.done }.toString()+"/"+t.parts.size,t.parts.isNotEmpty()) {
                t.parts.forEachIndexed { index,part->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(part.done,{ checked->set(t.copy(parts=t.parts.toMutableList().apply { this[index]=part.copy(done=checked) })) })
                        Text(part.title,Modifier.weight(1f))
                        IconButton(onClick={set(t.copy(parts=t.parts.filterIndexed { i,_->i!=index }))}){Icon(Icons.Default.Close,"Alt görevi kaldır")}
                    }
                }
                var sub by rememberSaveable { mutableStateOf("") }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Field(sub,"Alt görev",Modifier.weight(1f)) { sub=it }
                    IconButton(enabled=sub.isNotBlank(),onClick={set(t.copy(parts=t.parts+Part(sub.trim())));sub=""}) { Icon(Icons.Default.Add,"Alt görev ekle") }
                }
            }
            Disclosure("Notlar ve dosyalar",if(t.files.isEmpty()) "" else t.files.size.toString()+" ek",t.note.isNotEmpty()) {
                Field(t.note,"Açıklama",lines=3) { set(t.copy(note=it)) }
                t.files.forEach { f->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={
                            val uri=FileProvider.getUriForFile(c,c.packageName+".files",c.attachment(f.file))
                            runCatching { c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,f.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                                .onFailure { warning="Dosyayı açabilecek uygulama yok." }
                        },modifier=Modifier.weight(1f)) { Text(f.title) }
                        IconButton(onClick={set(t.copy(files=t.files-f))}) { Icon(Icons.Default.Close,"Eki kaldır") }
                    }
                }
                TextButton(onClick={ attach.launch(arrayOf("*/*")) }) {Text("Fotoğraf veya dosya ekle")}
            }
            Disclosure("Süre ve son teslim",t.deadline?.label("d MMM").orEmpty()) {
                Field(if(t.duration>0) t.duration.toString() else "","Süre (dakika)",number=true) { set(t.copy(duration=it.toIntOrNull()?:0)) }
                Option("Son teslim",t.deadline?.label("d MMM yyyy")?:"Seç") { c.dateDialog(t.deadline) { set(t.copy(deadline=it)) } }
                if(t.deadline!=null) Chip("Son teslimi kaldır") { set(t.copy(deadline=null)) }
            }
            if(exists) {
                Line()
                Option("Kopyala") { vm.put(t.copy(id=UUID.randomUUID().toString(),done=false,snooze=0),"Kopyalandı"); close() }
                if(!t.template) Option("Şablon olarak kaydet") { vm.put(t.copy(id=UUID.randomUUID().toString(),template=true,done=false),"Şablon kaydedildi");close() }
                if(source.repeat!=ONCE && !source.done) Option("Bu tekrarı atla",initial.date!!.label("d MMM")) { vm.put(source.skip(initial.date),"Atlandı");close() }
                Option(if(t.archived) "Arşivden çıkar" else "Arşivle") { vm.put(source.copy(archived=!source.archived));close() }
                TextButton(onClick={deleting=true}) {Text("Çöpe taşı",color=C.error)}
            }
            Spacer(Modifier.height(48.dp))
        }
    }
}
