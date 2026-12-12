package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.update.AppUpdateManager
import com.example.ui.theme.AppleBgNavy
import com.example.ui.theme.AppleCard
import com.example.ui.theme.AppleSeparator
import com.example.ui.theme.AppleTeal
import com.example.ui.theme.AppleOnTeal
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTealSoft
import com.example.ui.theme.AppleCardSecondary
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.StatusCancelled
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.ali.theme.aliCardBorderStroke
import com.ali.theme.aliPersonalityShape
import com.ali.theme.aliAccentBorder
import com.ali.theme.aliButtonShape

@Composable
fun AppleBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    // نظام ثيمات علي: خلفية هوية الثيم يرسمها AliScreen في الجذر،
    // فهذه الحاوية شفافة حتى لا تحجبها. نفس الواجهة كما كانت.
    Box(
        modifier = modifier.fillMaxSize()
    ) {
        content()
    }
}

@Composable
fun ApplePanelCard(
    modifier: Modifier = Modifier,
    containerColor: Color = AppleCardSurface,
    borderColor: Color = AppleSeparator,
    content: @Composable ColumnScope.() -> Unit
) {
    // v1.0.29 Apple dark: ONE shared card (AppleCard). Content is a Column, so
    // a button that would squeeze a title goes BELOW it, never beside it.
    // v1.0.35 (U-17): the dead glowAccent parameter is gone (it was documented
    // ignored and never reached AppleCard). borderColor STAYS: 10 call sites
    // pass it, and it is likewise ignored by AppleCard — removing it would
    // mean touching all 10 for zero benefit.
    AppleCard(
        modifier = modifier,
        containerColor = containerColor,
        content = content
    )
}

@Composable
fun PlayWithAgentPromoCard(
    onTakeOverPlayClick: () -> Unit,
    onExplainFeatureClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    // v1.0.36 (A-09): زر إغلاق اختياري — بلا قيمة يبقى شكل البطاقة
    // كما كان تماماً (مواقع الاستخدام الأخرى لا تمرره).
    onDismissClick: (() -> Unit)? = null
) {
    // v1.0.29 Apple dark: flat iOS card surface, subtle border —
    // the dark gradient is gone.
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = aliPersonalityShape(14.dp),
        color = AppleCardSurface,
        border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleSeparator.copy(alpha = 0.62f)))
    ) {
        Box(
            modifier = Modifier.padding(if (compact) 14.dp else 16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = aliPersonalityShape(14.dp),
                            color = AppleTeal.copy(alpha = 0.18f),
                            border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, AppleTeal.copy(alpha = 0.45f)))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SportsEsports,
                                contentDescription = "العب مع الوكيل",
                                tint = AppleTeal,
                                modifier = Modifier
                                    .padding(9.dp)
                                    .size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "العب مع الوكيل",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = AppleTextPrimary
                            )
                            Text(
                                text = "الحبّة العائمة وشريط الدردشة المصغّر",
                                style = MaterialTheme.typography.labelSmall,
                                color = AppleTextSecondary
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = StatusSuccessContainer,
                        border = BorderStroke(0.8.dp, StatusSuccess.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "مجانية",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = StatusSuccess,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }

                // v1.0.36 (A-09): إغلاق نهائي — يظهر فقط حيث يُمرَّر
                // المعالج (تبويب المحادثة)؛ محتوى البطاقة وأزرارها كما هي.
                if (onDismissClick != null) {
                    IconButton(
                        onClick = onDismissClick,
                        modifier = Modifier
                            .testTag("play_promo_dismiss")
                            .size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "إغلاق البطاقة",
                            tint = AppleTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                }

                if (!compact) {
                    Text(
                        text = "يراقب الوكيل التطبيق الخارجي عبر إمكانية الوصول مع كبسولة تحكم عائمة أنيقة وشريط دردشة مصغّر لتوجيهه فوراً دون مغادرة التطبيق.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleTextSecondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        border = aliAccentBorder(),
                        onClick = onTakeOverPlayClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("take_over_play_button"),
                        shape = aliButtonShape(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppleTeal,
                            contentColor = AppleOnTeal
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "تولّي اللعب",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onExplainFeatureClick,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("explain_play_feature_button"),
                        shape = aliButtonShape(),
                        border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleTeal.copy(alpha = 0.6f)))
                    ) {
                        Text(
                            text = "التفاصيل والمعاينة",
                            color = AppleTeal
                        )
                    }
                }
            }
        }
    }
}

