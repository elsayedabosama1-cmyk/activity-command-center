package com.commandcenter.nativeapp.data

// بيانات تجريبية للمحور الأول بس: بتخلي الشاشات تتقدم قبل ما الربط الحقيقي يبدأ.
// كل عنصر هنا موسوم «بيانات تجريبية» في الواجهة، ومفيش رقم منها بيتقدم كأنه حقيقي.
fun fakeHome(): HomeData {
    val now = System.currentTimeMillis()
    return HomeData(
        rows = listOf(
            FeedRow("خبر تجريبي: نموذج لعنوان في «الآن»", "بيانات تجريبية", now - 3 * 60_000),
            FeedRow("سعر تجريبي للذهب عيار ٢١", "بيانات تجريبية", now - 40 * 60_000),
            FeedRow("فيديو تجريبي على يوتيوب", "بيانات تجريبية", now - 3 * 3600_000),
        ),
        stats = listOf(
            StatCard("أخبار مِرصد", "٠", "بيانات تجريبية"),
            StatCard("متابعين الصفحات", "٠", "بيانات تجريبية"),
            StatCard("تفاعل آخر ٧ أيام", "٠", "بيانات تجريبية"),
            StatCard("مهام مفتوحة", "٠", "بيانات تجريبية"),
        ),
        sources = listOf(
            SourceState("أخبار مِرصد", false, null, "بيانات تجريبية"),
            SourceState("أسعار الذهب", false, null, "بيانات تجريبية"),
            SourceState("التفاعلات", false, null, "بيانات تجريبية"),
        ),
    )
}
