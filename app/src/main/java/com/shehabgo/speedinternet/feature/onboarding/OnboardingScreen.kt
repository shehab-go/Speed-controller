package com.shehabgo.speedinternet.feature.onboarding

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import com.shehabgo.speedinternet.ui.theme.accentForeground
import com.shehabgo.speedinternet.ui.theme.cardShadowColor
import kotlinx.coroutines.launch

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
    val isCurrentlyArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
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
                // Quick 1-tap language pill (switches directly between Arabic & English)
                val targetLang = if (isCurrentlyArabic) AppLanguage.ENGLISH else AppLanguage.ARABIC
                val toggleLabel = if (isCurrentlyArabic) {
                    stringResource(R.string.settings_lang_en)
                } else {
                    stringResource(R.string.settings_lang_ar)
                }
                val toggleDesc = stringResource(R.string.settings_language_title)
                Surface(
                    onClick = { onSelectLanguage(targetLang) },
                    shape = CircleShape,
                    color = scheme.surface,
                    modifier = Modifier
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
                if (!isLastPage) {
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
                        .padding(horizontal = SpacingTokens.Spacing300),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // Concentric soft-elevated Speed Gauge Utility hero orb
                    Surface(
                        shape = CircleShape,
                        color = scheme.surface,
                        modifier = Modifier
                            .size(124.dp)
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
                        animationSpec = tween(200),
                        label = "onboardingDotColor",
                    )
                    Box(
                        modifier = Modifier
                            .size(width = if (selected) 24.dp else 8.dp, height = 8.dp)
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
}

@Preview(showBackground = true)
@Composable
private fun OnboardingScreenPreview() {
    SpeedInternetTheme {
        OnboardingScreen(onFinished = {})
    }
}
