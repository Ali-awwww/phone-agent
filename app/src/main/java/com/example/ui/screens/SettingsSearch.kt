package com.example.ui.screens

/**
 * بحث أقسام شاشة الإعدادات/الإعدادات (1.0.56). المطابقة العربية
 * المتسامحة نفسها انتقلت إلى [com.example.text.ArabicSearch] في
 * 1.0.58 ليستعملها بحث المهام أيضًا؛ هذه الغلافات تبقي أسماء
 * الاستدعاء والاختبارات كما هي.
 */
fun normalizeArabicForSearch(text: String): String =
    com.example.text.normalizeArabicForSearch(text)

/** هل يطابق القسمُ الاستعلام؟ استعلام فارغ يطابق كل شيء. */
fun matchesSettingsQuery(query: String, sectionKeywords: String): Boolean =
    com.example.text.matchesArabicQuery(query, sectionKeywords)
