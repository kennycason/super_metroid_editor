lorom

; For Super Norfair. Rescue any save that loads Lower Tourian Save ($8F:DE23).
; Lower Tourian used Tourian index 0 originally and index 2 when restored.
; Saves from either version can outlive the corresponding room record.
; The actual gameplay load moves the checkpoint to the gunship and saves it again.
!savedStation = $7ED916
!savedArea = $7ED918
!station = $7E078B
!area = $7E079F
!selectedFile = $7E0952
!usedCrateriaStations = $7ED8F8
!babyDefeated = $0014

assert read2($80C4C5) == $91F8, "Crateria station 0 must load the gunship in Landing Site."

; File select uses both saved words to look up the preview room. Send it to
; Landing Site before the preview can read the obsolete Tourian record.
assert read4($81A8B1) == $7ED918AF && read3($81A8B5) == $079F8D, "Unexpected file-select area load."
assert read4($81A8B8) == $7ED916AF && read3($81A8BC) == $078B8D, "Unexpected file-select station load."
org $81A8B1
    jsl PreviewCheckpoint
    nop #10

; Recover just before Samus is initialized and the engine loads the checkpoint.
assert read4($828057) == $91E00D22, "Unexpected gameplay checkpoint initializer."
org $828057
    jsl RecoverCheckpoint

org $DFFF50
RecoveryStart:
PreviewCheckpoint:
    php
    rep #$30
    phx
    jsr IsLowerTourianSave
    bcs .gunship
    lda.l !savedArea
    sta.l !area
    lda.l !savedStation
    bra .setStation
.gunship:
    lda.w #$0000
    sta.l !area
.setStation:
    sta.l !station
    plx
    plp
    ora.w #$0000                 ; Match the native load's N/Z flags.
    rtl

RecoverCheckpoint:
    php
    rep #$30
    pha
    phx
    phy
    jsr IsLowerTourianSave
    bcc .initialize
    lda.w #$0000
    sta.l !area
    sta.l !station
    jsl $80858C                  ; Load the saved Crateria map before SaveToSRAM copies it back.
    lda.l !usedCrateriaStations
    ora.w #$0001
    sta.l !usedCrateriaStations
    lda.w #!babyDefeated
    jsl $808212                  ; Clear only the Baby Metroid death event.
    lda.l !selectedFile
    jsl $818000                  ; Persist the repaired checkpoint with native SRAM checksums.
.initialize:
    ply
    plx
    pla
    plp
    jml $91E00D                 ; Run the original InitializeSamus and return to the caller.

; Carry set for Lower Tourian or an empty entry for one of its former indices.
IsLowerTourianSave:
    lda.l !savedArea
    cmp.w #$0005
    bne .no
    lda.l !savedStation
    cmp.w #$0008
    bcs .no
    asl
    pha
    asl #3
    sec
    sbc $01,s                    ; Station records are 14 bytes.
    clc
    adc.l $80C4BF                ; Tourian's load-station list pointer.
    tax
    pla
    lda.l $800000,x              ; First word of the station record is the room pointer.
    cmp.w #$DE23
    beq .yes
    cmp.w #$0000
    bne .no
    lda.l !savedStation
    beq .yes                     ; Original Lower Tourian checkpoint.
    cmp.w #$0002
    beq .yes                     ; Restored Lower Tourian checkpoint.
.no:
    clc
    rts
.yes:
    sec
    rts
RecoveryEnd:

assert RecoveryEnd <= $DFFFF8, "Recovery code exceeded its reserved space."
!at #= $DFFF50
while !at < $DFFFF8
    assert read1(!at) == $FF, "Recovery code needs unused ROM space."
    !at #= !at+1
endif
