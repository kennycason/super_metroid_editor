lorom
incsrc "steady_shot.inc"

!damage = $0C2C
!movementType = $0A1F
!messageId = $002A

; The temperature menu uses the earlier X/A initialization at $81:B36C.
org $81B3B3
    jsl InitializeSteadyShot
    nop #2

org $8582F9
    jsl SetMessageLength
    nop

org $90B8E8
    jsl InitializeUnchargedShot

org $90B9E6
    jml BoostChargedShot

; Keep projectile code in bank $93 so bank $83 remains available for room FX.
org $93F800
InitializeSteadyShot:
    stz.w !steadyShotState
    ldx.w #$0000
    lda.w #$0000
    rtl

InitializeUnchargedShot:
    jsl $938000
    jsr AddSteadyShotDamage
    rtl

BoostChargedShot:
    ; Overcharge's damage and ammo adjustments have already run.
    jsr AddSteadyShotDamage
    lda.w $0C18,x
    pha
    jml $90B9EA

AddSteadyShotDamage:
    lda.w !steadyShotState
    cmp.w #!steadyShotEquipped
    bne .done
    lda.w !movementType
    and.w #$00FF
    beq .position
    cmp.w #$0005                  ; crouching
    bne .done
.position:
    ; Scrolling snapshots these positions after Samus's update each frame.
    lda.w $0AF6                   ; X and X subpixel
    cmp.w $0B10
    bne .done
    lda.w $0AF8
    cmp.w $0B12
    bne .done
    lda.w $0AFA                   ; Y and Y subpixel
    cmp.w $0B14
    bne .done
    lda.w $0AFC
    cmp.w $0B16
    bne .done
    lda.w !damage,x
    bmi .done
    phy
    lda.l SteadyShotDamagePercent
    tay
    lda.w !damage,x
    jsl $8082D6                ; unsigned product at $05F1-$05F4
    lda.w $05F3
    cmp.w #$0032               ; saturate before division at 32768 * 100
    bcs .saturate
    lda.w $05F2
    jsr DivideBy100
    xba
    pha
    lda.w $4216                ; carry the high division's remainder into the low byte
    xba
    sep #$20
    lda.w $05F1
    rep #$20
    jsr DivideBy100
    ora.b $01,s
    sta.w !damage,x
    pla
    ply
    rts
.saturate:
    lda.w #$7FFF
    sta.w !damage,x
    ply
.done:
    rts

DivideBy100:
    sta.w $4204
    sep #$20
    lda.b #100
    sta.w $4206
    rep #$20
    nop #8
    lda.w $4214
    rts

SetMessageLength:
    ; The next entry would land inside Spider Ball's tilemap at $85:9D00.
    cpx.w #(!messageId-1)*6
    beq .steadyShot
    sec
    sbc.b $00
    bra .store
.steadyShot:
    lda.w #$0040
.store:
    sta.b $09
    rtl

PlaySteadyShotPickup:
    lda.w #!steadyShotEquipped
    sta.w !steadyShotState
    lda.l $8489C2
    jsl $82E118
    lda.w #!messageId
    jsl $858080
    rtl
SteadyShotCodeEnd:
warnpc $93F900

org $93F900
SteadyShotDamagePercent:
    dw 125

org $84F474
CollectSteadyShot:
    phx
    phy
    jsl PlaySteadyShotPickup
    ply
    plx
    iny #3
    rts
warnpc $84F480
