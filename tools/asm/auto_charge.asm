; Auto Charge uses vanilla fire and charge animation handlers. The builder
; packages the optional pause controls separately from the gameplay hooks.
lorom
incsrc "charge_upgrades.inc"

!state = $09F4
!active = $0A1A
!enabled = $4143
!disabled = $4142
!beamAmmo = $09EC
!beamAmmoSignature = $B4F804
!beamAmmoMarker = $B34A
!flare = $0CD0
!paletteFrame = $0B62
!hyper = $0A76
!pose = $0A1C
!movementType = $0A1F
!selection = $09D2
!chargeThreshold = $90B860    ; native shot release CMP immediate operand
!cannonDrawingData = $90C7DF  ; 253 pointers, one for each native pose

org $81B2F1
    jsl InitializeAutoCharge
    nop #2

org $90B816
    jml AutoChargeBeamInput
    nop

org $90BBE1
    jml DrawAutoChargeFlare
    nop

; After HUD selection, before it dispatches to the selected weapon.
; Empty Auto Charge mode also clears any charge left from manual charging.
org $90DCF0
    jml CancelAutoChargeWhenUnavailable
    nop #2

org $90EB3B
    jsr DrawAutoChargeSamus

; Keep the suit pulse independent of cannon visibility.
org $91D750
    jml HandleAutoChargePalette
    nop #6

; The native pseudo-screw palette branches around this full-charge tint.
org $91D76C
    jml DrawAutoChargePalette
    nop #2

org $84F0C0
CollectAutoCharge:
    lda.w !state
    cmp.w #!disabled
    beq .showMessage          ; a second placement keeps the saved toggle
    lda.w #!enabled
    sta.w !state
.showMessage:
    phx
    phy
    lda.l $8489C2
    jsl $82E118               ; resume room music after the native fanfare
    lda.w #$0027
    jsl $858080
    ply
    plx
    iny #3
    rts
warnpc $84F100

org $84F100
DrawAutoChargeFlare:
    php                       ; displaced draw routine prologue
    jsr CheckAutoChargeCannon
    beq .hide
    sep #$20
    lda.b #$93
    jml $90BBE6
.hide:
    jml $90BC37               ; return without adding a flare or sparks to OAM

HandleAutoChargePalette:
    lda.w !flare
    beq .idle
    cmp.w #$003C              ; original threshold for the full-charge palette
    bpl .full
    cmp.w #$8000
    bcs .idle
    jsr CheckAutoChargeCannon
    bne .idle
    lda.w !paletteFrame
    and.w #$0002              ; use the two dimmest native frames while building
    sta.w !paletteFrame
    bra DrawNativeChargePalette
.full:
    jml $91D75A               ; native selection of charge or pseudo-screw colors
.idle:
    lda.w !active
    cmp.w #!enabled
    bne .nativeIdle
    lda.w !hyper
    bne .nativeIdle
    lda.w !paletteFrame
    beq .nativeIdle
    jsl $91DEBA               ; clear the buildup pulse when aiming or firing
.nativeIdle:
    jml $91D7B0

DrawAutoChargePalette:
    lda.w !active
    cmp.w #!enabled
    bne DrawNativeChargePalette
    lda.w !hyper
    bne DrawNativeChargePalette
    lda.w !movementType
    and.w #$00FF
    cmp.w #$0003              ; spin jump
    beq .hide
    cmp.w #$0014              ; wall jump
    bne DrawNativeChargePalette
.hide:
    jsl $91DEBA               ; clear the normal tint on entry before pseudo-screw
    jml $91D7B0               ; resume native visor and special palette handling

DrawNativeChargePalette:
    ldx.w $0A74               ; displaced suit palette index and charge palette table
    lda.w $D7D5,x
    jml $91D772

; Zero hides the automatic flare and sparks when the pose has no cannon to draw.
CheckAutoChargeCannon:
    lda.w !active
    cmp.w #!enabled
    bne .return
    lda.w !hyper
    bne .return
    jsl CheckAutoChargeRunningDrawPose
    bcs .visible              ; the drawing wrapper extends the cannon for this pose
    lda.w !pose
    cmp.w #$00FD
    bcs .hidden
    phx
    asl
    tax
    lda.l !cannonDrawingData,x
    ; The right-facing neutral takeoff and landing records draw an open cannon
    ; overlay for other weapons even while the base pose lowers the cannon.
    cmp.w #$CAD1              ; neutral takeoff
    beq .transition
    cmp.w #$CBF9              ; landing from a normal jump
    beq .transition
    cmp.w #$CC05              ; landing from a spin jump
    beq .transition
    tax
    lda.l $900001,x           ; drawing mode in the second byte of the pose record
    plx
    and.w #$0001              ; mode 1 draws the cannon, modes 0 and 2 do not aim it
