// شاشة «حول Agent ai»: الإصدار، سجل تغييرات بلغة بسيطة،
// تصدير سجل الأعطال (منقّى من الأسرار) للمشاركة، وتصدير/استيراد
// نسخة احتياطية واحدة JSON (ثيم + تفضيلات + حقائق + إجراءات
// متعلَّمة). لا جمع بيانات جديد: كل شيء محلي ويخرج فقط بفعل صريح.
package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape
import com.example.BuildConfig
import com.example.backup.BackupDecodeResult
import com.example.backup.SettingsBackup
import com.example.backup.SettingsBackupCodec
import com.example.backup.SettingsBackupStore
import com.example.diagnostics.DiagnosticsStore
import com.example.security.SensitiveDataScrubber
import com.example.ui.components.ApplePanelCard
import com.example.ui.components.DangerAction
import com.example.ui.components.GroupDivider
import com.example.ui.components.GroupedContainer
import com.example.ui.components.ScreenIntro
import com.example.ui.components.SettingRow
import com.example.ui.components.SettingSwitchRow
import com.example.ui.components.WhyExpander
import com.example.ui.components.uiNumber
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NightsStay
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.components.DialogPrimaryAction
import com.example.ui.components.DialogSecondaryAction
import com.example.ui.components.DialogDangerAction

private data class ChangelogEntry(val version: String, val textAr: String)

