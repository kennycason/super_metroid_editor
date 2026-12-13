; Beam Ammo gameplay for the vanilla NTSC base.
; tools/build_beam_ammo_patches.py builds this source against a verified base ROM.
lorom

!ammo = $09EC
!capacity = $09EE
!saveMarker = $09F0
!marker = $B34A
!maxCapacity = 999
!beamRefillMessage = $0021
!gunshipRefilledBeam = $0FAA   ; unused per-enemy word in ShipTop
!dropTileVram = $6440         ; OBJ tiles $44-$46, normally used by big energy

; Keep the existing save layout and use words already copied into SRAM.
org $81B309
    jsr InitializeBeamAmmo
org $8180E8
    jsr LoadBeamAmmo

org $81F400
InitializeBeamAmmo:
    stz $09D8                    ; displaced reserve missiles initialization
    lda.l BeamAmmoStartingAmount
    sta.w !ammo
    sta.w !capacity
    lda.w #!marker
    sta.w !saveMarker
    rts

LoadBeamAmmo:
    lda.w !saveMarker
    cmp.w #!marker
    beq .loaded
    lda.l BeamAmmoStartingAmount
    sta.w !ammo
    sta.w !capacity
    lda.w #!marker
    sta.w !saveMarker
.loaded:
    jmp $82E4                    ; LoadMap

; Refill beam ammo alongside the native supplies. Keep recharging until
; both ammo pools checked at the end of the ship's loop are full.
org $A2AAC3
    jsl RestoreGunshipAmmo
org $A2AAE7
    jsl CheckGunshipAmmo
    bmi ReturnFromGunship        ; wait another frame before asking to save
    nop #2
org $A2AB1E
ReturnFromGunship:
org $A2AB1F
    jsl ShowGunshipPrompt
    bcs ReturnFromGunship        ; open the save prompt on the next frame
    nop

org $81F480
RestoreGunshipAmmo:
    pha
    jsl $91DFF0                  ; displaced power bomb refill
    lda.w !ammo
    cmp.w !capacity
    bcs .full
    lda.w #$0001
    sta.w !gunshipRefilledBeam,x
    pla
    jml BeamAmmoRestore
.full:
    pla
    rtl

CheckGunshipAmmo:
    lda.w $09CE                  ; power bombs must still be full
    cmp.w $09D0
    bmi .return
    lda.w !ammo
    cmp.w !capacity
.return:
    rtl

; The native recharge loop has already returned for a frame, so the HUD
; reflects the refill when the message box pauses gameplay.
ShowGunshipPrompt:
    lda.w !gunshipRefilledBeam,x
    beq .savePrompt
    stz.w !gunshipRefilledBeam,x
    lda.w #!beamRefillMessage
    jsl $858080
    sec
    rtl
.savePrompt:
    lda.w #$001C
    jsl $858080
    clc
    rtl
warnpc $81F500

; Check before the native projectile counter is incremented. Debit after
; position/direction initialization succeeds.
org $90B88F
    jsr CheckBeamAmmo
org $90B8BD
    jsr InitializeAmmoShot
org $90B986
    jsr CheckBeamAmmo
org $90B9B4
    jsr InitializeAmmoShot
org $90BCD1
    jsr CheckHyperAmmo
org $90BCEB
    jsr InitializeHyperShot

org $90F6B8                    ; between Complementary Suits and Spider Ball
CheckBeamAmmo:
    lda.w !ammo
    beq .empty
    jmp $AC39
.empty:
    clc
    rts

InitializeAmmoShot:
    jsr $BA56
    bcs .done
    dec.w !ammo
.done:
    rts

CheckHyperAmmo:
    jsr ScriptedHyperBeam
    bcc CheckBeamAmmo
    jmp $AC39

InitializeHyperShot:
    jsr ScriptedHyperBeam
    bcc InitializeAmmoShot
    jmp $BA56

ScriptedHyperBeam:
    lda.w $079B
    cmp.w #$DD58                 ; Mother Brain
    beq .scripted
    lda.w #$000E                 ; Zebes timebomb
    jsl $808233
    rts
.scripted:
    sec
    rts

