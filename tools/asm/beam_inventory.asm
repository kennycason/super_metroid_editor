; Optional shared Weapons list. Native beam indices stay 0–4. The custom
; indices match the bits in MenuConfig and the order of CustomLabels.
lorom
incsrc "beam_equipment.inc"
incsrc "steady_shot.inc"

!cursor = $0755
!newButtons = $8F
!hyper = $0A76
!autoCharge = $09F4
!autoChargeRow = $0501
!steadyShotIndex = $0018     ; cursor index times two

; Offscreen row 31 of the equipment BG1 buffer. Rebuilt on each pause.
!rows = $7E3FDE             ; 13 tilemap offsets, one per selectable beam
!count = $7E3FF8            ; visible custom rows
!shift = $7E3FFA            ; bytes moved up from the native beam rows
!tilemap = $7E3800

org $82A1DB
    jsr PrepareWeapons
org $82AC15
    jsr SelectInitialWeapon
org $82AC6A
    dw HandleWeapons
org $82B0B3
    jsr SetConflictPaletteDestination
org $82B267
    jmp DrawBeamSelector
org $82B459
    jmp MoveLower
    nop #2
org $82B48C
    jmp MoveHigher
    nop #2
org $82B56B
    jsr ReadEquipmentToggle
    nop #2
org $82B595
    jsr SetToggleDestination
    nop #3

; The temperature menu uses the lower free space in bank $82. Fast Reload's
; entry at $82:FE7C ends immediately before these bank-local helpers.
org $82FE80
PrepareWeapons:
    jsl BuildWeaponRows
    ldy.w #$0000             ; displaced suit/misc tilemap setup
    rts

SelectInitialWeapon:
    lda.l !count
    beq .done
    lda.w $09D4              ; leave the native initial reserve selection
    bne .done
    ldx.w #$0000
    jsl FindLower
    txa
    asl #7
    ora.w #$0001
    sta.w !cursor
.done:
    lda.w $09D6              ; displaced reserve energy read
    rts

HandleWeapons:
    lda.l !count
    bne .shared
    jmp $AFBE
.shared:
    lda.w !cursor
    sta.b $12                ; native movement helpers restore this on failure
    lda.b !newButtons
    bit.w #$0100
    bne .right
    bit.w #$0400
    bne .down
    bit.w #$0800
    bne .up
    bit.w #$0080
    beq .done
    lda.w !cursor
    cmp.w #!autoChargeRow
    bcs .custom
    lda.w $09A6
    sta.b $24                ; previously equipped native beams
    lda.w #$000A
    sta.b $18
    jsr $B568                ; native toggle
    jmp $B068                ; preserve the native or patched Spazer/Plasma rule
.custom:
    jsr WeaponIndex
    jsl ToggleCustomBeam
.done:
    rts
.right:
    lda.w !cursor
    cmp.w #!autoChargeRow
    bcs .customRight
    jmp $AFDB                ; native beam-to-suit/boot movement
.customRight:
    ldx.w #$0000
    jsr $B4B7                ; first collected suit
    cmp.w #$FFFF
    bne .done
    ldx.w #$0000
    jmp $B511                ; first collected boot
.down:
    jsr WeaponIndex
    inx #2
    jmp $B456
.up:
    jsr WeaponIndex
    dex #2
    bmi .reserves
    jsr $B489
    cmp.w #$FFFF
    bne .done
.reserves:
    jmp $B43F

MoveLower:
    lda.l !count
    beq .native
    jsl FindLower
    bcc .cancel
    jmp $B474
.native:
    lda.w !hyper
    bne .cancel
    jmp $B45E
.cancel:
    jmp $B46D

MoveHigher:
    lda.l !count
    beq .native
    lda.w !cursor
    and.w #$00FF
    cmp.w #$0001
    beq +
    ldx.w #!steadyShotIndex  ; from boots, start at the bottom of Weapons
+   jsl FindHigher
    bcc .cancel
    jmp $B4A2
.native:
    lda.w !hyper
    bne .cancel
    jmp $B491
.cancel:
    jmp $B49D

ReadEquipmentToggle:
    lda.w !cursor
    and.w #$00FF
    cmp.w #$0001
    bne .native
    lda.w !cursor
    cmp.w #!autoChargeRow    ; reserve native button handling for indices 0–4
    bcs .blocked             ; suit/boot movement can land here with A held
