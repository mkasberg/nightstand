package com.mkasberg.nightstand.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mkasberg.nightstand.background.BUNDLED_BACKGROUND_CREDITS
import com.mkasberg.nightstand.background.BackgroundCredit
import com.mkasberg.nightstand.background.HOLIDAY_IMAGE_CREDITS
import com.mkasberg.nightstand.background.ImageLicense
import com.mkasberg.nightstand.sound.BundledSound
import com.mkasberg.nightstand.sound.BundledSounds
import com.mkasberg.nightstand.ui.components.GroupLabel
import com.mkasberg.nightstand.ui.components.MinTouch
import com.mkasberg.nightstand.ui.components.NsCard
import com.mkasberg.nightstand.ui.components.NsIcon
import com.mkasberg.nightstand.ui.components.NsIconView
import com.mkasberg.nightstand.ui.components.NsRow
import com.mkasberg.nightstand.ui.components.NsText
import com.mkasberg.nightstand.ui.components.ScrollBody
import com.mkasberg.nightstand.ui.components.SettingsFrame
import com.mkasberg.nightstand.ui.theme.NsDim
import com.mkasberg.nightstand.ui.theme.NsMuted
import com.mkasberg.nightstand.ui.theme.pd

/** A license used by something bundled, listed at the bottom of the Credits screen. */
private data class LicenseLink(val label: String, val url: String)

private val LICENSES: List<LicenseLink> =
    ImageLicense.entries.map { LicenseLink(it.label, it.url) } + listOf(
        LicenseLink("CC BY 4.0", "creativecommons.org/licenses/by/4.0"),
        LicenseLink("SIL Open Font License 1.1", "openfontlicense.org"),
    )

/**
 * Credits for everything bundled that someone else made: the background photos, the holiday paintings,
 * the alarm songs and the fonts. Opened from the bottom of the Backgrounds and Sounds screens; [from] stays highlighted in
 * the rail and is where Back returns.
 */
@Composable
fun CreditsScreen(
    from: SettingsSection,
    nav: SettingsNav,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    photos: List<BackgroundCredit> = BUNDLED_BACKGROUND_CREDITS,
    paintings: List<BackgroundCredit> = HOLIDAY_IMAGE_CREDITS,
    sounds: List<BundledSound> = BundledSounds.all,
) {
    SettingsFrame(
        current = from,
        title = "Credits",
        onSelectSection = nav.onSelectSection,
        onBackToClock = nav.onBackToClock,
        onOtherApps = nav.onOtherApps,
        onBack = onBack,
        modifier = modifier,
    ) {
        ScrollBody {
            NsText(
                "The bundled pictures, alarm songs and fonts were made by the people below and are in the public domain or " +
                    "shared under open licenses. The pictures are cropped and resized to fit the screen.",
                Modifier.padding(start = 4.pd, bottom = 16.pd), size = 13.0, color = NsMuted,
            )

            GroupLabel("Background photos")
            NsCard {
                photos.forEachIndexed { i, p ->
                    NsRow("“${p.title}”", subtitle = "${p.author} · ${p.license.label}\n${p.source}", divider = i > 0)
                }
            }

            GroupLabel("Holiday paintings", Modifier.padding(top = 18.pd))
            NsCard {
                paintings.forEachIndexed { i, p ->
                    NsRow(p.title, subtitle = "${p.author} · ${p.license.label}\n${p.source}", divider = i > 0)
                }
            }

            GroupLabel("Alarm sounds", Modifier.padding(top = 18.pd))
            NsCard {
                sounds.forEachIndexed { i, s -> NsRow(s.displayName, subtitle = s.credit, divider = i > 0) }
            }

            GroupLabel("Fonts", Modifier.padding(top = 18.pd))
            NsCard {
                NsRow("Outfit", subtitle = "The Outfit Project Authors · SIL Open Font License 1.1", divider = false)
                NsRow("Cormorant Garamond", subtitle = "The Cormorant Project Authors · SIL Open Font License 1.1")
            }

            GroupLabel("Licenses", Modifier.padding(top = 18.pd))
            LICENSES.forEach { l ->
                Row(Modifier.padding(start = 4.pd, bottom = 4.pd)) {
                    NsText(l.label, Modifier.width(220.pd), size = 12.5, color = NsMuted)
                    NsText(l.url, size = 12.5, color = NsDim)
                }
            }
        }
    }
}

/** A quiet "Credits ›" link for the bottom of a settings screen. */
@Composable
fun CreditsLink(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .heightIn(min = MinTouch)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.pd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.pd),
    ) {
        NsText(label, size = 12.5, weight = FontWeight.Medium, color = NsDim, maxLines = 1)
        NsIconView(NsIcon.CHEVRON, NsDim, size = 14.dp)
    }
}
