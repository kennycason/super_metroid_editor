; Project module: Metroid Queen
; SMEDIT description: Placeable Metroid Queen with authentic art, articulated attacks, mouth capture, stomach bombs, homing spit, cries, and aggression.
; SMEDIT enemy: $F7D3 | Metroid Queen | gfx=$0C40
;;;
;;; SMEDIT assembles the two custom roar programs below with this module.
;;;
;;; Milestone 8 keeps the proven Super Metroid integration seam and advances
;;; the M2 state cycle to wait -> advance -> open/close twice -> retreat ->
;;; three homing spit blobs. The independently rendered head now traverses the
;;; original M2 forward/up/down nybble-vector strings, leaves paired neck
;;; segments along its path, and retracts along the same curve. Desperation
;;; takes the original extra traversal step each frame. Alternate head poses
;;; are uploaded as six small tile runs, staying inside the enemy-VRAM budget.
;;; Body and head occupy independent tile slots and OAM objects: the body
;;; remains in the normal enemy spritemap while MainAI draws the head directly.
;;; M2's 150/100/50 HP aggression thresholds are scaled exactly to this
;;; 3000-HP port: calm at 2000+, aggressive below 2000, and desperate below
;;; 1000. The tiers shorten her reset window; desperation also doubles the
;;; attack animation rate and selects a shorter, sharper authored Queen roar.
;;; Both layered roars use the project-owned, song-independent SPC programs;
;;; sparse native footsteps, bite, and acid-launch Foley mark transitions
;;; without filling the sound queues every frame. Spit follows
;;; the original 16-frame initial bearing plus fourteen four-frame homing
;;; corrections, then coasts until it actually leaves the screen; it can also
;;; be shot down by Samus. Contact/shot/power-bomb
;;; behavior is native. The moving mouth now accepts missiles during a lunge,
;;; freezes the articulated neck for M2's original 96-frame stun, and captures
;;; only Morph/Spring Ball Samus. The Queen latches the ball in her jaw,
;;; retracts with Samus pinned to the moving mouth, applies stomach acid, and
;;; accepts either a 200-damage mouth bomb or the authentic 600-damage stomach
;;; bomb. Stomach hits use M2's steep vomiting neck, eject/unlock Samus, and
;;; make five full-health cycles lethal. Encounter flags and a bespoke death
;;; sequence remain later milestones.
;;; Regenerate the art from a legally acquired Metroid II ROM with
;;; scripts/compose_metroid_queen_graphics.py. The palette follows the EJRTQ
;;; v1.3 color design supplied by the user.
;;;
;;; The 64-byte header uses the first vanilla bank-$A0 free-space slot. Code,
;;; palette, and 3 KiB of tiles fit in bank $B5's documented trailing free
;;; space. Enemy resource banks must stay in $80-$BF: the native palette loader
;;; uses the selected bank's low addresses as WRAM mirrors for scratch state.

!MetroidQueen_Header = $F7D3
!MetroidQueen_State_Idle = $0000
!MetroidQueen_State_Advance = $0001
!MetroidQueen_State_AttackOpen = $0002
!MetroidQueen_State_AttackClosed = $0003
!MetroidQueen_State_Retreat = $0004
!MetroidQueen_State_SpitOpen = $0005
!MetroidQueen_State_SpitWait = $0006
!MetroidQueen_State_Stunned = $0007
!MetroidQueen_State_CapturePull = $0008
!MetroidQueen_State_CaptureRetract = $0009
!MetroidQueen_State_MouthHeld = $000A
!MetroidQueen_State_Swallow = $000B
!MetroidQueen_State_StomachHeld = $000C
!MetroidQueen_State_MouthEject = $000D
!MetroidQueen_State_VomitExtend = $000E
!MetroidQueen_State_VomitHold = $000F
!MetroidQueen_State_VomitRetract = $0010
!MetroidQueen_IdleFrames = $005A
!MetroidQueen_AdvanceFrames = $0030
!MetroidQueen_AttackOpenFrames = $0012
!MetroidQueen_AttackClosedFrames = $000A
!MetroidQueen_AttackCount = $0002
!MetroidQueen_Aggression_Calm = $0000
!MetroidQueen_Aggression_Aggressive = $0001
!MetroidQueen_Aggression_Desperate = $0002
!MetroidQueen_AggressiveHealth = $07D0
!MetroidQueen_DesperateHealth = $03E8
!MetroidQueen_StunFrames = $0060
!MetroidQueen_MissileDamage = $0014
!MetroidQueen_MouthBombDamage = $00C8
!MetroidQueen_StomachBombDamage = $0258
!MetroidQueen_VomitHoldFrames = $0050
!MetroidQueen_VomitEjectFrames = $0018
!MetroidQueen_VomitEjectStopTimer = !MetroidQueen_VomitHoldFrames-!MetroidQueen_VomitEjectFrames
!MetroidQueen_VomitPattern = $0300
!MetroidQueen_Sound_NormalRoar = $0080
!MetroidQueen_Sound_HurtRoar = $0030
!MetroidQueen_Sound_Spit = $004C
!MetroidQueen_Sound_Bite = $0053
!MetroidQueen_Sound_FootstepHard = $0004
!MetroidQueen_Sound_FootstepSoft = $0005

org Freespace_BankA0_F7D3
EnemyHeaders_MetroidQueen:
    %EnemyHeader(\
    %tileDataSize($0C40),
    %palette(MetroidQueen_Palette),
    %health(3000),
    %damage(80),
    %width($0040),
    %height($0018),
    %bank(MetroidQueen_InitAI>>16),
    %hurtAITime(0),
    %cry(0),
    %bossID(0),
    %initAI(MetroidQueen_InitAI),
    %parts(1),
    %unused(0),
    %mainAI(MetroidQueen_MainAI),
    %grappleAI(MetroidQueen_GrappleAI),
    %hurtAI(MetroidQueen_HurtAI),
    %frozenAI(MetroidQueen_FrozenAI),
    %timeIsFrozen(0),
    %deathAnimation(4),
    %powerBombReaction(MetroidQueen_PowerBombAI),
    %variantIndex(0),
    %enemyTouch(MetroidQueen_TouchAI),
    %enemyShot(MetroidQueen_ShotAI),
    %spritemap(0),
    %tileData(MetroidQueen_Tiles),
    %layer(5),
    %drops(EnemyDropChances_Waver),
    %vulnerabilities(EnemyVulnerabilities_Default),
    %name(EnemyName_Metroid))
warnpc $A0F813

org Freespace_BankB5_F000

MetroidQueen_InitAI:
    LDX.W EnemyIndex
    LDA.W #MetroidQueen_InstructionList
    STA.W Enemy.instList,X
    STZ.W Enemy.XSubPosition,X
    STZ.W Enemy.YSubPosition,X
    STZ.W Enemy.var0,X
    STZ.W Enemy.var4,X
    STZ.W Enemy.init0,X
    STZ.W Enemy.init1,X
    JSR.W MetroidQueen_UpdateAggression
    LDY.W #MetroidQueen_IdleFramesByAggression
    JSR.W MetroidQueen_LoadAggressionValue
    STA.W Enemy.var1,X
    LDA.W Enemy.XPosition,X
    STA.W Enemy.var2,X
    LDA.W Enemy.YPosition,X
    STA.W Enemy.var3,X
    RTL

MetroidQueen_MainAI:
    LDX.W EnemyIndex
    JSR.W MetroidQueen_UpdateAggression
    JSL.L MetroidQueen_DrawHead
    JSL.L MetroidQueen_CheckHeadContact
    LDX.W EnemyIndex
    LDA.W Enemy.var0,X
    BEQ .idle
    CMP.W #!MetroidQueen_State_Advance
    BEQ .advance
    CMP.W #!MetroidQueen_State_AttackOpen
    BEQ .attackOpen
    CMP.W #!MetroidQueen_State_AttackClosed
    BNE +
    JMP.W .attackClosed
+
    CMP.W #!MetroidQueen_State_Retreat
    BNE +
    JMP.W .retreat
+
    ; Bank $B8 handles the added spit phases and deterministic invalid-state
    ; recovery. Padding preserves the proven jaw-upload breakpoint addresses.
    JSL.L MetroidQueen_HandleExtendedOrInvalidState
    RTL
    fillbyte $EA : fill 17

.idle:
    LDA.W Enemy.var1,X
    BEQ .beginAdvance
    DEC.W Enemy.var1,X
    RTL

.beginAdvance:
    LDA.W #!MetroidQueen_State_Advance
    STA.W Enemy.var0,X
    LDA.W #!MetroidQueen_AdvanceFrames
    STA.W Enemy.var1,X
    RTL

.advance:
    JSL.L MetroidQueen_PlayMovementFootstep
    INC.W Enemy.XPosition,X
    DEC.W Enemy.var1,X
    BEQ +
    RTL
+
    LDA.W #!MetroidQueen_State_AttackOpen
    STA.W Enemy.var0,X
    LDY.W #MetroidQueen_AttackOpenFramesByAggression
    JSR.W MetroidQueen_LoadAggressionValue
    STA.W Enemy.var1,X
    LDA.W #!MetroidQueen_AttackCount
    STA.W Enemy.var4,X
    JSR.W MetroidQueen_SelectNextNeckPattern
    CMP.W #$0001
    BEQ .queueUpHead
    LDY.W #MetroidQueen_HeadFrameB_Uploads
    BRA .queueAttackHead
.queueUpHead:
    LDY.W #MetroidQueen_HeadFrameC_Uploads
.queueAttackHead:
    JSR.W MetroidQueen_QueueHeadFrame
    RTL

.attackOpen:
    JSL.L MetroidQueen_CheckOpenMouthMissile
    BCC +
    RTL
+
    JSL.L MetroidQueen_AdvanceNeck
    BCS +
    RTL
+
    DEC.W Enemy.var1,X
    BEQ +
    RTL
+
    LDA.W #!MetroidQueen_State_AttackClosed
    STA.W Enemy.var0,X
    LDY.W #MetroidQueen_HeadFrameA_Uploads
    JSR.W MetroidQueen_QueueHeadFrame
    RTL

.attackClosed:
    JSL.L MetroidQueen_RetractNeck
    BCS +
    RTL
+
    DEC.W Enemy.var4,X
    BEQ .beginRetreat
    LDA.W #!MetroidQueen_State_AttackOpen
    STA.W Enemy.var0,X
    LDY.W #MetroidQueen_AttackOpenFramesByAggression
    JSR.W MetroidQueen_LoadAggressionValue
    STA.W Enemy.var1,X
    JSR.W MetroidQueen_SelectNextNeckPattern
    CMP.W #$0001
    BEQ .queueSecondUpHead
    LDY.W #MetroidQueen_HeadFrameB_Uploads
    BRA .queueSecondAttackHead
.queueSecondUpHead:
    LDY.W #MetroidQueen_HeadFrameC_Uploads
.queueSecondAttackHead:
    JSR.W MetroidQueen_QueueHeadFrame
    RTL

.beginRetreat:
    LDA.W #!MetroidQueen_State_Retreat
    STA.W Enemy.var0,X
    STZ.W Enemy.var4,X
    RTL

.retreat:
    JSL.L MetroidQueen_PlayMovementFootstep
    LDA.W Enemy.XPosition,X
    CMP.W Enemy.var2,X
    BEQ .finishRetreat
    BCC .finishRetreat
    DEC.W Enemy.XPosition,X
    RTL

.finishRetreat:
    LDA.W Enemy.var2,X
    STA.W Enemy.XPosition,X
    JSL.L MetroidQueen_BeginSpit
.return:
    RTL
    fillbyte $EA : fill 8

; M2 sets a middle-health flag below 100/150 HP and a low-health flag below
; 50/150 HP. Recompute the equivalent tier every frame rather than latching it,
; which also makes debugger changes and future healing behavior deterministic.
MetroidQueen_UpdateAggression:
    LDA.W Enemy.health,X
    CMP.W #!MetroidQueen_DesperateHealth
    BCC .desperate
    CMP.W #!MetroidQueen_AggressiveHealth
    BCC .aggressive
    LDA.W #!MetroidQueen_Aggression_Calm
    BRA .store
.aggressive:
    LDA.W #!MetroidQueen_Aggression_Aggressive
    BRA .store
.desperate:
    LDA.W #!MetroidQueen_Aggression_Desperate
.store:
    STA.W Enemy.var5,X
    RTS

; Y selects a three-word calm/aggressive/desperate table. Return the selected
; word in A while preserving the live enemy-slot index in X.
MetroidQueen_LoadAggressionValue:
    PHX
    STY.B DP_Temp12
    LDA.W Enemy.var5,X
    ASL
    CLC
    ADC.B DP_Temp12
    TAX
    LDA.W $0000,X
    PLX
    RTS

MetroidQueen_IdleFramesByAggression:
    dw !MetroidQueen_IdleFrames,$003C,$001E
MetroidQueen_AttackOpenFramesByAggression:
    dw !MetroidQueen_AttackOpenFrames,!MetroidQueen_AttackOpenFrames,$0009
MetroidQueen_AttackClosedFramesByAggression:
    dw !MetroidQueen_AttackClosedFrames,!MetroidQueen_AttackClosedFrames,$0005

; M2 alternates a neutral strike with a height-selected strike while healthy;
; below 100/150 HP it uses the height-selected branch every time, and below
; 50/150 HP the neck also advances twice per frame. Translate that choice into
; a room-independent comparison with Samus: attack upward at an airborne
; target, downward at a low target, and forward through the middle band.
; Enemy.init0 packs pattern/cursor; init1 retains the calm-tier toggle.
MetroidQueen_SelectNextNeckPattern:
    LDA.W Enemy.var5,X
    BNE .selectByHeight
    LDA.W Enemy.init1,X
    EOR.W #$0001
    AND.W #$0001
    STA.W Enemy.init1,X
    BEQ .forward
.selectByHeight:
    LDA.W Enemy.YPosition,X
    SEC
    SBC.W #$000C
    STA.B DP_Temp24
    LDA.W SamusYPosition
    CMP.B DP_Temp24
    BCC .up
    LDA.W Enemy.YPosition,X
    CMP.W SamusYPosition
    BCC .down
    BEQ .down
.forward:
    LDA.W #$0000
    BRA .store
.up:
    LDA.W #$0001
    BRA .store
.down:
    LDA.W #$0002
.store:
    PHA
    XBA
    STA.W Enemy.init0,X
    PLA
    RTS

; Queue one pose's changed head tiles to the Queen's own enemy-VRAM slot. Each
; seven-byte descriptor is size, 24-bit source, and destination word offset.
; Enemy.GFXOffset makes this work no matter where SMEDIT places the Queen in a
; room's enemy-GFX list; $7000 is the first dynamic enemy tile in OBJ VRAM.
MetroidQueen_QueueHeadFrame:
    PHY
    PHX
    LDA.W Enemy.GFXOffset,X
    ASL
    ASL
    ASL
    ASL
    CLC
    ADC.W #$7000
    STA.B DP_Temp12
