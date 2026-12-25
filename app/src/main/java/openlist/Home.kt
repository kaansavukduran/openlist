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

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.collectLatest

val sortNames=listOf("Tarih ve saat","Öncelik","Alfabetik","Elle sırala")
val layouts=listOf("Liste","Pano","Tablo")

@Composable fun Home(vm:Agenda,p:Prefs,request:Intent?,consume:()->Unit) {
    val tasks by vm.tasks.collectAsState()
    val history by vm.events.collectAsState()
    val c=LocalContext.current
    var today by remember { mutableStateOf(LocalDate.now()) }
    var date by rememberSaveable { mutableStateOf(today) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var edit by rememberSaveable { mutableStateOf("") }
    var week by rememberSaveable { mutableStateOf(false) }
    var batchRepeat by rememberSaveable { mutableStateOf(false) }
    var editDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var widgetId by rememberSaveable { mutableIntStateOf(0) }
    var existing by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(listOf<String>()) }
    var menu by remember { mutableStateOf(false) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    var done by rememberSaveable { mutableStateOf(false) }
    var erase by remember { mutableStateOf<Task?>(null) }
    var showAll by rememberSaveable { mutableStateOf(true) }
    val snackbar=remember { SnackbarHostState() }
    val stateHolder=rememberSaveableStateHolder()
    val projects=remember(tasks,p.projects) {
        (p.projects+tasks.filterNot { it.trash }.map { it.project }).filter { it.isNotBlank() }.flatMap { path->
            val parts=path.split('/')
            parts.indices.map { parts.take(it+1).joinToString("/") }
        }.distinct().sorted()
    }
    val active=remember(tasks) { tasks.filter { it.active() } }
    fun editor(t:Task,exists:Boolean=true,day:LocalDate?=null) { editDay=day;existing=exists; edit=json.toJson(t) }
    fun newTask() {
        if(week) {
            val d=maxOf(date,p.programStart?:date).nextWeekday(date.dayOfWeek.value)
            editor(Task(date=d,days=listOf(d.dayOfWeek.value),repeat=WEEK,until=p.programEnd,plan=Plan(program=true)),false)
            return
        }
        editor(Task(date=when(tab) {0,1->date;else->null},project=if(page.startsWith("/")) page.drop(1) else "",
            tags=if(page.startsWith("#")) page.drop(1) else "",star=page=="Favoriler",template=page=="Şablonlar"),false)
    }
    fun exitSearch() { searching=false;query="" }
    fun navigate(n:Int) { week=false; snackbar.currentSnackbarData?.dismiss();selected=emptyList();tab=n;page="";date=today;exitSearch();showAll=true;view=0 }
    LaunchedEffect(request,tasks) {
        if(request!=null) {
            val id=request.getStringExtra("open")?.takeIf { it.isNotBlank() }
            if(request.action=="openlist.WIDGET") widgetId=request.getIntExtra("widget",0)
            else if(request.action=="openlist.ADD") {
                navigate(0)
                editor(Task(date=today.plusDays(request.getIntExtra("offset",0).coerceIn(0,1).toLong()),
                    project=request.getStringExtra("project").orEmpty(),tags=request.getStringExtra("tag").orEmpty()),false)
            }
            else if(id!=null) {
                val task=tasks.find { it.id==id }
                if(task==null && tasks.isEmpty()) return@LaunchedEffect
                if(task!=null && task.active()) {
                    val day=request.getStringExtra("day")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    editor(task,true,day?.takeIf { task.occurrences(it,it).any() })
                }
            }
            consume()
        }
    }
    LaunchedEffect(Unit) {
        vm.runIO { reschedule(vm.appContext) }
        var previous:LocalDate?=null
        while(true) {
            val now=LocalDate.now()
            if(date==today && tab==0) date=now
            today=now
            if(previous!=now) vm.normalize(now)
            previous=now
            delay(60000)
        }
    }
    LaunchedEffect(Unit) {
        vm.messages.collectLatest { (msg,u)->
            if(snackbar.showSnackbar(msg,if(u!=null) "Geri al" else null,duration=SnackbarDuration.Short)==SnackbarResult.ActionPerformed && u!=null) vm.undo(u)
        }
    }
    val infoPage=page in listOf("Ayarlar","İstatistikler","Geçmiş")
    val browse=tab==3 && page.isBlank() && !searching
    BackHandler(edit.isEmpty() && (tab!=0||searching||page!=""||selected.isNotEmpty()||date!=today)) {
        when {
            selected.isNotEmpty()->selected=emptyList()
            searching->exitSearch()
            week->{week=false;showAll=true}
            page!=""->{page="";view=0}
            else->navigate(0)
        }
    }
    val title=when {
        week->"Haftam"
        page.isNotBlank()->page.removePrefix("/").removePrefix("?")
        tab==0 && date!=today->date.label("d MMMM")
        tab==2->"Gelen kutusu"
        else->tabs[tab]
    }
    val entries=remember(week,active,tasks,tab,date,showAll,today,page,query,searching,p.sort,p.filters) {
        val rows=when {
            searching->active.filter { it.matches(query) }.map { Entry(it) }
            tab==0 || tab==1 -> {
                val end=if(tab==1 && showAll && !week) date.with(lastDayOfMonth()) else date
                active.flatMap { t->
                    val late=if(date==today && tab==0 && t.date!=null && t.date<today) listOf(Entry(t)) else emptyList()
                    val dates=t.occurrences(date,end).map { Entry(t,it) }.toList()
                    if(late.isNotEmpty()) late else dates
                }
            }
            tab==2->active.filter { it.date==null }.map {Entry(it)}
            else->when {
                page=="Arşiv"->tasks.filter { it.archived && !it.trash }
                page=="Çöp kutusu"->tasks.filter { it.trash }
                page=="Şablonlar"->tasks.filter { it.template && !it.trash && !it.archived }
                page=="Tamamlananlar"->tasks.filter { it.done && !it.trash && !it.archived }
                page=="Favoriler"->active.filter { it.star }
                page.startsWith("/")->active.filter { it.project==page.drop(1)||it.project.startsWith(page.drop(1)+"/") }
                page.startsWith("#")->active.filter { page.drop(1) in it.labels() }
                page.startsWith("?")->active.filter { p.filters.find { f->f.name==page.drop(1) }?.applies(it,today)==true }
                else->active
            }.map { Entry(it) }
        }
        rows.ordered(if(week) 3 else p.sort)
    }
    val finished=remember(history,date) { history.filter { (it.scheduled?:it.day)==date && it.action==FINISH } }
    val grouped=remember(entries,tab,searching,page,date,today) {
        entries.groupBy { row->
            when {
                searching->"Sonuçlar"
                tab==0 && row.day!=null && row.day<today && date==today->"Gecikenler"
                tab==0->if(today==date) "Bugünün görevleri" else "Görevler"
                tab==1->row.day?.label().orEmpty()
                page.startsWith("/") -> row.task.section.ifBlank { "Genel" }
                else->"Görevler"
            }
        }.entries.sortedBy { if(tab==1) it.value.first().day?.toEpochDay()?:0L else if(it.key=="Gecikenler") 0L else 1L }
    }
    fun open(row:Entry) {
        val t=row.task
        when {
            selected.isNotEmpty()->selected=selected.toggle(t.id)
            t.trash->erase=t
            t.template && !t.archived->editor(t.copy(template=false,id=UUID.randomUUID().toString(),date=today,done=false),false)
            else->editor(t,true,row.day)
        }
    }
    if(erase!=null) {
        val t=erase!!
        AlertDialog(onDismissRequest={erase=null},title={Heading(t.title)},text={Text("Kalıcı olarak silinen görev geri alınamaz.")},
            confirmButton={TextButton(onClick={vm.put(t.copy(trash=false),"Geri yüklendi");erase=null}){Text("Geri yükle")}},
            dismissButton={TextButton(onClick={vm.change(listOf(t),"Silindi",erase=true);erase=null}){Text("Kalıcı sil",color=C.error)}})
    }
    val showAdd=!infoPage && !browse && page !in listOf("Çöp kutusu","Arşiv","Tamamlananlar") && selected.isEmpty()
    Scaffold(containerColor=C.background,contentColor=C.onBackground,
        snackbarHost={SnackbarHost(snackbar)},bottomBar={
            Column {
                if(enlarged && showAdd) MainButton("+  Görev ekle",Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=4.dp)
                    .semantics { contentDescription="Görev ekle" }) { newTask() }
                TabBar(tab) { navigate(it) }
            }
        },
        floatingActionButton={
            if(showAdd && !enlarged) FloatingActionButton(onClick={newTask()},containerColor=orange,contentColor=Color.White,
                shape=RoundedCornerShape(18.dp),elevation=FloatingActionButtonDefaults.elevation(2.dp)) {
                Icon(Icons.Default.Add,"Görev ekle",Modifier.size(30.dp))
            }
        }) { insets->
        Column(Modifier.fillMaxSize().padding(insets).imePadding()) {
            if(selected.isNotEmpty()) {
                val batch=tasks.filter { it.id in selected }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick={selected=emptyList()}) {Icon(Icons.Default.Close,"Seçimi kaldır")}
                    Heading(selected.size.toString(),Modifier.weight(1f))
                    if(batchRepeat) BatchRepeat(vm,batch){batchRepeat=false;selected=emptyList()}
                    IconButton(onClick={batchRepeat=true}){Icon(Icons.Default.Refresh,"Haftalık tekrar")}
                    TextButton(onClick={c.dateDialog(today) { d->val items=batch.map { it.copy(date=d,snooze=0).align().withoutSkippedHead() }
                        if(items.any { it.until!=null && it.date!!>it.until }) vm.info("Seçilen tarih tekrar bitişini geçiyor.")
                        else {vm.change(items,"Tarih değişti");selected=emptyList()} }}) {Text("Tarih")}
                    IconButton(onClick={vm.change(batch.map { it.advance(today) },FINISH);selected=emptyList()}) {Icon(Icons.Default.Check,"Seçilenleri tamamla")}
                    IconButton(onClick={vm.change(batch.map { it.copy(trash=true) },"Çöpe taşındı");selected=emptyList()}) {Icon(Icons.Default.Delete,"Seçilenleri çöpe taşı")}
                }
            } else if(searching) {
                val focus=remember { FocusRequester() }
                LaunchedEffect(Unit){focus.requestFocus()}
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(12.dp).focusRequester(focus),singleLine=true,
                    placeholder={Text("Tüm görevlerde ara")},trailingIcon={IconButton(onClick={exitSearch()}){Icon(Icons.Default.Close,"Aramayı kapat")}})
            } else Row(Modifier.fillMaxWidth().padding(start=if(page=="" && !week) 18.dp else 4.dp,end=6.dp,top=12.dp,bottom=14.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if(page!="" || week) IconButton(onClick={page="";view=0;week=false;showAll=true}) {Icon(Icons.Default.KeyboardArrowLeft,"Geri")}
                Column(Modifier.weight(1f).clickable(enabled=tab==0) { c.dateDialog(date){date=it} }) {
                    Text(title,fontWeight=FontWeight.Bold,fontSize=28.sp,lineHeight=34.sp,letterSpacing=(-0.8).sp)
                    if(tab==0) Muted(date.label(if(date==today) "d MMMM EEEE" else "EEEE yyyy"),Modifier.padding(top=3.dp))
                }
                if(!infoPage && !week) IconButton(onClick={searching=true}) { Icon(Icons.Default.Search,"Ara") }
                if(browse) IconButton(onClick={page="Ayarlar"}) {Icon(Icons.Default.Settings,"Ayarlar")}
                else if(week) TextButton(onClick={week=false;showAll=true}){Text("Bitti")}
                else if(!infoPage) Box {
                    IconButton(onClick={menu=true}) { Icon(Icons.Default.MoreVert,"Görünüm ve sıralama") }
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                        layouts.forEachIndexed { i,name->DropdownMenuItem(text={Text(name)},onClick={view=i;menu=false},trailingIcon={if(i==view) Icon(Icons.Default.Check,null,tint=C.primary)}) }
                        Line()
                        sortNames.forEachIndexed { i,name->DropdownMenuItem(text={Text(name)},onClick={vm.settings(p.copy(sort=i));menu=false},trailingIcon={if(i==p.sort) Icon(Icons.Default.Check,null,tint=C.primary)}) }
                        Line()
                        DropdownMenuItem(text={Text("Ayarlar")},onClick={navigate(3);page="Ayarlar";menu=false})
                    }
                }
            }
            stateHolder.SaveableStateProvider("$tab/$page/$searching/$week") {
                when {
                    browse->Browse(vm,p,active,projects) { snackbar.currentSnackbarData?.dismiss();page=it }
                    page=="Ayarlar"->SettingsPage(vm,p)
                    page=="İstatistikler"->Insights(history,today,p)
                    page=="Geçmiş"->LazyColumn(Modifier.fillMaxWidth().padding(horizontal=18.dp)) {
                        if(history.isEmpty()) item { EmptyDay("Henüz işlem yok","Görev değişiklikleri burada görünür.") }
                        items(history,key={it.key}) { e->Column(Modifier.padding(vertical=10.dp)) { Text(e.title);Muted(e.day.label("d MMM yyyy")+" · "+e.action) };Line() }
                    }
                    view==1 && entries.isNotEmpty()->Row(Modifier.horizontalScroll(rememberScrollState()).fillMaxHeight()) {
                        entries.groupBy { it.task.section.ifBlank { priorities[it.task.priority] } }.forEach { (name,rows)->
                            LazyColumn(Modifier.padding(horizontal=6.dp).width(280.dp).background(C.surface,RoundedCornerShape(12.dp)),contentPadding=PaddingValues(bottom=90.dp)) {
                                item { Heading(name,Modifier.padding(16.dp)) }
                                items(rows,key={it.key}) { row->TaskRow(row,vm,p,today,row.task.id in selected,{selected=selected.toggle(row.task.id)},{open(row)}) }
                            }
                        }
                    }
                    else->LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=100.dp)) {
                        if(!searching && tab<=1) item {
                            if(week) WeekTools(vm,p,date,entries,active){date=it}
                            else {
                            if(tab==1) Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.End) {
                                Chip("Haftamı düzenle"){
                                    week=true;showAll=false

                                }
                            }
                            if(tab==0 && (entries.isNotEmpty() || finished.isNotEmpty())) {
                                Row(Modifier.padding(horizontal=18.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                                    val total=entries.size+finished.size
                                    LinearProgressIndicator(progress={finished.size.toFloat()/total},modifier=Modifier.weight(1f),trackColor=C.surfaceVariant)
                                    Muted("  ${finished.size} / $total")
                                }
                            }
                            DateStrip(date,today,active,tab==1,p.sunday) { date=it;showAll=false }
                            if(tab==1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                Chip("Seçili gün",!showAll){showAll=false}
                                Chip("Ay sonuna kadar",showAll){showAll=true}
                            }
                            }
                        }
                        if(entries.isEmpty()) item {
                            when {
                                searching -> EmptyDay("Sonuç bulunamadı","Başka bir kelime dene veya aramayı kapat.")
                                tab==0 && finished.isNotEmpty()->EmptyDay("Hepsi tamam","Bugün "+finished.size+" görev tamamladın.")
                                tab==0 || tab==1 -> EmptyDay("Günün boş","Yeni bir görev eklemek için + düğmesine dokun.")
                                tab==2->EmptyDay("Gelen kutusu boş","Tarih vermediğin görevler burada görünür.")
                                else->EmptyDay("Burada görev yok","Bu görünümde henüz bir kayıt yok.")
                            }
                        }
                        grouped.forEach { (group,rows)->
                            item {
                                Row(Modifier.padding(start=18.dp,end=18.dp,top=20.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Text(group,fontWeight=FontWeight.SemiBold,fontSize=16.sp,color=if(group=="Gecikenler") C.error else C.onSurface)
                                    Muted("  "+rows.size)
                                    if(view==2) { Spacer(Modifier.weight(1f));Muted("Proje      Öncelik") }
                                }
                            }
                            itemsIndexed(rows,key={_,it->it.key}) { i,row->
                                val t=row.task
                                val move:((Int)->Unit)?=if((p.sort!=3 && !week)||view!=0) null else { delta->
                                    val target=(i+delta).coerceIn(rows.indices)
                                    if(target!=i) {
                                        if(p.sort!=3) vm.settings(p.copy(sort=3))
                                        val ordered=rows.map { it.task }.toMutableList()
                                        ordered.add(target,ordered.removeAt(i))
                                        vm.change(ordered.mapIndexed { ix,task->if(tab<=1 && row.day!=null && !searching && group!="Gecikenler") task.ranked(row.day,ix) else task.copy(position=ix.toLong()) },"Sıralandı")
                                    }
                                }
                                Box(Modifier.animateItem()) {
                                    TaskRow(row,vm,p,today,t.id in selected,{selected=selected.toggle(t.id)},{open(row)},view==2,move,if(p.numbers || week) i+1 else null)
                                }
                            }
                        }
                        if(tab==0 && !searching && finished.isNotEmpty()) item {
                            Column(Modifier.padding(18.dp)) {
                                Option("Tamamlananlar",finished.size.toString()) { done=!done }
                                if(done) finished.forEach { e->Text("✓   "+e.title,Modifier.padding(vertical=7.dp),color=C.onSurfaceVariant,textDecoration=TextDecoration.LineThrough) }
                            }
                        }
                    }
                }
            }
        }
    }
    if(widgetId>0) WidgetSettings(widgetId,vm,p,tasks,history){widgetId=0}
    if(edit.isNotEmpty()) {
        val task=remember(edit){json.fromJson(edit,Task::class.java)}
        Surface(Modifier.fillMaxSize(),color=C.background) { key(edit) { Editor(vm,task,existing,p,projects,editDay) { edit="" } } }
    }
}