; A = rounds to grant. Used by drops and permanent expansions.
BeamAmmoRestore:
    clc
    adc.w !ammo
    cmp.w !capacity
    bcc .store
    lda.w !capacity
.store:
    sta.w !ammo
    rtl
warnpc $90F700

; The first four graphics commands are produced by the builder from the
; vanilla Morph Ball PLM scripts. Their saved item bits remain per placement.
org $84F500
ExpansionVisible:
    dw $EE64, ExpansionVisibleList
ExpansionChozo:
    dw $EE64, ExpansionChozoList
ExpansionHidden:
    dw $EE8E, ExpansionHiddenList
BeamRefillStation:
    dw SetupBeamRefillStation, StationIdle
BeamRefillRightAccess:
    dw SetupBeamRefillRight, StationRight
BeamRefillLeftAccess:
    dw SetupBeamRefillLeft, StationLeft

org $84F518
incsrc "expansion_lists.asm"

org $84F620
CollectExpansion:
    phx
    phy
    lda.w !capacity
    clc
    adc.l BeamAmmoExpansionAmount
    cmp.w #!maxCapacity
    bcc .store
    lda.w #!maxCapacity
.store:
    sta.w !capacity
    lda.l BeamAmmoExpansionAmount
    jsl BeamAmmoRestore
    lda.l $8489C2               ; missile pickup's configured fanfare duration
    jsl $82E118                 ; resume room music after the fanfare
    lda.w #$0020
    jsl $858080                 ; Beam Expanded message
    ply
    plx
    iny
    iny
    iny                         ; original Morph Ball instruction footprint
    rts

; Share identical pointers and definitions with Spider Ball and Hyper Beam.
; The shared end entry is the expansion's definition. The refill follows it
; as a private definition with an end tilemap pointer for its length.
org $858251
    dw $9C02
org $858255
    dw $9C00
org $8582F2
    dw $9C04
org $8582F7
    dw $9C0A
org $859C00
    incbin "message_table.bin"
org $859CC0
    dw $8436,$8289,$9DC0
org $859CCA
    dw BeamRefillTilemapEnd
org $859D80
    incbin "expansion_message.bin"
org $859DC0
    incbin "refill_message.bin"
BeamRefillTilemapEnd:

; Give the refill box the short native station delay, even when item fanfares
; use a different configured delay. Preserve the vanilla save-complete case.
org $85848C
    jmp BeamRefillMessageDelay
    nop
org $859E80
BeamRefillMessageDelay:
    cmp.b #$18
    beq .short
    cmp.b #!beamRefillMessage
    beq .short
    jmp $8490
.short:
    jmp $8493

; Additional special-block BTS values, immediately after the save trigger.
org $9491D5
    dw BeamRefillRightAccess, BeamRefillLeftAccess

org $84F660
SetupBeamRefillStation:
    ldx.w $1C87,y
    lda.l $7F0002,x
    and.w #$0FFF
    ora.w #$8000
    sta.l $7F0002,x
    inx
    inx
    lda.w #$B04E
    jsr $82B4
    ldx.w $1C87,y
    dex
    dex
    lda.w #$B04F
    jsr $82B4
    rts

SetupBeamRefillRight:
    lda.w $0B02
    and.w #$000F
    bne RejectBeamRefill
    lda.w $0A1C
    cmp.w #$008A
    bne RejectBeamRefill
    lda.w $0A1E
    bit.w #$0004
    beq RejectBeamRefill
    lda.w !ammo
    cmp.w !capacity
    bcs RejectBeamRefill
    lda.w $1C87,y
    dec
    dec
    jmp $B146

SetupBeamRefillLeft:
    lda.w $0B02
    and.w #$000F
    cmp.w #$0001
    bne RejectBeamRefill
    lda.w $0A1C
    cmp.w #$0089
    bne RejectBeamRefill
    lda.w $0A1E
    bit.w #$0008
    beq RejectBeamRefill
    lda.w !ammo
    cmp.w !capacity
    bcs RejectBeamRefill
    lda.w $1C87,y
    inc
    inc
    jmp $B146

RejectBeamRefill:
    lda.w #$0000
    sta.w $1C37,y
    sec
    rts

StationIdle:
    dw $8A24, StationActive
