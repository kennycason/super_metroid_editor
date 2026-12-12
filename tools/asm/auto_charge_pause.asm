; Optional Auto Charge equipment row. Index 5 belongs to this patch; native
; beam movement and equipment tables still use indices 0 through 4.
lorom

!state = $09F4
!disabled = $4142
!cursor = $0755
!autoChargeSelection = $0501
!controllerNew = $8F

!moveToReserves = $B43F
!moveLowerOnBeams = $B456
!moveLowerOnSuits = $B4B7
!moveLowerOnBoots = $B511
!queueSound = $809049

org $82A1DB
    jsr DrawAutoChargeLabel

org $82AC15
    jsr SelectInitialEquipment

org $82AC6A
    dw HandleBeamSelection

org $82B034
    jsr MoveAboveBeams
    nop #3

org $82B267
    jmp DrawEquipmentSelector

org $82B459
    jmp MoveToTopBeam
    nop #2

org $82B49D
    jsr MoveToAutoChargeIfVisible

org $82B56B
    jsr ReadEquipmentToggleInput
    nop #2

org $82F900
DrawAutoChargeLabel:
    lda.w !state
    and.w #$FFFE
    cmp.w #!disabled
    bne .done
    phx
    ldx.w #$000C
.checkFootprint:
    lda.l $7E3B86,x           ; row 14, columns 3–9 must still be empty
    bne .restore
    lda.l $7E3BC6,x           ; row 15 must still hold the native Weapons header
    cmp.l WeaponsHeader,x
    bne .restore
    dex #2
    bpl .checkFootprint
    ldx.w #$000C
.copy:
    lda.l WeaponsHeader,x
    sta.l $7E3B86,x
    dex #2
    bpl .copy
    lda.w #$3940
    sta.l $7E3BC6
    lda.w #$7940
    sta.l $7E3BD2
    jsr PaintAutoChargeRow
.restore:
    plx
.done:
    ldy.w #$0000             ; displaced suit/misc tilemap setup
    rts

PaintAutoChargeRow:
    lda.w !state
    and.w #$0001
    eor.w #$0001
    xba
    asl #2
    sta.b $12                ; $0400 applies the native unequipped palette
    ldx.w #$0008
.copy:
    lda.l AutoChargeRow,x
    ora.b $12
    sta.l $7E3BC8,x
    dex #2
    bpl .copy
    rts

AutoChargeRowVisible:
    lda.l $7E3BCA
    and.w #$03FF
    cmp.w #$0281
    rts

SelectInitialEquipment:
    lda.w $09D4              ; max reserve energy
    bne .resume
    jsr AutoChargeRowVisible
    bne .resume
    lda.w #!autoChargeSelection
    sta.w !cursor
.resume:
    lda.w $09D6              ; displaced current reserve energy read
    rts

HandleBeamSelection:
    lda.w !cursor
    cmp.w #!autoChargeSelection
    bne .native
    lda.b !controllerNew
    bit.w #$0100
    bne .right
    bit.w #$0400
    bne .down
    bit.w #$0800
    bne .up
    bit.w #$0080
    beq .return
    lda.w !state
    eor.w #$0001
    sta.w !state
    jsr PaintAutoChargeRow
    lda.w #$0038
    jsl !queueSound
    rts
.native:
    jmp $AFBE                ; native weapons handler
.right:
    lda.w !cursor
    sta.b $12
    ldx.w #$0000
    jsr !moveLowerOnSuits
    cmp.w #$0000
    beq .return
    ldx.w #$0000
    jmp !moveLowerOnBoots
.down:
    lda.w !cursor
    sta.b $12
    ldx.w #$0000
    jmp !moveLowerOnBeams
.up:
    jmp !moveToReserves
.return:
    rts

MoveAboveBeams:
    jsr AutoChargeRowVisible
    beq SelectAutoCharge
    ldx.w #$0000
    jmp !moveToReserves

MoveToTopBeam:
    cpx.w #$0000
    bne .native
    lda.b $12
    cmp.w #!autoChargeSelection
    beq .native
    jsr AutoChargeRowVisible
    bne .native
    jsr SelectAutoCharge
    jmp $B487                ; native move-lower exit
.native:
    lda.w $0A76              ; displaced Hyper Beam check
    bne .cancel
    jmp $B45E
.cancel:
    jmp $B46D

MoveToAutoChargeIfVisible:
    jsr AutoChargeRowVisible
    beq SelectAutoCharge
    lda.w #$FFFF             ; no higher beam found
    rts

SelectAutoCharge:
    lda.w #!autoChargeSelection
    sta.w !cursor
    lda.w #$0037
    jsl !queueSound
    lda.w #!autoChargeSelection
    rts

ReadEquipmentToggleInput:
    lda.w !cursor
    cmp.w #!autoChargeSelection
    beq .return              ; native movement can land here on the same frame as A
    lda.b !controllerNew
    bit.w #$0080
.return:
    rts

DrawEquipmentSelector:
    php
    rep #$30
    lda.w !cursor
    cmp.w #!autoChargeSelection
    bne .native
    ldx.w #$002F             ; same X as the native beam selection frame
    ldy.w #$007C             ; one tile above Charge Beam
    jmp $B29A                ; draw the native Weapons selector animation
.native:
    jmp $B26A

WeaponsHeader:
    dw $3941,$3943,$38F9,$38FA,$38FB,$7943,$7941
AutoChargeRow:
    dw $08FF,$0A81,$08D8,$0A82,$0A83 ; A CHRG, with Charge Beam's native CH tile
warnpc $82FA80              ; Fix Water FX uses the next free-space block
