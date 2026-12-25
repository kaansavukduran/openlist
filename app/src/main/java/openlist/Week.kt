package com.kaansavukduran.openlist

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable fun DayChips(days:List<Int>,exclude:Int=0,update:(List<Int>)->Unit) {
    val labels=listOf("Pzt","Sal","Çar","Per","Cum","Cmt","Paz")
    if(enlarged) {
        FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            labels.forEachIndexed { i,label->
                if(i+1!=exclude) Chip(label,i+1 in days) { update(days.toggle(i+1)) }
            }
        }
    } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
        labels.forEachIndexed { i,label->
            val active=i+1 in days
            if(i+1!=exclude) Box(Modifier.weight(1f).height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if(active) orange else C.surfaceVariant)
                .clickable { update(days.toggle(i+1)) }
                .semantics { selected=active;contentDescription=weekdays[i] },contentAlignment=Alignment.Center) {
                Text(label,color=if(active) Color.White else C.onSurface,fontSize=12.sp)
            }
        }
    }
}

@Composable fun WeekTools(vm:Agenda,p:Prefs,day:LocalDate,rows:List<Entry>,tasks:List<Task>,choose:(LocalDate)->Unit) {
    val c=LocalContext.current
    var dialog by rememberSaveable { mutableIntStateOf(0) }
    Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
        IconButton(onClick={choose(day.minusWeeks(1))}) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,"Önceki hafta") }
        TextButton(onClick={c.dateDialog(day,choose)},modifier=Modifier.weight(1f)) { Heading(day.label("d MMMM yyyy")) }
        IconButton(onClick={choose(day.plusWeeks(1))}) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,"Sonraki hafta") }
    }
    DateStrip(day,LocalDate.now(),tasks,false,p.sunday,choose)
    Column(Modifier.padding(horizontal=16.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Chip("Program tarihleri",p.programEnd!=null){dialog=1}
            if(rows.isNotEmpty()) Chip("Günü kopyala"){dialog=2}
        }
        Muted("Yeni görevler her "+weekdays[day.dayOfWeek.value-1].lowercase(tr)+" tekrarlanır. "+
            (p.programEnd?.let { it.label("d MMM yyyy")+" dahil." }?:"Bitiş sınırı yok."))
        if(rows.isNotEmpty()) Muted("Sırayı değiştirmek için ≡ simgesini sürükle veya dokun.")
    }
    if(dialog==1) {
        var start by rememberSaveable { mutableStateOf(p.programStart?:minOf(day,LocalDate.now())) }
        var end by rememberSaveable { mutableStateOf(p.programEnd) }
        val program=tasks.filter { it.rules.program && it.repeat==WEEK }
        val changed=program.map {
            it.copy(date=maxOf(it.date!!,start),until=end,left=0).align().withoutSkippedHead()
        }
        val valid=end==null || (end!!>=start && changed.none { it.date!!>end!! || it.archived })
        AlertDialog(onDismissRequest={dialog=0},title={Heading("Program tarihleri")},text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Muted("Haftam ekranında oluşturulan "+program.size+" etkin haftalık görev ve yeni görevler için geçerli. Diğer görevler korunur.")
                Option("Başlangıç",start.label("d MMM yyyy")) { c.dateDialog(start){start=it} }
                Option("Şu tarihe kadar",end?.label("d MMM yyyy")?:"Süresiz") { c.dateDialog(end?:start){end=it} }
                if(end!=null) Chip("Bitişi kaldır") { end=null }
                Muted("Başlangıçtan önceki açık tekrarlar atlanır. Son gün dahildir.")
                if(!valid) Muted("Bitiş tarihini tüm görevlerin ilk tekrarını kapsayacak şekilde uzat.",color=C.error)
            }
        },confirmButton={TextButton(enabled=valid,onClick={
            if(changed.isNotEmpty()) vm.change(changed,"Program tarihleri değişti",feedback=false)
            vm.settings(p.copy(programStart=start,programEnd=end))
            choose(start)
            dialog=0
        }){Text("Uygula")}},dismissButton={TextButton(onClick={dialog=0}){Text("Vazgeç")}})
    }
    if(dialog==2) {
        var days by remember { mutableStateOf(emptyList<Int>()) }
        val copies=days.flatMap { n->
            val d=maxOf(day,p.programStart?:day).nextWeekday(n)
            val existing=tasks.filter { it.occurrences(d,d).any() }
            rows.filterNot { r->existing.any { it.title==r.task.title && it.project==r.task.project && it.time==r.task.time } }
                .mapIndexed { index,row->row.task.weeklyCopy(d,existing.size+index,p.programEnd) }
        }
        val valid=copies.none { it.until!=null && it.date!!>it.until }
        AlertDialog(onDismissRequest={dialog=0},title={Heading("Günü kopyala")},text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Muted("Seçilen günlerin ilk gelişinden itibaren bağımsız haftalık görevler eklenir. Mevcut kayıtlar korunur.")
                DayChips(days,day.dayOfWeek.value){days=it}
                Muted(if(!valid) "Seçim program bitişini geçiyor." else "Eklenecek görev sayısı  "+copies.size)
            }
        },confirmButton={TextButton(enabled=copies.isNotEmpty() && valid,onClick={
            vm.change(copies,"Gün kopyalandı");dialog=0
        }){Text("Kopyala")}},dismissButton={TextButton(onClick={dialog=0}){Text("Vazgeç")}})
    }
}

@Composable fun BatchRepeat(vm:Agenda,batch:List<Task>,close:()->Unit) {
    val c=LocalContext.current
    var start by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var end by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var days by remember { mutableStateOf(listOf(start.dayOfWeek.value)) }
    val items=batch.map { it.copy(date=start,days=days,repeat=WEEK,step=1,left=0,until=end,
        plan=it.rules.copy(omitted=emptyList()),snooze=0).align() }
    val valid=days.isNotEmpty() && items.all { end==null || it.date!!<=end!! }
    AlertDialog(onDismissRequest=close,title={Heading("Haftalık tekrar")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Muted("${batch.size} görevin tekrar kuralı ve gelecekteki istisnaları değişecek.")
            DayChips(days){days=it}
            Option("Başlangıç",start.label("d MMM yyyy")){c.dateDialog(start){start=it}}
            Option("Şu tarihe kadar",end?.label("d MMM yyyy")?:"Süresiz"){c.dateDialog(end?:start){end=it}}
            if(end!=null) Chip("Bitişi kaldır"){end=null}
            if(!valid) Muted("Aralıkta en az bir gün seç.",color=C.error)
        }
    },confirmButton={TextButton(enabled=valid,onClick={vm.change(items,"Tekrar değişti");close()}){Text("Uygula")}},
        dismissButton={TextButton(onClick=close){Text("Vazgeç")}})
}