.native:
    lda.b !newButtons
    bit.w #$0080
    rts
.blocked:
    lda.w #$0000
    rts

SetToggleDestination:
    tay
    lda.w $0000,y
    sta.b $00
    cpx.w #$0002             ; the native category index times two
    bne .done
    sec
    sbc.l !shift
    sta.b $00
.done:
    rts

SetConflictPaletteDestination:
    lda.b $00
    sec
    sbc.l !shift
    sta.b $00
    lda.w #$0C00             ; displaced native palette selection
    rts

DrawBeamSelector:
    php
    rep #$30
    lda.l !count
    beq .native
    lda.w !cursor
    and.w #$00FF
    cmp.w #$0001
    bne .native
    jsr WeaponIndex
    lda.l !rows,x
    beq .done
    and.w #$07C0             ; row of the equipment BG1 tilemap
    lsr #3
    clc
    adc.w #$0004
    tay
    ldx.w #$002F
    jmp $B29A                ; native Weapons selector animation
.native:
    jmp $B26A
.done:
    plp
    rts

WeaponIndex:
    lda.w !cursor
    xba
    and.w #$00FF
    asl
    tax
    rts
warnpc $82FFFF

org $83D600
MenuConfig:
    dw $0000                 ; Auto, Quick, Overcharge, four Long Beam tiers, Steady Shot

BuildWeaponRows:
    phx
    phy
    lda.w #$0000
    ldx.w #$001C
.clear:
    sta.l !rows,x
    dex #2
    bpl .clear
    sta.b $18

    lda.w !hyper
    bne .nativeOnly          ; the game has already drawn the Hyper Beam tilemap
    lda.w !autoCharge
    and.w #$FFFE
    cmp.w #$4142
    bne +
    inc.b $18
+   lda.w $09F6              ; Quick Charge and Overcharge ownership
    and.w #$FFFC
    cmp.w #$4350
    bne +
    lda.w $09F6
    and.w #$0003
    asl
    tsb.b $18
+   lda.w $09F2              ; Long Beam ownership
    cmp.w #$4C42             ; legacy save owns the first Long Beam
    bne .longBeam
    lda.w #$0001
    bra .longBits
.longBeam:
    and.w #$FFF0
    cmp.w #$4C50
    bne .filter
    lda.w $09F2
    and.w #$000F
.longBits:
    asl #3
    tsb.b $18
.filter:
    lda.w !steadyShotState
    and.w #!steadyShotOwnedMask
    cmp.w #!steadyShotEquipped
    bne +
    lda.w #$0080
    tsb.b $18
+
    lda.b $18
    and.l MenuConfig
    bne .visible
.nativeOnly:
    ply
    plx
    rtl
.visible:
    sta.b $18
    ldx.w #$0000
.count:
    lsr
    bcc +
    inx
+   cmp.w #$0000
    bne .count
    txa
    sta.l !count
    sec
    sbc.w #$0002             ; rows 21 and 22 fit below Plasma
    bcc .nativeOrigin
    asl #6
    bra .storeShift
.nativeOrigin:
    lda.w #$0000
.storeShift:
    sta.l !shift
    sta.b $1A
    lda.w #$0408             ; native Charge Beam label
    sec
    sbc.b $1A
    sta.b $1C                ; next row's label offset
    sec
    sbc.w #$0042             ; header starts one column left of the label
    sta.b $24
    ldx.w #$0000
.header:
    lda.l WeaponsHeader,x
    phx
    ldx.b $24
    sta.l !tilemap,x
    plx
    inc.b $24
    inc.b $24
    inx #2
    cpx.w #$000E
    bcc .header

    stz.b $1E                ; native index, times two
.nativeRow:
    ldx.b $1E
    lda.l $82C04C,x          ; native Collected Beams mask
    bit.w $09A8
    beq .copyNative
    lda.b $1C
    sta.l !rows,x
.copyNative:
    jsr DrawSides
    ldx.b $1C
    ldy.w #$0005
.copyWord:
    txa
    clc
    adc.b $1A
    phx
    tax
    lda.l !tilemap,x         ; copy up, so later source rows are still intact
    plx
    sta.l !tilemap,x
    inx #2
    dey
    bne .copyWord
    jsr AdvanceRow
    inc.b $1E
    inc.b $1E
    lda.b $1E
    cmp.w #$000A
    bcc .nativeRow

    stz.b $20                ; offset into CustomLabels
