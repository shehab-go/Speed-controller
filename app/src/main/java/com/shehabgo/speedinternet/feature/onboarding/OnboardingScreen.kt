package com.shehabgo.speedinternet.feature.onboarding

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.ui.components.DsButton
import com.shehabgo.speedinternet.ui.components.DsButtonSize
import com.shehabgo.speedinternet.ui.components.DsButtonVariant
import com.shehabgo.speedinternet.ui.components.LanguagePickerBottomSheet
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import com.shehabgo.speedinternet.ui.theme.rememberIsReducedMotionEnabled
import com.shehabgo.speedinternet.ui.theme.tactilePressScale
import kotlinx.coroutines.launch
import kotlin.math.abs

@Immutable
private data class OnboardingPage(
    @param:DrawableRes val iconRes: Int,
    @param:StringRes val titleRes: Int,
    @param:StringRes val descRes: Int,
)

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectLanguage: (AppLanguage) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val shadowTint = scheme.cardShadowColor(lightAlpha = 0.08f, darkAlpha = 0.42f)
    var showLanguagePicker by remember { mutableStateOf(false) }
    val currentLocaleTag = androidx.compose.ui.platform.LocalConfiguration.current.locales.get(0)?.toLanguageTag()
    val detectedLanguage = remember(currentLocaleTag) { AppLanguage.fromCode(currentLocaleTag) }
    val pages = remember {
        listOf(
            OnboardingPage(
                iconRes = R.drawable.ic_speed,
                titleRes = R.string.onboarding_page1_title,
                descRes = R.string.onboarding_page1_desc,
            ),
            OnboardingPage(
                iconRes = R.drawable.ic_shield,
                titleRes = R.string.onboarding_page2_title,
                descRes = R.string.onboarding_page2_desc,
            ),
            OnboardingPage(
                iconRes = R.drawable.ic_video_saver,
                titleRes = R.string.onboarding_page3_title,
                descRes = R.string.onboarding_page3_desc,
            ),
        )
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val isLastPage = pagerState.currentPage == pages.lastIndex

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .padding(horizontal = SpacingTokens.Spacing500, vertical = SpacingTokens.Spacing400),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Language selector pill (opens full 12-language picker sheet)
                val toggleLabel = if (detectedLanguage == AppLanguage.SYSTEM) {
                    stringResource(R.string.settings_lang_en)
                } else {
                    detectedLanguage.nativeName
                }
                val toggleDesc = stringResource(R.string.settings_language_title)
                val langInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = { showLanguagePicker = true },
                    interactionSource = langInteraction,
                    shape = CircleShape,
                    color = scheme.surface,
                    modifier = Modifier
                        .tactilePressScale(langInteraction, pressedScale = 0.93f)
                        .shadow(
                            elevation = SpacingTokens.IconElevation,
                            shape = CircleShape,
                            ambientColor = shadowTint,
                            spotColor = shadowTint,
                        )
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "$toggleDesc: $toggleLabel"
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_language),
                            contentDescription = null,
                            tint = scheme.accentForeground,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = toggleLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = !isLastPage,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(150)),
                ) {
                    TextButton(
                        onClick = onFinished,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_skip),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val reducedMotion = rememberIsReducedMotionEnabled()
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { pageIndex ->
                val page = pages[pageIndex]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (!reducedMotion) {
                                val offset = abs(pagerState.getOffsetDistanceInPages(pageIndex)).coerceIn(0f, 1f)
                                alpha = 1f - (offset * 0.45f)
                            }
                        }
                        .padding(horizontal = SpacingTokens.Spacing300),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // Concentric soft-elevated Speed Gauge Utility hero orb (GPU-scaled in draw phase)
                    Surface(
                        shape = CircleShape,
                        color = scheme.surface,
                        modifier = Modifier
                            .size(124.dp)
                            .graphicsLayer {
                                if (!reducedMotion) {
                                    val offset = abs(pagerState.getOffsetDistanceInPages(pageIndex)).coerceIn(0f, 1f)
                                    val s = 1f - (offset * 0.16f)
                                    scaleX = s
                                    scaleY = s
                                }
                            }
                            .shadow(
                                elevation = 12.dp,
                                shape = CircleShape,
                                ambientColor = shadowTint,
                                spotColor = shadowTint,
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(10.dp)
                                .clip(CircleShape)
                                .background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(page.iconRes),
                                contentDescription = null,
                                tint = scheme.accentForeground,
                                modifier = Modifier.size(46.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(SpacingTokens.Spacing600))

                    Text(
                        text = stringResource(page.titleRes),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(SpacingTokens.Spacing300))

                    Text(
                        text = stringResource(page.descRes),
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = SpacingTokens.Spacing400),
            ) {
                pages.indices.forEach { idx ->
                    val selected = idx == pagerState.currentPage
                    val color by animateColorAsState(
                        targetValue = if (selected) scheme.accentForeground else scheme.outline,
                        animationSpec = tween(220),
                        label = "onboardingDotColor",
                    )
                    val dotWidth by animateDpAsState(
                        targetValue = if (selected) 26.dp else 8.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "onboardingDotWidth",
                    )
                    Box(
                        modifier = Modifier
                            .size(width = dotWidth, height = 8.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                }
            }

            DsButton(
                text = stringResource(
                    if (isLastPage) R.string.onboarding_get_started else R.string.onboarding_next,
                ),
                onClick = {
                    if (isLastPage) {
                        onFinished()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
                size = DsButtonSize.Large,
                variant = DsButtonVariant.Filled,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showLanguagePicker) {
        LanguagePickerBottomSheet(
            selectedLanguage = detectedLanguage,
            onSelectLanguage = onSelectLanguage,
            onDismiss = { showLanguagePicker = false },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingScreenPreview() {
    SpeedInternetTheme {
        OnboardingScreen(onFinished = {})
    }
}
