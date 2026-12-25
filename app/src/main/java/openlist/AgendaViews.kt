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

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import kotlin.math.roundToInt

val enlarged @Composable get() = LocalDensity.current.fontScale>=1.45f
val tabs=listOf("Bugün","Yaklaşan","Gelen","Göz at")
@Composable fun TabBar(tab:Int,choose:(Int)->Unit) {
    val accent=C.primary
    if(enlarged) {
        Column(Modifier.fillMaxWidth().background(C.surface).navigationBarsPadding()) {
            for(line in 0..1) Row {
                for(index in 2*line..2*line+1) {
                    val active=tab==index
                    Box(Modifier.weight(1f).heightIn(min=48.dp)
                        .clickable(role=Role.Tab) { choose(index) }.semantics { selected=active },
                        contentAlignment=Alignment.Center) {
                        if(active) Box(Modifier.align(Alignment.TopCenter).height(3.dp).width(38.dp).background(accent))
                        Text(tabs[index],Modifier.padding(vertical=5.dp),color=if(active) accent else C.onSurfaceVariant,
                            fontSize=13.sp,lineHeight=17.sp,fontWeight=if(active) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth().background(if(C.background==darkBase) Color(0xFF191B21) else C.surface).navigationBarsPadding()) {
        tabs.forEachIndexed { i,title->
            val active=tab==i
            val ink=if(active) accent else C.onSurfaceVariant
            Column(Modifier.weight(1f).clickable(role=Role.Tab) { choose(i) }.semantics { selected=active }
                .padding(bottom=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.width(34.dp).height(3.dp).background(if(active) accent else Color.Transparent,RoundedCornerShape(2.dp)))
                Spacer(Modifier.height(10.dp))
                Canvas(Modifier.size(23.dp)) {
                    val stroke=Stroke(1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round)
                    scale(size.width/24f,pivot=Offset.Zero) {
                        fun line(x:Float,y:Float,a:Float,b:Float)=drawLine(ink,Offset(x,y),Offset(a,b),1.8f,StrokeCap.Round)
                        when(i) {
                            0,1-> {
                                drawRoundRect(ink,Offset(3f,4.5f),Size(18f,16.5f),CornerRadius(3f),style=stroke)
                                line(7f,2.5f,7f,6f);line(17f,2.5f,17f,6f);line(3f,9f,21f,9f)
                                if(i==0) {line(9f,15f,11f,17f);line(11f,17f,15.5f,12.5f)}
                                else for(x in listOf(7f,12f,17f)) drawCircle(ink,1.2f,Offset(x,14.5f))
                            }
                            2->{
                                val path=Path().apply {
                                    moveTo(2f,13f);lineTo(6f,5f);lineTo(18f,5f);lineTo(22f,13f)
                                    lineTo(22f,19f);lineTo(2f,19f);close()
                                    moveTo(2f,13f);lineTo(8f,13f);lineTo(10f,15.5f);lineTo(14f,15.5f);lineTo(16f,13f);lineTo(22f,13f)
                                }
                                drawPath(path,ink,style=stroke)
                            }
                            else->for(x in listOf(3f,14f)) for(y in listOf(3f,14f)) drawRoundRect(ink,Offset(x,y),Size(7f,7f),CornerRadius(2f),style=stroke)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(title,color=ink,fontWeight=if(active) FontWeight.SemiBold else FontWeight.Medium,fontSize=12.sp,lineHeight=16.sp,textAlign=TextAlign.Center)
            }
        }
    }
}
val darkBase=Color(0xFF14151A)
@Composable fun EmptyDay(title:String,subtitle:String) {
    val quiet=C.outline
    val accent=C.primary
    val paper=C.surfaceVariant
    Column(Modifier.fillMaxWidth().padding(top=if(enlarged) 12.dp else 60.dp,bottom=42.dp,start=24.dp,end=24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Canvas(Modifier.size(if(enlarged) 52.dp else 94.dp)) {
            scale(size.width/100,pivot=Offset.Zero) {
                rotate(-9f,pivot=Offset(50f,50f)) {
                    drawRoundRect(paper,Offset(19f,13f),Size(60f,74f),CornerRadius(10f))
                    drawRoundRect(quiet,Offset(19f,13f),Size(60f,74f),CornerRadius(10f),style=Stroke(1.4f))
                    drawRoundRect(quiet,Offset(36f,9f),Size(26f,9f),CornerRadius(4f))
                    for(y in listOf(35f,50f,65f)) {
                        drawCircle(quiet,3f,Offset(33f,y),style=Stroke(1.5f))
                        drawLine(quiet,Offset(43f,y),Offset(64f,y),2.5f,StrokeCap.Round)
                    }
                }
                drawCircle(accent,17f,Offset(74f,70f))
                drawLine(paper,Offset(66f,70f),Offset(72f,76f),3.6f,StrokeCap.Round)
                drawLine(paper,Offset(72f,76f),Offset(82f,64f),3.6f,StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(12.dp))
        Heading(title)
        Text(subtitle,Modifier.padding(top=6.dp),color=C.onSurfaceVariant,fontSize=14.sp,textAlign=TextAlign.Center)
    }
}

fun LocalDate.startOfWeek(sunday:Boolean)=with(previousOrSame(if(sunday) DayOfWeek.SUNDAY else DayOfWeek.MONDAY))
@Composable fun DateStrip(day:LocalDate,today:LocalDate,tasks:List<Task>,month:Boolean,sunday:Boolean,select:(LocalDate)->Unit) {
    val names=if(enlarged) listOf("Pt","Sa","Ça","Pe","Cu","Ct","Pa") else listOf("Pzt","Sal","Çar","Per","Cum","Cmt","Paz")
    val start=(if(month) day.withDayOfMonth(1) else day).startOfWeek(sunday)
    val weeks=if(month) ((day.with(lastDayOfMonth()).toEpochDay()-start.toEpochDay())/7).toInt()+1 else 1
    val marked=remember(tasks,start,weeks) { tasks.flatMap { it.occurrences(start,start.plusDays(7L*weeks-1)).toList() }.toSet() }
    val c=LocalContext.current
    if(month) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        IconButton(onClick={select(day.minusMonths(1))}) { Icon(Icons.Default.KeyboardArrowLeft,"Önceki ay") }
        TextButton(onClick={c.dateDialog(day,select)},modifier=Modifier.weight(1f)) { Heading(day.label("MMMM yyyy")) }
        IconButton(onClick={select(day.plusMonths(1))}) { Icon(Icons.Default.KeyboardArrowRight,"Sonraki ay") }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal=6.dp)) {
        for(w in 0 until weeks) Row {
            for(i in 0..6) {
                val d=start.plusDays(w*7L+i)
                val active=d==day
                val accent=if(active) Color.White else if(d==today) C.primary else if(month&&d.month!=day.month) C.onSurfaceVariant else C.onSurface
                Column(Modifier.weight(1f).padding(horizontal=2.dp).clip(RoundedCornerShape(12.dp))
                    .background(if(active) orange else Color.Transparent).clickable { select(d) }
                    .semantics { contentDescription=d.label();selected=active }.heightIn(min=48.dp).padding(vertical=6.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    if(w==0) Text(names[d.dayOfWeek.value-1],fontSize=11.sp,
                        lineHeight=15.sp,color=if(active) Color.White else C.onSurfaceVariant)
                    Text(d.dayOfMonth.toString(),fontSize=if(enlarged) 14.sp else 16.sp,lineHeight=24.sp,fontWeight=FontWeight.SemiBold,color=accent)
                    Box(Modifier.padding(top=3.dp).size(4.dp).background(if(d in marked) (if(active) Color.White else C.primary) else Color.Transparent,CircleShape))
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Line()
}

data class Entry(val task:Task,val day:LocalDate?=task.date) {
    val projected get()=day!=task.date
    val key get()=task.id+"@"+day
}
@OptIn(ExperimentalFoundationApi::class)
@Composable fun TaskRow(row:Entry,vm:Agenda,p:Prefs,today:LocalDate,selected:Boolean,select:()->Unit,
    open:()->Unit,table:Boolean=false,move:((Int)->Unit)?=null,number:Int?=null) {
    val t=row.task
    val late=row.day!=null && row.day<today && t.active()
    val h=LocalHapticFeedback.current
    var pending by remember(row.key) { mutableStateOf(false) }
    val c=LocalContext.current
    fun complete() {

        if(!pending) {
            pending=true
            if(p.haptic) h.performHapticFeedback(HapticFeedbackType.LongPress)
            if(t.done) vm.put(t.copy(done=false),"Yeniden açıldı") else vm.change(listOf(if(row.projected) t.skip(row.day!!) else t.advance(today)),FINISH,scheduled=row.day?.takeIf { it>today })
        }
    }
    LaunchedEffect(pending) { if(pending) { delay(500);pending=false } }
    val ink=when(t.priority) { 3->C.error;2->C.primary;1->if(p.theme==1) Color(0xFF285E98) else Color(0xFF9FCEF9);else->C.outline }
    val checked=t.done || pending
    val gesture=if(!p.swipe || !t.active() || row.projected) Modifier else Modifier.pointerInput(t) {
        var dx=0f
        detectHorizontalDragGestures(onDragStart={dx=0f},onDragEnd={
            if(dx>72.dp.toPx()) complete()
            else if(dx< -72.dp.toPx()) {
                val tomorrow=today.plusDays(1)
                if(t.repeat==ONCE) vm.put(t.copy(date=tomorrow,snooze=0),"Yarına ertelendi")
                else vm.change(t.revise(t.date!!,t.copy(date=tomorrow,snooze=0),Scope.SINGLE),"Yarına ertelendi")
            }
        }) { _,x->dx+=x }
    }
    Row(Modifier.fillMaxWidth().background(if(selected) C.secondaryContainer else Color.Transparent)
        .then(gesture).combinedClickable(onClick=open,onLongClick=select).padding(horizontal=6.dp,vertical=if(p.compact) 1.dp else 8.dp),
        verticalAlignment=Alignment.CenterVertically) {
        if(t.template || t.trash || t.archived) IconButton(onClick=open) { Icon(Icons.Default.Edit,"Aç",tint=C.primary) }
        else Box(Modifier.size(48.dp).clickable(onClick={complete()},role=Role.Checkbox)
            .semantics { contentDescription=if(checked) "Yeniden aç" else "Tamamla";stateDescription=if(checked) FINISH else "Açık" },
            contentAlignment=Alignment.Center) {
            Box(Modifier.size(22.dp).border(1.8.dp,if(checked) C.primary else ink,CircleShape)
                .background(if(checked) C.primary else Color.Transparent,CircleShape),contentAlignment=Alignment.Center) {
                if(checked) Icon(Icons.Default.Check,null,Modifier.size(16.dp),tint=C.background)
            }
        }
        Column(Modifier.weight(1f).padding(vertical=4.dp)) {
            Text((number?.toString()?.padStart(2,'0')?.plus("  ")?:"")+t.title,fontSize=16.sp,lineHeight=22.sp,fontWeight=FontWeight.Medium,
                color=if(checked||row.projected) C.onSurfaceVariant else C.onSurface,textDecoration=if(checked) TextDecoration.LineThrough else null)
            val detail=buildList {
                if(row.day!=null && row.day!=today) add(row.day.label("d MMM"))
                if(t.time.isNotEmpty()) add(t.time)
                if(t.duration>0) add(t.duration.toString()+" dk")
                if(t.repeat!=0) add("↻ "+t.description())
                if(row.projected) add("Planlanan tekrar")
                if(t.parts.isNotEmpty()) add(t.parts.count { it.done }.toString()+"/"+t.parts.size)
                if(!table && t.project.isNotBlank()) add(t.project)
                if(t.section.isNotBlank()) add(t.section)
                if(t.labels().isNotEmpty()) add(t.labels().joinToString(" ") { "#"+it })
                if(t.priority!=0) add(priorities[t.priority])
                if(t.deadline!=null) add("Son "+t.deadline.label("d MMM"))
                if(t.reminders.isNotEmpty()) add(if(!c.allowed()) "Bildirim kapalı" else if(!c.exact()) "Yaklaşık bildirim" else "Hatırlatıcı")
            }
            if(detail.isNotEmpty()) Muted(detail.joinToString("  ·  "),Modifier.padding(top=3.dp),if(late) C.error else C.onSurfaceVariant)
        }
        if(table) {
            Muted(t.project.ifEmpty { "—" },Modifier.width(72.dp))
            Muted(priorities[t.priority],Modifier.width(60.dp))
        } else if(move!=null) {
            var dy by remember { mutableFloatStateOf(0f) }
            var show by remember { mutableStateOf(false) }
            Box {
            Text("≡",Modifier.size(48.dp).clickable { show=true }.semantics { contentDescription="Sırayı değiştir" }.pointerInput(row.key,move) {
                detectVerticalDragGestures(onDragStart={dy=0f},onDragEnd={move((dy/60.dp.toPx()).roundToInt())}) { _,v->dy+=v }
            }.padding(10.dp),fontSize=22.sp,color=C.onSurfaceVariant)
            DropdownMenu(show,{show=false}) {
                DropdownMenuItem(text={Text("Yukarı taşı")},onClick={show=false;move(-1)})
                DropdownMenuItem(text={Text("Aşağı taşı")},onClick={show=false;move(1)})
            }
            }
        } else if(t.active() && !row.projected) IconButton(onClick={ vm.change(listOf(t.copy(star=!t.star)),"Favori",feedback=false) }) {
            Icon(Icons.Default.Star,if(t.star) "Favorilerden çıkar" else "Favorilere ekle",Modifier.size(20.dp),tint=if(t.star) C.primary else C.outline)
        } else Spacer(Modifier.width(12.dp))
    }
    HorizontalDivider(Modifier.padding(start=54.dp,end=16.dp),color=C.outlineVariant)
}