.loop:
    LDA.W $0000,Y
    BEQ .done
    LDX.W VRAMWriteStack
    STA.B VRAMWrite.size,X
    LDA.W $0002,Y
    STA.B VRAMWrite.src,X
    LDA.W $0003,Y
    STA.B VRAMWrite.src+1,X
    LDA.W $0005,Y
    CLC
    ADC.B DP_Temp12
    STA.B VRAMWrite.dest,X
    TXA
    CLC
    ADC.W #$0007
    STA.W VRAMWriteStack
    TYA
    CLC
    ADC.W #$0007
    TAY
    BRA .loop
.done:
    JSL.L MetroidQueen_HeadUploadProbe
    PLX
    PLY
    RTS

MetroidQueen_HurtAI:
    RTL

; Enemy callbacks execute in the header's bank. These bank-$B5 wrappers reuse
; Super Metroid's verified native interaction code without copying it.
MetroidQueen_GrappleAI:
    JSL.L Common_GrappleAI_CancelGrappleBeam
    RTL

MetroidQueen_FrozenAI:
    JSL.L Common_NormalEnemyFrozenAI
    RTL

MetroidQueen_PowerBombAI:
    JSL.L Common_NormalEnemyPowerBombAI
    RTL

MetroidQueen_TouchAI:
    JML.L MetroidQueen_TouchAIExtended
    NOP

MetroidQueen_ShotAI:
    JML.L MetroidQueen_ShotAIExtended
    NOP

MetroidQueen_InstructionList:
    dw $0018,MetroidQueen_Spritemap
    dw $0006,MetroidQueen_Spritemap_Breathe
    dw $0018,MetroidQueen_Spritemap
    dw MetroidQueen_Instruction_Goto
    dw MetroidQueen_InstructionList

MetroidQueen_Instruction_Goto:
    LDA.W $0000,Y
    TAY
    RTL

; The independently rendered head occupies the last four tiles of each of the
; sheet's six VRAM rows. Frame A is restored from the base sheet and frame B is
; packed contiguously in bank $B6. Destination values are VRAM word offsets
; from the Queen's base.
MetroidQueen_HeadFrameA_Uploads:
    dw $0080 : dl MetroidQueen_Tiles+$0180 : dw $00C0
    dw $0080 : dl MetroidQueen_Tiles+$0380 : dw $01C0
    dw $0080 : dl MetroidQueen_Tiles+$0580 : dw $02C0
    dw $0080 : dl MetroidQueen_Tiles+$0780 : dw $03C0
    dw $0080 : dl MetroidQueen_Tiles+$0980 : dw $04C0
    dw $0080 : dl MetroidQueen_Tiles+$0B80 : dw $05C0
    dw $0000

MetroidQueen_HeadFrameB_Uploads:
    dw $0080 : dl MetroidQueen_HeadFrameB_Tiles+$0000 : dw $00C0
    dw $0080 : dl MetroidQueen_HeadFrameB_Tiles+$0080 : dw $01C0
    dw $0080 : dl MetroidQueen_HeadFrameB_Tiles+$0100 : dw $02C0
    dw $0080 : dl MetroidQueen_HeadFrameB_Tiles+$0180 : dw $03C0
    dw $0080 : dl MetroidQueen_HeadFrameB_Tiles+$0200 : dw $04C0
    dw $0080 : dl MetroidQueen_HeadFrameB_Tiles+$0280 : dw $05C0
    dw $0000

MetroidQueen_HeadFrameC_Uploads:
    dw $0080 : dl MetroidQueen_HeadFrameC_Tiles+$0000 : dw $00C0
    dw $0080 : dl MetroidQueen_HeadFrameC_Tiles+$0080 : dw $01C0
    dw $0080 : dl MetroidQueen_HeadFrameC_Tiles+$0100 : dw $02C0
    dw $0080 : dl MetroidQueen_HeadFrameC_Tiles+$0180 : dw $03C0
    dw $0080 : dl MetroidQueen_HeadFrameC_Tiles+$0200 : dw $04C0
    dw $0080 : dl MetroidQueen_HeadFrameC_Tiles+$0280 : dw $05C0
    dw $0000

; The body uses six 16x16 objects per scanline. Its rightmost four tile columns
; are reserved for direct head rendering, preserving the enemy loader's
; 16-tile VRAM row stride. The M2 art faces right toward Samus and the ship.
MetroidQueen_Spritemap:
    dw $0012
    %spritemapEntry(1, $1C0, $E8, 0, 0, 2, 0, $100)
    %spritemapEntry(1, $1D0, $E8, 0, 0, 2, 0, $102)
    %spritemapEntry(1, $1E0, $E8, 0, 0, 2, 0, $104)
    %spritemapEntry(1, $1F0, $E8, 0, 0, 2, 0, $106)
    %spritemapEntry(1, $000, $E8, 0, 0, 2, 0, $108)
    %spritemapEntry(1, $010, $E8, 0, 0, 2, 0, $10A)
    %spritemapEntry(1, $1C0, $F8, 0, 0, 2, 0, $120)
    %spritemapEntry(1, $1D0, $F8, 0, 0, 2, 0, $122)
    %spritemapEntry(1, $1E0, $F8, 0, 0, 2, 0, $124)
    %spritemapEntry(1, $1F0, $F8, 0, 0, 2, 0, $126)
    %spritemapEntry(1, $000, $F8, 0, 0, 2, 0, $128)
    %spritemapEntry(1, $010, $F8, 0, 0, 2, 0, $12A)
    %spritemapEntry(1, $1C0, $08, 0, 0, 2, 0, $140)
    %spritemapEntry(1, $1D0, $08, 0, 0, 2, 0, $142)
    %spritemapEntry(1, $1E0, $08, 0, 0, 2, 0, $144)
    %spritemapEntry(1, $1F0, $08, 0, 0, 2, 0, $146)
    %spritemapEntry(1, $000, $08, 0, 0, 2, 0, $148)
    %spritemapEntry(1, $010, $08, 0, 0, 2, 0, $14A)

; A one-pixel lift supplies a restrained breathing frame while the actual M2
; head/foot animation frames are being converted.
MetroidQueen_Spritemap_Breathe:
    dw $0012
    %spritemapEntry(1, $1C0, $E7, 0, 0, 2, 0, $100)
    %spritemapEntry(1, $1D0, $E7, 0, 0, 2, 0, $102)
    %spritemapEntry(1, $1E0, $E7, 0, 0, 2, 0, $104)
    %spritemapEntry(1, $1F0, $E7, 0, 0, 2, 0, $106)
    %spritemapEntry(1, $000, $E7, 0, 0, 2, 0, $108)
    %spritemapEntry(1, $010, $E7, 0, 0, 2, 0, $10A)
    %spritemapEntry(1, $1C0, $F7, 0, 0, 2, 0, $120)
    %spritemapEntry(1, $1D0, $F7, 0, 0, 2, 0, $122)
    %spritemapEntry(1, $1E0, $F7, 0, 0, 2, 0, $124)
    %spritemapEntry(1, $1F0, $F7, 0, 0, 2, 0, $126)
    %spritemapEntry(1, $000, $F7, 0, 0, 2, 0, $128)
    %spritemapEntry(1, $010, $F7, 0, 0, 2, 0, $12A)
    %spritemapEntry(1, $1C0, $07, 0, 0, 2, 0, $140)
    %spritemapEntry(1, $1D0, $07, 0, 0, 2, 0, $142)
    %spritemapEntry(1, $1E0, $07, 0, 0, 2, 0, $144)
    %spritemapEntry(1, $1F0, $07, 0, 0, 2, 0, $146)
    %spritemapEntry(1, $000, $07, 0, 0, 2, 0, $148)
    %spritemapEntry(1, $010, $07, 0, 0, 2, 0, $14A)

MetroidQueen_Palette:
; SMEDIT_METROID_QUEEN_PALETTE
    dw $0000,$0000,$18D2,$1C0A,$3BF7,$25B8,$142F,$637F
    dw $25D5,$0127,$42DB,$0DEB,$18E3,$45DB,$0012,$0029
MetroidQueen_Palette_End:

