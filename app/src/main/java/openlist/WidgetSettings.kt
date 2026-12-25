package com.kaansavukduran.openlist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

@Composable fun WidgetSettings(id:Int,vm:Agenda,p:Prefs,tasks:List<Task>,history:List<Event>,close:()->Unit) {
    val c=LocalContext.current
    var draft by rememberSaveable(id) { mutableStateOf(json.toJson(c.widgetOptions(id))) }
    val o=remember(draft){json.fromJson(draft,WidgetOptions::class.java)}
    fun update(new:WidgetOptions) { draft=json.toJson(new) }
    val names=when(o.source) {
        2->(p.projects+tasks.map { it.project }).filter { it.isNotBlank() }.distinct()
        3->tasks.flatMap { it.labels() }.distinct()
        4->p.filters.map { it.name }
        else->emptyList()
    }
    val data=remember(o,tasks,p,history){o.content(tasks,history,p)}
    BackHandler {close()}
    Surface(Modifier.fillMaxSize(),color=C.background) {
        Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick=close){Text("Kapat")}
                Heading("Widget",Modifier.weight(1f))
                MainButton("Kaydet",enabled=o.source<2 || o.name in names) {
                    c.widgetStore.edit().putString("options$id",draft).apply()
                    vm.runIO { refreshWidgets(vm.appContext) }
                    close()
                }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=12.dp),
                verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Column(Modifier.fillMaxWidth().background(Color(0xff747580),RoundedCornerShape(18.dp))
                    .background(Color(o.paper(c)).copy(alpha=o.opacity/100f),RoundedCornerShape(18.dp)).padding(15.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(if(p.lock) "OpenList" else o.title+"  ▾",Modifier.weight(1f),color=Color(o.accent(c)),fontWeight=FontWeight.Bold)
                        if(o.progress && !p.lock) Text("${data.done}/${data.total}",color=Color(o.muted(c)))
                        Text("   ＋",color=Color(o.accent(c)),fontSize=20.sp)
                    }
                    if(o.progress && !p.lock) LinearProgressIndicator(progress={data.done.toFloat()/maxOf(data.total,1)},modifier=Modifier.fillMaxWidth().padding(vertical=6.dp),color=Color(o.accent(c)))
                    if(data.lines.isEmpty()) Text(if(p.lock) "Kilidi aç" else "Görev yok",Modifier.padding(vertical=14.dp),color=Color(o.muted(c)))
                    data.lines.take(3).forEach { line->
                        Row(Modifier.padding(vertical=(5+o.density*4).dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(if(line.done) "✓   " else "○   ",color=Color(o.accent(c)))
                            Text(line.title,Modifier.weight(1f),fontSize=o.font.sp,color=Color(o.ink(c)))
                            Text(line.time,fontSize=12.sp,color=Color(o.muted(c)))
                        }
                    }
                }
                Muted("Bu widget’ın ayarları diğerlerini etkilemez.")
                Heading("Gösterilecek liste")
                Choices(listOf("Bugün","Yarın","Proje","Etiket","Filtre"),o.source){update(o.copy(source=it,name=""))}
                if(o.source>1) {
                    if(names.isEmpty()) Muted("Önce uygulamada bir kayıt oluştur.")
                    else Choices(names,names.indexOf(o.name)){update(o.copy(name=names[it]))}
                }
                Line()
                Heading("Tema")
                Choices(listOf("Sistem","Açık","Koyu"),o.theme){update(o.copy(theme=it))}
                Muted("Arka plan opaklığı  %${o.opacity}")
                Slider(o.opacity.toFloat(),{update(o.copy(opacity=it.roundToInt()))},valueRange=0f..100f)
                Heading("Satırlar")
                Choices(listOf("Kompakt","Normal","Geniş"),o.density){update(o.copy(density=it))}
                Heading("Yazı boyutu")
                Choices(listOf("Küçük","Normal","Büyük"),o.size){update(o.copy(size=it))}
                Toggle("Görev numaraları",o.numbers){update(o.copy(numbers=it))}
                Toggle("Saatler",o.time){update(o.copy(time=it))}
                Toggle("İlerleme",o.progress){update(o.copy(progress=it))}
                Toggle("Tamamlananlar",o.completed){update(o.copy(completed=it))}
            }
        }
    }
}
