package com.supermetroid.editor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.supermetroid.editor.data.CommunitySamusInjectionArtifact
import com.supermetroid.editor.data.CommunitySamusSpriteSource
import com.supermetroid.editor.data.ProjectCreditAttribution
import com.supermetroid.editor.data.ProjectCreditsGroup
import com.supermetroid.editor.rom.CreditsData
import java.text.Normalizer

internal fun CommunitySamusSpriteSource.creditAttribution(): ProjectCreditAttribution? {
    val artifact = injectionArtifact ?: return null
    val catalog = catalogName != null && catalogRevision != null
    val mapRando = artifact.formatId == CommunitySamusInjectionArtifact.MAP_RANDOMIZER_IPS_V1
    return ProjectCreditAttribution(
        id = "samus:$sha256",
        assetSlot = "samus",
        assetName = creditsName ?: displayName,
        authors = authors,
        sourceUrl = sourceUrl,
        repositoryName = "MapRandoSprites".takeIf { catalog },
        repositoryUrl = "https://github.com/blkerby/MapRandoSprites".takeIf { catalog },
        providerName = if (mapRando) "Map Randomizer" else "SpriteSomething",
        providerUrl = if (mapRando) "https://github.com/blkerby/MapRandomizer" else "https://github.com/Artheau/SpriteSomething",
        revision = catalogRevision ?: artifact.providerRevision,
    )
}

internal fun automaticCreditGroup(source: ProjectCreditAttribution): ProjectCreditsGroup {
    val text = listOf(source.assetName) +
        (if (source.authors.isEmpty()) emptyList() else listOf("Art by") + source.authors) +
        listOfNotNull(source.repositoryName, source.providerName).distinct()
    return ProjectCreditsGroup(
        header = if (source.assetSlot == "samus") "COMMUNITY SAMUS" else "COMMUNITY ASSETS",
        names = text.flatMap(::creditTextLines).distinct().toMutableList(),
        attribution = source,
    )
}

/** Replace obsolete untouched output. An edited section remains the author's own credit text. */
internal fun reconcileAutomaticCredits(
    groups: List<ProjectCreditsGroup>,
    assetSlot: String,
    source: ProjectCreditAttribution?,
): List<ProjectCreditsGroup> {
    val result = groups.filterNot { group ->
        val previous = group.attribution
        previous?.assetSlot == assetSlot && previous.id != source?.id && group == automaticCreditGroup(previous)
    }.map { group ->
        val previous = group.attribution
        if (source != null && previous?.id == source.id && previous != source) {
            if (group == automaticCreditGroup(previous)) automaticCreditGroup(source) else group.copy(attribution = source)
        } else group
    }.toMutableList()
    if (source != null && result.none { it.attribution?.id == source.id }) result += automaticCreditGroup(source)
    return result
}

private fun creditTextLines(value: String): List<String> {
    val digits = listOf(" ZERO ", " ONE ", " TWO ", " THREE ", " FOUR ", " FIVE ", " SIX ", " SEVEN ", " EIGHT ", " NINE ")
    val text = Normalizer.normalize(value, Normalizer.Form.NFD).uppercase()
        .replace(Regex("\\p{M}+"), "")
        .flatMap { character ->
            when (character) {
                in '0'..'9' -> digits[character - '0'].toList()
                in 'A'..'Z', ' ' -> listOf(character)
                else -> listOf(' ')
            }
        }.joinToString("").trim().replace(Regex(" +"), " ")
    if (text.isEmpty()) return emptyList()
    val lines = mutableListOf<String>()
    var row = ""
    for (word in text.split(' ').flatMap { it.chunked(CreditsData.MAX_NAME_LENGTH) }) {
        if (row.isNotEmpty() && row.length + 1 + word.length > CreditsData.MAX_NAME_LENGTH) {
            lines += row
            row = ""
        }
        row = if (row.isEmpty()) word else "$row $word"
    }
    if (row.isNotEmpty()) lines += row
    return lines
}

@Composable
internal fun AutoCreditsControl(editor: EditorState) {
    val enabled = androidx.compose.runtime.remember(editor.project, editor.editVersion) { editor.project.generalSettings.autoCreditsEnabled }
    val font = LocalEditorTheme.current.fontSize.value
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.toggleable(enabled, role = Role.Checkbox, onValueChange = editor::setAutoCreditsEnabled),
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(enabled, onCheckedChange = null)
                Text("Auto Credits", fontSize = font.body)
            }
            if (enabled) TextButton(onClick = { editor.syncAutomaticCredits() }) { Text("Refresh attribution", fontSize = font.detail) }
        }
        Text("Add an editable section for applied community assets. Reorder it in End Credits.",
            fontSize = font.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        editor.autoCreditsProblem?.let { Text(it, fontSize = font.detail, color = MaterialTheme.colorScheme.error) }
    }
}