MetroidQueen_Tiles:
; SMEDIT_METROID_QUEEN_TILES
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$06,$06,$28,$29,$05,$E5,$06,$1E,$10,$16,$08,$09,$08,$08
    db $07,$07,$39,$3F,$D6,$FF,$1A,$FF,$E1,$FF,$29,$3F,$16,$1F,$F7,$FF
    db $00,$00,$70,$70,$1B,$FA,$C0,$F8,$4C,$4C,$23,$23,$31,$31,$6F,$EF
    db $F1,$F1,$8D,$FD,$04,$FE,$07,$FF,$B3,$FF,$DC,$FF,$CE,$FF,$10,$FF
    db $8E,$9E,$8B,$9B,$81,$09,$C1,$89,$E0,$C4,$A0,$84,$30,$24,$30,$24
    db $61,$FF,$64,$FF,$76,$7F,$36,$BF,$1B,$DF,$5B,$DF,$CB,$EF,$CB,$EF
    db $01,$0D,$10,$12,$38,$38,$C5,$C5,$83,$83,$82,$82,$CC,$CD,$B1,$B2
    db $F2,$FF,$ED,$FF,$C7,$FF,$3A,$FF,$7C,$FF,$7D,$FF,$32,$FF,$4C,$FE
    db $00,$00,$C0,$C0,$F8,$F8,$80,$9E,$00,$60,$00,$80,$80,$00,$20,$20
    db $C0,$C0,$30,$F0,$07,$FF,$61,$FF,$9E,$FE,$00,$80,$60,$60,$DC,$FC
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$1F,$1F,$7C,$7F,$3F,$FF,$0F,$3F,$07,$0F,$03,$07,$03,$07
    db $1F,$1F,$60,$7F,$80,$FF,$00,$FF,$00,$3F,$40,$4F,$30,$37,$30,$37
    db $0F,$1F,$C6,$CF,$63,$E7,$A3,$E7,$E1,$E1,$E0,$E0,$80,$80,$00,$00
    db $E0,$FF,$20,$EF,$10,$F7,$10,$F7,$1E,$FF,$11,$F1,$76,$F6,$8F,$8F
    db $C0,$C7,$73,$F3,$B9,$F9,$F9,$F9,$F9,$F9,$F3,$F3,$66,$67,$27,$27
    db $00,$C7,$08,$FB,$04,$FD,$04,$FD,$04,$FD,$08,$FB,$90,$F7,$50,$77
    db $00,$00,$00,$80,$80,$DC,$BC,$FF,$8F,$CF,$07,$87,$03,$73,$F0,$F8
    db $80,$80,$78,$F8,$23,$FF,$00,$FF,$30,$FF,$08,$8F,$84,$F7,$03,$FB
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$03,$03,$04,$07,$08,$0C
    db $00,$00,$00,$00,$00,$00,$01,$01,$03,$03,$04,$07,$08,$0F,$13,$1F
    db $01,$01,$0E,$0E,$38,$3B,$40,$4E,$07,$1F,$38,$38,$6C,$EC,$13,$73
    db $1E,$1F,$71,$7F,$C4,$FF,$B1,$FF,$E0,$FF,$C7,$FF,$13,$FF,$8C,$FF
    db $98,$90,$44,$40,$1E,$9C,$46,$44,$03,$02,$F3,$F2,$2E,$2C,$85,$84
    db $67,$F7,$BB,$FB,$61,$FD,$B9,$FD,$FC,$FE,$0C,$FE,$D1,$FD,$7A,$FE
    db $04,$44,$04,$44,$1A,$3A,$0F,$2F,$05,$25,$04,$44,$09,$49,$62,$E2
    db $BB,$FF,$BB,$FF,$C5,$FF,$D0,$FF,$DA,$FF,$BB,$FF,$B6,$FF,$1D,$FF
    db $71,$69,$E6,$DE,$1B,$06,$2E,$20,$EE,$E6,$D2,$C2,$BB,$9B,$2C,$0F
    db $86,$EF,$01,$DF,$E0,$E6,$D1,$F1,$11,$F7,$2D,$EF,$44,$DF,$D0,$DF
    db $02,$0C,$1F,$00,$E1,$07,$4C,$4D,$69,$69,$EC,$EC,$18,$F8,$FE,$06
    db $F1,$FD,$E0,$E0,$18,$1F,$B2,$FF,$96,$FF,$13,$FF,$07,$FF,$01,$07
    db $74,$74,$F6,$76,$06,$06,$02,$C2,$90,$F0,$A0,$A0,$E8,$E8,$58,$58
    db $8A,$FE,$09,$7F,$89,$8F,$21,$E3,$09,$F9,$5C,$FC,$16,$FE,$A6,$FE
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$C0,$C0,$C0,$00,$00,$00,$70
    db $00,$00,$00,$00,$00,$00,$C0,$C0,$20,$E0,$20,$E0,$F0,$F0,$88,$F8
    db $00,$02,$00,$00,$0C,$0C,$1E,$1E,$13,$1F,$1D,$1F,$1F,$1F,$1F,$1F
    db $19,$1B,$0C,$0C,$12,$1E,$20,$3E,$20,$3F,$60,$7F,$60,$7F,$60,$7F
    db $6F,$6D,$EF,$EF,$F6,$D6,$F1,$F1,$67,$66,$17,$17,$3B,$BB,$3C,$B4
    db $6F,$6F,$EF,$EF,$F6,$F6,$F1,$F1,$67,$67,$17,$17,$BB,$BB,$BC,$BC
    db $60,$00,$59,$19,$26,$26,$8C,$00,$9E,$0C,$9F,$0F,$0E,$04,$8A,$80
    db $00,$66,$19,$40,$26,$19,$00,$BF,$0C,$B2,$0F,$B0,$04,$3A,$80,$3A
    db $02,$02,$03,$01,$03,$01,$03,$01,$03,$01,$03,$02,$01,$00,$21,$20
    db $02,$01,$01,$02,$01,$02,$01,$02,$01,$02,$02,$01,$00,$01,$20,$1E
    db $1C,$00,$43,$00,$4C,$0C,$2B,$03,$A5,$01,$64,$00,$D9,$00,$F4,$00
    db $00,$FC,$00,$FF,$0C,$F3,$03,$FC,$01,$FE,$00,$FF,$00,$FF,$00,$3F
    db $00,$00,$00,$00,$C0,$00,$21,$00,$93,$81,$CE,$42,$26,$02,$CD,$00
    db $00,$00,$00,$00,$00,$C0,$00,$E1,$81,$72,$42,$BD,$02,$F9,$00,$FB
    db $00,$00,$00,$00,$EF,$00,$FF,$EF,$18,$18,$70,$30,$E0,$20,$80,$00
    db $00,$00,$00,$00,$00,$EF,$EF,$10,$18,$E7,$30,$CF,$20,$DF,$00,$FF
    db $1D,$00,$00,$00,$80,$00,$C0,$80,$60,$40,$30,$20,$31,$20,$37,$30
    db $00,$1D,$00,$00,$00,$80,$80,$40,$40,$A0,$20,$D0,$20,$D3,$30,$C7
    db $A0,$90,$54,$4C,$79,$47,$3F,$00,$09,$09,$48,$7B,$B9,$F9,$FE,$FE
    db $4F,$DF,$A3,$EF,$80,$C7,$40,$40,$36,$3F,$84,$FF,$06,$FF,$01,$FF
    db $83,$80,$99,$98,$88,$88,$91,$71,$E0,$9C,$3C,$23,$37,$A0,$D4,$C0
    db $7C,$FC,$66,$FE,$77,$FF,$0E,$7F,$03,$9F,$C0,$E3,$48,$E8,$2B,$EB
    db $A2,$62,$C1,$31,$73,$0F,$1C,$03,$CF,$C0,$00,$F0,$F0,$0F,$5F,$40
    db $1D,$7F,$0E,$3F,$80,$8F,$E0,$E3,$30,$F0,$0F,$FF,$00,$0F,$A0,$E0
    db $F7,$04,$C7,$00,$EF,$00,$EF,$00,$D7,$00,$EF,$00,$FF,$8F,$F0,$10
    db $04,$B8,$00,$BB,$00,$B7,$00,$B7,$00,$3B,$00,$90,$8F,$00,$10,$0F
    db $FE,$00,$FF,$00,$F9,$00,$F0,$00,$F8,$00,$FC,$00,$FF,$80,$FD,$E0
    db $00,$01,$00,$9C,$00,$3F,$00,$3F,$00,$9F,$00,$5F,$80,$0F,$E0,$07
    db $0D,$00,$81,$00,$E3,$00,$72,$00,$38,$00,$1C,$00,$0D,$00,$06,$00
    db $00,$FF,$00,$7F,$00,$9F,$00,$EF,$00,$F7,$00,$FB,$00,$FB,$00,$FE
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $05,$05,$04,$04,$02,$02,$02,$02,$51,$11,$40,$00,$C2,$00,$98,$18
    db $05,$38,$04,$89,$02,$84,$02,$24,$11,$66,$00,$63,$00,$E3,$18,$E1
    db $70,$F8,$F8,$F8,$F0,$F0,$60,$6C,$4C,$5E,$1E,$9F,$0E,$8F,$84,$C4
    db $04,$FC,$04,$FC,$0C,$FC,$92,$FE,$20,$7E,$20,$BF,$30,$BF,$0B,$CF
    db $0F,$0F,$06,$06,$00,$00,$01,$01,$03,$03,$01,$01,$00,$00,$00,$00
    db $30,$3F,$39,$3F,$1E,$1E,$18,$19,$04,$07,$02,$03,$00,$00,$00,$00
    db $3D,$01,$DA,$02,$05,$04,$21,$01,$43,$01,$41,$00,$D0,$00,$10,$00
    db $01,$BC,$02,$D8,$04,$21,$01,$EC,$01,$DA,$00,$D5,$00,$D4,$00,$1E
    db $3D,$10,$32,$10,$3B,$10,$39,$10,$36,$10,$39,$20,$3E,$00,$01,$00
    db $10,$2F,$10,$2F,$10,$2F,$10,$2F,$10,$2F,$20,$1F,$00,$3F,$00,$01
    db $3C,$00,$CF,$C0,$76,$60,$53,$10,$AB,$00,$31,$00,$D7,$01,$2E,$06
    db $00,$CF,$C0,$37,$60,$9B,$10,$ED,$00,$FD,$00,$FE,$01,$F8,$06,$F1
    db $B5,$00,$49,$00,$D3,$00,$33,$10,$E6,$20,$C4,$C0,$08,$00,$18,$08
    db $00,$FB,$00,$F7,$00,$EF,$10,$CF,$20,$1F,$C0,$3F,$00,$FF,$08,$F7
    db $E0,$00,$80,$00,$10,$00,$0D,$01,$17,$00,$27,$00,$0E,$00,$9F,$00
    db $00,$FF,$00,$FF,$00,$FF,$01,$FE,$00,$FC,$00,$FD,$00,$F9,$00,$F0
    db $56,$10,$CC,$88,$C7,$85,$E7,$04,$F3,$02,$B1,$01,$D8,$00,$6C,$00
    db $10,$EB,$88,$73,$85,$78,$04,$F8,$02,$FC,$01,$FE,$00,$FF,$00,$FF
    db $B8,$38,$FC,$C0,$FF,$00,$FF,$00,$8F,$00,$CF,$00,$C6,$80,$06,$00
    db $38,$C7,$C0,$03,$00,$0C,$00,$77,$00,$F7,$00,$72,$80,$39,$00,$F9
    db $DA,$D0,$BB,$B1,$EB,$E2,$7B,$76,$3B,$26,$F7,$EC,$3E,$00,$FC,$D0
    db $25,$F5,$44,$F5,$14,$F6,$80,$F6,$C0,$E6,$00,$EC,$C1,$C1,$03,$D3
    db $70,$E8,$73,$DB,$ED,$B1,$1F,$E0,$F7,$00,$C7,$00,$0F,$00,$0D,$02
    db $07,$EF,$04,$DF,$02,$B3,$00,$E0,$08,$08,$38,$38,$F0,$F0,$F0,$F2
    db $60,$20,$E0,$20,$A6,$00,$FF,$07,$E8,$08,$F0,$00,$F8,$00,$FF,$00
    db $20,$9F,$20,$1F,$00,$7F,$07,$78,$08,$77,$00,$7F,$00,$3F,$00,$3F
    db $1E,$18,$07,$04,$23,$23,$18,$10,$1C,$10,$3E,$20,$BF,$20,$3F,$20
    db $18,$E3,$04,$F9,$23,$DC,$10,$E7,$10,$E7,$20,$C7,$20,$CF,$20,$CF
    db $84,$00,$C2,$00,$C1,$00,$F1,$C0,$08,$00,$08,$00,$00,$00,$C5,$00
    db $00,$FC,$00,$FE,$00,$FF,$C0,$3F,$00,$FF,$00,$FF,$00,$FF,$00,$FF
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $48,$48,$DF,$4F,$9C,$8C,$08,$08,$34,$00,$F8,$A0,$F0,$70,$78,$18
    db $48,$30,$4F,$B0,$8C,$70,$08,$E0,$00,$F4,$A0,$58,$70,$80,$18,$63
    db $A0,$20,$80,$00,$A0,$20,$F1,$71,$C1,$01,$7F,$02,$01,$00,$00,$00
    db $20,$C0,$00,$C0,$20,$C0,$71,$80,$01,$C0,$02,$7D,$00,$01,$00,$1E
    db $36,$30,$0F,$0E,$C1,$C1,$CC,$C0,$2E,$2E,$6C,$6C,$CD,$CD,$1D,$09
    db $30,$C7,$0E,$31,$C1,$1E,$C0,$0F,$2E,$80,$6C,$00,$CD,$20,$09,$36
    db $78,$40,$9E,$18,$C1,$80,$7E,$7E,$9F,$81,$BE,$9A,$BE,$BA,$9B,$9B
    db $40,$B8,$18,$E6,$80,$7F,$7E,$01,$81,$3E,$9A,$24,$BA,$04,$9B,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$07,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$07
    db $B9,$08,$7A,$10,$74,$20,$79,$20,$F3,$41,$E4,$00,$C0,$00,$82,$80
    db $08,$E7,$10,$4F,$20,$5F,$20,$5E,$41,$BC,$00,$FB,$00,$FF,$80,$7F
    db $31,$10,$65,$20,$CA,$40,$8A,$80,$16,$00,$25,$00,$2F,$00,$5D,$10
    db $10,$EF,$20,$DF,$40,$3F,$80,$7F,$00,$FF,$00,$FF,$00,$FF,$10,$EF
    db $DF,$C4,$BD,$89,$BC,$98,$77,$13,$6F,$2B,$D3,$11,$87,$05,$C5,$04
    db $20,$E4,$42,$CB,$43,$DB,$88,$9B,$90,$BB,$2C,$3D,$78,$7D,$3A,$3E
    db $B4,$00,$F7,$00,$5B,$00,$EC,$00,$FB,$00,$7F,$00,$3F,$00,$7F,$00
    db $00,$7F,$00,$3F,$00,$BF,$00,$1F,$00,$07,$00,$80,$00,$E0,$00,$FF
    db $04,$00,$0D,$00,$EB,$00,$97,$00,$7F,$00,$DF,$00,$FE,$00,$FC,$00
    db $00,$FB,$00,$F3,$00,$F6,$00,$EC,$00,$8D,$00,$3B,$00,$F3,$00,$CF
    db $FF,$27,$FF,$2F,$BD,$EF,$BB,$C4,$37,$C8,$77,$88,$6F,$90,$FE,$01
    db $27,$27,$2F,$2F,$EF,$EF,$C4,$C4,$C8,$C8,$88,$88,$90,$90,$11,$11
    db $DF,$E0,$DE,$E1,$EF,$90,$FF,$00,$DD,$23,$FE,$81,$6F,$91,$FE,$03
    db $E1,$E1,$E1,$E1,$90,$90,$08,$08,$27,$27,$91,$91,$91,$91,$13,$13
    db $E5,$00,$E9,$00,$49,$00,$48,$00,$C8,$00,$89,$00,$99,$00,$BC,$00
    db $00,$3F,$00,$3E,$00,$BE,$00,$BF,$00,$BF,$00,$FF,$00,$FF,$00,$FF
    db $3C,$20,$63,$20,$50,$10,$20,$00,$90,$00,$C0,$00,$CE,$0E,$1E,$1E
    db $20,$DF,$20,$C3,$10,$E0,$00,$D0,$00,$68,$00,$B1,$0E,$C0,$1E,$80
    db $FD,$00,$3A,$00,$C4,$00,$38,$00,$00,$00,$00,$00,$38,$38,$7C,$7C
    db $00,$FF,$00,$FE,$00,$FC,$00,$38,$00,$00,$00,$80,$38,$00,$7C,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$1C,$00,$01,$01,$0B,$02,$06,$00,$01,$00,$00,$00,$00,$00
    db $00,$07,$00,$1F,$01,$0E,$02,$0D,$00,$07,$00,$01,$00,$00,$00,$00
    db $1C,$1C,$E0,$E0,$1F,$00,$E0,$00,$0F,$00,$F0,$00,$00,$00,$00,$00
    db $1C,$E3,$E0,$00,$00,$1F,$00,$FF,$00,$FF,$00,$F0,$00,$00,$00,$00
    db $09,$09,$00,$00,$00,$00,$F8,$00,$07,$00,$00,$00,$00,$00,$00,$00
    db $09,$C0,$00,$F6,$00,$3F,$00,$FF,$00,$07,$00,$00,$00,$00,$00,$00
    db $D3,$93,$11,$11,$00,$00,$0E,$0E,$18,$08,$E0,$00,$00,$00,$00,$00
    db $93,$40,$11,$00,$00,$E0,$0E,$F0,$08,$F0,$00,$E0,$00,$00,$00,$00
    db $1F,$07,$3C,$10,$7C,$18,$FF,$7C,$C7,$C4,$BF,$81,$C1,$01,$01,$00
    db $07,$18,$10,$23,$18,$63,$7C,$83,$C4,$38,$81,$7E,$01,$C0,$00,$01
    db $64,$00,$3C,$04,$F9,$18,$F0,$60,$F0,$F0,$87,$80,$70,$00,$80,$00
    db $00,$FF,$04,$FB,$18,$87,$60,$0F,$F0,$07,$80,$77,$00,$F0,$00,$80
    db $1D,$10,$0B,$08,$87,$03,$C7,$03,$CF,$07,$F9,$01,$06,$00,$01,$00
    db $10,$EE,$08,$F4,$03,$F8,$03,$F8,$07,$F0,$01,$FE,$00,$07,$00,$01
    db $E1,$C0,$F0,$E0,$B8,$30,$86,$00,$00,$80,$00,$C0,$80,$C0,$00,$00
    db $1E,$DE,$0F,$EF,$47,$77,$79,$79,$0E,$8E,$20,$E0,$20,$E0,$C0,$C0
    db $81,$00,$FF,$00,$7C,$00,$01,$01,$07,$07,$00,$00,$00,$00,$00,$00
    db $7E,$7E,$00,$00,$83,$83,$FE,$FF,$78,$7F,$0F,$0F,$00,$00,$00,$00
    db $F2,$02,$99,$00,$FE,$30,$7F,$0F,$80,$80,$00,$00,$00,$00,$00,$00
    db $0D,$0F,$66,$66,$01,$31,$80,$8F,$7F,$FF,$80,$80,$00,$00,$00,$00
    db $EE,$00,$F7,$00,$FC,$00,$03,$00,$FC,$00,$00,$00,$00,$00,$00,$00
    db $00,$11,$00,$0F,$00,$FF,$00,$FF,$00,$FC,$00,$00,$00,$00,$00,$00
    db $F9,$00,$C6,$00,$38,$00,$C0,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$3F,$00,$FE,$00,$F8,$00,$C0,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$0C,$00,$02,$00,$00,$00,$00,$00,$08
    db $10,$10,$3C,$3C,$7E,$7E,$72,$7E,$FD,$FF,$FF,$FF,$FF,$FF,$F7,$FF
    db $E3,$08,$41,$14,$00,$A2,$00,$7D,$BC,$42,$FE,$01,$4C,$B3,$00,$7E
    db $FF,$00,$F7,$00,$E3,$00,$7D,$00,$FE,$00,$FF,$00,$FF,$00,$7E,$00
MetroidQueen_Tiles_End:

assert MetroidQueen_Tiles_End-MetroidQueen_Tiles == $0C00

; M2 tiles $F0/$F1 form the Queen's blob. They are vertically compacted to
; 16x8 so the two-tile projectile fits the last twelve bytes of bank $8D's
; spritemap space while retaining the original EJRTQ colours and silhouette.
MetroidQueen_SpitTiles:
; SMEDIT_METROID_QUEEN_SPIT_TILES
    db $00,$02,$00,$EF,$00,$FF,$00,$7F,$00,$FF,$00,$7F,$00,$FF,$00,$CE
    db $00,$02,$6F,$CE,$FF,$4C,$75,$1B,$FF,$77,$7E,$33,$FF,$E7,$4A,$84
    db $00,$40,$00,$F7,$00,$FF,$00,$FF,$00,$FF,$00,$FE,$00,$FF,$00,$63
    db $00,$40,$F6,$63,$FF,$22,$F7,$EE,$FD,$EE,$7E,$D8,$FF,$B7,$42,$21
