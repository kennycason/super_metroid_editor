; Long Beam for the vanilla NTSC base. Built by tools/build_long_beam_patch.py.
lorom
incsrc "beam_equipment.inc"

!acquired = $09F2
!legacyMarker = $4C42
!marker = $4C50               ; low four bits record the acquired upgrades
!remaining = $0C7C             ; native projectile variables, unused by direct beams
!remainingHigh = $0CA4         ; native projectile phases, used by special beam attacks
!direction = $0C04
!xSpeed = $0BDC
!ySpeed = $0BF0

org $81B34E
    jsl InitializeLongBeam
    nop #2

org $90B968                   ; uncharged beam velocity initialization
    jsl InitializeLimitedShot
org $90BA32                   ; charged beam velocity initialization
    jsl InitializeLimitedShot

; Run after native acceleration, before movement and block collision.
org $90AF2B
    jml MoveLimitedBeam
org $90B11C
    jml MoveLimitedWaveBeam

org $84FAC0
CollectLongBeam:
    phx
    phy
    jsr ReadOwnedUpgrades
    ora.w $0000,y             ; slot's ownership bit and message ID
    and.w #$000F
    ora.w #!marker
    sta.w !acquired
    lda.l $8489C2             ; configured item fanfare duration
    jsl $82E118               ; resume room music after fanfare
    ply
    phy
    lda.w $0001,y             ; slot's message ID
    and.w #$00FF
    jsl $858080
    ply
    plx
    iny #3                    ; displaced Morph Ball collection arguments
    rts

InitializeLongBeam:
    stz.w $09DA               ; displaced in-game timer initialization
    stz.w $09DC
    stz.w !acquired           ; native SRAM copies this word on save and load
    stz.w !beamDisabled
    rtl

InitializeLimitedShot:
    lda.w !direction,x
    and.w #$000F
    tax
    lda.l DiagonalDirection,x
    and.w #$00FF
    sta.b $12                 ; offset within an ownership row (0 or 4)
    jsr ReadOwnedUpgrades
    jsl FilterEquippedLongBeams
    asl #3                    ; eight bytes per ownership row
    ora.b $12
    tax
    ldy.b $14                 ; original projectile slot
    lda.l ShotRanges,x
    sta.w !remaining,y
    lda.l ShotRanges+2,x
    sta.w !remainingHigh,y
    jml $90B197               ; original InitializeBeamVelocities

ReadOwnedUpgrades:
    lda.w !acquired
    cmp.w #!legacyMarker
    bne .checkTag
    lda.w #$0001              ; a v1 save owns the original Long Beam
    rts
.checkTag:
    and.w #$FFF0
    cmp.w #!marker
    bne .empty
    lda.w !acquired
    and.w #$000F
    rts
.empty:
    lda.w #$0000
    rts

MoveLimitedBeam:
    sta.w !ySpeed,x           ; displaced write
    jsr ApplyRange
    bcs .expired
    tyx                       ; original direction index for collision dispatch
    jml $90AF2F
.expired:
    jml $90AF35               ; return without colliding beyond the range

MoveLimitedWaveBeam:
    sta.w !ySpeed,x
    lda.w $0C68,x             ; Hyper Beam uses this path, but its own pre-instruction
    cmp.w #$B159
    beq .move
    jsr ApplyRange
    bcs .expired
.move:
    tyx
    jml $90B120
.expired:
    jml $90B126

; Consume the larger axis step in 8.8 fixed point. Diagonal shots get a budget
; scaled by 1/sqrt(2). Clamp the final step before the engine tests collisions.
macro clampSpeed(speed)
    lda.w <speed>,x
    bpl ?positive
    eor.w #$FFFF
    inc
    cmp.w !remaining,x
    bcc ?done
    lda.w !remaining,x
    eor.w #$FFFF
    inc
    bra ?store
?positive:
    cmp.w !remaining,x
    bcc ?done
    lda.w !remaining,x
?store:
    sta.w <speed>,x
?done:
endmacro

ApplyRange:
    lda.w !remainingHigh,x
    bmi .move                 ; $FFFF selects native range for this shot
    ora.w !remaining,x
    beq .expire
    lda.w !xSpeed,x
    bpl +
    eor.w #$FFFF
    inc
+   sta.b $12
    lda.w !ySpeed,x
    bpl +
    eor.w #$FFFF
    inc
+   cmp.b $12
    bcc +
    sta.b $12
+   lda.w !remaining,x
    sec
    sbc.b $12
    bcs .store
    pha
    lda.w !remainingHigh,x
    beq .clamp
    dec.w !remainingHigh,x
    pla
.store:
    sta.w !remaining,x
.move:
    clc
    rts
.clamp:
    pla
    %clampSpeed(!xSpeed)
    %clampSpeed(!ySpeed)
    stz.w !remaining,x
    bra .move
.expire:
    jsl $90ADB7               ; native Clear Projectile releases the slot
    sec
    rts
warnpc $84FC00

org $84FC00
ShotRanges:
; Default payload has the original pickup and restores vanilla range on bit 0.
    rep 8 : dw 96*256,0,96*181,0,0,$FFFF,0,$FFFF
ShotRanges_End:
assert ShotRanges_End == $84FC80

org $84FEC0
DiagonalDirection:
    db 0,4,0,4,0,0,4,0,4,0,0

org $83DC00
FilterEquippedLongBeams:
    %maskDisabledBeamUpgrades(2)
    rtl
warnpc $83DC20
