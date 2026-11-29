package com.listamia.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.listamia.app.data.CategoryCatalog
import com.listamia.app.data.CategoryDefinition
import com.listamia.app.ui.theme.Paper
import com.listamia.app.ui.theme.readableHeadingColor
import java.util.UUID

@Composable
internal fun CategorySettings(categories:List<CategoryDefinition>,save:(List<CategoryDefinition>,(String?)->Unit)->Unit){
    val items=CategoryCatalog.complete(categories)
    var editing by rememberSaveable{mutableStateOf<String?>(null)}
    var error by rememberSaveable{mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)}
    fun submit(next:List<CategoryDefinition>,after:()->Unit={}){
        if(busy)return
        busy=true
        save(next.mapIndexed{i,c->c.copy(position=i)}){message->
            busy=false;error=message
            if(message==null)after()
        }
    }
    Text("Скрытые категории не предлагаются для новых задач. Уже сохранённые записи остаются видимыми.",style=MaterialTheme.typography.bodySmall)
    SettingsPanel{
        items.forEachIndexed{i,c->
            key(c.id){
                Row(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                    DiaryGlyph(c.icon,Modifier.size(24.dp),c.color?.let{readableHeadingColor(Color(it),Paper)}?:MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(horizontal=8.dp)){
                        Text(c.title)
                        if(c.hidden)Text("Скрыта",style=MaterialTheme.typography.labelSmall)
                        TextButton(onClick={editing=c.id},enabled=!busy,modifier=Modifier.testTag("edit-category-"+c.id)){Text("Изменить")}
                    }
                    IconButton(onClick={val n=items.toMutableList();n.add(i-1,n.removeAt(i));submit(n)},enabled=!busy&&i>0,
                        modifier=Modifier.semantics{contentDescription="Выше: "+c.title}){Text("↑")}
                    IconButton(onClick={val n=items.toMutableList();n.add(i+1,n.removeAt(i));submit(n)},enabled=!busy&&i<items.lastIndex,
                        modifier=Modifier.semantics{contentDescription="Ниже: "+c.title}){Text("↓")}
                }
                if(i<items.lastIndex)HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    CompactAction("Новая категория",{editing="NEW"},Modifier.fillMaxWidth().testTag("add-category"),filled=true,enabled=!busy&&items.size<CategoryCatalog.MAX)
    if(error!=null)Text(error.orEmpty(),color=MaterialTheme.colorScheme.error)
    editing?.let{id->
        val initial=items.firstOrNull{it.id==id}
        if(id=="NEW"||initial!=null)CategoryEditor(initial,items,busy,onDismiss={if(!busy)editing=null},onSave={c->
            submit(if(initial==null)items+c else items.map{if(it.id==c.id)c else it}){editing=null}
        })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditor(initial:CategoryDefinition?,all:List<CategoryDefinition>,busy:Boolean,onDismiss:()->Unit,onSave:(CategoryDefinition)->Unit){
    val id=rememberSaveable(initial?.id){initial?.id?:UUID.randomUUID().toString()}
    var name by rememberSaveable(id){mutableStateOf(initial?.title.orEmpty())}
    var color by rememberSaveable(id){mutableStateOf(initial?.color)}
    var icon by rememberSaveable(id){mutableStateOf(initial?.icon?:"folder")}
    var hidden by rememberSaveable(id){mutableStateOf(initial?.hidden?:false)}
    val palette=listOf(null,0xFF79513B.toInt(),0xFF28558C.toInt(),0xFF326B45.toInt(),0xFFA43737.toInt(),0xFF8C3448.toInt(),0xFF7950A0.toInt(),0xFF63656D.toInt(),0xFFA17A32.toInt())
    val item=CategoryDefinition(id,name.trim(),color,icon,initial?.position?:all.size,hidden)
    val valid=CategoryCatalog.valid(all.filterNot{it.id==id}+item)
    CompactDialog(onDismiss,header={CompactTitle(if(initial==null)"Новая категория" else "Категория")},footer={
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            CompactAction("Отмена",onDismiss,Modifier.weight(1f),enabled=!busy)
            CompactAction("Сохранить",{onSave(item)},Modifier.weight(1f).testTag("save-category"),filled=true,enabled=valid&&!busy)
        }
    }){
        OutlinedTextField(name,{name=it.take(40).filterNot(Char::isISOControl)},label={Text("Название")},singleLine=true,
            enabled=initial?.builtIn!=true,modifier=Modifier.fillMaxWidth().testTag("category-name"))
        Text("Цвет",style=MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            palette.forEachIndexed{i,c->
                FilterChip(color==c,{color=c},label={
                    if(c==null)Text("Авто")else Box(Modifier.size(22.dp).background(Color(c),CircleShape))
                },modifier=Modifier.semantics{contentDescription="Цвет категории "+(i+1)})
            }
        }
        Text("Значок",style=MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            CategoryCatalog.icons.forEach{choice->
                FilterChip(icon==choice,{icon=choice},label={DiaryGlyph(choice,Modifier.size(22.dp))},
                    modifier=Modifier.semantics{contentDescription="Значок "+choice}.testTag("category-icon-"+choice))
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
            Text("Скрыть категорию",Modifier.weight(1f))
            Switch(hidden,{hidden=it},modifier=Modifier.testTag("category-hidden"))
        }
        if(!valid&&name.isNotBlank())Text("Название должно быть уникальным.",color=MaterialTheme.colorScheme.error)
    }
}