MetroidQueen_SpitTiles_End:

assert MetroidQueen_SpitTiles_End-MetroidQueen_Tiles == $0C40
warnpc $B60000

; Long-call seam used by the bank-$B8 state helpers. Keeping this wrapper at a
; fixed trailing address avoids moving the already-verified bank-$B5 AI.
org $B5FFE0
MetroidQueen_QueueHeadFrame_Long:
    JSR.W MetroidQueen_QueueHeadFrame
    RTL
warnpc $B60000

; The native projectile engine requires its header, init, pre-instruction, and
; instruction list to share bank $86. This bank has $B5A bytes of documented
; free space, so the module remains self-contained and independently toggled.
org Freespace_Bank86_F4A6

EnemyProjectile_MetroidQueenSpit:
    %EnemyProjectile(\
    %initAI(InitAI_EnemyProjectile_MetroidQueenSpit),
    %preInst(PreInstruction_EnemyProjectile_MetroidQueenSpit),
    %instList(InstList_EnemyProjectile_MetroidQueenSpit),
    %radius(8, 4),
    %properties($1060),
    %hitList(0),
    %shotList(InstList_EnemyProjectile_Delete))

InstList_EnemyProjectile_MetroidQueenSpit:
    dw $7FFF,MetroidQueen_SpitSpritemap
    dw Instruction_EnemyProjectile_Sleep

; A = 0/1/2 selects M2's Samus, Samus-16, and Samus+16 initial targets.
; Afterwards every blob independently corrects toward current Samus.
InitAI_EnemyProjectile_MetroidQueenSpit:
    PHX
    LDX.W EnemyIndex
    LDA.W Enemy.XPosition,X
    CLC
    ADC.W #$0038
    STA.W EnemyProjectile_XPositions,Y
    LDA.W Enemy.YPosition,X
    SEC
    SBC.W #$0004
    STA.W EnemyProjectile_YPositions,Y
    TYX
    LDA.W EnemyProjectile_InitParam0
    CMP.W #$0001
    BEQ .targetUpperLeft
    CMP.W #$0002
    BEQ .targetLowerRight
    LDA.W SamusXPosition
    BRA .setTargetX
.targetUpperLeft:
    LDA.W SamusXPosition
    SEC
    SBC.W #$0010
    BRA .setTargetX
.targetLowerRight:
    LDA.W SamusXPosition
    CLC
    ADC.W #$0010
.setTargetX:
    SEC
    SBC.W EnemyProjectile_XPositions,X
    STA.B DP_Temp12
    LDA.W EnemyProjectile_InitParam0
    CMP.W #$0001
    BEQ .targetUpperY
    CMP.W #$0002
    BEQ .targetLowerY
    LDA.W SamusYPosition
    BRA .setTargetY
.targetUpperY:
    LDA.W SamusYPosition
    SEC
    SBC.W #$0010
    BRA .setTargetY
.targetLowerY:
    LDA.W SamusYPosition
    CLC
    ADC.W #$0010
.setTargetY:
    SEC
    SBC.W EnemyProjectile_YPositions,X
    STA.B DP_Temp14
    JSL.L CalculateAngleOf_12_14_Offset
    JSR.W MetroidQueenSpit_SetVelocityFromAngle
    LDA.W #$0E10
    STA.W EnemyProjectile_Timers,X
    PLX
    RTS

PreInstruction_EnemyProjectile_MetroidQueenSpit:
    JSR.W Move_EnemyProjectile_AccordingToAngleAndSpeed
    JSR.W MetroidQueenSpit_IsWithinScreenMargin
    BCC .delete
    LDA.W EnemyProjectile_Timers,X
    CMP.W #$FFFF
    BEQ .return
    AND.W #$00FF
    BEQ .retarget
    DEC.W EnemyProjectile_Timers,X
.return:
    RTS
.retarget:
    LDA.W EnemyProjectile_Timers,X
    AND.W #$FF00
    BEQ .coast
    SEC
    SBC.W #$0100
    ORA.W #$0003
    STA.W EnemyProjectile_Timers,X
    JSL.L CalculateAngleOfSamusFromEnemyProjectile
    JSR.W MetroidQueenSpit_SetVelocityFromAngle
    RTS
.coast:
    LDA.W #$FFFF
    STA.W EnemyProjectile_Timers,X
    RTS
.delete:
    STZ.W EnemyProjectile_ID,X
    RTS

; M2 keeps spent homing blobs alive until their screen coordinate reaches its
; off-screen boundary. Use the SNES viewport plus a 16-pixel sprite margin so
; they do not vanish in the middle of a large room or linger after exiting it.
MetroidQueenSpit_IsWithinScreenMargin:
    LDA.W EnemyProjectile_XPositions,X
    SEC
    SBC.W Layer1XPosition
    CLC
    ADC.W #$0010
    CMP.W #$0120
    BCS .outside
    LDA.W EnemyProjectile_YPositions,X
    SEC
    SBC.W Layer1YPosition
    CLC
    ADC.W #$0010
    CMP.W #$0100
    BCS .outside
    SEC
    RTS
.outside:
    CLC
    RTS

MetroidQueenSpit_SetVelocityFromAngle:
    EOR.W #$FFFF
    INC
    CLC
    ADC.W #$0040
    AND.W #$00FF
    STA.L EnemyProjectileAngles,X
    STA.B DP_Temp12
    LDA.W #$0002
    STA.B DP_Temp14
    JSL.L Do_Some_Math_With_Sine_Cosine_Terrible_Label_Name
    LDA.B DP_Temp16
    STA.W EnemyProjectile_XVelocity,X
    LDA.B DP_Temp18
    STA.W EnemyProjectile_Var0,X
    LDA.B DP_Temp1A
    STA.W EnemyProjectile_YVelocity,X
    LDA.B DP_Temp1C
    STA.W EnemyProjectile_Var1,X
    RTS

warnpc $870000

; Enemy-projectile drawing fixes DB to $8D. The final fifteen free bytes hold
; this exact two-object spritemap (twelve bytes).
org Freespace_Bank8D_FFF1
MetroidQueen_SpitSpritemap:
    dw $0002
    %spritemapEntry(0, $1F8, $FC, 0, 0, 3, 0, $160)
    %spritemapEntry(0, $000, $FC, 0, 0, 3, 0, $161)
warnpc $8E0000

; Bank $B8 is empty in retail Super Metroid. Extended phase logic lives here
; so the original bank-$B5 render/AI seam and its tested addresses stay fixed.
org Freespace_BankB8_8000

MetroidQueen_HandleExtendedOrInvalidState:
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_SpitOpen
    BNE +
    JMP.W MetroidQueen_SpitOpenAI
+
    CMP.W #!MetroidQueen_State_SpitWait
    BNE +
    JMP.W MetroidQueen_SpitWaitAI
+
    CMP.W #!MetroidQueen_State_Stunned
    BNE +
    JMP.W MetroidQueen_StunnedAI
+
    CMP.W #!MetroidQueen_State_CapturePull
    BNE +
    JMP.W MetroidQueen_CapturePullAI
+
    CMP.W #!MetroidQueen_State_CaptureRetract
    BNE +
    JMP.W MetroidQueen_CaptureRetractAI
+
    CMP.W #!MetroidQueen_State_MouthHeld
    BNE +
    JMP.W MetroidQueen_MouthHeldAI
+
    CMP.W #!MetroidQueen_State_Swallow
    BNE +
    JMP.W MetroidQueen_SwallowAI
+
    CMP.W #!MetroidQueen_State_StomachHeld
    BNE +
    JMP.W MetroidQueen_StomachHeldAI
+
    CMP.W #!MetroidQueen_State_MouthEject
    BNE +
    JMP.W MetroidQueen_MouthEjectAI
+
    CMP.W #!MetroidQueen_State_VomitExtend
    BNE +
    JMP.W MetroidQueen_VomitExtendAI
+
    CMP.W #!MetroidQueen_State_VomitHold
    BNE +
    JMP.W MetroidQueen_VomitHoldAI
+
    CMP.W #!MetroidQueen_State_VomitRetract
    BNE +
    JMP.W MetroidQueen_VomitRetractAI
+
    STZ.W Enemy.var0,X
    STZ.W Enemy.var4,X
    JSR.W MetroidQueen_ResetIdleTimer
    RTL

; The Queen advances and retreats one pixel per frame. Sound only at the three
; 16-pixel gait boundaries in either direction, alternating the two restrained
; native landing thuds. Distance zero is excluded so arriving home and starting
; the spit sequence do not stack a fourth footstep into the launch Foley.
MetroidQueen_PlayMovementFootstep:
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_Advance
    BEQ .advance
    LDA.W Enemy.XPosition,X
    SEC
    SBC.W Enemy.var2,X
    BRA .test
.advance:
    LDA.W Enemy.var1,X
.test:
    BEQ .return
    BIT.W #$000F
    BNE .return
    BIT.W #$0010
    BEQ .soft
    LDA.W #!MetroidQueen_Sound_FootstepHard
    BRA .queue
.soft:
    LDA.W #!MetroidQueen_Sound_FootstepSoft
.queue:
    JSL.L QueueSound_Lib3_Max3
.return:
    RTL

MetroidQueen_BeginSpit:
    LDA.W #!MetroidQueen_State_SpitOpen
    STA.W Enemy.var0,X
    LDA.W #$0020
    STA.W Enemy.var1,X
    STZ.W Enemy.var4,X
    LDY.W #MetroidQueen_HeadFrameB_Uploads
    JSL.L MetroidQueen_QueueHeadFrame_Long
    LDA.W #$0000
    LDY.W #EnemyProjectile_MetroidQueenSpit
    JSL.L SpawnEnemyProjectileY_ParameterA_XGraphics
    LDA.W #$0001
    LDY.W #EnemyProjectile_MetroidQueenSpit
    JSL.L SpawnEnemyProjectileY_ParameterA_XGraphics
    LDA.W #$0002
    LDY.W #EnemyProjectile_MetroidQueenSpit
    JSL.L SpawnEnemyProjectileY_ParameterA_XGraphics
    ; Native acid-launch Foley gives the three blobs a wet attack transient;
    ; the independent Queen roar underneath it is stable in every music bank.
    LDA.W #!MetroidQueen_Sound_Spit
    JSL.L QueueSound_Lib2_Max6
    JSR.W MetroidQueen_PlayHealthCry
    RTL

MetroidQueen_SpitOpenAI:
    LDA.W Enemy.var1,X
    BEQ .closeMouth
    DEC.W Enemy.var1,X
    BNE .return
.closeMouth:
    LDA.W #!MetroidQueen_State_SpitWait
    STA.W Enemy.var0,X
    LDY.W #MetroidQueen_HeadFrameA_Uploads
    JSL.L MetroidQueen_QueueHeadFrame_Long
.return:
    RTL

MetroidQueen_SpitWaitAI:
    LDY.W #$0022
.findProjectile:
    LDA.W EnemyProjectile_ID,Y
    CMP.W #EnemyProjectile_MetroidQueenSpit
    BEQ .return
    DEY
    DEY
    BPL .findProjectile
    STZ.W Enemy.var0,X
    JSR.W MetroidQueen_ResetIdleTimer
.return:
    RTL

MetroidQueen_ResetIdleTimer:
    PHX
    LDA.W Enemy.var5,X
    ASL
    TAX
    LDA.L MetroidQueen_IdleFramesByAggression,X
    PLX
    STA.W Enemy.var1,X
    RTS

MetroidQueen_PlayHealthCry:
    ; Compare live health rather than the cached aggression tier so the very
    ; hit that crosses the threshold immediately gets the sharper cry.
    LDA.W Enemy.health,X
    CMP.W #!MetroidQueen_DesperateHealth
    BCC .hurt
    LDA.W #!MetroidQueen_Sound_NormalRoar
    JSL.L QueueSound_Lib2_Max6
    RTS
.hurt:
    LDA.W #!MetroidQueen_Sound_HurtRoar
    JSL.L QueueSound_Lib3_Max3
    RTS

; The Queen's native header necessarily owns a broad body rectangle. Once the
; mouth is stunned, that rectangle must stop inflicting damage/knockback or it
; can repel Morph Ball Samus before the moving-mouth test gets a fair frame.
; Keep contact harmless through every locked capture and ejection state.
MetroidQueen_TouchAIExtended:
    LDX.W EnemyIndex
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_Stunned
    BCC .normal
    CMP.W #!MetroidQueen_State_VomitRetract+1
    BCS .normal
    RTL
.normal:
    JSL.L Common_NormalEnemyTouchAI
    RTL

; The independently rendered articulated head lies outside the native body
; rectangle during a strike. Give its visible 48x40 area a matching contact
; box, while keeping the stunned/captured sequence harmless so Morph Ball can
; enter and remain in the jaw. Native invincibility prevents duplicate body and
; head damage on the same frame.
MetroidQueen_CheckHeadContact:
    LDX.W EnemyIndex
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_Stunned
    BCS .return
    LDA.W SamusInvincibilityTimer
    BNE .return
    JSR.W MetroidQueen_CalculateHeadWorldOrigin
    LDA.B DP_Temp14
    SEC
    SBC.W SamusXRadius
    STA.B DP_Temp24
    LDA.W SamusXPosition
    CMP.B DP_Temp24
    BCC .return
    LDA.B DP_Temp14
    CLC
    ADC.W #$0030
    ADC.W SamusXRadius
    STA.B DP_Temp24
    CMP.W SamusXPosition
    BCC .return
    LDA.B DP_Temp12
    SEC
    SBC.W SamusYRadius
    STA.B DP_Temp24
    LDA.W SamusYPosition
    CMP.B DP_Temp24
    BCC .return
    LDA.B DP_Temp12
    CLC
    ADC.W #$0028
    ADC.W SamusYRadius
    STA.B DP_Temp24
    CMP.W SamusYPosition
    BCC .return
    JSL.L Common_NormalEnemyTouchAI
.return:
    RTL

MetroidQueen_ShotAIExtended:
    LDX.W EnemyIndex
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_MouthHeld
    BEQ .mouthBomb
    CMP.W #!MetroidQueen_State_StomachHeld
    BEQ .stomachBomb
.normal:
    JSL.L Common_NormalEnemyShotAI
    LDX.W EnemyIndex
    LDA.W Enemy.health,X
    BEQ .return
    JSR.W MetroidQueen_PlayHealthCry
.return:
    RTL
.mouthBomb:
    JSR.W MetroidQueen_ClaimExplodedCapturedBomb
    BCC .normal
    JSR.W MetroidQueen_HandleMouthBombHit
    RTL
.stomachBomb:
    JSR.W MetroidQueen_ClaimExplodedCapturedBomb
    BCC .normal
    JSR.W MetroidQueen_HandleStomachBombHit
    RTL

