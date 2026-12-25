package com.supermetroid.editor.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.supermetroid.editor.data.MusicInstrumentBankEdit
import com.supermetroid.editor.rom.RomParser
import kotlinx.coroutines.*

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SoundBankManager(parser: RomParser, target: SampleBankPreview.Target,
    onApply: (MusicInstrumentBankEdit, String) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var overview by remember { mutableStateOf<SoundBankManagement.Overview?>(null) }
    var message by remember { mutableStateOf("Checking bank resources…") }
    var busy by remember { mutableStateOf(true) }
    LaunchedEffect(parser, target) {
        try { overview = withContext(Dispatchers.Default) { SoundBankManagement.inspect(parser, target) }; message = "Resources are shared across this bank's tracks and effects." }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { message = error.message ?: "Cannot inspect this bank" }
        finally { busy = false }
    }
    fun action(label: String, plan: () -> MusicInstrumentBankEdit) {
        scope.launch {
            busy = true
            try { val bank = withContext(Dispatchers.Default) { plan() }; onApply(bank, label); onClose() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { message = error.message ?: "Cannot update this bank" }
            finally { busy = false }
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SoundBankManagerContent(target.bankName, target.note.instrument, overview, busy, message,
            onCreate = { action("Create sound") { SoundBankManagement.create(parser, target).second } },
            onCopy = { from, into -> action("Copy sound #$from to #$into") { SoundBankManagement.duplicate(parser, target, from, into) } },
            onRemove = { srcn -> action("Remove unused project sample") { SoundBankManagement.removeSample(parser, target, srcn) } }, onClose = onClose)
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SoundBankManagerContent(bankName: String, initialSource: Int, overview: SoundBankManagement.Overview?, busy: Boolean, message: String,
    onCreate: () -> Unit, onCopy: (Int, Int) -> Unit, onRemove: (Int) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val fs = LocalEditorTheme.current.fontSize.value
    var source by remember { mutableStateOf(initialSource) }
    var destination by remember { mutableStateOf<Int?>(null) }
    var choosingSource by remember { mutableStateOf(false) }
    var choosingDestination by remember { mutableStateOf(false) }
    Surface(modifier.widthIn(max = 1040.dp).fillMaxWidth().heightIn(max = 760.dp), shape = SoundControlShape,
            color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${bankName} · Sound bank", fontSize = fs.heading, modifier = Modifier.weight(1f))
                    OutlinedButton(onClose, shape = SoundControlShape) { Text("Close", fontSize = fs.body) }
                }
                overview?.let { info ->
                    SynthModule(Modifier.fillMaxWidth()) {
                        Text("${info.freeBytes} B free · largest gap ${info.largestGap} B", fontSize = fs.body)
                        Text("${info.samples.sumOf { it.bytes }} B in samples · ${info.freeSampleSlots.size} free sample slots · ${info.emptySounds.size}/42 empty sounds", fontSize = fs.detail)
                        Text(info.creationProblem ?: "Recordings need one gap. Try a compact copy in Presets for large sounds.", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SynthModule(Modifier.fillMaxWidth()) {
                        Text("Create / copy a sound", fontSize = fs.body)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Button(onCreate, enabled = !busy && info.emptySounds.isNotEmpty(), shape = SoundControlShape,
                                modifier = Modifier.testTag("bank-new-sound")) { Text(info.emptySounds.firstOrNull()?.let { "New sound · #$it" } ?: "No empty sound slots", fontSize = fs.body) }
                            Box {
                                OutlinedButton({ choosingSource = true }, enabled = !busy, shape = SoundControlShape) {
                                    Text("Copy from #$source", fontSize = fs.body)
                                    Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp))
                                }
                                DropdownMenu(choosingSource, { choosingSource = false }, modifier = Modifier.widthIn(min = 280.dp, max = 420.dp).heightIn(max = 360.dp)) {
                                    Text("Copy settings from · scroll for more", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                                    for (entry in info.instruments.filter(InstrumentDescriptions::playable)) DropdownMenuItem(text = {
                                        Column {
                                            Text("#${entry.index} · ${InstrumentDescriptions.title(entry, info.soundNames)}", fontSize = fs.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(InstrumentDescriptions.detail(entry), fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }, onClick = { source = entry.index; choosingSource = false })
                                }
                            }
                            Box {
                                OutlinedButton({ choosingDestination = true }, enabled = !busy, shape = SoundControlShape) {
                                    Text(destination?.let { "Replace #$it" } ?: "Choose destination", fontSize = fs.body)
                                    Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp))
                                }
                                DropdownMenu(choosingDestination, { choosingDestination = false }, modifier = Modifier.widthIn(min = 280.dp, max = 420.dp).heightIn(max = 360.dp)) {
                                    Text("Replace slot · scroll for more", fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                                    for (entry in info.instruments.filter { it.index != source }) DropdownMenuItem(text = {
                                        Column {
                                            Text("#${entry.index} · ${if (entry.index in info.emptySounds) "Empty slot" else InstrumentDescriptions.title(entry, info.soundNames)}", fontSize = fs.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(if (InstrumentDescriptions.empty(entry)) "No sample assigned" else InstrumentDescriptions.detail(entry), fontSize = fs.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }, onClick = { destination = entry.index; choosingDestination = false })
                                }
                            }
                            Button({ destination?.let { onCopy(source, it) } },
                                enabled = !busy && destination != null && source != destination, shape = SoundControlShape, modifier = Modifier.testTag("bank-copy-sound")) { Text("Copy into slot", fontSize = fs.body) }
                        }
                        val sineBytes = SoundBankManagement.SINE_BYTES
                        Text(when {
                            info.largestGap < sineBytes || info.freeSampleSlots.isEmpty() -> "New sine needs $sineBytes B and a slot unless reused. Copy shares a sample."
                            info.preferredGap < sineBytes -> "A new sine may use space needed for custom sound effects."
                            else -> "New sine · $sineBytes B. Copy replaces only the destination sound."
                        }, fontSize = fs.detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val scroll = rememberScrollState()
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(end = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (info.samples.isEmpty()) Text("No project samples in this bank yet. Use New sample from the sound editor to add one.", fontSize = fs.body)
                            for (sample in info.samples) SynthModule(Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${sample.name} · Sample #${sample.srcn}", fontSize = fs.body)
                                        Text("${sample.bytes} B · ${if (sample.users.isEmpty()) "Unused by bank sounds" else "Used by sounds ${sample.users.joinToString { "#$it" }}"}", fontSize = fs.detail)
                                    }
                                    OutlinedButton({ onRemove(sample.srcn) },
                                        enabled = !busy && sample.users.isEmpty(), shape = SoundControlShape, modifier = Modifier.testTag("bank-remove-sample-${sample.srcn}")) { Text("Remove", fontSize = fs.detail) }
                                }
                            }
                        }
                        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                    }
                }
                Text(message, fontSize = fs.detail, modifier = Modifier.fillMaxWidth())
            }
        }
}