/**
 * معاينة مرئية مطابقة للتصميم الحقيقي للحبّة العائمة (Pill) بأسلوب iPhone.
 */
@Composable
fun FloatingPillShowcaseCard(
    statusText: String = "الوكيل جاهز",
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = aliPersonalityShape(32.dp),
        color = Color(0xB8141418),
        border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleTeal.copy(alpha = 0.25f)))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                border = aliCardBorderStroke(),
                modifier = Modifier.size(34.dp),
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.18f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = "فتح شريط الدردشة المصغّر",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // 1.1.3: شارة مين ماسك كما في الحبّة الحقيقية.
            Surface(
                shape = aliPersonalityShape(14.dp),
                color = Color(0xFF14B8A6)
            ) {
                Text(
                    text = com.example.game.PlaySession.controlChipShortAr(
                        com.example.game.PlaySession.ControlHolder.AGENT
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF04211D),
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // 3 أزرار دائرية 48dp: إيقاف مؤقت، إيقاف أحمر مصمت، يد/تسليم
            Surface(
                border = aliCardBorderStroke(),
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = AppleCardSecondary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = "إيقاف مؤقت",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Surface(
                border = aliCardBorderStroke(),
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = StatusCancelled
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "إيقاف",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Surface(
                border = aliCardBorderStroke(),
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = AppleCardSecondary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PanTool,
                        contentDescription = "أكمل بنفسي",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

/**
 * معاينة مرئية مطابقة للتصميم الحقيقي لشريط الدردشة المصغّر (Mini Chat Bar) — يبقى داكناً شبه شفاف.
 */
@Composable
fun MiniChatBarShowcaseCard(
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = aliPersonalityShape(24.dp),
        color = Color(0xB8141418),
        border = aliCardBorderStroke() ?: (BorderStroke(1.dp, AppleTeal.copy(alpha = 0.25f)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Agent ai • " + com.example.game.PlaySession.controlChipAr(
                        com.example.game.PlaySession.ControlHolder.AGENT
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextSecondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        border = aliCardBorderStroke(),modifier = Modifier.size(28.dp), shape = CircleShape, color = AppleCardSecondary) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                    Surface(
                        border = aliCardBorderStroke(),modifier = Modifier.size(28.dp), shape = CircleShape, color = StatusCancelled) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                    Surface(
                        border = aliCardBorderStroke(),modifier = Modifier.size(28.dp), shape = CircleShape, color = AppleCardSecondary) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PanTool, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }

            // الصف العلوي: رد الوكيل في فقاعة داكنة صغيرة محاذاة لليمين
            Surface(
                border = aliCardBorderStroke(),
                shape = aliPersonalityShape(14.dp),
                color = AppleCardSecondary
            ) {
                Text(
                    text = "سأنفّذ خطوة «ابدأ الآن» ثم أواصل اللعب.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }

            // الصف السفلي باتجاه RTL: حقل نص مستدير داكن + ميكروفون دائري + إرسال بتيل #14B8A6
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = aliPersonalityShape(20.dp),
                    color = AppleCardSurface,
                    border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, AppleSeparator.copy(alpha = 0.30f)))
                ) {
                    Text(
                        text = "اكتب أمرك للوكيل…",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }

                Surface(
                    border = aliCardBorderStroke(),
                    modifier = Modifier.size(38.dp),
                    shape = CircleShape,
                    color = AppleCardSecondary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "تحدث بالصوت",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Surface(
                    border = aliCardBorderStroke(),
                    modifier = Modifier.size(38.dp),
                    shape = CircleShape,
                    color = AppleTeal
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "إرسال",
                            tint = AppleOnTeal,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlayFeatureInfoDialog(
    onDismiss: () -> Unit,
    onStartGameplay: () -> Unit,
    onOpenPermissions: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppleCardSurface,
        shape = aliPersonalityShape(28.dp),
        titleContentColor = AppleTextPrimary,
        textContentColor = AppleTextPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    tint = AppleTeal
                )
                Text(
                    text = "العب مع الوكيل — v${AppUpdateManager.CURRENT_VERSION}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    softWrap = true,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "الحبّة العائمة تظهر فوق التطبيقات الأخرى وتختفي داخل الوكيل. اضغط جسمها لطيّها، أو افتح الشريط المصغّر لتوجيه الوكيل فورًا.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppleTextPrimary
                )

                Text(
                    text = "معاينة الحبّة العائمة:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppleTealSoft
                )
                FloatingPillShowcaseCard()

                Text(
                    text = "معاينة شريط الدردشة المصغّر:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AppleTealSoft
                )
                MiniChatBarShowcaseCard()

            Surface(
                shape = aliPersonalityShape(16.dp),
                color = AppleBgNavy,
                border = aliCardBorderStroke() ?: (BorderStroke(0.8.dp, AppleSeparator.copy(alpha = 0.30f)))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "• الحبّة فيها 3 أزرار: إيقاف مؤقت، إيقاف أحمر، وأكمل بنفسي، وتُطوى إلى فقاعة صغيرة. وشارتها الملوّنة تقول دائمًا مين ماسك: «الوكيل» أو «أنت» أو «موقوف».",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                    Text(
                        text = "• الضغط على «أكمل بنفسي» يسلّمك التحكم ويطويها إلى فقاعة تقول «أنت تتحكم» مع زر «استئناف الوكيل» وزر إيقاف أحمر فوري — تنهي الجلسة بضغطة دون إعادة فتح الحبّة.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                    Text(
                        text = "• حتى عند إيقافك الفوري يصلك ملخص جلسة صادق: حركات الوكيل والمدة وكم لعبت بنفسك وصفر صرف. لا شراء ولا لعب تنافسي، وإيقاعه ثوانٍ لكل حركة فلا يناسب ألعاب ردة الفعل.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppleTextSecondary
                    )
                }
            }
        }
        },
        confirmButton = {
            Button(
                border = aliAccentBorder(),
                onClick = onStartGameplay,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("start_gameplay_loop_button"),
                shape = aliButtonShape(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleOnTeal
                )
            ) {
                Text("تولّي اللعب الآن", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpenPermissions != null) {
                    OutlinedButton(
                        onClick = onOpenPermissions,
                        modifier = Modifier.height(48.dp),
                        shape = aliButtonShape(),
                        border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleTeal.copy(alpha = 0.6f)))
                    ) {
                        Text("الإعدادات", color = AppleTeal)
                    }
                }
                DialogSecondaryAction(
                    onClick = onDismiss,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("إغلاق", color = AppleTextSecondary)
                }
            }
        }
    )
}

@Composable
fun GameAccessibilityGateDialog(
    appLabel: String,
    explanationAr: String,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenPermissionsTab: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("game_accessibility_gate_dialog"),
        containerColor = AppleCardSurface,
        shape = aliPersonalityShape(28.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.AccessibilityNew,
                contentDescription = "خدمة إمكانية الوصول غير مفعّلة",
                tint = StatusPending
            )
        },
        title = {
            Text(
                text = "تفعيل إمكانية الوصول مطلوب للألعاب",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AppleTextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = explanationAr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppleTextPrimary
                )
                Surface(
                    shape = aliPersonalityShape(14.dp),
                    color = StatusPendingContainer,
                    border = BorderStroke(0.8.dp, StatusPending.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "حماية بوابة الألعاب («$appLabel»):",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = StatusPending
                        )
                        Text(
                            text = "لن تُفتح أي لعبة قبل التحقق الفعلي من تفعيل خدمة إمكانية الوصول، لضمان قراءة الشاشة وحماية الأزرار والتوقّف الفوري عند الطلب.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppleTextPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                border = aliAccentBorder(),
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("game_gate_open_accessibility_button"),
                shape = aliButtonShape(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppleTeal,
                    contentColor = AppleOnTeal
                )
            ) {
                Text("فتح إعدادات إمكانية الوصول", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenPermissionsTab,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("game_gate_open_permissions_button"),
                    shape = aliButtonShape(),
                    border = aliAccentBorder() ?: (BorderStroke(1.dp, AppleTeal.copy(alpha = 0.6f)))
                ) {
                    Text("تبويب الإعدادات", color = AppleTeal)
                }
                DialogSecondaryAction(
                    onClick = onDismiss,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("game_gate_dismiss_button")
                ) {
                    Text("إغلاق", color = AppleTextSecondary)
                }
            }
        }
    )
}