private val CHANGELOG = listOf(
    ChangelogEntry(
        "1.0.93",
        "«جاهزية المتجر»: تدقيق شامل لطريق Agent ai إلى " +
            "قمة تطبيقات المتجر المنافسة — جدول جاهزية " +
            "صريح بما هو جاهز وناقص وبقرارك، ومسودات " +
            "سياسة خصوصية وأمان بيانات وصفحة متجر عربية " +
            "وإنجليزية صادقة من وقائع التطبيق، وإعلانات " +
            "أذونات حساسة بمبرر كل إذن، وأيقونة متجر " +
            "512 جاهزة، وخطة سد مرتبة بالأثر أولها زر " +
            "حذف كل بياناتك وإفصاح الوصول. لا نشر ولا " +
            "تغيير سلوك؛ النشر ومفتاح الإصدار بقرارك."
    ),
    ChangelogEntry(
        "1.0.92",
        "«اختبارات تفاعل آلية»: صار التطبيق يُجرَّب بضغط " +
            "وتنقّل فعلي داخل شاشاته قبل كل تسليم — بحث " +
            "الإعدادات والتنقّل للموصّلات، منح السماح " +
            "الدائم وإلغاؤه وإلغاء الكل، بطاقة جلب المفتاح " +
            "وإلغاؤها بلا متصفح، زر فتح خريطة التطبيق، " +
            "بطاقة المهمة المنقطعة استئنافًا وإلغاءً، " +
            "وأزرار مفاتيح المزوّدات. تسعة اختبارات تفاعل " +
            "جديدة تفشل فعلًا عند كسر تدفق (أُثبت بكسر " +
            "مقصود ثم أُعيد)، فوق اختبارات المنطق واللقطات " +
            "القائمة. لا تغيير في سلوك التطبيق نفسه."
    ),
    ChangelogEntry(
        "1.0.91",
        "«أي مزوّد»: المزوّد المخصص صار له حقل اختياري " +
            "«صفحة الحصول على المفتاح» برابط https صارم " +
            "يُحفظ مع إعداده لا مع مفتاحه، فتظهر له أزرار " +
            "«احصل على مفتاح» و«اجلب مفتاحي بمساعدتي» " +
            "بنفس حد عدم قراءة الشاشة. و«اختبار المفتاح» " +
            "يعرض تشخيصًا عربيًا واضحًا — نجاح أو مفتاح " +
            "مرفوض أو حصة منتهية أو شبكة أو نموذج غير " +
            "موجود أو عنوان خاطئ — مع خطوة إصلاح لكل " +
            "حالة، وبلا عرض مفتاحك أو رد المزوّد الخام."
    ),
    ChangelogEntry(
        "1.0.90",
        "«استئناف آمن بعد انقطاع المهمة»: إن ماتت العملية أو " +
            "أُعيد تشغيل الجهاز أثناء مهمة، تجد عند عودتك بطاقة " +
            "بالمهمة المنقطعة وآخر خطوة مؤكدة وما لم يُؤكد. لا " +
            "استئناف تلقائي أبدًا — «استئناف آمن» يعيد ملاحظة " +
            "الشاشة الحالية ويكمل المتبقي فقط دون تكرار خطوة " +
            "مؤكدة وخاصة الحساسة، وأي إجراء حساس باقٍ بموافقتك " +
            "المعتادة؛ و«إلغاء المهمة» يلغي ويسجّل. تُحفظ عناوين " +
            "الخطوات فقط، لا لقطات ولا نصوص شاشة ولا أسرار."
    ),
    ChangelogEntry(
        "1.0.89",
        "«خريطة التطبيق»: صار الوكيل يعرف بيته نفسه — " +
            "كل شاشة وقسم وميزة بمكانها ووصفها في سجل " +
            "واحد يستدعيه عند الحاجة فقط. قل «أظهر موصّل " +
            "كذا» فيفتح الموصّلات ويبرز موصّلك بعينه (أو " +
            "يقول بصراحة إنه غير موجود)، و«افتح الثيمات/" +
            "الاستهلاك…» فينقّلك مباشرة، و«وين بلاقي " +
            "السماح الدائم؟» فيجيبك بالمكان مع زر يفتحه، " +
            "و«شو فيك تعمل؟» فيلخّص قدراته من الخريطة " +
            "الحقيقية لا من خياله. الخريطة بنية التطبيق " +
            "فقط بلا أسرار ولا بياناتك، والنموذج نفسه " +
            "يختار الوجهة منها، والتنقّل الداخلي لا " +
            "ينفّذ إجراءً حساسًا بذاته."
    ),
    ChangelogEntry(
        "1.0.88",
        "«اجلب مفتاحي بمساعدتي» في بطاقة كل مزوّد جاهز " +
            "بشاشة المزوّدات المجانية: بطاقة خطوات عربية " +
            "ثم يفتح الوكيل صفحة مفاتيح المزوّد الرسمية " +
            "في متصفحك ويرافقك بشريط عائم تقدر توقفه " +
            "متى شئت. أنت تسجّل الدخول وتنشئ المفتاح " +
            "وتنسخه بنفسك وتلصقه هنا مشفرًا — الوكيل لا " +
            "يقرأ شاشتك ولا مفتاحك ولا ينسخه ولا يسجّله " +
            "أبدًا، ولا يكتب كلمة مرور أو رمزًا نيابة " +
            "عنك."
    ),
    ChangelogEntry(
        "1.0.87",
        "«سماح دائم»: بحوار الموافقة زر «سماح دائم " +
            "لهذا النوع» بنطاق ضيّق مكتوب صراحة — فتح " +
            "تطبيق، إرسال لمستلم محدد، تبديل إعداد، " +
            "ضغط/كتابة داخل تطبيق محدد، أو أداة موصّل " +
            "MCP بالاسم — فلا تُسأل كل قليل. الدفع " +
            "وكلمات المرور والرموز وحذف البيانات لا " +
            "تُسمح دائمًا أبدًا وتبقى بسؤال كل مرة. " +
            "الإدارة من «السماح الدائم» في الإعدادات: " +
            "كل سماح ونطاقه وتاريخ منحه وإلغاء فردي أو " +
            "الكل، وكل تنفيذ بلا سؤال يُسجَّل في تاريخ " +
            "المهام."
    ),
    ChangelogEntry(
        "1.0.86",
        "«قسم الإعدادات»: تبويب «الأذونات» صار اسمه " +
            "«الإعدادات» في كل مكان، والأذونات الأساسية " +
            "مجموعة واحدة بصفوف مضغوطة وزر إعدادات صغير " +
            "بجانب كل عنوان بدل زر عريض لكل إذن، وبطاقة " +
            "الإعداد الموجّه تنكمش لصف واحد إن أُنجزت " +
            "أساسياتها. وفي «المزوّدات المجانية» زر " +
            "«احصل على مفتاح» لكل مزوّد جاهز يفتح صفحة " +
            "إنشاء المفتاح الرسمية في متصفحك — أنشئه " +
            "هناك والصقه هنا ولا تشاركه مع أحد."
    ),
    ChangelogEntry(
        "1.0.85",
        "«تجربة إضافات الفيديو» مكيفة داخل الوكيل: " +
            "خطط أقصر بأقل خطوات بلا مساس بالتحقق " +
            "والأمان والموافقات، ومراجعة بعين جديدة " +
            "(سياق نظيف) للمهام المعقدة أو الحساسة فقط " +
            "تنبّهك قبل التنفيذ بلا تعديل تلقائي، وقسم " +
            "«اقتراحات لك» أعلى مركز الإعدادات من " +
            "استخدامك الفعلي — اقتراح فقط بلا تفعيل " +
            "تلقائي، وقراءة الويب عبر موصّل MCP تختاره " +
            "بمفتاحك وكل نداء بموافقتك، بلا كشط كوكيز. " +
            "وأُزيل زر إصلاح مكرر من تنبيه موت الخدمة " +
            "حين يعرضه شريط الحالة أصلًا."
    ),
    ChangelogEntry(
        "1.0.84",
        "«سياق متابعة المحادثة»: أوامر المتابعة القصيرة " +
            "مثل «ابعتها لفلان» و«افتحه مرة ثانية» " +
            "و«كمّل» تُفهم من آخر مهمة في نفس المحادثة " +
            "بدل البدء من الصفر — النموذج نفسه يقرر إن " +
            "كان أمرك متابعة أم أمرًا جديدًا مستقلًا، " +
            "وحين يربطه بالسياق يظهر لك سطر «اعتمدت " +
            "على: …» وزر «تجاهل السياق» يمسحه. السياق " +
            "آخر ٣٠ دقيقة فقط ويُمسح مع مسح الدردشة، " +
            "والموافقات الحساسة كما هي بلا تجاوز."
    ),
    ChangelogEntry(
        "1.0.83",
        "«سؤال توضيحي ذكي»: إن كان أمرك غامضًا فعلًا " +
            "(هدف غير محدد أو تطبيقان متشابهان أو «هذا» " +
            "بلا سياق) لا يخمّن الوكيل ولا يفشل بصمت — " +
            "النموذج نفسه يسألك سؤالًا واحدًا قصيرًا مع " +
            "خيارات جاهزة للضغط، أو اكتب جوابك أو قله " +
            "صوتيًا، فيكمل مهمتك الأصلية. لا سؤال عند " +
            "الوضوح، وسؤال واحد كحد أقصى لكل مهمة، " +
            "والموافقات الحساسة كما هي بلا تجاوز."
    ),
    ChangelogEntry(
        "1.0.82",
        "اسم جديد: صار اسم التطبيق «Agent ai» في كل " +
            "مكان — الأيقونة والعناوين والإشعارات " +
            "والودجت والدليل. لا شيء آخر تغيّر: بياناتك " +
            "وإعداداتك كما هي، والتثبيت فوق الحالي."
    ),
    ChangelogEntry(
        "1.0.81",
        "«سرعة القرار» بلا مساس بقيمة النموذج: النموذج " +
            "صاحب القرار دائمًا ولا مهمة بلا نموذج. قرار " +
            "الخطوة البسيط على شاشة موسومة يذهب للطبقة " +
            "الخفيفة المجانية أولًا والمعقد يبقى على الكبيرة، " +
            "وإن لم يرد الخفيف بقرار صالح يصعّد تلقائيًا " +
            "للكبير. طبقة كل قرار معلنة في «الاستهلاك» " +
            "(قرار خفيف/كبير) بعدّادها. انتظار استقرار " +
            "الشاشة صار يلتقط المستقرة أصلًا بفحص أول سريع، " +
            "واللقطة تُجهَّز بالتوازي مع ملخص الشاشة."
    ),
    ChangelogEntry(
        "1.0.80",
        "«أول خمس دقائق» — جرّب الوكيل قبل أي إذن: في " +
            "الإعداد الموجَّه اكتب أمرًا فيفهمه النموذج " +
            "نفسه ويعرض خطته خطوة خطوة بلا تنفيذ، ثم " +
            "تُطلب الأذونات واحدة واحدة مع سببها عند " +
            "حاجتها فقط. بطاقة «شو بشوف وشو ما بشوف» " +
            "بلغة بسيطة في الإعداد ومركز الإعدادات، " +
            "وتنبيه مهذب مرة باليوم كحد أقصى إن ماتت " +
            "خدمة حرجة والوكيل كان يعمل (مع «لا تنبهني»)، " +
            "وبطاقة صباح واحدة مرة باليوم إن فعّلت الروتين " +
            "الصباحي. النموذج صاحب القرار دائمًا — لا " +
            "مهمة بلا نموذج."
    ),
    ChangelogEntry(
        "1.0.79",
        "«الموصّلات» — عميل MCP داخل الوكيل: أضف خادم " +
            "MCP خارجيًا بعنوان HTTPS ورمز اختياري مشفر " +
            "على هاتفك فقط خارج النسخ الاحتياطي والتقارير. " +
            "«اختبار الاتصال» بضغطتك وحدها يكتشف أدواته " +
            "ويعرضها كما أعلنها الخادم، وتفعّل ما تريد " +
            "منها. أثناء مهمة يقترح الوكيل نداء أداة " +
            "مفعّلة ولا يُنفَّذ حتى توافق صراحة على هذا " +
            "النداء بعينه — بلا تخرّج موافقة أبدًا — " +
            "ونتيجتها بيانات غير موثوقة منقّاة من الأسرار " +
            "لا تعليمات تُطاع، وسجل المهام يسمّي الموصّل " +
            "والأداة. بلا موصّلات يعمل الوكيل كما هو تمامًا."
    ),
    ChangelogEntry(
        "1.0.78",
        "«إصلاح انهيار الإقلاع» — عطل حقيقي من سجل " +
            "أخطاء هاتف علي: كان التطبيق ينهار عند كل " +
            "إقلاع إذا كان التعلّم التنبؤي مفعّلًا، لأن " +
            "مسار الإقلاع يلمس مكوّنًا قبل إنشائه. نُقل " +
            "إعلان المكوّن قبل مسار الإقلاع وأُضيف اختبار " +
            "انحدار يثبت الإقلاع مع التعلّم مفعّلًا."
    ),
    ChangelogEntry(
        "1.0.77",
        "«فرز تحذيرات lint» — جودة داخلية: صُنّفت " +
            "التحذيرات المتراكمة وأُصلحت ذات المعنى منها " +
            "إصلاحًا حقيقيًا (كتابة تفضيلات أخف على الخيط " +
            "الرئيسي حيث لا حاجة لمزامنة، ثوابت إصدارات " +
            "أقدم تعمل على كل الأجهزة، أيقونة أحادية " +
            "للثيمات وحشوة أمان لأيقونة المشغّل)، وبقي " +
            "المقصود موثقًا بسببه. لا قدرة حُذفت ولا " +
            "سلوك تغيّر."
    ),
    ChangelogEntry(
        "1.0.76",
        "«حاويات مرتبة — الجولة الثانية» بطلب علي: اكتمل " +
            "التدقيق البصري على ما تبقى — حوار اللعب وبوابته " +
            "وشريط تسليم التحكم (أزراره صارت بهدف لمس كامل " +
            "48dp)، وكل الحوارات العامة بهرمية أزرار موحدة " +
            "بلا زر نصي عائم، والتطبيقات والسجل والمهام " +
            "صارت حاوية واحدة مقسمة بصريًا بعناصر كسولة " +
            "وفواصل داخلية دون كسر أداء القائمة، وتواريخ " +
            "السجل بأرقام لاتينية مقروءة. لا قدرة حُذفت " +
            "ولا سلوك تغيّر."
    ),
    ChangelogEntry(
        "1.0.75",
        "«حاويات مرتبة» بطلب علي: تدقيق بصري لكل الأقسام " +
            "باللقطات، ثم نظام حاويات موحد — الإعدادات " +
            "المتشابهة داخل حاوية واحدة بفواصل داخلية لا " +
            "بطاقة ضخمة لكل بند، صف إعداد موحد برقاقة أيقونة " +
            "ووصف سطر واحد وشارة حالة بمكان ثابت، هرمية " +
            "أزرار واحدة، أرقام لاتينية معزولة الاتجاه، " +
            "وشروح طويلة مطوية خلف «لماذا؟» بدل فقرات تملأ " +
            "الشاشة. طُبّق على الأذونات ومركز الإعدادات " +
            "والصحة والموثوقية والمزوّدات وحول والاستهلاك " +
            "والملخص وما تعلّمه والمعلقة والبحث الشامل " +
            "والإعداد الموجَّه والدليل، مع بقاء شخصية " +
            "الثيمات ظاهرة في الحاويات. لا قدرة حُذفت ولا " +
            "سلوك تغيّر: تجميع واختصار شرح فقط."
    ),
    ChangelogEntry(
        "1.0.74",
        "«إعداد أول تشغيل موجَّه»: بطاقة الترحيب القديمة " +
            "بخطوتين صارت مسار سبع خطوات قصيرة — ترحيب بما " +
            "يفعله الوكيل وحدوده بصدق، خدمة إمكانية الوصول، " +
            "الإشعارات، استثناء تحسين البطارية، اختيار ثيم " +
            "بمعاينة كاملة قبل التثبيت، مزوّد احتياطي مجاني " +
            "اختياري صراحة بلا إلحاح وبلا اقتراح مدفوع، وأول " +
            "أمر آمن يصل حقل الإدخال مسودة بلا تنفيذ حتى " +
            "تضغط إرسال. حالة كل خطوة مقاسة فعليًا من جهازك " +
            "عند الفتح والعودة من إعدادات النظام (تم/تخطي/" +
            "لاحقًا) مع تقدم «خطوة N من ٧»، وتخطي أي خطوة " +
            "و«سأكمل لاحقًا» محفوظان فيستأنف من حيث توقفت. " +
            "لا حجب لاستعمال التطبيق ولا طلب أذونات مفاجئ، " +
            "وبعد الإكمال تعيد فتحه من مركز الإعدادات " +
            "والأدوات (مجموعة المساعدة) لمراجعة أي خطوة."
    ),
    ChangelogEntry(
        "1.0.73",
        "«مركز الإعدادات والأدوات» في تبويب الإعدادات: كانت " +
            "الأدوات المتقدمة قائمة مسطّحة من أزرار متشابهة " +
            "وأقسام «حول» لا تُبلغ إلا بالتمرير داخلها. صارت " +
            "كل وجهة في مجموعة بسيطة — الحالة والصحة، الذكاء " +
            "والمزوّدات، الذاكرة والتعلم، الخصوصية والأمان، " +
            "النسخ والبيانات، المساعدة — بصف أيقونة وعنوان " +
            "ووصف وحالة مختصرة حقيقية (احتياطي جاهز أو بلا " +
            "مفتاح، قفل مفعّل أو مطفأ، آخر نسخة تلقائية " +
            "وعمرها، أذونات جاهزة بعددها). قفل التطبيق وساعات " +
            "الهدوء والنسخ والاحتفاظ وتقرير المشكلة تُفتح من " +
            "المركز بقفزة لقسمها في «حول» مباشرة. بحث " +
            "الإعدادات أعلى الشاشة كما هو ويصفّي بنود المركز، " +
            "ولا قدرة حُذفت ولا شاشة داخلية تغيّرت: تنظيم " +
            "وصول فقط."
    ),
    ChangelogEntry(
        "1.0.72",
        "«صحة الوكيل» في الأدوات المتقدمة: فحص شامل بضغطة " +
            "واحدة يجمع حالة وكيلك الموزعة على شاشات كثيرة " +
            "في نظرة واحدة صادقة — إمكانية الوصول والبطارية " +
            "والإشعارات والظهور فوق التطبيقات والمنبهات " +
            "الدقيقة مقاسة من جهازك لحظة الفتح، وGemini " +
            "والمزوّدات الاحتياطية بحالاتها، وآخر نسخة " +
            "احتياطية تلقائية وتاريخها، والأوامر المعلقة " +
            "وعددها وحالاتها، وآخر عطل، وزمن الإقلاع " +
            "المقاس، وقفل التطبيق وساعات الهدوء، واستهلاك " +
            "آخر ٧ أيام. خلاصة «N من M جاهز» على المنطبق " +
            "فقط مع تسمية أهم إجراء واحد، وزر كل بند لوجهته " +
            "الصحيحة، وإعادة فحص عند العودة من الإعدادات " +
            "أو بزرها، ومشاركة تقرير بمعاينة حرفية منقّاة " +
            "بلا مفاتيح ولا نصوص شاشة. فحص محلي تمامًا: " +
            "لا شبكة ولا طلب أذونات مفاجئ."
    ),
    ChangelogEntry(
        "1.0.71",
        "«المزوّدات المجانية» في الأدوات المتقدمة: Gemini " +
            "المجاني يبقى الأساسي لأنه يرى الشاشة، وإن نفدت " +
            "حصته أو تعذّر مؤقتًا يبدّل الوكيل تلقائيًا " +
            "لاحتياطي مجاني نصي بمفتاحك (Groq وOpenRouter " +
            "جاهزان، وأي مزوّد مجاني آخر بعنوانه ونموذجه) " +
            "ويخبرك بالتبديل وسببه ويعود للأساسي بعد تهدئة " +
            "ربع ساعة. مفتاحك يُدخل من التطبيق ويُحفظ مشفرًا " +
            "على هاتفك، يظهر محجوبًا آخر ٤ فقط، ولا يخرج في " +
            "نسخة أو تصدير أو تقرير أبدًا، وحذفه واختباره " +
            "ممكنان. مهام الرؤية والصوت تبقى على Gemini " +
            "حصرًا فلا تدهور صامت، وبلا مفاتيح إضافية يعمل " +
            "الوكيل كما اليوم تمامًا. عدّاد كل مزوّد في شاشة " +
            "الاستهلاك، والحدود معلنة في الشاشة: حصص المجاني " +
            "تتغير وتُخنق وقد تسجّل الطبقات المجانية الطلبات."
    ),
    ChangelogEntry(
        "1.0.70",
        "شاشة الأوامر أنظف: شريط علوي واحد بلا إطار داخلي، " +
            "وشريط حالة واحد مضغوط دُمج فيه تحذير إمكانية " +
            "الوصول (يبقى واضحًا بزر «تفعيل» وتفاصيله " +
            "بالتوسيع) فلا يأكل نصف الشاشة، وصف أوامر سريعة " +
            "واحد يجمع المفضلة والاقتراحات الجاهزة بلا ازدواج " +
            "ويختفي أثناء الكتابة أو البحث — كل رقاقة مسودة " +
            "لا تُنفَّذ حتى تضغط إرسال. نجمة التثبيت صارت " +
            "أيقونة بجانب وقت رسالتك بدل سطر نصي، واسم الوكيل " +
            "لا يتكرر على كل رد، ووقت الرسالة أوضح. لا قدرة " +
            "حُذفت: البحث واللعب والسرد وقائمة ⋮ كما هي."
    ),
    ChangelogEntry(
        "1.0.69",
        "«ملخص آخر ٧ أيام» في الأدوات المتقدمة: حصاد وكيلك " +
            "بأرقام حقيقية فقط — مهامك المسجلة بنتائجها " +
            "ومتوسط خطواتها وأكثر أوامرك تكرارًا، ونداءات " +
            "النموذج وتوكناتها كما أبلغ الخادم أو «غير " +
            "مقاسة»، وما تعلّمه جديدًا في الفترة بتواريخه " +
            "الحقيقية، والفترة مصرّح بها بتاريخيها ونطاق " +
            "القياس معلن. مشاركة بمعاينة حرفية قبل الخروج " +
            "منقّاة من الأسرار، بلا إشعار دوري ولا إرسال " +
            "تلقائي، وحالة «لا بيانات كافية بعد» صادقة إن " +
            "خلت الفترة."
    ),
    ChangelogEntry(
        "1.0.68",
        "«تصدير المحادثة» من قائمة ⋮ في المحادثة: محادثتك " +
            "ملكك وتأخذها معك نصًا عربيًا مرتبًا زمنيًا " +
            "بمرسل كل رسالة ووقتها، من الرسائل المحمّلة فقط " +
            "مع تصريح بعددها ومداها وإن وجدت أقدم غير محمّلة. " +
            "معاينة حرفية كاملة قابلة للتمرير قبل المشاركة، " +
            "والمشاركة تخرج النص كما رأيته حرفيًا — لقطة لحظة " +
            "المعاينة، وكل النصوص منقّاة من الأسرار قبل أي " +
            "خروج. حد حجم مصرّح به يقصّ من الأقدم مع تصريح " +
            "داخل النص نفسه إن طالت المحادثة جدًا، ولا حذف " +
            "ولا أرشفة مرتبطة بالتصدير."
    ),
    ChangelogEntry(
        "1.0.67",
        "«بحث شامل داخل الوكيل» في الأدوات المتقدمة: حقل " +
            "واحد بمطابقة عربية متسامحة يبحث في كل ما يعرفه " +
            "الوكيل محليًا — مهام سابقة بنتائجها وعدد " +
            "خطواتها، حقائق متذكرة، إجراءات متعلمة، عادات " +
            "مستنتجة، أوامر مفضلة، ذاكرة ألعاب، وأقسام " +
            "الدليل والإعدادات بوجهاتها الحقيقية — بنتائج " +
            "مصنفة وعدّاد صادق لكل قسم وحد أقصى معروض مع " +
            "تصريح إن قُصّت النتائج. لا تنفيذ ولا حذف من " +
            "البحث أبدًا: النتيجة مسودة في حقل الإدخال أو " +
            "انتقال لوجهتها، والنصوص منقّاة من الأسرار. " +
            "المهام من أحدث سجلات الخطوات المحمّلة فقط."
    ),
    ChangelogEntry(
        "1.0.66",
        "«ساعات الهدوء» في شاشة حول: نافذة زمنية تختارها " +
            "(الافتراضي عند التفعيل من 23:00 إلى 07:00 وتعبر " +
            "منتصف " +
            "الليل، والمفتاح مطفأ افتراضيًا) يكتم فيها الوكيل " +
            "إزعاجه فقط — سرد الخطوات صوتيًا وإشعار اكتمال " +
            "أمر الطابور. ما لا يتغير أبدًا: موافقات الأفعال " +
            "الحساسة تظهر دائمًا، إشعار التنفيذ وزر إيقافه " +
            "يبقيان، أوامرك المباشرة تُنفّذ فورًا وردودها لا " +
            "تُكتم، وتذكيراتك ومنبهاتك لا تُمس. البطاقة تعرض " +
            "الحالة الآن بساعة جهازك، وإعداد الهدوء لا ينتقل " +
            "مع النسخة الاحتياطية."
    ),
    ChangelogEntry(
        "1.0.65",
        "شاشة «الأوامر المعلقة» في الأدوات المتقدمة: كل أمر " +
            "ينتظر التنفيذ يظهر بحالته الصادقة وعمره — " +
            "بانتظار الشبكة، أو بانتظار تأكيدك لأنه مضى " +
            "عليه أكثر من ساعتين، أو منتهٍ بعد أكثر من يوم " +
            "ولن يُنفّذ — مع شرح متى سيُنفّذ أو لماذا لن " +
            "يُنفّذ تلقائيًا. تقدر إلغاء أي أمر بتأكيد، أو " +
            "تشغيله كمسودة في حقل الإدخال بلا تنفيذ حتى " +
            "تضغط إرسال، ومسح المنتهية دفعة واحدة. لا تنفيذ " +
            "مباشر من الشاشة أبدًا، والنصوص منقّاة من " +
            "الأسرار عند العرض."
    ),
    ChangelogEntry(
        "1.0.64",
        "نسخ احتياطي تلقائي محلي في شاشة حول: كل أسبوع عند " +
            "فتح التطبيق تُحفظ نسخة بنفس صيغة التصدير داخل " +
            "تخزين التطبيق الخاص فقط — بلا شبكة ولا سحابة — " +
            "ويُحتفظ بآخر ٣ نسخ. مفعّل افتراضيًا لأنه محلي " +
            "خاص، وتقدر إطفاءه أو حذف نسخه أو استعادة آخرها " +
            "(بتحقق وتأكيد ودمج لا يحذف ذاكرة أحدث). النسخ " +
            "المحلية تضيع إن حُذف التطبيق أو فُقد الهاتف، " +
            "فالتصدير اليدوي لملف خارجي يبقى الحماية الكاملة."
    ),
    ChangelogEntry(
        "1.0.63",
        "شاشة «موثوقية الخلفية» في الأدوات المتقدمة: قائمة " +
            "فحص بحالات مقاسة فعليًا من جهازك — إعفاء تحسين " +
            "البطارية وخدمة إمكانية الوصول (بندان حرجان " +
            "نقصهما قد يوقف مهام الخلفية)، والإشعارات والظهور " +
            "فوق التطبيقات والمنبهات الدقيقة وقفل التطبيق — " +
            "مع ملخص «كم من كم جاهز» وتنبيه صريح عند نقص " +
            "بند حرج، وكل زر يفتح صفحة إعدادات النظام " +
            "الصحيحة مباشرة. وإرشاد صادق لقيد التشغيل " +
            "التلقائي عند بعض المصنّعين الذي لا يُكشف " +
            "تلقائيًا."
    ),
    ChangelogEntry(
        "1.0.62",
        "قفل اختياري للتطبيق في شاشة حول: فعّله إن أردت فيطلب " +
            "بصمتك أو رمز جهازك عند فتح التطبيق وعند العودة " +
            "إليه بعد غياب أطول من دقيقة — الافتراضي مطفأ، " +
            "وتفعيله أو إطفاؤه يتطلب تحققًا ناجحًا أولًا. " +
            "القفل يحمي الواجهة فقط: لا يوقف مهمة جارية ولا " +
            "إشعارات التنفيذ، والودجت والاختصارات تصل لشاشة " +
            "القفل."
    ),
    ChangelogEntry(
        "1.0.61",
        "أوامر مفضلة سريعة: ثبّت أي أمر من رسائلك في " +
            "المحادثة أو من سجل المهام فيظهر رقاقة فوق حقل " +
            "الإدخال — النقر يضعه مسودة جاهزة للإرسال ولا " +
            "ينفّذ شيئًا، والضغط المطوّل يحذفه بتأكيد. وبحث " +
            "في المحادثة من زر العدسة أعلى الدردشة: يصفّي " +
            "الرسائل بمطابقة عربية متسامحة مع عدّاد نتائج، " +
            "وإغلاقه يعيد المحادثة كاملة."
    ),
    ChangelogEntry(
        "1.0.60",
        "قسم «عادات مستنتجة» في شاشة «ما تعلّمه الوكيل»: " +
            "العادات التي لاحظها الوكيل من تكرار أفعالك " +
            "بتكرارها ويومها وساعتها التقريبية — احذف أي " +
            "عادة أو امسحها كلها بتأكيد. و«الاحتفاظ " +
            "بالبيانات» في شاشة حول: اختر ٣٠ أو ٩٠ يومًا " +
            "ليُحذف عند فتح التطبيق ما هو أقدم من سجلات " +
            "الأفعال ورؤوس المهام وسجل الأعطال، مع عرض آخر " +
            "تنفيذ وعدد ما حُذف فعلًا. الافتراضي بلا حذف " +
            "تلقائي."
    ),
    ChangelogEntry(
        "1.0.59",
        "شاشة «ما تعلّمه الوكيل» في الأدوات المتقدمة: حقائقك " +
            "المتذكرة وإجراءاتك المتعلَّمة وذاكرة ألعابك في مكان " +
            "واحد — احذف أي عنصر أو امسح الحقائق كلها بتأكيد، " +
            "ولا يُعرض أي سر. تدقيق وصول للشاشات الجديدة " +
            "(الاستهلاك والدليل وتقرير المشكلة والمهام) بأهداف " +
            "لمس 48dp وأوصاف لكل زر."
    ),
    ChangelogEntry(
        "1.0.58",
        "«إرسال تقرير مشكلة» في شاشة حول: نص واحد بالإصدار " +
            "والجهاز والثيم والأذونات الأساسية وقياس الإقلاع " +
            "واستهلاك آخر ٧ أيام وآخر الأعطال المنقّاة، مع وصف " +
            "اختياري ومعاينة حرفية قبل المشاركة. وفي «المهام»: " +
            "بحث نصي وفلتر نتيجة وإحصاء نجاح آخر ٣٠ يومًا من " +
            "المهام ذات الرأس المسجل فقط."
    ),
    ChangelogEntry(
        "1.0.57",
        "سجل «المهام» في تبويب السجل: كل مهمة منفذة تظهر " +
            "بأمرها ووقتها وعدد خطواتها ونتيجتها الإجمالية، " +
            "وتتوسع لعرض خطواتها بحالاتها. إعادة تشغيل أمر " +
            "سابق كمسودة في حقل الإدخال (لا تنفيذ تلقائي)، " +
            "ومشاركة تقرير المهمة نصيًا منقّى من الأسرار."
    ),
    ChangelogEntry(
        "1.0.56",
        "استهلاك دائم: نداءات النموذج والتوكنات اليوم وآخر ٧ " +
            "و٣٠ يومًا تبقى بعد إغلاق التطبيق، ومتوسط خطوات " +
            "المهمة صار مقاسًا من خطوات مربوطة بمعرّف مهمة. " +
            "شاشة «دليل الاستخدام» في الأدوات المتقدمة، وبحث " +
            "يصفّي أقسام شاشة الإعدادات الطويلة."
    ),
    ChangelogEntry(
        "1.0.55",
        "شاشة «الاستهلاك» في الأدوات المتقدمة: نداءات النموذج " +
            "مقسمة (تخطيط/قرار/تحقق) والتوكنات كما يبلغها الخادم، " +
            "وإجراءات آخر ٧ أيام — وما لا يُقاس مكتوب صراحة. " +
            "بلاطة إعدادات سريعة للأمر الصوتي، ومشاركة نص إلى " +
            "الوكيل صارت مسودة في حقل الإدخال لا تنفيذًا تلقائيًا."
    ),
    ChangelogEntry(
        "1.0.54",
        "حضور على مستوى النظام: ودجت شاشة رئيسية (أمر سريع " +
            "وصوتي وحالة)، اختصارات ضغطة مطولة، وزر إيقاف فعلي " +
            "في إشعار التنفيذ مع عرض الخطوة الحالية."
    ),
    ChangelogEntry(
        "1.0.53",
        "إمكانية وصول: خط كبير بلا قصّ نصوص، أهداف لمس 48dp في " +
            "الشرائح والأيقونات والعناوين القابلة للطي، واسم الإذن " +
            "التقني سطر صغير لا ينكسر. مسارات خطأ أصدق: سبب الرجوع " +
            "للخطة يُعلن، إلغاؤك لا يُبتلع، وفشل النموذج أثناء اللعب " +
            "يوقف بتقرير جلسة بعدد الحركات."
    ),
    ChangelogEntry(
        "1.0.52",
        "تصوير الشاشات المتبقية (قياس/تشخيص/عينات تنبيه/حوار لعب) " +
            "وإصلاح ما كشفته: متوسط مدة القياس بالثواني، محاذاة زر " +
            "مسح سجل الأعطال، وزر العينة السلبية يبدو معطّلًا فعلًا " +
            "بلا إذن ميكروفون."
    ),
    ChangelogEntry(
        "1.0.51",
        "تصوير الشاشات على JVM ومراجعتها بصريًا: أزرار اللعب والنطق " +
            "والقائمة في الشريط العلوي بدل حاوية مطوية، عناصر الأذونات " +
            "مباشرة بعد التهيئة بلا شرح مكرر، وشرائح تصفية تلتفّ بدل " +
            "أن تنقصّ عند حافة الشاشة."
    ),
    ChangelogEntry(
        "1.0.50",
        "شاشة «حول» مع سجل تغييرات، وتصدير/استيراد نسخة احتياطية " +
            "واحدة (الثيم والتفضيلات والحقائق والإجراءات المتعلَّمة)، " +
            "وتنظيف كود وموارد غير مستخدمة."
    ),
    ChangelogEntry(
        "1.0.49",
        "اختبارات الوحدة تعمل كاملة (524 اختبارًا) وإصلاح فك ملفات " +
            "WAV الصوتية الذي كان يكسر التفريغ دون اتصال."
    ),
    ChangelogEntry(
        "1.0.48",
        "تحقق آلي حتمي لمهام قياس الأداء، وإصلاح أصول الحديث، " +
            "وتصغير حجم التطبيق."
    ),
    ChangelogEntry(
        "1.0.47",
        "أدوات احترافية: قياس أداء مرجعي، تشخيص إقلاع وسجل أعطال، " +
            "تهيئة أول تشغيل على مراحل، وتسجيل عينات كلمة التنبيه."
    ),
    ChangelogEntry(
        "1.0.45 – 1.0.46",
        "وضع اللعب: تقرير قبل اللعب من الشاشة، حدود جلسة صفر صرف، " +
            "ذاكرة لعبة متعلَّمة، وتسليم التحكم باللمس أو الصوت."
    ),
    ChangelogEntry(
        "1.0.42 – 1.0.44",
        "نجاة المهمة عند موت العملية مع بانر استئناف، سرد صوتي " +
            "اختياري للخطوات، ذاكرة متصلة («تذكّر أن…»)، وإصلاح " +
            "التفريغ الصوتي دون اتصال."
    ),
    ChangelogEntry(
        "1.0.39 – 1.0.41",
        "حلقة قرار لكل خطوة من الشاشة الحية بدل خطة عمياء، نقر " +
            "بالإحداثيات مقيد بلقطة وحراس شراء، وتنظيف واجهة وإصلاح لاغ الكتابة."
    )
)