; Native enemy collision invokes the shot callback only when a bomb's fuse has
; reached zero. Reclassify that initialized explosion so it is not collided a
; second time, and clear the engine's eager deletion bit so the animation can
; finish visibly while the Queen begins her reaction.
MetroidQueen_ClaimExplodedCapturedBomb:
    LDA.W CollisionIndex
    ASL
    TAY
    LDA.W SamusProjectile_Types,Y
    AND.W #$FF00
    CMP.W #$0500
    BNE .notBomb
    LDA.W SamusProjectile_BombTimers-$A,Y
    BNE .notBomb
    LDA.W SamusProjectile_Types,Y
    AND.W #$00FF
    ORA.W #$0600
    STA.W SamusProjectile_Types,Y
    LDA.W SamusProjectile_Directions,Y
    AND.W #$FF0F
    STA.W SamusProjectile_Directions,Y
    SEC
    RTS
.notBomb:
    CLC
    RTS

; Scan Samus's five ordinary projectile slots against the independently moving
; mouth. Native enemy collision only knows the Queen's broad body rectangle,
; so keeping this local to her AI is what makes the mechanic follow every neck
; path without installing a global engine hook. Normal and super missiles are
; accepted; beams and bombs are ignored here.
MetroidQueen_CheckOpenMouthMissile:
    LDX.W EnemyIndex
    JSR.W MetroidQueen_CalculateOpenMouthPosition
    LDY.W #$0008
.loop:
    LDA.W SamusProjectile_Types,Y
    AND.W #$0F00
    CMP.W #$0100
    BEQ .testPosition
    CMP.W #$0200
    BNE .next
.testPosition:
    LDA.B DP_Temp14
    SEC
    SBC.W #$0020
    STA.B DP_Temp24
    LDA.W SamusProjectile_XPositions,Y
    SEC
    SBC.B DP_Temp24
    CMP.W #$0040
    BCS .next
    LDA.B DP_Temp12
    SEC
    SBC.W #$0014
    STA.B DP_Temp24
    LDA.W SamusProjectile_YPositions,Y
    SEC
    SBC.B DP_Temp24
    CMP.W #$0028
    BCS .next

    PHX
    TYX
    JSL.L Clear_Projectile
    PLX
    LDA.W #!MetroidQueen_State_Stunned
    STA.W Enemy.var0,X
    LDA.W #!MetroidQueen_StunFrames
    STA.W Enemy.var1,X
    LDA.W #$0008
    STA.W Enemy.flashTimer,X
    LDA.W #!MetroidQueen_MissileDamage
    JSR.W MetroidQueen_HurtByAmount
    BCS .killed
    JSR.W MetroidQueen_PlayHealthCry
    SEC
    RTL
.killed:
    LDA.W #$0004
    JSL.L EnemyDeath
    SEC
    RTL
.next:
    DEY
    DEY
    BPL .loop
    CLC
    RTL

; The paralysis window freezes both the neck cursor and its hold timer. M2's
; original $60-frame window is retained: long enough to roll into the jaw, but
; short enough that a missed capture resumes the interrupted lunge promptly.
; Morph/Spring Ball contact with the stunned mouth begins capture; otherwise the
; interrupted lunge resumes when the window expires. Hold Select during the
; stun to display the mouth actor centre and the ball-centre catch boundary.
MetroidQueen_StunnedAI:
    JSR.W MetroidQueen_CheckMorphAtStunnedMouth
    BCS .return
    LDA.W Enemy.var1,X
    BEQ .resume
    DEC.W Enemy.var1,X
    BNE .return
.resume:
    LDA.W #!MetroidQueen_State_AttackOpen
    STA.W Enemy.var0,X
    PHX
    LDA.W Enemy.var5,X
    ASL
    TAX
    LDA.L MetroidQueen_AttackOpenFramesByAggression,X
    PLX
    STA.W Enemy.var1,X
.return:
    RTL

MetroidQueen_CheckMorphAtStunnedMouth:
    ; Super Metroid's morph-transition poses ($37/$38) are already physically
    ; ball-sized, but report movement type $0F until the animation completes.
    ; Explicitly accept those poses and the standard Morph/Spring movement
    ; types. The radius fallback keeps custom ball poses compatible.
    LDA.W MovementType
    AND.W #$00FF
    CMP.W #$0004
    BEQ .testOverlap
    CMP.W #$0008
    BEQ .testOverlap
    CMP.W #$0011
    BEQ .testOverlap
    CMP.W #$0012
    BEQ .testOverlap
    CMP.W #$0013
    BEQ .testOverlap
    LDA.W Pose
    CMP.W #$0037
    BEQ .testOverlap
    CMP.W #$0038
    BEQ .testOverlap
.checkRadius:
    LDA.W SamusYRadius
    CMP.W #$0008
    BCS .noCapture
.testOverlap:
    ; M2's $15,$12 mouth coordinate is the top-left origin of an asymmetric
    ; actor, not its centre. Its native hitbox extends X 0..18 and Y 0..33,
    ; placing the catch area forward and below the head where the open jaw is.
    ; Expand those edges by Samus's physical ball radii for rectangle overlap.
    JSR.W MetroidQueen_CalculateStunnedMouthActorOrigin
    JSL.L MetroidQueen_MouthPositionProbe
    LDA.B DP_Temp14
    SEC
    SBC.W SamusXRadius
    STA.B DP_Temp24
    LDA.W SamusXPosition
    CMP.B DP_Temp24
    BCC .noCapture
    LDA.B DP_Temp14
    CLC
    ADC.W #$0012
    ADC.W SamusXRadius
    STA.B DP_Temp24
    CMP.W SamusXPosition
    BCC .noCapture
.xOverlap:
    LDA.B DP_Temp12
    SEC
    SBC.W SamusYRadius
    STA.B DP_Temp24
    LDA.W SamusYPosition
    CMP.B DP_Temp24
    BCC .noCapture
    LDA.B DP_Temp12
    CLC
    ADC.W #$0021
    ADC.W SamusYRadius
    STA.B DP_Temp24
    CMP.W SamusYPosition
    BCC .noCapture
.capture:
    LDA.W #$0000
    JSL.L Run_Samus_Command
    LDX.W EnemyIndex
    ; Contact means ownership immediately: centre the ball in the mouth, close
    ; the jaw, and retract with Samus attached instead of using a proximity pull.
    LDA.W #!MetroidQueen_State_CaptureRetract
    STA.W Enemy.var0,X
    STZ.W Enemy.var1,X
    LDY.W #MetroidQueen_HeadFrameA_Uploads
    JSL.L MetroidQueen_QueueHeadFrame_Long
    LDX.W EnemyIndex
    JSR.W MetroidQueen_PinSamusToMouth
    ; One wet bite at ownership transfer; no per-frame capture noise.
    LDA.W #!MetroidQueen_Sound_Bite
    JSL.L QueueSound_Lib2_Max6
    SEC
    RTS
.noCapture:
    CLC
    RTS

MetroidQueen_CapturePullAI:
    JSR.W MetroidQueen_ApplyStomachAcid
    JSR.W MetroidQueen_CalculateCapturedMouthPosition
    JSR.W MetroidQueen_MoveSamusTowardTarget
    BCC .return
    LDA.W #!MetroidQueen_State_CaptureRetract
    STA.W Enemy.var0,X
    LDY.W #MetroidQueen_HeadFrameA_Uploads
    JSL.L MetroidQueen_QueueHeadFrame_Long
.return:
    RTL

MetroidQueen_CaptureRetractAI:
    JSR.W MetroidQueen_PinSamusToMouth
    JSL.L MetroidQueen_RetractNeck
    BCC .return
    LDX.W EnemyIndex
    LDA.W #!MetroidQueen_State_MouthHeld
    STA.W Enemy.var0,X
    STZ.W Enemy.var1,X
    JSR.W MetroidQueen_PrepareCapturedMorphForBombs
    JSR.W MetroidQueen_EnableCapturedBombInput
.return:
    RTL

MetroidQueen_MouthHeldAI:
    JSR.W MetroidQueen_PinSamusToMouth
    JSR.W MetroidQueen_ApplyStomachAcid
    ; Held input is intentional. A player already holding left during the bite
    ; should continue into the stomach as soon as jaw retraction completes.
    LDA.B DP_Controller1Input
    BIT.W #$0200
    BEQ .return
    JSR.W MetroidQueen_LockSamus
    LDA.W #!MetroidQueen_State_Swallow
    STA.W Enemy.var0,X
    STZ.W Enemy.var1,X
.return:
    RTL

MetroidQueen_HandleMouthBombHit:
    LDA.W #!MetroidQueen_MouthBombDamage
    JSR.W MetroidQueen_HurtByAmount
    BCS .killed
    LDA.W #$0010
    STA.W Enemy.flashTimer,X
    JSR.W MetroidQueen_LockSamus
    LDA.W #!MetroidQueen_State_MouthEject
    STA.W Enemy.var0,X
    LDA.W #$0018
    STA.W Enemy.var1,X
    LDY.W #MetroidQueen_HeadFrameB_Uploads
    JSL.L MetroidQueen_QueueHeadFrame_Long
    JSR.W MetroidQueen_PlayHealthCry
    RTS
.killed:
    JSR.W MetroidQueen_KillWhileCaptured
    RTS

MetroidQueen_SwallowAI:
    JSR.W MetroidQueen_ApplyStomachAcid
    JSR.W MetroidQueen_CalculateStomachPosition
    JSR.W MetroidQueen_MoveSamusTowardTarget
    BCC .return
    LDA.W #!MetroidQueen_State_StomachHeld
    STA.W Enemy.var0,X
    JSR.W MetroidQueen_HideSamusAndEnableBombInput
.return:
    RTL

MetroidQueen_StomachHeldAI:
    JSR.W MetroidQueen_CalculateStomachPosition
    JSR.W MetroidQueen_SetSamusToTarget
    JSR.W MetroidQueen_ApplyStomachAcid
    RTL

MetroidQueen_HandleStomachBombHit:
    LDA.W #!MetroidQueen_StomachBombDamage
    JSR.W MetroidQueen_HurtByAmount
    BCS .killed
    LDA.W #$0010
    STA.W Enemy.flashTimer,X
    JSR.W MetroidQueen_BeginVomit
    RTS
.killed:
    JSR.W MetroidQueen_KillWhileCaptured
    RTS

MetroidQueen_MouthEjectAI:
    JSR.W MetroidQueen_ApplyStomachAcid
    INC.W SamusXPosition
    INC.W SamusXPosition
    LDA.W Enemy.var1,X
    BIT.W #$0001
    BEQ +
    DEC.W SamusYPosition
+
    JSR.W MetroidQueen_ZeroSamusMotion
    DEC.W Enemy.var1,X
    BNE .return
    LDY.W #MetroidQueen_HeadFrameA_Uploads
    JSL.L MetroidQueen_QueueHeadFrame_Long
    JSR.W MetroidQueen_UnlockSamus
    LDX.W EnemyIndex
    STZ.W Enemy.init0,X
    LDA.W #!MetroidQueen_State_Retreat
    STA.W Enemy.var0,X
.return:
    RTL

MetroidQueen_BeginVomit:
    JSR.W MetroidQueen_RestoreAndLockSamus
    LDX.W EnemyIndex
    LDA.W #!MetroidQueen_VomitPattern
    STA.W Enemy.init0,X
    LDA.W #!MetroidQueen_State_VomitExtend
    STA.W Enemy.var0,X
    STZ.W Enemy.var1,X
    LDY.W #MetroidQueen_HeadFrameC_Uploads
    JSL.L MetroidQueen_QueueHeadFrame_Long
    JSR.W MetroidQueen_CalculateCapturedMouthPosition
    JSR.W MetroidQueen_SetSamusToTarget
    JSR.W MetroidQueen_PlayHealthCry
    RTS

MetroidQueen_VomitExtendAI:
    JSR.W MetroidQueen_PinSamusToMouth
    JSL.L MetroidQueen_AdvanceNeck
    BCC .return
    LDX.W EnemyIndex
    LDA.W #!MetroidQueen_State_VomitHold
    STA.W Enemy.var0,X
    LDA.W #!MetroidQueen_VomitHoldFrames
    STA.W Enemy.var1,X
.return:
    RTL

MetroidQueen_VomitHoldAI:
    ; M2 holds this state for $50 frames, but Samus's movement ends earlier.
    ; This port has already carried her from the stomach into the extended
    ; mouth, so use a short 48-pixel up/level/down release rather than applying
    ; M2's entire stomach-to-screen path a second time. The Queen keeps holding
    ; the neck pose after Samus regains control.
    LDA.W Enemy.var1,X
    CMP.W #!MetroidQueen_VomitEjectStopTimer
    BEQ .countdown
    BCC .countdown
    INC.W SamusXPosition
    INC.W SamusXPosition
    CMP.W #$0049
    BCS .moveUp
    CMP.W #$0041
    BCS .zeroMotion
    INC.W SamusYPosition
    BRA .zeroMotion
.moveUp:
    DEC.W SamusYPosition
    DEC.W SamusYPosition
.zeroMotion:
    JSR.W MetroidQueen_ZeroSamusMotion
.countdown:
    DEC.W Enemy.var1,X
    BEQ .beginRetract
    LDA.W Enemy.var1,X
    CMP.W #!MetroidQueen_VomitEjectStopTimer
    BNE .return
    JSR.W MetroidQueen_UnlockSamus
    RTL
.beginRetract:
    LDX.W EnemyIndex
    LDA.W #!MetroidQueen_State_VomitRetract
    STA.W Enemy.var0,X
.return:
    RTL

MetroidQueen_VomitRetractAI:
    JSL.L MetroidQueen_RetractNeck
    BCC .return
    LDX.W EnemyIndex
    LDY.W #MetroidQueen_HeadFrameA_Uploads
    JSL.L MetroidQueen_QueueHeadFrame_Long
    STZ.W Enemy.init0,X
    LDA.W #!MetroidQueen_State_Retreat
    STA.W Enemy.var0,X
.return:
    RTL

; Return the current head origin in world coordinates. The up-attack lift is
; applied only while an open/up pose is actually being displayed; M2 lowers
; that head by $10 again before retracting with Samus in the closed jaw.
MetroidQueen_CalculateHeadWorldOrigin:
    JSR.W MetroidQueen_CalculateHeadOffset
    LDA.W Enemy.XPosition,X
    CLC
    ADC.W #$000C
    ADC.B DP_Temp20
    STA.B DP_Temp14
    LDA.W Enemy.YPosition,X
    SEC
    SBC.W #$0018
    CLC
    ADC.B DP_Temp22
    STA.B DP_Temp12
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_AttackOpen
    BEQ .testUpPattern
    CMP.W #!MetroidQueen_State_Stunned
    BEQ .testUpPattern
    CMP.W #!MetroidQueen_State_CapturePull
    BEQ .testUpPattern
    CMP.W #!MetroidQueen_State_VomitExtend
    BEQ .testUpPattern
    CMP.W #!MetroidQueen_State_VomitHold
    BNE .return
