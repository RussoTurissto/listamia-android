package com.listamia.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(tableName="task_categories")
data class CategoryDefinition(
    @PrimaryKey val id:String,
    val title:String,
    val color:Int?,
    val icon:String,
    val position:Int,
    val hidden:Boolean=false,
){
    @get:Ignore val builtIn:Boolean get()=id=="WORK"||id=="PERSONAL"
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM task_categories ORDER BY position,id")
    fun observeAll():Flow<List<CategoryDefinition>>
    @Query("SELECT * FROM task_categories ORDER BY position,id")
    suspend fun all():List<CategoryDefinition>
    @Insert(onConflict=OnConflictStrategy.REPLACE)
    suspend fun upsert(items:List<CategoryDefinition>)
    @Query("DELETE FROM task_categories")
    suspend fun deleteAll()
}

object CategoryCatalog {
    const val MAX=50
    val icons=listOf("folder","calendar","star","list","clock","notebook","image","pen","chart","sparkles")
    val defaults=listOf(
        CategoryDefinition("WORK","Работа",null,"folder",0),
        CategoryDefinition("PERSONAL","Личные",null,"notebook",1)
    )
    fun validId(id:String)=runCatching{UUID.fromString(id).toString()==id}.getOrDefault(false)
    fun complete(stored:List<CategoryDefinition>):List<CategoryDefinition>{
        val byId=stored.associateBy{it.id}
        return (defaults.filter{it.id !in byId}+stored).sortedWith(compareBy<CategoryDefinition>{it.position}.thenBy{it.id})
    }
    fun valid(items:List<CategoryDefinition>):Boolean {
        if(items.size>MAX||items.map{it.id}.toSet().size!=items.size)return false
        val all=complete(items)
        return all.size<=MAX && all.map{it.title.lowercase(java.util.Locale.ROOT)}.toSet().size==all.size &&
            all.all{c->
                (c.builtIn||validId(c.id)) && c.title==c.title.trim() && c.title.isNotEmpty() && c.title.length<=40 &&
                c.title.none{it.isISOControl()} && c.icon in icons && c.position in 0 until MAX &&
                (c.color==null||(c.color ushr 24)==255) &&
                (!c.builtIn||c.title==defaults.first{it.id==c.id}.title)
            }
    }
    fun lookup(items:List<CategoryDefinition>,id:String)=items.firstOrNull{it.id==id}
        ?: defaults.firstOrNull{it.id==id}
}
