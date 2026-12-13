lorom
incsrc "charge_upgrades.inc"
incsrc "beam_equipment.inc"

!ownership = $09F6
!ownershipTag = $4350
!quickBit = $0001
!overBit = $0002
!quickPlm = $84F7D0
!overPlm = $84FF00
!flare = $0CD0
!previousCharge = $0DC2
!normalCharge = $90B860        ; native shot release CMP operand
!overCharge = $0064
!selection = $09D2
!hyper = $0A76
!ammo = $09EC
!ammoPatchTag = $B4F804
!damage = $0C2C
!oamStack = $0590
!oamTile = $0372
!quickChargeSteps = $83D500    ; next counter (low byte), frames at current counter (high byte)
!quickChargeFrames = $0A98    ; unused Samus RAM

org $81B354
    jsl InitializeChargeUpgrades
    nop #2

org $90B843
    jml AdvanceManualCharge
    nop #8

org $90B86D
    jml ReleaseQuickCharge
    nop #2

org $90B9E2
    jsl InitializeOverchargeShot

org $90BC9F
    jsl DrawOverchargeFlare

org $84FED0
CollectChargeUpgrade:
    phx
    phy
    jsl ReadOwnedChargeUpgrades
    ora.w $0000,y               ; ownership bit followed by message ID
    and.w #$0003
    ora.w #!ownershipTag
    sta.w !ownership
    lda.l $8489C2
    jsl $82E118
    ply
    phy
    lda.w $0001,y
    and.w #$00FF
    jsl $858080
    ply
    plx
    iny #3
    rts
warnpc $84FF00

org !chargeUpgradeTagAddress
    dw !chargeUpgradeHookTag

; Auto Charge calls this only while Beam is selected and ammo is available.
AdvanceAutomaticCharge:
    lda.w !flare
    cmp.l !normalCharge
    bcc .advance
    jsl ReadEquippedChargeUpgrades
    bit.w #!overBit
    beq .normalMaximum
    lda.l !overPlm
    cmp.w #$EE64
    bne .normalMaximum
    lda.w !flare
    cmp.w #!overCharge
    bcs .done
.advance:
    jsr IncrementCharge
    sta.w !flare
.done:
    rtl
.normalMaximum:
    lda.l !normalCharge        ; a pause-menu toggle may have disabled Overcharge mid-charge
    sta.w !flare
    rtl

InitializeChargeUpgrades:
    stz.w $09DE
    stz.w $09E0
    stz.w !ownership
    stz.w !beamDisabled
    rtl

ReadOwnedChargeUpgrades:
    lda.w !ownership
    and.w #$FFFC
    cmp.w #!ownershipTag
    bne .empty
    lda.w !ownership
    and.w #$0003
    rtl
.empty:
    lda.w #$0000
    rtl

ReadEquippedChargeUpgrades:
    jsl ReadOwnedChargeUpgrades
    %maskDisabledBeamUpgrades(0)
    rtl

AdvanceManualCharge:
    lda.w !flare
    cmp.w #$0078               ; native special beam attack threshold
    bpl .specialBeamAttack
    jsr IncrementCharge
    sta.w !flare
    jml $90B84F                ; native initial shot when the counter reaches one
.specialBeamAttack:
    jml $90B876

IncrementCharge:
    pha
    lda.w !selection
    bne .normal                ; keep the native timing with Power Bombs selected
    jsl ReadEquippedChargeUpgrades
    bit.w #!quickBit
    beq .normal
    lda.l !quickPlm
    cmp.w #$EE64
    bne .normal
    pla
    cmp.w #$0078
    bcs .increment
    cmp.w #$0000
    bne .countFrame
    stz.w !quickChargeFrames
.countFrame:
    phx
    asl
    tax
    lda.l !quickChargeSteps,x
    xba
    and.w #$00FF
    inc.w !quickChargeFrames
    cmp.w !quickChargeFrames
    beq .advance
    bcs .hold
.advance:
    stz.w !quickChargeFrames
    lda.l !quickChargeSteps,x
    and.w #$00FF
    plx
    rts
.hold:
    plx
    lda.w !flare
    rts
.normal:
    pla
.increment:
    inc
    rts
warnpc $83D300

org $83D300
InitializeOverchargeShot:
    jsl $938000                ; initialize damage, graphics, and hitbox first
    lda.w !previousCharge      ; the native release handler already cleared the live flare
    jsr IsOvercharged
    bcc .done
    jsr HasBeamAmmo
    bne .boost
    lda.w !ammo
    inc                        ; include the round Beam Ammo already spent on the shot
    cmp.l OverchargeAmmoCost
    bcc .done                  ; keep regular charged damage if the full cost was unaffordable
    sbc.l OverchargeAmmoCost
    sta.w !ammo
.boost:
    phy
    lda.l OverchargeDamagePercent
    tay
    lda.w !damage,x
    jsl $8082D6                ; 16-bit product at $05F1–$05F4
    lda.w $05F3
    cmp.w #$0032               ; 32768 * 100 would exceed the signed damage limit
    bcs .saturate
    lda.w $05F2                ; divide the 24-bit product in two stages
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
    rtl
.saturate:
    lda.w #$7FFF
    sta.w !damage,x
    ply
.done:
    rtl

DivideBy100:
    sta.w $4204
    sep #$20
    lda.b #100
    sta.w $4206
    rep #$20
    nop #8
    lda.w $4214
    rts

; Keep the existing flare shape and apply the white enemy-flash palette to its OAM
; entries only. The beam palette, sparks, and Samus suit keep their own colors.
DrawOverchargeFlare:
    cmp.w #$001E
    bcs .native                ; subsequent spritemaps are sparks
    pha
    lda.w !flare
    jsr IsOvercharged
    bcc .restore
    jsr HasBeamAmmo
    bne .overcharged
    lda.w !ammo
    cmp.l OverchargeAmmoCost
    bcc .restore
.overcharged:
    pla
    ldx.w !oamStack
    phx
    jsl $818A37
    plx
.recolor:
    cpx.w !oamStack
    beq .done
    lda.w !oamTile,x
    and.w #$F1FF               ; shared white/grey OBJ palette 0
    sta.w !oamTile,x
    txa
    clc
    adc.w #$0004
    and.w #$01FF
    tax
    bra .recolor
.done:
    rtl
.restore:
    pla
.native:
    jml $818A37

IsOvercharged:
    cmp.w #$8000
    bcs .no
    cmp.w #!overCharge
    bcc .no
    lda.w !selection
    ora.w !hyper
    bne .no
    jsl ReadEquippedChargeUpgrades
    lsr #2
    rts
.no:
    clc
    rts

HasBeamAmmo:
    lda.l !ammoPatchTag
    cmp.w #$B34A
    rts
warnpc $83D400

org $83D480
OverchargeDamagePercent:
    dw 150
OverchargeAmmoCost:
    dw 2

org $83D4A0
ReleaseQuickCharge:
    lda.w !selection
    bne .fire
    lda.w $0CCC
    and.w #$00FF
    beq .fire
    jsl ReadEquippedChargeUpgrades
    bit.w #!quickBit
    beq .fire
    jml $90B885                ; retry while Shot is released and the first shot cools down
.fire:
    stz.w !flare
    pea.w $B872                ; native flare clear ends in RTS, then continues at $90B873
    jml $90BCBE
warnpc $83D4D0