.testUpPattern:
    LDA.W Enemy.init0,X
    AND.W #$FF00
    CMP.W #$0100
    BEQ .lift
    CMP.W #!MetroidQueen_VomitPattern
    BNE .return
.lift:
    LDA.B DP_Temp12
    SEC
    SBC.W #$0010
    STA.B DP_Temp12
.return:
    RTS

MetroidQueen_CalculateOpenMouthPosition:
    JSR.W MetroidQueen_CalculateHeadWorldOrigin
    LDA.B DP_Temp14
    CLC
    ADC.W #$0012
    STA.B DP_Temp14
    LDA.B DP_Temp12
    CLC
    ADC.W #$000E
    STA.B DP_Temp12
    RTS

; M2 positions the invisible stunned-mouth actor by its top-left hitbox origin.
; Keep that authentic anchor separate from the point where captured Samus is
; held, which sits nine pixels forward and eight pixels down inside the jaw.
MetroidQueen_CalculateStunnedMouthActorOrigin:
    JSR.W MetroidQueen_CalculateHeadWorldOrigin
    LDA.B DP_Temp14
    CLC
    ADC.W #$0015
    STA.B DP_Temp14
    LDA.B DP_Temp12
    CLC
    ADC.W #$0012
    STA.B DP_Temp12
    RTS

MetroidQueen_CalculateCapturedMouthPosition:
    JSR.W MetroidQueen_CalculateStunnedMouthActorOrigin
    LDA.B DP_Temp14
    CLC
    ADC.W #$0009
    STA.B DP_Temp14
    LDA.B DP_Temp12
    CLC
    ADC.W #$0008
    STA.B DP_Temp12
    RTS

MetroidQueen_CalculateStomachPosition:
    LDA.W Enemy.XPosition,X
    SEC
    SBC.W #$0018
    STA.B DP_Temp14
    LDA.W Enemy.YPosition,X
    CLC
    ADC.W #$0008
    STA.B DP_Temp12
    RTS

; Move Samus toward DP $14/$12 without overshooting. Swallowing and vomiting
; traverse a large body-to-mouth distance, so move four horizontal and two
; vertical pixels per frame. Carry reports alignment on both axes.
MetroidQueen_MoveSamusTowardTarget:
    STZ.B DP_Temp24
    LDA.W SamusXPosition
    CMP.B DP_Temp14
    BEQ .xDone
    BCC .xBelow
    SEC
    SBC.B DP_Temp14
    CMP.W #$0005
    BCC .setX
    DEC.W SamusXPosition
    DEC.W SamusXPosition
    DEC.W SamusXPosition
    DEC.W SamusXPosition
    BRA .moveY
.xBelow:
    LDA.B DP_Temp14
    SEC
    SBC.W SamusXPosition
    CMP.W #$0005
    BCC .setX
    INC.W SamusXPosition
    INC.W SamusXPosition
    INC.W SamusXPosition
    INC.W SamusXPosition
    BRA .moveY
.setX:
    LDA.B DP_Temp14
    STA.W SamusXPosition
.xDone:
    INC.B DP_Temp24
.moveY:
    LDA.W SamusYPosition
    CMP.B DP_Temp12
    BEQ .yDone
    BCC .yBelow
    SEC
    SBC.B DP_Temp12
    CMP.W #$0003
    BCC .setY
    DEC.W SamusYPosition
    DEC.W SamusYPosition
    BRA .sync
.yBelow:
    LDA.B DP_Temp12
    SEC
    SBC.W SamusYPosition
    CMP.W #$0003
    BCC .setY
    INC.W SamusYPosition
    INC.W SamusYPosition
    BRA .sync
.setY:
    LDA.B DP_Temp12
    STA.W SamusYPosition
.yDone:
    INC.B DP_Temp24
.sync:
    JSR.W MetroidQueen_ZeroSamusMotion
    LDA.B DP_Temp24
    CMP.W #$0002
    BEQ .aligned
    CLC
    RTS
.aligned:
    SEC
    RTS

MetroidQueen_PinSamusToMouth:
    JSR.W MetroidQueen_CalculateCapturedMouthPosition
MetroidQueen_SetSamusToTarget:
    LDA.B DP_Temp14
    STA.W SamusXPosition
    LDA.B DP_Temp12
    STA.W SamusYPosition
MetroidQueen_ZeroSamusMotion:
    STZ.W SamusXSubPosition
    STZ.W SamusYSubPosition
    LDA.W SamusXPosition
    STA.W SamusPreviousXPosition
    LDA.W SamusYPosition
    STA.W SamusPreviousYPosition
    STZ.W SamusXBaseSpeed
    STZ.W SamusXBaseSubSpeed
    STZ.W SamusXExtraRunSpeed
    STZ.W SamusXExtraRunSubSpeed
    STZ.W SamusYSubSpeed
    STZ.W SamusYSpeed
    RTS

; Captured transition poses are physically Morph Ball but suppress weapon input.
; Normalize to a stable facing Morph pose before enabling native bomb handling.
MetroidQueen_PrepareCapturedMorphForBombs:
    LDA.W PoseXDirection
    AND.W #$00FF
    CMP.W #$0004
    BEQ .facingLeft
    LDA.W #$001D
    BRA .setPose
.facingLeft:
    LDA.W #$0041
.setPose:
    STA.W Pose
    JSL.L InitializeSamusPose_1
    JSL.L Set_Samus_AnimationFrame_if_PoseChanged
    RTS

MetroidQueen_EnableCapturedBombInput:
    LDA.W #$0001
    JSL.L Run_Samus_Command
    RTS

MetroidQueen_LockSamus:
    LDA.W #$0000
    JSL.L Run_Samus_Command
    RTS

; M2 keeps weapon handling active in its dedicated stomach pose. Super Metroid
; has no equivalent, so hide the pinned ball and temporarily use normal input;
; enemy AI restores the exact target position after native bomb processing.
MetroidQueen_HideSamusAndEnableBombInput:
    LDA.W #$000A
    JSL.L Run_Samus_Command
    JMP.W MetroidQueen_EnableCapturedBombInput

MetroidQueen_RestoreAndLockSamus:
    LDA.W #$000B
    JSL.L Run_Samus_Command
    JMP.W MetroidQueen_LockSamus

MetroidQueen_UnlockSamus:
    JSR.W MetroidQueen_ZeroSamusMotion
    ; Command B restores ordinary drawing if Samus was hidden in the stomach,
    ; then performs the same normal-state unlock as command 1.
    LDA.W #$000B
    JSL.L Run_Samus_Command
    RTS

; M2 deals two energy every sixteen frames and plays its acid cue twice as
; often. Feed Super Metroid's native periodic-damage accumulator so suits,
; reserve tanks, and the normal death path continue to work correctly.
MetroidQueen_ApplyStomachAcid:
    LDA.W IGTFrames
    BIT.W #$0007
    BNE .damage
    LDA.W #$002D
    JSL.L QueueSound_Lib3_Max3
.damage:
    LDA.W IGTFrames
    BIT.W #$000F
    BNE .return
    LDA.W PeriodicDamage
    CLC
    ADC.W #$0002
    STA.W PeriodicDamage
.return:
    RTS

; A is the scaled damage amount. Carry means the hit was lethal.
MetroidQueen_HurtByAmount:
    STA.B DP_Temp24
    LDA.W Enemy.health,X
    CMP.B DP_Temp24
    BCC .lethal
    SEC
    SBC.B DP_Temp24
    STA.W Enemy.health,X
    BEQ .lethal
    CLC
    RTS
.lethal:
    STZ.W Enemy.health,X
    SEC
    RTS

MetroidQueen_KillWhileCaptured:
    LDA.W Enemy.XPosition,X
    CLC
    ADC.W #$0030
    STA.W SamusXPosition
    LDA.W Enemy.YPosition,X
    SEC
    SBC.W #$0020
    STA.W SamusYPosition
    JSR.W MetroidQueen_UnlockSamus
    LDX.W EnemyIndex
    LDA.W #$0004
    JSL.L EnemyDeath
    RTS

; Advance one original M2 neck vector per frame. The desperate tier performs
; the original second traversal step in the same frame. Carry means the head
; has reached the pattern's terminal position and may run its hold timer.
MetroidQueen_AdvanceNeck:
    LDX.W EnemyIndex
    PHX
    LDA.W Enemy.init0,X
    XBA
    AND.W #$00FF
    ASL
    TAX
    LDA.L MetroidQueen_NeckPatternLengths,X
    STA.B DP_Temp20
    PLX
    LDA.W Enemy.init0,X
    AND.W #$00FF
    CMP.B DP_Temp20
    BCS .done
    INC.W Enemy.init0,X
    LDA.W Enemy.var5,X
    CMP.W #!MetroidQueen_Aggression_Desperate
    BNE .testDone
    LDA.W Enemy.init0,X
    AND.W #$00FF
    CMP.B DP_Temp20
    BCS .done
    INC.W Enemy.init0,X
.testDone:
    LDA.W Enemy.init0,X
    AND.W #$00FF
    CMP.B DP_Temp20
    BCS .done
    CLC
    RTL
.done:
    SEC
    RTL

; M2 retracts on alternating frames, walking the same string backwards until
; the cursor returns to the shoulder. Carry signals completed retraction.
MetroidQueen_RetractNeck:
    LDX.W EnemyIndex
    LDA.W Enemy.init0,X
    AND.W #$00FF
    BEQ .done
    LDA.W Enemy.frameCounter,X
    AND.W #$0001
    BEQ .moving
    DEC.W Enemy.init0,X
    LDA.W Enemy.init0,X
    AND.W #$00FF
    BEQ .done
.moving:
    CLC
    RTL
.done:
    SEC
    RTL

; Draw the head separately from the body. This reproduces the exact static
; composite at offset (+12,-24), including the one-pixel breathing lift, while
; making the origin available to the upcoming neck-pattern traversal. The
; common OAM helper expects DB:Y to address the spritemap and DP $00/$03 to
; contain the enemy's base tile and palette bits.
MetroidQueen_DrawHead:
    PHB
    PHX
    PHY
    PEA.W MetroidQueen_HeadSpritemapA>>8&$FF00
    PLB
    PLB
    LDX.W EnemyIndex
    JSR.W MetroidQueen_CalculateHeadOffset
    LDA.W Enemy.XPosition,X
    SEC
    SBC.W Layer1XPosition
    CLC
    ADC.W #$000C
    ADC.B DP_Temp20
    STA.B DP_Temp14
    LDA.W Enemy.YPosition,X
    SEC
    SBC.W Layer1YPosition
    SEC
    SBC.W #$0018
    CLC
    ADC.B DP_Temp22
    STA.B DP_Temp12
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_AttackOpen
    BEQ .testUpLift
    CMP.W #!MetroidQueen_State_Stunned
    BEQ .testUpLift
    CMP.W #!MetroidQueen_State_CapturePull
    BEQ .testUpLift
    CMP.W #!MetroidQueen_State_VomitExtend
    BEQ .testUpLift
    CMP.W #!MetroidQueen_State_VomitHold
    BNE +
.testUpLift:
    LDA.W Enemy.init0,X
    AND.W #$FF00
    CMP.W #$0100
    BEQ .applyUpLift
    CMP.W #!MetroidQueen_VomitPattern
    BNE +
.applyUpLift:
    LDA.B DP_Temp12
    SEC
    SBC.W #$0010
    STA.B DP_Temp12
+
    LDA.W Enemy.spritemap,X
    CMP.W #MetroidQueen_Spritemap_Breathe
    BNE +
    DEC.B DP_Temp12
+
    LDA.W Enemy.flashTimer,X
    BEQ .notFlashing
    LDA.W NumberOfTimesMainEnemyRoutineExecuted
    AND.W #$0002
    BNE .paletteZero
.notFlashing:
    LDA.W Enemy.freezeTimer,X
    BEQ .useEnemyPalette
    CMP.W #$005A
    BCS .paletteFrozen
    BIT.W #$0002
    BEQ .useEnemyPalette
.paletteFrozen:
    LDA.W #$0C00
    BRA .storePalette
.paletteZero:
    LDA.W #$0000
    BRA .storePalette
.useEnemyPalette:
    LDA.W Enemy.palette,X
.storePalette:
    STA.B DP_Temp03
    LDA.W Enemy.GFXOffset,X
    STA.B DP_Temp00
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_AttackOpen
    BEQ .openNeckPose
    CMP.W #!MetroidQueen_State_Stunned
    BEQ .openNeckPose
    CMP.W #!MetroidQueen_State_CapturePull
    BEQ .openNeckPose
    CMP.W #!MetroidQueen_State_VomitExtend
    BEQ .openNeckPose
    CMP.W #!MetroidQueen_State_VomitHold
    BEQ .openNeckPose
    CMP.W #!MetroidQueen_State_MouthEject
    BEQ .frameB
    CMP.W #!MetroidQueen_State_SpitOpen
    BEQ .frameB
    LDY.W #MetroidQueen_HeadSpritemapA
    BRA .draw
.openNeckPose:
    LDA.W Enemy.init0,X
    AND.W #$FF00
    CMP.W #$0100
    BEQ .frameC
    CMP.W #!MetroidQueen_VomitPattern
    BEQ .frameC
.frameB:
    LDY.W #MetroidQueen_HeadSpritemapB
    BRA .draw
.frameC:
    LDY.W #MetroidQueen_HeadSpritemapC
.draw:
    ; The direct OAM helper wraps negative coordinates. Cull a fully off-screen
    ; 48x40 head before calling it, but still process individually clipped neck
    ; segments that may cross the edge while the head itself is out of view.
    LDA.B DP_Temp14
    CLC
    ADC.W #$0030
    CMP.W #$0130
    BCS .drawNeck
    LDA.B DP_Temp12
    CLC
    ADC.W #$0028
    CMP.W #$0108
    BCS .drawNeck
    JSL.L MetroidQueen_HeadDrawProbe
    JSL.L AddSpritemapToOAM_WithBaseTileNumber_NoOffScreen
.drawNeck:
    JSR.W MetroidQueen_DrawNeck
    JSR.W MetroidQueen_DrawMouthCatchDebug
    PLY
    PLX
    PLB
    RTL

