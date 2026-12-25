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

private val dark=darkColorScheme(
    inverseSurface=Color(0xFF30333E),inverseOnSurface=Color(0xFFF3F3F6),inversePrimary=Color(0xFFFFAC80),
    primary=Color(0xFFFF804D),onPrimary=Color(0xFF14151A),background=Color(0xFF14151A),
    surface=Color(0xFF1C1E25),onSurface=Color(0xFFF3F3F6),onBackground=Color(0xFFF3F3F6),
    onSurfaceVariant=Color(0xFFACB0BF),surfaceVariant=Color(0xFF272A33),
    secondaryContainer=Color(0xFF482B22),onSecondaryContainer=Color(0xFFFFAD89),
    outline=Color(0xFF797F90),outlineVariant=Color(0xFF32343D),error=Color(0xFFFF8B78))
private val light=lightColorScheme(primary=Color(0xFFAC3F15),background=Color(0xFFFAF9F7),surface=Color.White,
    surfaceVariant=Color(0xFFF1EEEB),onSurfaceVariant=Color(0xFF595963),outlineVariant=Color(0xFFDEDEE2),
    secondaryContainer=Color(0xFFFFE0D2),onSecondaryContainer=Color(0xFF8F310E))
val C @Composable get()=MaterialTheme.colorScheme
val orange=Color(0xFFC64A1F)
@Composable fun OpenTheme(mode:Int,content:@Composable ()->Unit) {
    MaterialTheme(colorScheme=when(mode) { 1->light; 2->dark.copy(background=Color.Black,surface=Color(0xFF101010)); else->dark },content=content)
}
@Composable fun MainButton(title:String,modifier:Modifier=Modifier,enabled:Boolean=true,onClick:()->Unit) {
    Button(onClick,modifier.heightIn(min=48.dp),enabled,shape=RoundedCornerShape(10.dp),
        colors=ButtonDefaults.buttonColors(containerColor=orange,contentColor=Color.White)) { Text(title,fontWeight=FontWeight.SemiBold) }
}
@Composable fun Muted(text:String,modifier:Modifier=Modifier,color:Color=C.onSurfaceVariant) {
    Text(text,modifier,color=color,fontSize=13.sp,lineHeight=19.sp)
}
@Composable fun Heading(text:String,modifier:Modifier=Modifier) {
    Text(text,modifier,color=C.onSurface,fontSize=17.sp,lineHeight=23.sp,fontWeight=FontWeight.SemiBold)
}
@Composable fun Line()=HorizontalDivider(color=C.outlineVariant)
@Composable fun Option(text:String,value:String="",onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).heightIn(min=52.dp).padding(vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Text(text,Modifier.weight(1f),fontSize=15.sp)
        if(value.isNotBlank()) Text(value,Modifier.widthIn(max=182.dp),fontSize=14.sp,color=C.primary,textAlign=TextAlign.End)
        Text("›",Modifier.padding(start=12.dp),fontSize=20.sp,color=C.onSurfaceVariant)
    }
}
@Composable fun Toggle(text:String,value:Boolean,onChange:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(text,Modifier.weight(1f),fontSize=15.sp)
        Switch(value,onChange)
    }
}
@Composable fun Field(value:String,label:String,modifier:Modifier=Modifier,lines:Int=1,number:Boolean=false,onValue:(String)->Unit) {
    OutlinedTextField(value,{ if(!number || (it.length<=4 && it.all(Char::isDigit))) onValue(it) },modifier.fillMaxWidth(),
        label={ Text(label) }, singleLine=lines==1,minLines=lines,shape=RoundedCornerShape(10.dp),
        keyboardOptions=KeyboardOptions(keyboardType=if(number) KeyboardType.Number else KeyboardType.Text,
            capitalization=KeyboardCapitalization.Sentences))
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Choices(values:List<String>,active:Int,onSelect:(Int)->Unit) {
    FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        values.forEachIndexed { i,name-> Chip(name,i==active) { onSelect(i) } }
    }
}
@Composable fun Chip(name:String,chosen:Boolean=false,onClick:()->Unit) {
    FilterChip(chosen,onClick,label={ Text(name,fontSize=13.sp) },shape=RoundedCornerShape(9.dp),
        colors=FilterChipDefaults.filterChipColors(selectedContainerColor=C.secondaryContainer,selectedLabelColor=C.onSecondaryContainer))
}
@Composable fun Confirm(title:String,body:String,yes:String,close:()->Unit,apply:()->Unit) {
    AlertDialog(onDismissRequest=close,title={Heading(title)},text={Text(body)},
        dismissButton={TextButton(onClick=close){Text("Vazgeç")}},
        confirmButton={TextButton(onClick={close();apply()}){Text(yes)}})
}