.customRow:
    lsr.b $18
    bcc .nextCustom
    ldx.b $1E
    lda.b $1C
    sta.l !rows,x
    jsr DrawSides
    jsr PaintCustomLabel
    jsr AdvanceRow
.nextCustom:
    inc.b $1E
    inc.b $1E
    lda.b $20
    clc
    adc.w #$000A
    sta.b $20
    cmp.w #$0050
    bcc .customRow
    ldx.b $1C
    lda.w #$B941
    sta.l !tilemap-2,x
    lda.w #$B942
    sta.l !tilemap,x
    sta.l !tilemap+2,x
    sta.l !tilemap+4,x
    sta.l !tilemap+6,x
    sta.l !tilemap+8,x
    lda.w #$F941
    sta.l !tilemap+10,x
    lda.w #$3954
    sta.l $7E3C52            ; original wireframe connector on the right edge
.done:
    ply
    plx
    rtl

DrawSides:
    ldx.b $1C
    lda.w #$3940
    sta.l !tilemap-2,x
    lda.w #$7940
    sta.l !tilemap+10,x
    rts

AdvanceRow:
    lda.b $1C
    clc
    adc.w #$0040
    sta.b $1C
    rts

PaintCustomLabel:
    stz.b $22
    ldx.b $1E
    cpx.w #$000A
    beq .autoCharge
    cpx.w #!steadyShotIndex
    bne .upgrade
    lda.w !steadyShotState
    bit.w #$0001
    beq .paint
    bra .disabled
.autoCharge:
    lda.w !autoCharge
    bit.w #$0001
    bne .paint
    bra .disabled
.upgrade:
    lda.w !beamDisabled
    and.w #!beamEquipmentTagMask
    cmp.w #!beamEquipmentTag
    bne .paint
    lda.w !beamDisabled
    and.l DisabledBits-10,x
    beq .paint
.disabled:
    lda.w #$0400             ; native unequipped palette
    sta.b $22
.paint:
    ldy.b $20
    lda.b $1C
    sta.b $1A                ; destination, after the native rows have been copied
    lda.w #$0005
    sta.b $24
.word:
    tyx
    lda.l CustomLabels,x
    ora.b $22
    ldx.b $1A
    sta.l !tilemap,x
    iny #2
    inc.b $1A
    inc.b $1A
    dec.b $24
    bne .word
    rts

ToggleCustomBeam:
    lda.l !rows,x
    beq .done
    sta.b $1C
    stx.b $1E
    cpx.w #$000A
    beq .autoCharge
    cpx.w #!steadyShotIndex
    bne .upgrade
    lda.w !steadyShotState
    eor.w #$0001
    sta.w !steadyShotState
    bra .repaint
.autoCharge:
    lda.w !autoCharge
    eor.w #$0001
    sta.w !autoCharge
    bra .repaint
.upgrade:
    lda.w !beamDisabled
    and.w #!beamEquipmentTagMask
    cmp.w #!beamEquipmentTag
    bne .defaultEquipment
    lda.w !beamDisabled
    bra .toggle
.defaultEquipment:
    lda.w #!beamEquipmentTag
.toggle:
    eor.l DisabledBits-10,x
    sta.w !beamDisabled
.repaint:
    txa
    sec
    sbc.w #$000A
    sta.b $20
    asl #2
    clc
    adc.b $20                ; ten bytes per custom label
    sta.b $20
    jsr PaintCustomLabel
    lda.w #$0038
    jsl $809049
.done:
    rtl

DisabledBits:
    dw $0000,$0001,$0002,$0004,$0008,$0010,$0020

FindLower:
    cpx.w #!steadyShotIndex+2
    bcs NotFound
    lda.l !rows,x
    bne Found
    inx #2
    bra FindLower

FindHigher:
    txa
    bmi NotFound
    lda.l !rows,x
    bne Found
    dex #2
    bra FindHigher

Found:
    sec
    rtl
NotFound:
    clc
    rtl

WeaponsHeader:
    dw $3941,$3943,$38F9,$38FA,$38FB,$7943,$7941
warnpc $83DB00

org $83DB00
CustomLabels:
    ; Replaced with native-font tilemaps by the patch builder.
    fillbyte $FF
    fill $50