; While the stunned jaw is waiting, Select reveals the dedicated mouth actor.
; The markers show its forward/downward M2 bounds expanded by a normal 7px
; Morph Ball, with the middle marker distinguishing the jaw's interior.
MetroidQueen_DrawMouthCatchDebug:
    LDX.W EnemyIndex
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_Stunned
    BNE .return
    LDA.B DP_Controller1Input
    BIT.W #$2000
    BEQ .return
    JSR.W MetroidQueen_CalculateStunnedMouthActorOrigin
    LDA.B DP_Temp14
    SEC
    SBC.W Layer1XPosition
    STA.B DP_Temp14
    LDA.B DP_Temp12
    SEC
    SBC.W Layer1YPosition
    STA.B DP_Temp12
    LDY.W #MetroidQueen_MouthCatchDebugSpritemap
    JSL.L AddSpritemapToOAM_WithBaseTileNumber_NoOffScreen
.return:
    RTS

; Decode the traversed prefix of the selected M2 nybble-pair string. DP $20
; receives X and DP $22 receives signed Y, both relative to the shoulder.
MetroidQueen_CalculateHeadOffset:
    ; Rendering already selects bank $B8, but AI collision reaches this helper
    ; through an enemy callback whose data bank is different. Select the pattern
    ; bank locally so the invisible mouth always follows the rendered head.
    PHB
    PEA.W MetroidQueen_NeckPattern_Forward>>8&$FF00
    PLB
    PLB
    STZ.B DP_Temp20
    STZ.B DP_Temp22
    LDA.W Enemy.init0,X
    AND.W #$00FF
    STA.B DP_Temp24
    BEQ .return
    JSR.W MetroidQueen_LoadNeckPattern
.loop:
    JSR.W MetroidQueen_AccumulateNeckVector
    DEC.B DP_Temp24
    BNE .loop
.return:
    PLB
    RTS

MetroidQueen_LoadNeckPattern:
    PHX
    LDA.W Enemy.init0,X
    XBA
    AND.W #$00FF
    ASL
    TAX
    LDY.W MetroidQueen_NeckPatternPointers,X
    PLX
    RTS

MetroidQueen_AccumulateNeckVector:
    STZ.B DP_Temp26
    SEP #$20
    LDA.W $0000,Y
    STA.B DP_Temp26
    REP #$20
    LDA.B DP_Temp26
    AND.W #$000F
    CLC
    ADC.B DP_Temp20
    STA.B DP_Temp20
    LDA.B DP_Temp26
    AND.W #$00F0
    LSR
    LSR
    LSR
    LSR
    CMP.W #$0008
    BCC +
    ORA.W #$FFF0
+
    CLC
    ADC.B DP_Temp22
    STA.B DP_Temp22
    INY
    RTS

; Reconstruct the original trail from the traversed pattern prefix. M2 emits a
; paired 8x8 segment once movement since the previous segment reaches either
; 8 horizontal pixels or 12 absolute vertical pixels.
MetroidQueen_DrawNeck:
    LDX.W EnemyIndex
    LDA.W Enemy.var0,X
    CMP.W #!MetroidQueen_State_AttackOpen
    BEQ +
    CMP.W #!MetroidQueen_State_AttackClosed
    BEQ +
    CMP.W #!MetroidQueen_State_Stunned
    BEQ +
    CMP.W #!MetroidQueen_State_CapturePull
    BEQ +
    CMP.W #!MetroidQueen_State_CaptureRetract
    BEQ +
    CMP.W #!MetroidQueen_State_VomitExtend
    BEQ +
    CMP.W #!MetroidQueen_State_VomitHold
    BEQ +
    CMP.W #!MetroidQueen_State_VomitRetract
    BEQ +
    JMP.W .return
+
    LDA.W Enemy.init0,X
    AND.W #$00FF
    CMP.W #$0004
    BCS +
    JMP.W .return
+
    STA.B DP_Temp2A
    STZ.B DP_Temp20
    STZ.B DP_Temp22
    STZ.B DP_Temp24
    STZ.B DP_Temp28
    STZ.B DP_Temp2C
    JSR.W MetroidQueen_LoadNeckPattern
.loop:
    JSR.W MetroidQueen_AccumulateNeckVector
    INC.B DP_Temp24
    LDA.B DP_Temp26
    AND.W #$000F
    CLC
    ADC.B DP_Temp28
    STA.B DP_Temp28
    LDA.B DP_Temp26
    AND.W #$00F0
    LSR
    LSR
    LSR
    LSR
    CMP.W #$0008
    BCC +
    EOR.W #$000F
    INC
+
    CLC
    ADC.B DP_Temp2C
    STA.B DP_Temp2C
    LDA.B DP_Temp28
    CMP.W #$0008
    BCS .emit
    LDA.B DP_Temp2C
    CMP.W #$000C
    BCC .next
.emit:
    STZ.B DP_Temp28
    STZ.B DP_Temp2C
    PHY
    LDX.W EnemyIndex
    LDA.W Enemy.XPosition,X
    SEC
    SBC.W Layer1XPosition
    CLC
    ADC.W #$000C
    ADC.B DP_Temp20
    STA.B DP_Temp14
    LDA.W Enemy.YPosition,X
    SEC
    SBC.W Layer1YPosition
    SEC
    ; The M2 neck pair is anchored one full 8x16 object above the native
    ; head-relative OAM origin after conversion to Super Metroid coordinates.
    SBC.W #$0013
    CLC
    ADC.B DP_Temp22
    STA.B DP_Temp12
    LDA.W Enemy.spritemap,X
    CMP.W #MetroidQueen_Spritemap_Breathe
    BNE +
    DEC.B DP_Temp12
+
    ; Clip each 8x16 pair independently. This prevents negative X/Y positions
    ; from wrapping to the opposite screen while preserving edge crossings.
    LDA.B DP_Temp14
    CLC
    ADC.W #$0008
    CMP.W #$0108
    BCS .skipPiece
    LDA.B DP_Temp12
    CLC
    ADC.W #$0010
    CMP.W #$00F0
    BCS .skipPiece
    LDY.W #MetroidQueen_NeckSpritemap
    JSL.L AddSpritemapToOAM_WithBaseTileNumber_NoOffScreen
.skipPiece:
    PLY
.next:
    LDA.B DP_Temp24
    CMP.B DP_Temp2A
    BCS .return
    JMP.W .loop
.return:
    RTS

; Head frame A: 20 nontransparent 8x8 tiles packed into the sheet's reserved
; four-column strips. Offsets are relative to the independently movable head.
MetroidQueen_HeadSpritemapA:
    dw $0014
    %spritemapEntry(0, $000, $00, 0, 0, 2, 0, $10C)
    %spritemapEntry(0, $008, $00, 0, 0, 2, 0, $10D)
    %spritemapEntry(0, $010, $00, 0, 0, 2, 0, $10E)
    %spritemapEntry(0, $018, $00, 0, 0, 2, 0, $10F)
    %spritemapEntry(0, $020, $00, 0, 0, 2, 0, $11C)
    %spritemapEntry(0, $000, $08, 0, 0, 2, 0, $11D)
    %spritemapEntry(0, $008, $08, 0, 0, 2, 0, $11E)
    %spritemapEntry(0, $010, $08, 0, 0, 2, 0, $11F)
    %spritemapEntry(0, $018, $08, 0, 0, 2, 0, $12C)
    %spritemapEntry(0, $020, $08, 0, 0, 2, 0, $12D)
    %spritemapEntry(0, $000, $10, 0, 0, 2, 0, $12E)
    %spritemapEntry(0, $008, $10, 0, 0, 2, 0, $12F)
    %spritemapEntry(0, $010, $10, 0, 0, 2, 0, $13C)
    %spritemapEntry(0, $018, $10, 0, 0, 2, 0, $13D)
    %spritemapEntry(0, $020, $10, 0, 0, 2, 0, $13E)
    %spritemapEntry(0, $028, $10, 0, 0, 2, 0, $13F)
    %spritemapEntry(0, $010, $18, 0, 0, 2, 0, $14C)
    %spritemapEntry(0, $018, $18, 0, 0, 2, 0, $14D)
    %spritemapEntry(0, $020, $18, 0, 0, 2, 0, $14E)
    %spritemapEntry(0, $028, $18, 0, 0, 2, 0, $14F)

; Head frame B: the forward/open mouth pose uses the same 24 tile slots but a
; distinct 21-object map, matching M2's sparse 6x6 source tilemap.
MetroidQueen_HeadSpritemapB:
    dw $0015
    %spritemapEntry(0, $000, $00, 0, 0, 2, 0, $10C)
    %spritemapEntry(0, $008, $00, 0, 0, 2, 0, $10D)
    %spritemapEntry(0, $010, $00, 0, 0, 2, 0, $10E)
    %spritemapEntry(0, $018, $00, 0, 0, 2, 0, $10F)
    %spritemapEntry(0, $020, $00, 0, 0, 2, 0, $11C)
    %spritemapEntry(0, $028, $00, 0, 0, 2, 0, $11D)
    %spritemapEntry(0, $000, $08, 0, 0, 2, 0, $11E)
    %spritemapEntry(0, $008, $08, 0, 0, 2, 0, $11F)
    %spritemapEntry(0, $010, $08, 0, 0, 2, 0, $12C)
    %spritemapEntry(0, $018, $08, 0, 0, 2, 0, $12D)
    %spritemapEntry(0, $020, $08, 0, 0, 2, 0, $12E)
    %spritemapEntry(0, $028, $08, 0, 0, 2, 0, $12F)
    %spritemapEntry(0, $000, $10, 0, 0, 2, 0, $13C)
    %spritemapEntry(0, $008, $10, 0, 0, 2, 0, $13D)
    %spritemapEntry(0, $010, $10, 0, 0, 2, 0, $13E)
    %spritemapEntry(0, $018, $10, 0, 0, 2, 0, $13F)
    %spritemapEntry(0, $008, $18, 0, 0, 2, 0, $14C)
    %spritemapEntry(0, $010, $18, 0, 0, 2, 0, $14D)
    %spritemapEntry(0, $018, $18, 0, 0, 2, 0, $14E)
    %spritemapEntry(0, $010, $20, 0, 0, 2, 0, $14F)
    %spritemapEntry(0, $018, $20, 0, 0, 2, 0, $15C)

MetroidQueen_HeadSpritemapC:
    dw $0015
    %spritemapEntry(0, $008, $00, 0, 0, 2, 0, $10C)
    %spritemapEntry(0, $010, $00, 0, 0, 2, 0, $10D)
    %spritemapEntry(0, $018, $00, 0, 0, 2, 0, $10E)
    %spritemapEntry(0, $008, $08, 0, 0, 2, 0, $10F)
    %spritemapEntry(0, $010, $08, 0, 0, 2, 0, $11C)
    %spritemapEntry(0, $018, $08, 0, 0, 2, 0, $11D)
    %spritemapEntry(0, $000, $10, 0, 0, 2, 0, $11E)
    %spritemapEntry(0, $008, $10, 0, 0, 2, 0, $11F)
    %spritemapEntry(0, $010, $10, 0, 0, 2, 0, $12C)
    %spritemapEntry(0, $018, $10, 0, 0, 2, 0, $12D)
    %spritemapEntry(0, $000, $18, 0, 0, 2, 0, $12E)
    %spritemapEntry(0, $008, $18, 0, 0, 2, 0, $12F)
    %spritemapEntry(0, $010, $18, 0, 0, 2, 0, $13C)
    %spritemapEntry(0, $018, $18, 0, 0, 2, 0, $13D)
    %spritemapEntry(0, $020, $18, 0, 0, 2, 0, $13E)
    %spritemapEntry(0, $000, $20, 0, 0, 2, 0, $13F)
    %spritemapEntry(0, $008, $20, 0, 0, 2, 0, $14C)
    %spritemapEntry(0, $010, $20, 0, 0, 2, 0, $14D)
    %spritemapEntry(0, $018, $20, 0, 0, 2, 0, $14E)
    %spritemapEntry(0, $020, $20, 0, 0, 2, 0, $14F)
    %spritemapEntry(0, $028, $20, 0, 0, 2, 0, $15C)

MetroidQueen_NeckSpritemap:
    dw $0002
    %spritemapEntry(0, $000, $00, 0, 0, 2, 0, $15E)
    %spritemapEntry(0, $000, $08, 0, 0, 2, 0, $15F)

; Reuse the bright neck tile for a temporary 3x3 diagnostic outline. After
; expanding M2's X 0..18 / Y 0..33 actor by a 7px ball, eligible ball centres
; span X -7..25 and Y -7..40 relative to the actor origin.
MetroidQueen_MouthCatchDebugSpritemap:
    dw $0009
    %spritemapEntry(0, $1F9, $F9, 0, 0, 2, 0, $15E)
    %spritemapEntry(0, $005, $F9, 0, 0, 2, 0, $15E)
    %spritemapEntry(0, $012, $F9, 0, 0, 2, 0, $15E)
    %spritemapEntry(0, $1F9, $0D, 0, 0, 2, 0, $15E)
    %spritemapEntry(0, $005, $0D, 0, 0, 2, 0, $15F)
    %spritemapEntry(0, $012, $0D, 0, 0, 2, 0, $15E)
    %spritemapEntry(0, $1F9, $21, 0, 0, 2, 0, $15E)
    %spritemapEntry(0, $005, $21, 0, 0, 2, 0, $15E)
    %spritemapEntry(0, $012, $21, 0, 0, 2, 0, $15E)

MetroidQueen_NeckPatternPointers:
    dw MetroidQueen_NeckPattern_Forward
    dw MetroidQueen_NeckPattern_Up
    dw MetroidQueen_NeckPattern_Down
    dw MetroidQueen_NeckPattern_Vomit
MetroidQueen_NeckPatternLengths:
    dw $0017,$0014,$0014,$0007

; Exact movement bytes from M2RoS bank $03: Y is a signed upper nybble and X
; is an unsigned lower nybble. The $81/$80 traversal sentinels are represented
; by the cursor bounds above.
MetroidQueen_NeckPattern_Forward:
    db $01,$02,$12,$02,$12,$12,$12,$12,$13,$13,$13,$F3
    db $03,$03,$F3,$03,$F3,$F3,$F3,$00,$00,$00,$00
MetroidQueen_NeckPattern_Up:
    db $E3,$E3,$E3,$E3,$E3,$E2,$E2,$E2,$E2,$E2,$E2,$D2
    db $D2,$D2,$D2,$D2,$D2,$00,$00,$00
MetroidQueen_NeckPattern_Down:
    db $33,$33,$32,$32,$32,$32,$33,$23,$23,$24,$23,$23
    db $23,$24,$13,$13,$13,$13,$13,$00
MetroidQueen_NeckPattern_Vomit:
    db $93,$93,$93,$D3,$00,$00,$00

warnpc $B8FFD8

; Stable runtime-test seam after calculating the live articulated mouth actor.
org $B8FFD8
MetroidQueen_MouthPositionProbe:
    RTL

; Stable runtime-test seam after every complete head-tile upload. Keeping the
; probe out of the evolving AI body avoids brittle source-address assertions.
org $B8FFE8
MetroidQueen_HeadDrawProbe:
    RTL