.idle:
    dw $0006, StationFrame0
    dw $0006, StationFrame1
    dw $0006, StationFrame2
    dw $8724, .idle

StationActive:
    dw BranchIfBeamAmmoFull, StationIdle
    dw $874E : db $10
.animate:
    dw $0002, StationFrame0
    dw $0002, StationFrame1
    dw $0002, StationFrame2
    dw $873F, .animate
    dw $8724, StationActive

StationRight:
    dw BranchIfBeamAmmoFull, .done
    dw $8C10 : db $37
    dw $0006,$9FB5
    dw $0060,$9FBB
    dw RefillBeamAmmo, .unlock
    dw $0001,$9FBB               ; let the HUD update before opening the message
    dw ShowBeamRefillMessage
.unlock:
    dw UnlockAfterBeamRefill
    dw $0006,$9FBB
    dw $8C10 : db $38
    dw $0006,$9FBB
    dw $0006,$9FB5
.done:
    dw $86BC

StationLeft:
    dw BranchIfBeamAmmoFull, .done
    dw $8C10 : db $37
    dw $0006,$9FC1
    dw $0060,$9FC7
    dw RefillBeamAmmo, .unlock
    dw $0001,$9FC7
    dw ShowBeamRefillMessage
.unlock:
    dw UnlockAfterBeamRefill
    dw $0006,$9FC7
    dw $8C10 : db $38
    dw $0006,$9FC7
    dw $0006,$9FC1
.done:
    dw $86BC

BranchIfBeamAmmoFull:
    lda.w !ammo
    cmp.w !capacity
    bcc .stay
    lda.w #$0001
    jsl $90F084
    lda.w $0000,y
    tay
    rts
.stay:
    iny
    iny
    rts

RefillBeamAmmo:
    lda.w !capacity
    cmp.w !ammo
    beq .skipMessage
    sta.w !ammo
    iny
    iny
    rts
.skipMessage:
    lda.w $0000,y
    tay
    rts

ShowBeamRefillMessage:
    lda.w #!beamRefillMessage
    jsl $858080
    rts

UnlockAfterBeamRefill:
    phx
    phy
    lda.w #$0001
    jsl $90F084
    ply
    plx
    rts

StationFrame0:
    dw $0001,$80F0
    db $00,$FF
    dw $0001,$10F3,$0000
StationFrame1:
    dw $0001,$80F1
    db $00,$FF
    dw $0001,$10F3,$0000
StationFrame2:
    dw $0001,$80F2
    db $00,$FF
    dw $0001,$10F3,$0000

; Install blue station tiles into four unreferenced CRE tile slots after the
; native copies. F0-F3 are unused CRE metatiles. All existing art stays in place.
org $82E41D
    jsl LoadBlueStationTilesInRam
    nop #3
org $82E7A8
    jsl LoadBlueStationTilesInVram
org $82E845
    jsl LoadBlueStationMetatiles
    nop #3
org $82EAF5
    jsl LoadBlueStationMetatiles
    nop #3

org $83D000
LoadBlueStationTilesInRam:
    jsl $80B0FF
    dl $7E7000
    php
    phx
    rep #$30
    ldx.w #$001E
.loop:
    lda.l StationTile0,x
    sta.l $7E7000+(($28D-$280)*32),x
    lda.l StationTile1,x
    sta.l $7E7000+(($29D-$280)*32),x
    lda.l StationTile2,x
    sta.l $7E7000+(($2E6-$280)*32),x
    lda.l StationTile3,x
    sta.l $7E7000+(($2E7-$280)*32),x
    dex
    dex
    bpl .loop
    plx
    plp
    rtl

macro vramTile(tile, data)
    lda.w #<tile>*16
    sta.w $2116
    ldx.w #$0000
?loop:
    lda.l <data>,x
    sta.w $2118
    inx
    inx
    cpx.w #$0020
    bcc ?loop
endmacro

LoadBlueStationTilesInVram:
    jsl $80B271
    php
    phx
    rep #$30
    %vramTile($28D, StationTile0)
    %vramTile($29D, StationTile1)
    %vramTile($2E6, StationTile2)
    %vramTile($2E7, StationTile3)
    plx
    plp
    rtl

