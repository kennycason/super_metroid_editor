lorom

; Alternative to Lower Tourian Save Recovery for a restored save station.
; Recover only when the checkpoint is Lower Tourian and saved event $14 is set.
!savedStation = $7ED916
!savedArea = $7ED918
!station = $7E078B
!area = $7E079F
!selectedFile = $7E0952
!usedCrateriaStations = $7ED8F8
!tourianStations = $80C4BF
!lowerTourianRoom = $DE23
!babyDefeated = $0014
!savedBabyEventByte = $7ED822
!savedBabyEventMask = $0010

assert read2($80C4C5) == $91F8, "Crateria station 0 must load the gunship in Landing Site."

; The preview uses the selected file's SRAM mirror but never rewrites SRAM.
assert read4($81A8B1) == $7ED918AF && read3($81A8B5) == $079F8D, "Unexpected file-select area load."
assert read4($81A8B8) == $7ED916AF && read3($81A8BC) == $078B8D, "Unexpected file-select station load."
org $81A8B1
    jsl PreviewCheckpoint
    nop #10

; Title loads, death reloads, and quick restarts share this initializer.
assert read4($828057) == $91E00D22, "Unexpected gameplay checkpoint initializer."
org $828057
    jsl RecoverCheckpoint

org $DFF700
RecoveryStart:
PreviewCheckpoint:
    php
    rep #$30
    phx
    phy
    jsr ResolveCheckpoint
    bcs .gunship
    pha
    lda.l !savedArea
    sta.l !area
    pla
    bra .setStation
.gunship:
    lda.w #$0000
    sta.l !area
.setStation:
    sta.l !station
    ply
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
    jsr ResolveCheckpoint
    bcs .repair
    cmp.l !savedStation
    beq .initialize
    sta.l !station               ; Use the restored entry for an old, empty station index.
    bra .initialize
.repair:
    lda.w #$0000
    sta.l !area
    sta.l !station
    jsl $80858C                  ; Load the saved Crateria map before SaveToSRAM copies it back.
    lda.l !usedCrateriaStations
    ora.w #$0001
    sta.l !usedCrateriaStations
    lda.w #!babyDefeated
    jsl $808212                  ; Reset Baby and preserve the other events.
    lda.l !selectedFile
    jsl $818000                  ; Persist the repaired checkpoint with native SRAM checksums.
.initialize:
    ply
    plx
    pla
    plp
    jml $91E00D

; Carry set requests recovery. Otherwise A is the saved or restored station index.
ResolveCheckpoint:
    lda.l !savedArea
    cmp.w #$0005
    bne .originalStation
    lda.l !savedStation
    cmp.w #$0008
    bcs .originalStation
    tay
    asl
    pha
    asl #3
    sec
    sbc $01,s                    ; Station records are 14 bytes.
    clc
    adc.l !tourianStations
    tax
    pla
    lda.l $800000,x
    cmp.w #!lowerTourianRoom
    beq .checkBaby
    cmp.w #$0000
    bne .originalStation        ; An occupied index belongs to its current room.
    cpy.w #$0000
    beq .checkBaby               ; Original Lower Tourian station index.
    cpy.w #$0002
    bne .originalStation        ; The former restored station used index 2.
.checkBaby:
    lda.l !savedBabyEventByte
    bit.w #!savedBabyEventMask
    bne .recover
    lda.l $800000,x
    bne .originalStation        ; A live-Baby save with a valid entry can load normally.
    lda.l !tourianStations
    tax
    ldy.w #$0000
.findRestoredStation:
    lda.l $800000,x
    cmp.w #!lowerTourianRoom
    beq .restoredStation
    txa
    clc
    adc.w #$000E
    tax
    iny
    cpy.w #$0008
    bcc .findRestoredStation
.originalStation:
    lda.l !savedStation
    clc
    rts
.restoredStation:
    tya
    clc
    rts
.recover:
    sec
    rts
RecoveryEnd:

assert RecoveryEnd <= $DFF800, "Recovery code exceeded the unused space before the other Super Norfair patches."
!at #= $DFF700
while !at < $DFF800
    assert read1(!at) == $FF, "Recovery code needs unused ROM space."
    !at #= !at+1
endif
