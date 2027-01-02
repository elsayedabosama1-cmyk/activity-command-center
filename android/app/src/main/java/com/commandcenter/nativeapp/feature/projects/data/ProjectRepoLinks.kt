package com.commandcenter.nativeapp.feature.projects.data

// المستودعات المرتبطة بمشاريع بعينها. مفيش تخمين هنا: المشروع اللي مفيش له
// مستودع مؤكد بيتعرض «بدون مستودع مرتبط» في الواجهة.
// مرصد: مستودع mirsad هو اللي فيه الموقع والتطبيق وصفحة فيسبوك والريلز (سجل المستودعات، ١٦ ديسمبر).
internal val PROJECT_REPOS: Map<String, String> = mapOf(
    "P01" to "https://github.com/elsayedabosama1-cmyk/mirsad",
    "P16" to "https://github.com/elsayedabosama1-cmyk/mirsad",
)

fun repoOf(projectId: String): String? = PROJECT_REPOS[projectId]