LoadBlueStationMetatiles:
    jsl $80B0FF
    dl $7EA000
    php
    phx
    rep #$30
    ldx.w #$001E
.loop:
    lda.l StationMetatiles,x
    sta.l $7EA780,x
    dex
    dex
    bpl .loop
    plx
    plp
    rtl

warnpc $83D100
; The editor reads this contiguous asset from the bundled IPS for the room preview.
org $83D100
StationMetatiles:
incbin "station_metatiles.bin"
StationTile0:
incbin "station_0.bin"
StationTile1:
incbin "station_1.bin"
StationTile2:
incbin "station_2.bin"
StationTile3:
incbin "station_3.bin"

org $89F400
incbin "expansion.4bpp"

; Drop table entries are species word and two byte weights, ending on species
; zero. The vanilla roll (including its low-energy protection) comes first.
org $B4F800
BeamAmmoStartingAmount:
    dw 30
BeamAmmoExpansionAmount:
    dw 10
BeamAmmoSignature:
    dw $B34A
BeamAmmoDropWeights:
    fillbyte $00
    fill $302                    ; 192 enemy records plus a two-byte terminator
BeamAmmoSmallDropAmount:
    dw 2
BeamAmmoBigDropAmount:
    dw 3
warnpc $B4FB0C

org $86EEB1
    jsr SelectPickup
org $86EEB7
    dw $0009
org $86EEC1
    dw DropLists
org $86EF3E
    jsr SelectSpawnedPickup
    nop #4
org $86EF48
    dw $0009
org $86EF52
    dw DropLists
org $86F028
    dw CollectPickup
org $86F08F
    dw CollectPickup

org $8683D6
    jsr SelectDropSpritemap
    bcs SkipEnemyProjectileDraw  ; drop tile transfer couldn't fit this frame
    nop
org $868426
SkipEnemyProjectileDraw:

; Golden Torizo's vanilla death routine passes Bomb Torizo's header.
org $A0BAFA
    lda.w #$EF7F

; These encounters start an escape instead of calling a death-drop routine.
org $A6C131
    jsl CeresRidleyReward
org $A9B30F
    jsl MotherBrainReward

org $86F600
SelectSpawnedPickup:
    ; X points to the projectile definition here. Y is the new projectile slot.
    phx
    tyx
    sta.l $7EF3C8,x
    jsr SelectPickup
    plx
    cmp.w #$0000
    rts

SelectPickup:
    jsr $F106                    ; vanilla drop and health hysteresis
    cmp.w #$0006
    bne .remember
    lda.w #$0009                 ; outside the expanded pickup table
.remember:
    pha
    phx
    phy
    lda.w $0E1A
    and.w #$00FF
    bne .native
    lda.w !ammo
    cmp.w !capacity
    bcs .native
    lda.l $7EF3C8,x
    tay
    ldx.w #$0000
.find:
    lda.l BeamAmmoDropWeights,x
    beq .native
    tya
    cmp.l BeamAmmoDropWeights,x
    beq .roll
    inx
    inx
    inx
    inx
    bra .find
.roll:
    lda.l BeamAmmoDropWeights+2,x
    beq .native
    pha
    phx
.random:
    jsl $808111
    and.w #$00FF
    beq .random
    dec
    plx
    tay
    pla
    pha
    and.w #$00FF
    sta $01,s
    tya
    sec
    sbc $01,s
    tay
    pla
    bcc .one
    lda.l BeamAmmoDropWeights+2,x
    xba
    and.w #$00FF
    pha
    tya
    cmp $01,s
    pla
    bcs .native
    lda.w #$0008
    bra .chosen
.one:
    lda.w #$0007
.chosen:
    ply
    plx
    sta $01,s
    pla
    rts
.native:
    ply
    plx
    pla
    rts

DropLists:
    dw $0000,$ED8D,$EDA3,$EDEB,$EDB9,$EDDD,$0000,SmallAmmoDrop,BigAmmoDrop
CollectPickup:
    dw $0000,$F0BB,$F0CA,$F0D9,$F0E8,$F0F7,$0000,CollectSmallAmmo,CollectBigAmmo

