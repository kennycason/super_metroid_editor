; Reserve removal and beam ammo HUD. Leave a blank tile between Grapple and
; X-ray, with the minimap starting at column 26.
lorom

!hudRow1 = $7EC608
!hudRow2 = $7EC648
!counterOffset = $80
!energyColumn = 4*2
!beamColumn = 7*2
!missileColumn = 11*2
!superColumn = 15*2
!powerBombColumn = 18*2
!grappleColumn = 21*2
!xrayColumn = 24*2

org $84EF27
    dw $B333
org $84EF7B
    dw $B333
org $84EFCF
    dw $B333

; Replace the reserve tilemap routine. Clear its panel after the game loads
; the equipment tilemap so other patches can still customize that tilemap.
org $828F70
ClearReservePanel:
    php
    rep #$30
    phx
    lda.w #$0000
    sta.l $7E3902               ; cable at column 1, rows 4–8
    sta.l $7E3942
    sta.l $7E3982
    sta.l $7E39C2
    sta.l $7E3A02
    ldx.w #$0014
.clearSupplyPanel:
    sta.l $7E3A42,x             ; columns 1–11, rows 9–13
    sta.l $7E3A82,x
    sta.l $7E3AC2,x
    sta.l $7E3B02,x
    sta.l $7E3B42,x
    dex
    dex
    bpl .clearSupplyPanel
    plx
    plp
    rts
    padbyte $EA
    pad $828FD4

org $8180EB
    jsr ClearReservesOnLoad
org $81F460
ClearReservesOnLoad:
    stz $09C0
    stz $09D4
    stz $09D6
    lda.w $D916                  ; displaced SRAMMirror_SaveStationIndex read
    rts

org $8099D6
    dl !hudRow1+(!missileColumn)
org $8099E5
    dl !hudRow1+(!missileColumn)
org $8099EC
    dl !hudRow1+(!missileColumn)+2
org $8099F3
    dl !hudRow1+(!missileColumn)+4
org $8099FA
    dl !hudRow2+(!missileColumn)
org $809A01
    dl !hudRow2+(!missileColumn)+2
org $809A08
    dl !hudRow2+(!missileColumn)+4
org $809A1A
    dw !superColumn
org $809A2A
    dw !powerBombColumn
org $809A3A
    dw !grappleColumn
org $809A4A
    dw !xrayColumn

; Counter offsets in both the initial-load and per-frame paths.
org $809B0A
    dw !counterOffset+(!missileColumn)
org $809B15
    dw !counterOffset+(!superColumn)
org $809B26
    dw !counterOffset+(!powerBombColumn)
org $809C11
    dw !counterOffset+(!missileColumn)
org $809C27
    dw !counterOffset+(!superColumn)
org $809C50
    dw !counterOffset+(!powerBombColumn)
org $809D6E
    dw !missileColumn, !superColumn, !powerBombColumn, !grappleColumn, !xrayColumn

org $809B4E
    jsr DrawBeamAmmoHUD
    jmp $9B8B                   ; next native HUD task: health

; Start the ENERGY label and both rows of tank pips at column 0.
org $80994B
    dw $2C0B,$2C0C,$2C0D,$2C32,$2C09,$2C0F,$2C0F
org $809BF4
    dw !counterOffset+(!energyColumn)
org $809CCE
    dw $0040,$0042,$0044,$0046,$0048,$004A,$004C
    dw $0000,$0002,$0004,$0006,$0008,$000A,$000C

org $80F000
DrawBeamAmmoHUD:
    lda.l $B4F804               ; gameplay patch signature
    cmp.w #$B34A
    bne .done
    ; Match the missile plaque: mirror its side tiles around the beam orb.
    ldx.w #$1000                ; native highlighted palette
    lda.w $09D2                 ; HUD selection 0 is the beam
    beq .paletteReady
    ldx.w #$1400                ; native unselected palette
.paletteReady:
    stx.w $077C
    lda.w #$204B
    ora.w $077C
    sta.l !hudRow1+(!beamColumn)
    ora.w #$4000                ; mirror the right edge
    sta.l !hudRow1+(!beamColumn)+4
    lda.w #$2046
    ora.w $077C
    sta.l !hudRow1+(!beamColumn)+2
    lda.w #$204C
    ora.w $077C
    sta.l !hudRow2+(!beamColumn)
    ora.w #$4000
    sta.l !hudRow2+(!beamColumn)+4
    lda.w #$2047
    ora.w $077C
    sta.l !hudRow2+(!beamColumn)+2
    lda.w #$9DD3
    sta $00
    lda.w #$0080
    sta $02
    lda.w $09EC
    ldx.w #!counterOffset+(!beamColumn)
    jmp $9D78                   ; native three-digit drawing routine
.done:
    rts

; Original reserve graphics are unused once its HUD and pickup are removed.
org $9AB660
incbin "beam_hud.2bpp"