@Composable
fun AboutScreen(
    // 1.0.58: لتقرير المشكلة (ملخص استهلاك آخر ٧ أيام).
    // اختياري حتى تعمل المعاينات/اللقطات المباشرة بدونه —
    // عندها يقول التقرير بصدق إن الملخص تعذّرت قراءته.
    modelUsageDailyStore: com.example.data.local.ModelUsageDailyStore? = null,
    // 1.0.73: قسم يُقفز إليه عند الفتح من مركز الإعدادات
    // (problem/backup/retention/lock/quiet) — null يفتح من
    // الأعلى كما كان دائمًا.
    initialSection: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusAr by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<SettingsBackup?>(null) }
    var busy by remember { mutableStateOf(false) }
    val crashCount = remember { DiagnosticsStore(context).crashes().size }
    // تقرير المشكلة: وصف اختياري + معاينة حرفية قبل المشاركة.
    // تغيير الوصف بعد المعاينة يُبطلها حتى لا يُشارك نص غير
    // الذي رآه علي.
    var problemDescription by remember { mutableStateOf("") }
    var problemPreview by remember { mutableStateOf<String?>(null) }
    var usage7Days by remember {
        mutableStateOf<com.example.data.ai.UsagePeriodSummary?>(null)
    }
    // 1.0.60: احتفاظ بالبيانات — اختيار علي وآخر تنفيذ فعلي.
    val retentionStore = remember {
        com.example.diagnostics.DataRetentionStore(context)
    }
    var retentionChoice by remember {
        mutableStateOf(retentionStore.choice())
    }
    val retentionLastRun = remember { retentionStore.lastRun() }
    // 1.0.62: قفل اختياري — افتراضيًا مطفأ، والتبديل نفسه
    // يتطلب تحقق بصمة/رمز ناجحًا أولًا.
    val appLockStore = remember {
        com.example.security.AppLockStore(context)
    }
    var appLockEnabled by remember { mutableStateOf(appLockStore.isEnabled()) }
    val appLockAvailability = remember {
        com.example.security.AppLockAuthenticator.availability(context)
    }
    // 1.0.64: نسخ احتياطي تلقائي محلي — حالة صادقة من
    // الملفات الفعلية، واستعادة عبر مسار الاستيراد نفسه.
    val autoBackupStore = remember {
        com.example.backup.AutoBackupStore(context)
    }
    var autoBackupStatus by remember {
        mutableStateOf(autoBackupStore.status())
    }
    var pendingImportFromAuto by remember { mutableStateOf(false) }
    var confirmDeleteAutoBackups by remember { mutableStateOf(false) }
    // 1.0.66: ساعات الهدوء — مطفأة افتراضيًا، والحالة
    // تُحسب من ساعة الجهاز وتتحدث كل نصف دقيقة أثناء بقاء
    // الشاشة مفتوحة حتى لا تكذب عند عبور حد النافذة.
    val quietHoursStore = remember {
        com.example.quiet.QuietHoursStore(context)
    }
    var quietSettings by remember {
        mutableStateOf(quietHoursStore.settings())
    }
    var quietNowMinute by remember {
        mutableStateOf(
            com.example.quiet.QuietHoursPolicy.nowMinuteOfDay()
        )
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000L)
            quietNowMinute =
                com.example.quiet.QuietHoursPolicy.nowMinuteOfDay()
        }
    }
    androidx.compose.runtime.LaunchedEffect(modelUsageDailyStore) {
        val store = modelUsageDailyStore ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        val records = withContext(Dispatchers.IO) { store.loadLastDays(7) }
        usage7Days = com.example.data.ai.ModelUsageDaily
            .summarizePeriod(records, now, days = 7)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val backup = SettingsBackupStore.collect(
                        context, BuildConfig.VERSION_NAME
                    )
                    val json = SettingsBackupCodec.encode(backup)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("no output stream")
                    backup
                }
            }
            busy = false
            statusAr = result.fold(
                onSuccess = { backup ->
                    "صُدّرت النسخة الاحتياطية: ${backup.memories.size} حقيقة، " +
                        "${backup.procedures.size} إجراء متعلَّم، " +
                        "${backup.preferences.size} ملفات تفضيلات" +
                        (if (backup.themeId != null) "، والثيم «${backup.themeId}»." else ".")
                },
                onFailure = { "تعذّر تصدير النسخة الاحتياطية — جرّب مكانًا آخر للحفظ." }
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes()
                    } ?: error("no input stream")
                    SettingsBackupCodec.decode(String(bytes, Charsets.UTF_8))
                }.getOrElse {
                    BackupDecodeResult.Error(
                        "تعذّرت قراءة الملف — قد لا يكون ملف نسخ احتياطي."
                    )
                }
            }
            busy = false
            when (decoded) {
                is BackupDecodeResult.Ok -> {
                    pendingImportFromAuto = false
                    pendingImport = decoded.backup
                }
                is BackupDecodeResult.Error -> statusAr = decoded.messageAr
            }
        }
    }

    pendingImport?.let { backup ->
        val exportedText = if (backup.exportedAtMs > 0) {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                .format(Date(backup.exportedAtMs))
        } else "وقت غير معروف"
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = {
                Text(
                    if (pendingImportFromAuto) {
                        "استعادة آخر نسخة تلقائية؟"
                    } else {
                        "استيراد نسخة احتياطية؟"
                    }
                )
            },
            text = {
                Text(
                    "نسخة من $exportedText" +
                        (if (backup.appVersion.isNotBlank())
                            " (إصدار التطبيق ${backup.appVersion})" else "") +
                        ":\n• ${backup.memories.size} حقيقة متذكَّرة (تُدمج، لا تُحذف الحالية)\n" +
                        "• ${backup.procedures.size} إجراء متعلَّم (يُدمج بالاسم)\n" +
                        "• ${backup.preferences.size} ملفات تفضيلات (تُستبدل كما في النسخة)" +
                        (if (backup.themeId != null) "\n• الثيم «${backup.themeId}»" else "")
                )
            },
            confirmButton = {
                DialogPrimaryAction(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            val report = withContext(Dispatchers.IO) {
                                runCatching {
                                    SettingsBackupStore.apply(context, backup)
                                }
                            }
                            busy = false
                            pendingImport = null
                            statusAr = report.fold(
                                onSuccess = { it.summaryAr() },
                                onFailure = {
                                    "تعذّر تطبيق النسخة الاحتياطية — لم يتغيّر شيء جزئيًا؟ " +
                                        "تحقق من التفضيلات والثيم ثم أعد المحاولة."
                                }
                            )
                        }
                    }
                ) {
                    Text(
                        if (pendingImportFromAuto) "استعادة" else "استيراد"
                    )
                }
            },
            dismissButton = {
                DialogSecondaryAction(onClick = { pendingImport = null }) { Text("إلغاء") }
            }
        )
    }

    if (confirmDeleteAutoBackups) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAutoBackups = false },
            title = { Text("حذف النسخ التلقائية؟") },
            text = {
                Text(
                    "ستُحذف النسخ التلقائية المحفوظة " +
                        "(${autoBackupStatus.count}) من تخزين " +
                        "التطبيق الخاص. إعداداتك وذاكرتك الحالية " +
                        "لا تُمس، والنسخ التلقائي نفسه يبقى كما " +
                        "هو (مفعّلًا أو مطفأً) — إن كان مفعّلًا " +
                        "ستُنشأ نسخة جديدة عند استحقاق الأسبوع."
                )
            },
            confirmButton = {
                DialogDangerAction(
                    enabled = !busy,
                    onClick = {
                        confirmDeleteAutoBackups = false
                        busy = true
                        scope.launch {
                            val deleted = withContext(Dispatchers.IO) {
                                autoBackupStore.deleteAll()
                            }
                            busy = false
                            autoBackupStatus = autoBackupStore.status()
                            statusAr = "حُذفت $deleted نسخة تلقائية."
                        }
                    }
                ) { Text("حذف") }
            },
            dismissButton = {
                DialogSecondaryAction(
                    onClick = { confirmDeleteAutoBackups = false }
                ) { Text("إلغاء") }
            }
        )
    }

    // قفزة القسم (1.0.73): فهارس العناصر ثابتة الترتيب —
    // ترويسة، [حالة عابرة]، تقرير، نسخ، احتفاظ، قفل، هدوء،
    // أعطال، ما الجديد — والحالة العابرة غائبة عند الفتح.
    val aboutListState =
        androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(initialSection) {
        val index = when (initialSection) {
            "problem" -> 1
            "backup" -> 2
            "retention" -> 3
            "lock" -> 4
            "quiet" -> 5
            else -> 0
        }
        if (index > 0) aboutListState.scrollToItem(index)
    }
    LazyColumn(
        state = aboutListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ScreenIntro(
                    title = "حول Agent ai",
                    shortLine = "مساعد يستخدم هاتفك كالإنسان بسهم " +
                        "ظاهر، وتقدر تستلم التحكم منه في أي لحظة"
                )
                Text(
                    "الإصدار " + uiNumber(BuildConfig.VERSION_NAME) +
                        " (بناء " + uiNumber(BuildConfig.VERSION_CODE) + ")",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextSecondary,
                    modifier = Modifier.testTag("about_version")
                )
            }
        }

        statusAr?.let { status ->
            item {
                GroupedContainer {
                    SettingRow(
                        title = status,
                        icon = Icons.Rounded.BugReport,
                        modifier = Modifier.testTag("about_status")
                    )
                }
            }
        }

        item {
            ApplePanelCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingRow(
                        title = "إرسال تقرير مشكلة",
                        icon = Icons.Rounded.BugReport,
                        subtitle = "نص واحد منقّى بمعاينة حرفية قبل المشاركة"
                    )
                    WhyExpander(
                        horizontalPadding = 0.dp,
                        text = "يجمع الإصدار والجهاز والثيم والأذونات " +
                            "الأساسية وقياس الإقلاع واستهلاك آخر 7 أيام " +
                            "وآخر الأعطال — بلا مفاتيح ولا نصوص شاشات " +
                            "ولا حقائق ذاكرة. عاين النص كاملًا قبل " +
                            "مشاركته، فالمعاينة هي ما سيخرج حرفيًا."
                    )
                    OutlinedTextField(
                        value = problemDescription,
                        onValueChange = {
                            problemDescription = it
                            // الوصف تغيّر: المعاينة القديمة لم تعد
                            // هي ما سيُشارك.
                            problemPreview = null
                        },
                        modifier = Modifier.fillMaxWidth()
                            .semantics {
                                contentDescription =
                                    "وصف المشكلة (اختياري)"
                            }
                            .testTag("problem_description_field"),
                        shape = aliButtonShape(),
                        placeholder = {
                            Text("صِف المشكلة باختصار (اختياري)…")
                        },
                        minLines = 2,
                        maxLines = 4
                    )
                    OutlinedButton(
                        onClick = {
                            val diagnostics = DiagnosticsStore(context)
                            val essentials = com.example.permissions
                                .PermissionHelper
                                .getAllPermissionStatuses(context)
                                .filter {
                                    it.type ==
                                        com.example.permissions
                                            .AgentPermissionType.ACCESSIBILITY ||
                                        it.type ==
                                        com.example.permissions
                                            .AgentPermissionType.NOTIFICATIONS
                                }
                                .map {
                                    com.example.diagnostics
                                        .EssentialPermissionState(
                                            nameAr = it.titleAr
                                                .substringBefore(" ("),
                                            granted = it.isGranted
                                        )
                                }
                            val themeId = context.getSharedPreferences(
                                "ali_theme", android.content.Context.MODE_PRIVATE
                            ).getString("theme_id", null)
                            val data = com.example.diagnostics.ProblemReportData(
                                versionName = BuildConfig.VERSION_NAME,
                                versionCode = BuildConfig.VERSION_CODE,
                                androidRelease = android.os.Build.VERSION
                                    .RELEASE ?: "",
                                sdkInt = android.os.Build.VERSION.SDK_INT,
                                deviceModel = android.os.Build.MODEL ?: "",
                                themeNameAr = com.ali.theme.AliThemes
                                    .byId(themeId).nameAr,
                                essentialPermissions = essentials,
                                startupSamplesMs = diagnostics.startupSamples(),
                                usage7Days = usage7Days,
                                crashes = diagnostics.crashes(),
                                userDescription = problemDescription
                            )
                            val format = SimpleDateFormat(
                                "yyyy-MM-dd HH:mm:ss", Locale.US
                            )
                            problemPreview = com.example.diagnostics
                                .ProblemReport.build(data) { ms ->
                                    format.format(Date(ms))
                                }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .testTag("problem_report_preview_button"),
                        shape = aliButtonShape(),
                        border = aliAccentBorder()
                            ?: BorderStroke(1.dp, AppleSeparator)
                    ) {
                        Text(
                            "معاينة التقرير",
                            color = AppleTeal,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    problemPreview?.let { preview ->
                        Text(
                            preview,
                            style = MaterialTheme.typography.bodySmall,
                            color = AppleTextPrimary,
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState())
                                .testTag("problem_report_preview")
                        )
                        Button(
                            onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_SUBJECT,
                                        "تقرير مشكلة — Agent ai"
                                    )
                                    putExtra(Intent.EXTRA_TEXT, preview)
                                }
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(
                                            send, "مشاركة تقرير المشكلة"
                                        )
                                    )
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("problem_report_share_button"),
                            shape = aliButtonShape(),
                            border = aliAccentBorder(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppleTeal,
                                contentColor = AppleOnTeal
                            )
                        ) {
                            Text(
                                "مشاركة هذا النص كما هو",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item {
            ApplePanelCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingRow(
                        title = "النسخ الاحتياطي للإعدادات",
                        icon = Icons.Rounded.Backup,
                        subtitle = "ملف واحد للثيم والتفضيلات والذاكرة، بلا مفاتيح",
                        modifier = Modifier.testTag("backup_card_title")
                    )
                    WhyExpander(
                        horizontalPadding = 0.dp,
                        text = "ملف JSON واحد يحمل الثيم والتفضيلات " +
                            "والحقائق المتذكَّرة والإجراءات المتعلَّمة — " +
                            "بلا مفاتيح ولا كلمات مرور. احفظه في مكان " +
                            "خاص: فيه ذاكرتك."
                    )
                    Button(
                        onClick = {
                            val stamp = SimpleDateFormat(
                                "yyyyMMdd", Locale.US
                            ).format(Date())
                            exportLauncher.launch("wakeel-backup-$stamp.json")
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .testTag("export_backup_button"),
                        shape = aliButtonShape(),
                        border = aliAccentBorder(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppleTeal,
                            contentColor = AppleOnTeal
                        )
                    ) { Text("تصدير نسخة احتياطية", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/json", "text/plain")
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .testTag("import_backup_button"),
                        shape = aliButtonShape(),
                        border = aliAccentBorder()
                            ?: BorderStroke(1.dp, AppleSeparator)
                    ) {
                        Text(
                            "استيراد نسخة احتياطية",
                            color = AppleTeal,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    GroupDivider()
                    SettingRow(
                        title = "نسخ تلقائي محلي",
                        icon = Icons.Rounded.Backup,
                        subtitle = "نسخة أسبوعية داخل تخزين التطبيق الخاص فقط"
                    )
                    WhyExpander(
                        horizontalPadding = 0.dp,
                        text = "كل أسبوع عند فتح التطبيق تُحفظ نسخة " +
                            "بنفس الصيغة داخل تخزين التطبيق الخاص " +
                            "فقط — بلا شبكة ولا سحابة ولا صلاحيات " +
                            "جديدة، وبلا مفاتيح ولا أسرار — ويُحتفظ " +
                            "بآخر 3 نسخ. مفعّل افتراضيًا لأنه محلي " +
                            "خاص فقط. حدّه الصريح: النسخ المحلية تضيع " +
                            "إن حُذف التطبيق أو فُقد الهاتف، فالتصدير " +
                            "اليدوي أعلاه لملف خارجي يبقى الحماية " +
                            "الكاملة. الاستعادة تدمج الحقائق " +
                            "والإجراءات ولا تحذف ذاكرة أحدث من النسخة."
                    )
                    SettingSwitchRow(
                        title = if (autoBackupStatus.enabled) {
                            "النسخ التلقائي مفعّل"
                        } else {
                            "النسخ التلقائي مطفأ"
                        },
                        subtitle = "تشغيل أو إيقاف النسخ الاحتياطي " +
                            "التلقائي المحلي",
                        checked = autoBackupStatus.enabled,
                        enabled = !busy,
                        onCheckedChange = { enabled ->
                            autoBackupStore.setEnabled(enabled)
                            autoBackupStatus = autoBackupStore.status()
                            statusAr = if (enabled) {
                                "فُعّل النسخ التلقائي المحلي — " +
                                    "ستُنشأ نسخة عند فتح " +
                                    "التطبيق إن استحقت."
                            } else {
                                "أُطفئ النسخ التلقائي — لن " +
                                    "تُنشأ نسخ جديدة، والنسخ " +
                                    "القائمة تبقى كما هي."
                            }
                        },
                        testTag = "auto_backup_toggle"
                    )
                    Text(
                        buildString {
                            val latestAtMs = autoBackupStatus.latestAtMs
                            if (latestAtMs == null) {
                                append("آخر نسخة تلقائية: لا توجد بعد.")
                            } else {
                                val whenText = SimpleDateFormat(
                                    "dd/MM/yyyy HH:mm",
                                    Locale.getDefault()
                                ).format(Date(latestAtMs))
                                append("آخر نسخة تلقائية: $whenText")
                            }
                            append(
                                "\nالنسخ المحفوظة: " +
                                    "${autoBackupStatus.count} من ٣."
                            )
                            autoBackupStatus.lastFailureAtMs?.let { failedAt ->
                                val failedText = SimpleDateFormat(
                                    "dd/MM/yyyy HH:mm",
                                    Locale.getDefault()
                                ).format(Date(failedAt))
                                append(
                                    " تعذّر إنشاء النسخة الأخيرة " +
                                        "($failedText) — ستُعاد " +
                                        "المحاولة عند فتح التطبيق."
                                )
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary,
                        modifier = Modifier.testTag("auto_backup_status")
                    )
                    OutlinedButton(
                        onClick = {
                            busy = true
                            scope.launch {
                                val decoded = withContext(Dispatchers.IO) {
                                    val raw = autoBackupStore
                                        .readLatestRaw()
                                    if (raw == null) {
                                        BackupDecodeResult.Error(
                                            "لا توجد نسخة تلقائية " +
                                                "محفوظة للاستعادة."
                                        )
                                    } else {
                                        SettingsBackupCodec.decode(raw)
                                    }
                                }
                                busy = false
                                when (decoded) {
                                    is BackupDecodeResult.Ok -> {
                                        pendingImportFromAuto = true
                                        pendingImport = decoded.backup
                                    }
                                    is BackupDecodeResult.Error ->
                                        statusAr = decoded.messageAr
                                }
                            }
                        },
                        enabled = !busy && autoBackupStatus.count > 0,
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("auto_backup_restore_button"),
                        shape = aliButtonShape(),
                        border = aliAccentBorder()
                            ?: BorderStroke(1.dp, AppleSeparator)
                    ) {
                        Text(
                            "استعادة آخر نسخة تلقائية",
                            // لون صريح يلغي تعتيم التعطيل:
                            // المعطّل يجب أن يبدو معطّلًا.
                            color = if (!busy &&
                                autoBackupStatus.count > 0
                            ) {
                                AppleTeal
                            } else {
                                AppleTextSecondary
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = { confirmDeleteAutoBackups = true },
                        enabled = !busy && autoBackupStatus.count > 0,
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("auto_backup_delete_button"),
                        shape = aliButtonShape(),
                        border = aliAccentBorder()
                            ?: BorderStroke(1.dp, AppleSeparator)
                    ) {
                        Text(
                            "حذف النسخ التلقائية",
                            color = if (!busy &&
                                autoBackupStatus.count > 0
                            ) {
                                AppleTeal
                            } else {
                                AppleTextSecondary
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            ApplePanelCard {
                Column(
                    modifier = Modifier.padding(16.dp)
                        .testTag("retention_card"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingRow(
                        title = "الاحتفاظ بالبيانات",
                        icon = Icons.Rounded.DeleteSweep,
                        subtitle = "حذف تلقائي للسجلات الأقدم من حدّ تختاره"
                    )
                    WhyExpander(
                        horizontalPadding = 0.dp,
                        text = "اختر حدًّا لحذف تلقائي عند فتح " +
                            "التطبيق: سجلات الأفعال ورؤوس المهام وسجل " +
                            "الأعطال الأقدم من الحد تُحذف. لا يمس هذا " +
                            "حقائقك المتذكرة ولا إجراءاتك المتعلَّمة " +
                            "ولا ذاكرة ألعابك ولا استهلاك النموذج. " +
                            "الافتراضي بلا حذف تلقائي حتى تختار بنفسك."
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.example.diagnostics.RetentionChoice.entries
                            .forEach { choice ->
                                val selected = choice == retentionChoice
                                val tag = when (choice) {
                                    com.example.diagnostics
                                        .RetentionChoice.NEVER ->
                                        "retention_choice_never"
                                    com.example.diagnostics
                                        .RetentionChoice.DAYS_30 ->
                                        "retention_choice_30"
                                    com.example.diagnostics
                                        .RetentionChoice.DAYS_90 ->
                                        "retention_choice_90"
                                }
                                if (selected) {
                                    Button(
                                        onClick = {},
                                        modifier = Modifier.weight(1f)
                                            .heightIn(min = 52.dp)
                                            .testTag(tag),
                                        shape = aliButtonShape(),
                                        border = aliAccentBorder(),
                                        colors = ButtonDefaults
                                            .buttonColors(
                                                containerColor = AppleTeal,
                                                contentColor = AppleOnTeal
                                            )
                                    ) {
                                        Text(
                                            choice.labelAr,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            retentionChoice = choice
                                            retentionStore.setChoice(choice)
                                            statusAr = if (choice ==
                                                com.example.diagnostics
                                                    .RetentionChoice.NEVER
                                            ) {
                                                "أُوقف الحذف التلقائي — " +
                                                    "لن يُحذف شيء من " +
                                                    "تلقاء نفسه."
                                            } else {
                                                "سيُحذف ما هو أقدم من " +
                                                    "${choice.labelAr} " +
                                                    "عند فتح التطبيق " +
                                                    "التالي."
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                            .heightIn(min = 52.dp)
                                            .testTag(tag),
                                        shape = aliButtonShape(),
                                        border = aliAccentBorder()
                            ?: BorderStroke(1.dp, AppleSeparator)
                                    ) {
                                        Text(
                                            choice.labelAr,
                                            color = AppleTeal,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                    }
                    Text(
                        if (retentionLastRun == null) {
                            "لم يُنفَّذ حذف تلقائي بعد."
                        } else {
                            val whenText = SimpleDateFormat(
                                "dd/MM/yyyy HH:mm", Locale.getDefault()
                            ).format(Date(retentionLastRun.ranAtMs))
                            "آخر تنفيذ: $whenText — حُذف " +
                                "${retentionLastRun.deletedActionLogs} " +
                                "سجل فعل و" +
                                "${retentionLastRun.deletedTaskRuns} " +
                                "رأس مهمة و" +
                                "${retentionLastRun.deletedCrashes} عطل."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary,
                        modifier = Modifier.testTag("retention_last_run")
                    )
                }
            }
        }

        item {
            ApplePanelCard {
                Column(
                    modifier = Modifier.padding(16.dp)
                        .testTag("app_lock_card"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingRow(
                        title = "قفل التطبيق",
                        icon = Icons.Rounded.Lock,
                        subtitle = "اختياري ومطفأ افتراضيًا — بصمة أو رمز جهازك"
                    )
                    WhyExpander(
                        horizontalPadding = 0.dp,
                        text = "إن فعّلته يطلب التطبيق بصمتك أو رمز " +
                            "جهازك عند فتحه وعند العودة إليه بعد غياب " +
                            "أطول من دقيقة. القفل يحمي واجهة التطبيق " +
                            "فقط: لا يوقف مهمة جارية ولا إشعارات " +
                            "التنفيذ ولا زر إيقافها، والودجت والبلاطة " +
                            "والاختصارات تفتح التطبيق لكنها تصل لشاشة " +
                            "القفل. تفعيله أو إطفاؤه يتطلب تحققًا " +
                            "ناجحًا أولًا، وإعداد القفل لا ينتقل مع " +
                            "النسخة الاحتياطية."
                    )
                    Text(
                        when (appLockAvailability) {
                            com.example.security.AppLockAvailability
                                .API_TOO_OLD ->
                                "غير متاح على إصدار أندرويد هذا " +
                                    "(يحتاج أندرويد 10 أو أحدث) — " +
                                    "يبقى القفل مطفأً."
                            com.example.security.AppLockAvailability
                                .NO_DEVICE_CREDENTIAL ->
                                "لا قفل شاشة على هذا الجهاز — " +
                                    "فعّل رمزًا أو نمطًا أو بصمة " +
                                    "في إعدادات الجهاز أولًا، ثم " +
                                    "عد هنا لتفعيل قفل التطبيق."
                            com.example.security.AppLockAvailability
                                .AVAILABLE ->
                                if (appLockEnabled) {
                                    "القفل مفعّل حاليًا."
                                } else {
                                    "القفل مطفأ حاليًا."
                                }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        modifier = Modifier.testTag("app_lock_state")
                    )
                    val lockAvailable = appLockAvailability ==
                        com.example.security.AppLockAvailability.AVAILABLE
                    Button(
                        onClick = {
                            val activity = context as?
                                android.app.Activity
                            if (activity == null) {
                                statusAr = "تعذّر بدء التحقق من " +
                                    "هذه الشاشة — أعد فتح التطبيق " +
                                    "وحاول مجددًا."
                            } else {
                                val target = !appLockEnabled
                                com.example.security
                                    .AppLockAuthenticator.authenticate(
                                        activity = activity,
                                        titleAr = if (target) {
                                            "تفعيل قفل التطبيق"
                                        } else {
                                            "إطفاء قفل التطبيق"
                                        },
                                        subtitleAr =
                                            "تحقق ببصمتك أو رمز جهازك",
                                        onSuccess = {
                                            appLockStore
                                                .setEnabled(target)
                                            appLockEnabled = target
                                            if (target) {
                                                // الجلسة الحالية
                                                // مفتوحة بتحقق
                                                // ناجح للتو.
                                                com.example.security
                                                    .AppLockSession
                                                    .markUnlocked(
                                                        System
                                                            .currentTimeMillis()
                                                    )
                                            }
                                            statusAr = if (target) {
                                                "فُعّل قفل التطبيق — " +
                                                    "سيطلب بصمتك أو " +
                                                    "رمز جهازك عند " +
                                                    "الفتح والعودة " +
                                                    "بعد غياب أطول " +
                                                    "من دقيقة."
                                            } else {
                                                "أُطفئ قفل التطبيق."
                                            }
                                        },
                                        onError = { _, messageAr ->
                                            statusAr = messageAr +
                                                " لم يتغيّر إعداد " +
                                                "القفل."
                                        }
                                    )
                            }
                        },
                        enabled = lockAvailable && !busy,
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("app_lock_toggle_button"),
                        shape = aliButtonShape(),
                        border = aliAccentBorder(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppleTeal,
                            contentColor = AppleOnTeal
                        )
                    ) {
                        Text(
                            if (appLockEnabled) {
                                "إطفاء القفل"
                            } else {
                                "تفعيل القفل"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            ApplePanelCard {
                Column(
                    modifier = Modifier.padding(16.dp)
                        .testTag("quiet_hours_card"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingSwitchRow(
                        title = "ساعات الهدوء",
                        icon = Icons.Rounded.NightsStay,
                        subtitle = if (quietSettings.enabled) {
                            "مفعّلة — يكتم الإزعاج لا العمل"
                        } else {
                            "مطفأة — نافذة تكتم سرد الخطوات وإشعار الاكتمال"
                        },
                        checked = quietSettings.enabled,
                        enabled = !busy,
                        onCheckedChange = { enabled ->
                            quietHoursStore.setEnabled(enabled)
                            quietSettings = quietHoursStore.settings()
                            statusAr = if (enabled) {
                                "فُعّلت ساعات الهدوء " +
                                    com.example.quiet.QuietHoursPolicy
                                        .formatMinute(
                                            quietSettings.startMinute
                                        ) + "–" +
                                    com.example.quiet.QuietHoursPolicy
                                        .formatMinute(
                                            quietSettings.endMinute
                                        ) +
                                    " — يُكتم سرد الخطوات وإشعار " +
                                    "اكتمال الطابور أثناءها فقط."
                            } else {
                                "أُطفئت ساعات الهدوء — عاد السرد " +
                                    "وإشعارات الاكتمال كما كانت."
                            }
                        },
                        testTag = "quiet_hours_toggle"
                    )
                    WhyExpander(
                        horizontalPadding = 0.dp,
                        text = "نافذة زمنية تختارها يكتم فيها الوكيل " +
                            "إزعاجه فقط: سرد الخطوات صوتيًا وإشعار " +
                            "اكتمال أمر الطابور (رسالة المحادثة تبقى). " +
                            "ما لا يتغير أبدًا: موافقات الأفعال الحساسة " +
                            "تظهر دائمًا، إشعار التنفيذ الجاري وزر " +
                            "إيقافه يبقيان، أوامرك المباشرة تُنفّذ " +
                            "فورًا وردودها لا تُكتم، وتذكيراتك " +
                            "ومنبهاتك وإشعار الحديث لا تُمس. المفتاح " +
                            "مطفأ افتراضيًا، وعند التفعيل أول مرة " +
                            "النافذة من 23:00 إلى 07:00 وتعبر منتصف " +
                            "الليل؛ إن تساوى الوقتان فلا نافذة. إعداد " +
                            "الهدوء لا ينتقل مع النسخة الاحتياطية."
                    )
                    Text(
                        com.example.quiet.QuietHoursPolicy.statusAr(
                            quietSettings, quietNowMinute
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppleTextPrimary,
                        modifier = Modifier.testTag("quiet_hours_status")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                android.app.TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        quietHoursStore
                                            .setStartMinute(
                                                hour * 60 + minute
                                            )
                                        quietSettings =
                                            quietHoursStore.settings()
                                    },
                                    quietSettings.startMinute / 60,
                                    quietSettings.startMinute % 60,
                                    true
                                ).show()
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("quiet_hours_start_button"),
                            shape = aliButtonShape(),
                            border = aliAccentBorder()
                            ?: BorderStroke(1.dp, AppleSeparator)
                                ?: androidx.compose.foundation
                                    .BorderStroke(1.dp, AppleSeparator)
                        ) {
                            Text(
                                "البداية: " +
                                    com.example.quiet.QuietHoursPolicy
                                        .formatMinute(
                                            quietSettings.startMinute
                                        ),
                                color = if (!busy) {
                                    AppleTeal
                                } else {
                                    AppleTextSecondary
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                android.app.TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        quietHoursStore
                                            .setEndMinute(
                                                hour * 60 + minute
                                            )
                                        quietSettings =
                                            quietHoursStore.settings()
                                    },
                                    quietSettings.endMinute / 60,
                                    quietSettings.endMinute % 60,
                                    true
                                ).show()
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("quiet_hours_end_button"),
                            shape = aliButtonShape(),
                            border = aliAccentBorder()
                            ?: BorderStroke(1.dp, AppleSeparator)
                                ?: androidx.compose.foundation
                                    .BorderStroke(1.dp, AppleSeparator)
                        ) {
                            Text(
                                "النهاية: " +
                                    com.example.quiet.QuietHoursPolicy
                                        .formatMinute(
                                            quietSettings.endMinute
                                        ),
                                color = if (!busy) {
                                    AppleTeal
                                } else {
                                    AppleTextSecondary
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item {
            ApplePanelCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingRow(
                        title = "سجل الأعطال",
                        icon = Icons.Rounded.BugReport,
                        subtitle = if (crashCount == 0) {
                            "لا أعطال مسجلة على هذا الجهاز"
                        } else {
                            uiNumber(crashCount) +
                                " عطل مسجل محليًا (آخر 5)، منقّى من " +
                                "الأسرار قبل الحفظ وقبل المشاركة"
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val records = DiagnosticsStore(context).crashes()
                            val text = buildString {
                                appendLine(
                                    "سجل أعطال Agent ai — الإصدار " +
                                        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                                )
                                records.forEach { record ->
                                    appendLine()
                                    appendLine(
                                        SimpleDateFormat(
                                            "yyyy-MM-dd HH:mm:ss", Locale.US
                                        ).format(Date(record.atMs))
                                    )
                                    appendLine(SensitiveDataScrubber.scrub(record.summary))
                                    appendLine(SensitiveDataScrubber.scrub(record.stack))
                                }
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "سجل أعطال Agent ai")
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(
                                Intent.createChooser(send, "مشاركة سجل الأعطال")
                            )
                        },
                        enabled = crashCount > 0 && !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .testTag("share_crash_log_button"),
                        shape = aliButtonShape(),
                        border = aliAccentBorder()
                            ?: BorderStroke(1.dp, AppleSeparator)
                    ) {
                        Text(
                            "مشاركة سجل الأعطال",
                            color = AppleTeal,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            ApplePanelCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingRow(
                        title = "ما الجديد",
                        icon = Icons.Rounded.Backup,
                        subtitle = "سجل تغييرات بلغة بسيطة، الأحدث أولًا"
                    )
                    CHANGELOG.forEach { entry ->
                        GroupDivider()
                        SettingRow(
                            title = uiNumber(entry.version),
                            subtitle = entry.textAr
                        )
                    }
                }
            }
        }
    }
}
