; Reject ordinary Morph Ball bombs at doors. Build against vanilla NTSC.
lorom

!regularBomb = $0500
!powerBomb = $0300
!plmShot = $1D77

; Blue doors already reject power bombs. Keep that behavior and add bombs.
org $84C7C4
    jsr BlueDoorIgnoresBomb

; Unlocked grey doors use the generic any-shot pre-instruction. Redirect
; only the doors, so other PLMs that use the generic routine still work.
org $84BA99                    ; Bomb Torizo grey door
    dw GreyDoorShot
org $84BE8A                    ; left
    dw GreyDoorShot
org $84BEF3                    ; right
    dw GreyDoorShot
org $84BF5C                    ; up
    dw GreyDoorShot
org $84BFC5                    ; down
    dw GreyDoorShot

org $84F8C0
BlueDoorIgnoresBomb:
    cmp.w #!regularBomb
    beq .return
    cmp.w #!powerBomb
.return:
    rts

GreyDoorShot:
    lda.w !plmShot,x
    and.w #$0F00
    cmp.w #!regularBomb
    beq .ignore
    jmp $BD0F                  ; native go-to-link-if-shot pre-instruction
.ignore:
    stz.w !plmShot,x
    rts
warnpc $84F8E0