org $B8FFF0
MetroidQueen_HeadUploadProbe:
    RTL
warnpc $B90000

org Freespace_BankB6_F200
MetroidQueen_HeadFrameB_Tiles:
; SMEDIT_METROID_QUEEN_HEAD_FRAME_B_TILES
    db $00,$00,$1F,$1F,$7C,$7F,$3F,$FF,$0F,$3F,$07,$0F,$03,$07,$03,$07
    db $1F,$1F,$60,$7F,$80,$FF,$00,$FF,$00,$3F,$40,$4F,$30,$37,$30,$37
    db $0F,$1F,$C6,$CF,$63,$E7,$A3,$E7,$E1,$E1,$E0,$E0,$80,$80,$00,$00
    db $E0,$FF,$20,$EF,$10,$F7,$10,$F7,$1E,$FF,$11,$F1,$76,$F6,$8F,$8F
    db $3C,$3C,$BE,$BE,$DF,$DF,$EF,$EF,$F7,$F7,$EF,$EF,$DE,$DE,$5F,$5F
    db $3C,$3C,$3E,$82,$03,$DD,$09,$EE,$11,$F6,$09,$EE,$02,$DC,$03,$5C
    db $00,$00,$00,$01,$0C,$3D,$39,$7B,$79,$7B,$79,$7B,$E4,$E4,$00,$1B
    db $01,$01,$3E,$3F,$42,$7F,$84,$FF,$84,$FF,$84,$FF,$00,$E4,$00,$1B
    db $00,$00,$40,$D0,$9C,$BC,$98,$BB,$81,$81,$00,$3E,$3E,$FF,$D3,$D3
    db $F0,$F0,$2E,$FE,$43,$FF,$44,$FF,$40,$C1,$00,$3E,$00,$FF,$2C,$FF
    db $00,$00,$00,$00,$80,$00,$CC,$80,$3E,$0C,$32,$30,$86,$82,$37,$07
    db $00,$00,$00,$00,$00,$80,$80,$4C,$0C,$F2,$30,$0E,$82,$7C,$07,$F0
    db $00,$02,$00,$00,$0C,$0C,$1E,$1E,$13,$1F,$1D,$1F,$1F,$1F,$1F,$1F
    db $19,$1B,$0C,$0C,$12,$1E,$20,$3E,$20,$3F,$60,$7F,$60,$7F,$60,$7F
    db $6F,$6D,$EF,$EF,$F6,$D6,$F1,$F1,$67,$66,$17,$17,$3B,$BB,$3C,$B4
    db $6F,$6F,$EF,$EF,$F6,$F6,$F1,$F1,$67,$67,$17,$17,$BB,$BB,$BC,$BC
    db $20,$00,$58,$18,$24,$24,$8D,$00,$9C,$0C,$9F,$0F,$0D,$04,$4B,$00
    db $00,$67,$18,$43,$24,$18,$00,$BD,$0C,$B0,$0F,$B0,$04,$39,$00,$DB
    db $E4,$E4,$09,$00,$76,$00,$20,$00,$B0,$10,$A0,$00,$A0,$00,$78,$38
    db $E4,$1B,$00,$FF,$00,$76,$00,$20,$10,$A0,$00,$A0,$00,$A0,$38,$40
    db $DB,$1B,$1B,$1B,$13,$13,$12,$12,$02,$02,$00,$00,$00,$00,$00,$00
    db $1B,$C0,$1B,$00,$13,$00,$12,$00,$02,$00,$00,$00,$00,$00,$00,$00
    db $B1,$B1,$34,$34,$52,$52,$50,$50,$00,$00,$00,$00,$00,$00,$00,$00
    db $B1,$00,$34,$00,$52,$00,$50,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $0F,$0F,$06,$06,$00,$00,$01,$01,$03,$03,$01,$01,$00,$00,$00,$00
    db $30,$3F,$39,$3F,$1E,$1E,$18,$19,$04,$07,$02,$03,$00,$00,$00,$00
    db $3C,$00,$DA,$00,$05,$00,$29,$01,$43,$01,$45,$00,$D0,$00,$44,$00
    db $00,$BD,$00,$DA,$00,$25,$01,$EC,$01,$DA,$00,$D5,$00,$D4,$00,$7C
    db $4B,$08,$5F,$4F,$9F,$8C,$0F,$08,$2E,$00,$3D,$00,$78,$30,$7C,$38
    db $08,$D3,$4F,$30,$8C,$73,$08,$C7,$00,$BE,$00,$BD,$30,$48,$38,$44
    db $60,$20,$40,$00,$60,$20,$70,$70,$80,$00,$60,$60,$00,$00,$00,$00
    db $20,$40,$00,$40,$20,$40,$70,$00,$00,$C0,$60,$80,$00,$00,$00,$00
    db $88,$00,$84,$00,$60,$20,$3C,$1C,$23,$03,$12,$00,$0D,$00,$02,$00
    db $00,$FA,$00,$FD,$20,$5E,$1C,$23,$03,$30,$00,$1E,$00,$0F,$00,$03
    db $1C,$0C,$90,$00,$50,$00,$28,$00,$08,$00,$87,$83,$46,$46,$82,$02
    db $0C,$10,$00,$90,$00,$50,$00,$A8,$00,$C8,$83,$64,$46,$30,$02,$B8
    db $00,$00,$00,$00,$00,$00,$00,$00,$80,$80,$10,$10,$20,$20,$08,$08
    db $00,$00,$00,$00,$00,$00,$00,$00,$80,$00,$10,$00,$20,$00,$08,$40
    db $40,$00,$80,$00,$40,$00,$30,$00,$08,$00,$04,$00,$03,$00,$00,$00
    db $00,$D8,$00,$CC,$00,$67,$00,$37,$00,$0B,$00,$05,$00,$03,$00,$00
    db $32,$32,$E4,$E4,$6C,$6C,$30,$00,$00,$00,$0C,$0C,$0F,$0F,$E0,$00
    db $32,$00,$E4,$00,$6C,$00,$00,$B0,$00,$D8,$0C,$F0,$0F,$60,$00,$E0
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$0C,$00,$02,$00,$00,$00,$00,$00,$08
    db $10,$10,$3C,$3C,$7E,$7E,$72,$7E,$FD,$FF,$FF,$FF,$FF,$FF,$F7,$FF
    db $E3,$08,$41,$14,$00,$A2,$00,$7D,$BC,$42,$FE,$01,$4C,$B3,$00,$7E
    db $FF,$00,$F7,$00,$E3,$00,$7D,$00,$FE,$00,$FF,$00,$FF,$00,$7E,$00
MetroidQueen_HeadFrameB_Tiles_End:

assert MetroidQueen_HeadFrameB_Tiles_End-MetroidQueen_HeadFrameB_Tiles == $0300

MetroidQueen_HeadFrameC_Tiles:
; SMEDIT_METROID_QUEEN_HEAD_FRAME_C_TILES
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$01,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$01,$01,$02,$03,$02,$02
    db $00,$00,$00,$05,$09,$1B,$13,$37,$06,$0E,$E4,$EC,$CC,$DF,$08,$D8
    db $07,$07,$1A,$1F,$20,$3B,$40,$77,$C1,$CF,$02,$EE,$00,$DF,$00,$D8
    db $B8,$38,$E0,$A0,$40,$00,$9C,$1C,$40,$40,$C0,$C0,$20,$20,$90,$90
    db $38,$80,$A0,$40,$00,$C0,$1C,$80,$40,$00,$C0,$00,$20,$00,$90,$00
    db $03,$03,$01,$03,$00,$03,$00,$00,$00,$01,$01,$03,$01,$03,$30,$3C
    db $04,$07,$04,$07,$04,$07,$02,$02,$02,$03,$00,$03,$1C,$1F,$00,$3C
    db $26,$26,$27,$23,$A4,$A0,$24,$20,$24,$20,$12,$10,$12,$10,$12,$10
    db $26,$18,$23,$9C,$A0,$1C,$20,$1C,$20,$9C,$10,$CE,$10,$CE,$10,$CE
    db $00,$00,$80,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$80,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$01,$00,$00,$07,$07,$1F,$1F,$3C,$3F,$3F,$3F
    db $00,$00,$01,$01,$02,$03,$0E,$0E,$18,$1F,$20,$3F,$40,$7F,$40,$7F
    db $1C,$1F,$E7,$E7,$FB,$FB,$3C,$FC,$06,$1E,$E3,$E7,$E2,$E2,$40,$C0
    db $E0,$FF,$00,$E7,$00,$FB,$01,$FD,$80,$9E,$00,$E7,$00,$E2,$1C,$DC
    db $12,$10,$92,$90,$64,$60,$0C,$00,$0C,$00,$53,$42,$BC,$9C,$98,$88
    db $10,$4E,$90,$2E,$60,$9C,$00,$FC,$00,$0C,$42,$31,$9C,$60,$88,$71
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$C0,$40,$80,$00,$10,$10
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$40,$80,$00,$80,$10,$00
    db $7F,$7F,$7E,$7E,$0E,$FE,$02,$0E,$00,$02,$00,$00,$00,$00,$03,$03
    db $80,$FF,$81,$FF,$00,$FE,$00,$0E,$38,$3A,$0D,$0D,$09,$09,$04,$07
    db $DF,$DB,$1F,$1F,$6E,$6E,$F6,$F6,$F9,$D9,$75,$75,$2E,$2E,$0F,$8D
    db $DF,$DF,$1F,$1F,$6E,$6E,$F6,$F6,$F9,$F9,$75,$75,$2E,$2E,$8F,$8F
    db $48,$40,$27,$03,$D3,$01,$E9,$40,$EC,$04,$D4,$04,$C4,$04,$02,$02
    db $40,$38,$03,$3C,$01,$DE,$40,$AF,$04,$EB,$04,$D2,$04,$D2,$02,$31
    db $C0,$C0,$A8,$88,$30,$10,$70,$00,$00,$00,$E0,$E0,$80,$80,$00,$00
    db $C0,$00,$88,$20,$10,$20,$00,$70,$00,$00,$E0,$00,$80,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$54,$54,$45,$45,$CD,$CD
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$54,$00,$45,$00,$CD,$00
    db $06,$07,$07,$07,$07,$07,$03,$03,$03,$03,$00,$00,$00,$00,$00,$00
    db $08,$0F,$08,$0F,$08,$0F,$0C,$0F,$0C,$0F,$07,$07,$03,$03,$00,$00
    db $60,$E0,$B0,$F0,$F0,$F0,$F1,$F1,$E3,$E3,$E7,$E7,$07,$07,$00,$00
    db $0F,$EF,$06,$F6,$09,$F9,$0A,$FB,$14,$F7,$10,$F7,$E8,$EF,$F7,$F7
    db $00,$00,$43,$00,$40,$00,$A0,$00,$00,$00,$90,$10,$CF,$0F,$20,$00
    db $00,$30,$00,$6B,$00,$6B,$00,$AC,$00,$9F,$10,$8F,$0F,$C0,$00,$20
    db $F0,$00,$21,$00,$00,$00,$00,$00,$18,$18,$E0,$E0,$03,$00,$FC,$00
    db $00,$F0,$00,$E3,$00,$1D,$00,$FF,$18,$E4,$E0,$03,$00,$1F,$00,$FC
    db $ED,$ED,$F8,$00,$07,$00,$00,$00,$01,$00,$30,$00,$80,$00,$00,$00
    db $ED,$00,$00,$F8,$00,$FF,$00,$FF,$00,$0F,$00,$F0,$00,$80,$00,$00
    db $00,$00,$20,$20,$C0,$C0,$80,$80,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$20,$00,$C0,$00,$80,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00,$00
    db $00,$00,$00,$00,$00,$00,$00,$0C,$00,$02,$00,$00,$00,$00,$00,$08
    db $10,$10,$3C,$3C,$7E,$7E,$72,$7E,$FD,$FF,$FF,$FF,$FF,$FF,$F7,$FF
    db $E3,$08,$41,$14,$00,$A2,$00,$7D,$BC,$42,$FE,$01,$4C,$B3,$00,$7E
    db $FF,$00,$F7,$00,$E3,$00,$7D,$00,$FE,$00,$FF,$00,$FF,$00,$7E,$00
MetroidQueen_HeadFrameC_Tiles_End:

assert MetroidQueen_HeadFrameC_Tiles_End-MetroidQueen_HeadFrameC_Tiles == $0300
warnpc $B6F800

; SMEDIT sound effect: {"library":2,"id":128,"name":"Metroid Queen roar","routingId":89,"voices":[{"steps":[{"opcode":249,"params":[143,224]},{"opcode":245,"params":[96,128]},{"opcode":7,"params":[208,8,156,28]},{"opcode":7,"params":[144,8,136,18]},{"opcode":255,"params":[]}]},{"steps":[{"opcode":252,"params":[]},{"opcode":20,"params":[176,12,164,4]},{"opcode":16,"params":[144,12,164,4]},{"opcode":12,"params":[112,12,164,6]},{"opcode":8,"params":[64,12,164,10]},{"opcode":255,"params":[]}]}],"baseline":[{"steps":[{"opcode":249,"params":[143,224]},{"opcode":245,"params":[96,128]},{"opcode":7,"params":[208,8,156,28]},{"opcode":7,"params":[144,8,136,18]},{"opcode":255,"params":[]}]},{"steps":[{"opcode":252,"params":[]},{"opcode":20,"params":[176,12,164,4]},{"opcode":16,"params":[144,12,164,4]},{"opcode":12,"params":[112,12,164,6]},{"opcode":8,"params":[64,12,164,10]},{"opcode":255,"params":[]}]}]}
; SMEDIT sound effect: {"library":3,"id":48,"name":"Metroid Queen hurt roar","routingId":4,"voices":[{"steps":[{"opcode":249,"params":[143,224]},{"opcode":245,"params":[192,128]},{"opcode":7,"params":[224,8,170,20]},{"opcode":7,"params":[160,8,140,12]},{"opcode":255,"params":[]}]},{"steps":[{"opcode":252,"params":[]},{"opcode":23,"params":[224,12,164,3]},{"opcode":18,"params":[192,12,164,3]},{"opcode":13,"params":[144,12,164,4]},{"opcode":8,"params":[80,12,164,8]},{"opcode":255,"params":[]}]}],"baseline":[{"steps":[{"opcode":249,"params":[143,224]},{"opcode":245,"params":[192,128]},{"opcode":7,"params":[224,8,170,20]},{"opcode":7,"params":[160,8,140,12]},{"opcode":255,"params":[]}]},{"steps":[{"opcode":252,"params":[]},{"opcode":23,"params":[224,12,164,3]},{"opcode":18,"params":[192,12,164,3]},{"opcode":13,"params":[144,12,164,4]},{"opcode":8,"params":[80,12,164,8]},{"opcode":255,"params":[]}]}]}