SmallAmmoDrop:
    dw $0008,$B281,$0008,$B288,$0008,$B28F,$0008,$B296,$81AB,SmallAmmoDrop
BigAmmoDrop:
    dw $0008,$B29D,$0008,$B2B3,$0008,$B2C9,$0008,$B2DF,$81AB,BigAmmoDrop

CollectSmallAmmo:
    lda.l BeamAmmoSmallDropAmount
    bra CollectBeamDrop
CollectBigAmmo:
    lda.l BeamAmmoBigDropAmount
CollectBeamDrop:
    jsl BeamAmmoRestore
    lda.w #$0003
    jsl $8090C1
    rts

CeresRidleyReward:
    jsl $8081A6                 ; original SetBossBitsInAForCurrentArea
    php
    rep #$20
    pha
    lda.w #$E13F
    bra SpawnEscapeReward

MotherBrainReward:
    jsl $8081A6
    php
    rep #$20
    pha
    lda.w #$EC7F
SpawnEscapeReward:
    ; Drop at Samus so the reward is reachable when the timer starts.
    pha
    lda.b $12
    pha
    lda.b $14
    pha
    lda.l $7E0AF6
    sta.b $12
    lda.l $7E0AFA
    sta.b $14
    lda $05,s                   ; enemy header saved below the two coordinates
    jsl $A0920E                 ; Spawn_Enemy_Drops preserves X and Y
    pla
    sta.b $14
    pla
    sta.b $12
    pla
    pla
    plp
    rtl
warnpc $86F800

; These dust-cloud copies of the native energy pickup maps are unused.
org $8DB281
incbin "drop_spritemaps.bin"
warnpc $8DB2E6

; Stream one frame of each pickup through the three tiles normally used by
; big energy. Sharing the visual phase lets both colors keep the exact native
; frames without borrowing beam, Grapple, or room-specific graphics slots.
org $86F800
SelectDropSpritemap:
    ldy.w $1B6B,x                ; displaced spritemap load
    cpy.w #$B281
    bcc .native
    cpy.w #$B2E6
    bcc .ammo
    cpy.w #$C080                 ; native big energy maps
    bcc .native
    cpy.w #$C0C9
    bcs .native
    jsr QueueDropTiles
    bcs .return
    ldy.w #$C080                 ; original layout of the four tile-$44 quarters
    cmp.w #$0006
    bne .native
    ldy.w #$C0C2                 ; vanilla fourth frame uses its own tile $42
    bra .native
.ammo:
    jsr QueueDropTiles
    bcs .return
    phx
    asl                         ; each instruction-list frame is two words
    tax
    cpy.w #$B29D
    bcs .big
    lda.l SmallAmmoDrop+2,x
    bra .select
.big:
    lda.l BigAmmoDrop+2,x
.select:
    tay
    plx
.native:
    lda.w $19BB,x                ; displaced graphics index load
    clc
.return:
    rts

QueueDropTiles:
    ; Return the phase as a word index in A, or set carry if the queue is full.
    phx
    ldx.w $0330
    cpx.w #$0007
    bcc .enqueue
    lda.b $CE,x                  ; VRAM destination of the previous queue entry
    cmp.w #!dropTileVram
    beq .queued
.enqueue:
    cpx.w #$01FA                 ; seven bytes must fit in the 512-byte queue
    bcs .full
    lda.w #$0060
    sta.b $D0,x
    jsr DropPhase
    tax
    lda.l DropTileSources,x
    ldx.w $0330
    sta.b $D2,x
    lda.w #DropTiles>>16
    sta.b $D4,x
    lda.w #!dropTileVram
    sta.b $D5,x
    txa
    clc
    adc.w #$0007
    sta.w $0330
.queued:
    jsr DropPhase
    clc
.full:
    plx
    rts

DropPhase:
    lda.w $05B6                  ; accepted NMI frames, stable while drawing OAM
    and.w #$0018                ; eight frames per cel, like the native pickups
    lsr
    lsr
    rts

DropTileSources:
    dw DropTiles,DropTiles+$60,DropTiles+$C0,DropTiles+$120
warnpc $86F900

org $86F900
DropTiles:
    incbin "drop_tiles.4bpp"
warnpc $86FA80