.return:
    rts
.transition:
    plx
.hidden:
    lda.w #$0000
    rts
.visible:
    lda.w #$0001
    rts
warnpc $84F1D0

org $84F1D0
BuildAutomaticCharge:
    lda.l !chargeUpgradeTagAddress
    cmp.w #!chargeUpgradeHookTag
    bne .native
    jsl !advanceAutomaticCharge
    jml $90B885
.native:
    lda.w !flare
    cmp.l !chargeThreshold
    bcs .return
    inc
    sta.w !flare
.return:
    jml $90B885
warnpc $84F200

org $84F8E0
InitializeAutoCharge:
    stz.w !state
    stz.w !active
    stz.w !selection          ; displaced SelectedHUDItem and CollectedBeams initialization
    stz.w $09A8
    rtl

AutoChargeBeamInput:
    lda.w !hyper
    bne .hyper
    lda.w !selection
    bne .native
    lda.w !state
    cmp.w #!enabled
    bne .native
    jsr CheckBeamAmmoForAutoCharge
    beq .return               ; even with Charge Beam equipped, an empty pool stays idle
    lda.w #!enabled
    sta.w !active
    lda.w $0B5E               ; pending shot during a pose transition
    bne .fire
    lda.b $8F                 ; newly pressed controller 1 buttons
    bit.w $09B2               ; configured shot binding
    beq .buildCharge
.fire:
    lda.w $0CCC
    and.w #$00FF
    bne .buildCharge          ; native projectile cooldown still applies
    lda.w $0CCE
    cmp.w #$0005
    bcs .buildCharge
    lda.w !flare
    cmp.l !chargeThreshold
    bcs .charged
    jml $90B864               ; vanilla uncharged release clears flare then fires
.charged:
    jml $90B86D
.buildCharge:
    jmp BuildAutomaticCharge
.return:
    jml $90B885
.native:
    jml $90B81B
.hyper:
    jml $90B823

CancelAutoChargeWhenUnavailable:
    lda.w !hyper
    bne .forget               ; Hyper Beam owns its own flare state
    lda.w !state
    cmp.w #!enabled
    bne .cancelIfActive
    lda.w !selection
    bne .cancelIfActive
    jsr CheckBeamAmmoForAutoCharge
    beq .cancel
    lda.w !movementType       ; detect the morph and spring ball handlers
    and.w #$00FF
    cmp.w #$001C
    bcs .resume
    tax
    lda.l MorphMovement,x
    and.w #$00FF
    beq .resume
.cancelIfActive:
    lda.w !active
    cmp.w #!enabled
    bne .resume
.cancel:
    lda.w !flare
    beq .forget
    pha
    stz.w !flare
    stz.w $0DC0               ; resume charging SFX flag
    jsl $91DEBA               ; restore the suit palette
    pla
    cmp.w #$0010
    bcc .forget
    lda.w #$0002
    jsl $80902B               ; end the charging sound
.forget:
    stz.w !active
.resume:
    lda.w !movementType
    and.w #$00FF
    jml $90DCF6

CheckBeamAmmoForAutoCharge:
    lda.l !beamAmmoSignature  ; use the ROM signature, as the Beam Ammo HUD does
    cmp.w #!beamAmmoMarker
    bne .return               ; zero flag is set only when Beam Ammo is installed and empty
    lda.w !beamAmmo
.return:
    rts

MorphMovement:
    db 0,0,0,0,1,0,0,1,1,1,0,0,0,0,0,0,0,1,1,0,0,0,0,0,0,0,0,0,0

CheckAutoChargeRunningDrawPose:
    lda.w !active
    cmp.w #!enabled
    bne .native
    lda.w !selection
    ora.w !hyper
    bne .native
    jsr CheckBeamAmmoForAutoCharge
    beq .native                ; the current frame's shot may have spent the last round
    lda.w !pose
    cmp.w #$0009              ; running right with the cannon lowered
    beq .raised
    cmp.w #$000A              ; running left with the cannon lowered
    beq .raised
.native:
    clc
.raised:
    rtl                       ; carry set and A = current pose when the sprite should change
warnpc $84FA00

org $90FFE4                   ; after the directional Spider Ball routine
DrawAutoChargeSamus:
    jsl CheckAutoChargeRunningDrawPose
    bcc .native
    pha
    inc #2                    ; native cannon-extended poses $000B/$000C
    sta.w !pose
    jsr $EB4B                 ; draw Samus and the flare using the same pose
    pla
    sta.w !pose
    rts
.native:
    jmp $EB4B
warnpc $90FFFF
