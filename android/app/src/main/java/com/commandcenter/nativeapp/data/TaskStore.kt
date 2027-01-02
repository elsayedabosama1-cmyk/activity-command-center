package com.commandcenter.nativeapp.data

// مخزن المهام: واجهة واحدة للقراءة والكتابة. محور ٣ هو اللي هينفّذها بمخزن حقيقي على الجهاز.
// أرقام الرئيسية بتقرا من هنا، مش من أي سجل مدمج.
data class TaskItem(
    val id: String,
    val title: String,
    val project: String?,
    val status: String,
    val dueAt: Long?,
    val updatedAt: Long,
)

interface TaskStore {
    fun all(): List<TaskItem>
    fun open(): List<TaskItem> = all().filter { it.status != "مكتمل" && it.status != "ملغي" }
    fun completedCount(): Int = all().count { it.status == "مكتمل" }
    fun overdue(now: Long): List<TaskItem> = open().filter { (it.dueAt ?: Long.MAX_VALUE) < now }
}

// محور ١: مخزن فاضي. محور ٣ بيحل محله بمخزن محفوظ على الجهاز.
object EmptyTaskStore : TaskStore {
    override fun all(): List<TaskItem> = emptyList()
}
