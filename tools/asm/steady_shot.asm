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
    lsr #2
    clc
    adc.w !damage,x
    bpl .store
    lda.w #$7FFF
.store:
    sta.w !damage,x
.done:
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
assert SteadyShotCodeEnd == $93F88C, "Update the Steady Shot IPS code range to match."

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
